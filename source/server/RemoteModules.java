package server;
import com.google.gson.*;
import com.alibaba.csp.sentinel.Entry;
import java.net.*;import java.net.http.*;import java.time.Duration;import java.util.*;

/** Synchronous module RPC, discovered in Nacos and traced with the caller's active context. No fabricated fallback. */
public final class RemoteModules {
 private static final Gson JSON=new Gson();
 private static final HttpClient HTTP=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
 public static boolean enabled(){return Boolean.getBoolean("zlink.remote.modules");}
 public static void requireAvailable(String... roles){
  if(!enabled())return;
  for(String role:roles)try{
   URI uri=ServiceRouting.discover(System.getenv("NACOS_SERVER_ADDR"),ServiceRouting.serviceName(role)).resolve("/api/health");
   var request=HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(3)).GET();
   try(RequestTracing scope=RequestTracing.exit(request,"/api/health",uri.getAuthority())){
    var response=HTTP.send(request.build(),HttpResponse.BodyHandlers.ofString());scope.status(response.statusCode());
    JsonObject health=JsonParser.parseString(response.body()).getAsJsonObject();
    if(response.statusCode()!=200||!health.get("serviceRole").getAsString().equals(role))throw new java.io.IOException("Module health check failed");
   }
  }catch(Exception failure){if(failure instanceof InterruptedException)Thread.currentThread().interrupt();throw new IllegalStateException("Required module unavailable before scene mutation: "+role,failure);}
 }
 @SuppressWarnings("unchecked") public static Map<String,Object> call(String role,String action,Object payload){
  String path="/api/modules/"+role+"/"+action;
  try(Entry entry=TrafficGovernance.downstream(role)){
   URI uri=ServiceRouting.discover(System.getenv("NACOS_SERVER_ADDR"),ServiceRouting.serviceName(role)).resolve(path);
   var request=HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(12)).header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(JSON.toJson(payload)));
   try(RequestTracing scope=RequestTracing.exit(request,path,uri.getAuthority())){
    try{
     var response=HTTP.send(request.build(),HttpResponse.BodyHandlers.ofString());scope.status(response.statusCode());
     if(response.statusCode()!=200)throw new java.io.IOException(role+" HTTP "+response.statusCode()+": "+response.body());
     return JSON.fromJson(response.body(),Map.class);
    }catch(Exception failure){scope.error(failure);TrafficGovernance.failed(failure,entry);throw failure;}
   }
  }catch(Exception failure){if(failure instanceof InterruptedException)Thread.currentThread().interrupt();throw new IllegalStateException("Module "+role+"/"+action+" unavailable: "+failure.getMessage(),failure);}
 }
}
