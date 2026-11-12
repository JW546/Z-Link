package utils;

import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.*;

/** Optional local service discovery. DDS topics and Agent decisions remain independent. */
public final class NacosRegistration implements AutoCloseable {
    private final String address;
    private final String parameters;
    private final String beat;
    private final String service;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {Thread t=new Thread(r,"zlink-nacos-registration");t.setDaemon(true);return t;});
    private boolean registered;
    public NacosRegistration(String address, String service, String ip, int port) {
        this.address=address.replaceAll("/+$","");
        this.service=service;
        parameters="serviceName="+encode(service)+"&groupName=DEFAULT_GROUP&ip="+encode(ip)+"&port="+port+"&ephemeral=true";
        beat="{\"serviceName\":\"DEFAULT_GROUP@@"+service+"\",\"ip\":\""+ip+"\",\"port\":"+port+",\"cluster\":\"DEFAULT\",\"weight\":1}";
    }
    public static NacosRegistration startIfConfigured(int port) {
        return startIfConfigured(port,"zlink-intent-collaboration");
    }
    public static NacosRegistration startIfConfigured(int port,String service) {
        String addr=System.getenv("NACOS_SERVER_ADDR");
        if(addr==null||addr.isBlank()) return null;
        NacosRegistration registry=new NacosRegistration(addr,service,"127.0.0.1",port);
        registry.scheduler.scheduleWithFixedDelay(()->{try {registry.renew();} catch(Exception ex){registry.registered=false;System.err.println("[Nacos] registration unavailable: "+ex.getMessage());}},0,5,TimeUnit.SECONDS);
        Runtime.getRuntime().addShutdownHook(new Thread(registry::close,"zlink-nacos-shutdown"));
        return registry;
    }
    public synchronized void renew() throws Exception {
        if(!registered) {
            String response=request("POST","/v1/ns/instance",parameters);
            if(!"ok".equalsIgnoreCase(response.trim()))throw new IllegalStateException("registration rejected: "+response);
            registered=true;
            System.out.println("[Nacos] registered "+service);
        }
        String response=request("PUT","/v1/ns/instance/beat",parameters+"&beat="+encode(beat));
        if(!response.matches("(?s).*\\\"code\\\"\\s*:\\s*10200.*")){registered=false;throw new IllegalStateException("heartbeat rejected: "+response);}
    }
    private String request(String method,String path,String body) throws Exception {
        HttpRequest req=HttpRequest.newBuilder(URI.create(address+path)).timeout(Duration.ofSeconds(3)).header("Content-Type","application/x-www-form-urlencoded").method(method,HttpRequest.BodyPublishers.ofString(body)).build();
        HttpResponse<String> res=client.send(req,HttpResponse.BodyHandlers.ofString());
        if(res.statusCode()!=200)throw new IllegalStateException("HTTP "+res.statusCode());
        return res.body();
    }
    private static String encode(String value){return URLEncoder.encode(value,StandardCharsets.UTF_8);}
    @Override public synchronized void close(){scheduler.shutdownNow();if(registered)try{request("DELETE","/v1/ns/instance",parameters);}catch(Exception ignored){}registered=false;}
}
