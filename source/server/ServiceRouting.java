package server;

import com.google.gson.*;
import com.sun.net.httpserver.HttpExchange;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/** Nacos discovery for HTTP service calls; simulation DDS remains inside its owning process. */
public final class ServiceRouting {
    private static final HttpClient CLIENT=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    public static String serviceName(String role){
        return switch(role){case "gateway" -> "zlink-intent-collaboration";case "navigation" -> "zlink-navigation";case "simulation" -> "zlink-simulation";case "intent","communication","device-state","planning","explanation","evaluation" -> "zlink-"+role;default -> throw new IllegalArgumentException("Unknown service role: "+role);};
    }
    public static String owner(String path){
        if(path.startsWith("/api/modules/")){String[] parts=path.split("/");if(parts.length>=4&&ModuleServices.ROLES.contains(parts[3]))return parts[3];}
        // Keep the legacy planning/execution/history state together while the new module endpoints own scene capabilities.
        if(path.startsWith("/api/nlu/")||path.startsWith("/api/agent/")||path.equals("/api/missions")||path.equals("/api/mission/action"))return "intent";
        if(path.startsWith("/api/navigation/"))return "navigation";
        if(path.startsWith("/api/simulation/"))return "simulation";
        return "gateway";
    }
    public static URI discover(String address,String service)throws IOException,InterruptedException{
        HttpRequest req=HttpRequest.newBuilder(URI.create(address.replaceAll("/+$","")+"/v1/ns/instance/list?healthyOnly=true&groupName=DEFAULT_GROUP&serviceName="+URLEncoder.encode(service,StandardCharsets.UTF_8))).timeout(Duration.ofSeconds(3)).GET().build();
        HttpResponse<String> res=CLIENT.send(req,HttpResponse.BodyHandlers.ofString());
        if(res.statusCode()!=200)throw new IOException("Nacos discovery HTTP "+res.statusCode());
        JsonObject data=JsonParser.parseString(res.body()).getAsJsonObject();
        if(data.has("hosts"))for(JsonElement element:data.getAsJsonArray("hosts")){
            JsonObject instance=element.getAsJsonObject();
            if(instance.get("healthy").getAsBoolean()&&instance.get("enabled").getAsBoolean())
                return URI.create("http://"+instance.get("ip").getAsString()+":"+instance.get("port").getAsInt());
        }
        throw new IOException("No healthy Nacos instance for "+service);
    }
    public static void forward(HttpExchange exchange,String address,String role)throws IOException{
        com.alibaba.csp.sentinel.Entry resource=null;
        try{
            resource=TrafficGovernance.downstream(role);
            URI target=discover(address,serviceName(role)).resolve(exchange.getRequestURI().toString());
            byte[] body=exchange.getRequestBody().readAllBytes();
            HttpRequest.Builder request=HttpRequest.newBuilder(target).timeout(Duration.ofSeconds(60)).header("Content-Type","application/json").method(exchange.getRequestMethod(),body.length==0?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofByteArray(body));
            HttpResponse<byte[]> response;
            try(RequestTracing tracing=RequestTracing.exit(request,exchange.getRequestURI().getPath(),target.getAuthority())){
                response=CLIENT.send(request.build(),HttpResponse.BodyHandlers.ofByteArray());tracing.status(response.statusCode());
                if(response.statusCode()>=500)TrafficGovernance.failed(new IOException("Downstream HTTP "+response.statusCode()),resource);
            }
            exchange.getResponseHeaders().set("Content-Type",response.headers().firstValue("Content-Type").orElse("application/json; charset=utf-8"));
            exchange.getResponseHeaders().set("X-ZLink-Service",serviceName(role));
            exchange.sendResponseHeaders(response.statusCode(),response.body().length);
            exchange.getResponseBody().write(response.body());exchange.close();
        }catch(Exception failure){
            boolean blocked=failure instanceof com.alibaba.csp.sentinel.slots.block.BlockException;
            if(!blocked&&resource!=null)TrafficGovernance.failed(failure,resource);
            if(failure instanceof InterruptedException)Thread.currentThread().interrupt();
            byte[] body=new Gson().toJson(java.util.Map.of("ok",false,"stage",blocked?"SENTINEL_CIRCUIT_OPEN":"SERVICE_DISCOVERY_OR_CALL","reason",blocked?"下游服务暂时熔断，请稍后重试。":serviceName(role)+" unavailable: "+failure.getMessage())).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type","application/json; charset=utf-8");
            exchange.sendResponseHeaders(503,body.length);exchange.getResponseBody().write(body);exchange.close();
        }finally{if(resource!=null)resource.exit();}
    }
}
