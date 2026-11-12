package integration;
import com.sun.net.httpserver.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import utils.NacosRegistration;
public class NacosRegistrationTest {
 public static void main(String[] args)throws Exception{
  List<String> methods=new ArrayList<>();boolean[] fail={false};
  HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
  server.createContext("/nacos/v1/ns/instance",e->{methods.add(e.getRequestMethod());String body=new String(e.getRequestBody().readAllBytes(),StandardCharsets.UTF_8);if(!body.contains("serviceName=test")||!body.contains("port=8123"))throw new AssertionError(body);String response=fail[0]?"denied":e.getRequestURI().getPath().endsWith("/beat")?"{\"code\":10200}":"ok";byte[] bytes=response.getBytes(StandardCharsets.UTF_8);e.sendResponseHeaders(200,bytes.length);e.getResponseBody().write(bytes);e.close();});server.start();
  try(NacosRegistration registration=new NacosRegistration("http://127.0.0.1:"+server.getAddress().getPort()+"/nacos","test","127.0.0.1",8123)){
   registration.renew();registration.renew();if(!methods.equals(List.of("POST","PUT","PUT")))throw new AssertionError(methods);
   fail[0]=true;boolean rejected=false;try{registration.renew();}catch(IllegalStateException expected){rejected=true;}if(!rejected)throw new AssertionError("failed heartbeat falsely accepted");
   fail[0]=false;registration.renew();
  }finally{server.stop(0);}
  if(!methods.get(methods.size()-1).equals("DELETE"))throw new AssertionError("missing deregistration");
  System.out.println("PASS registration, heartbeat, rejection, recovery and deregistration");
 }
}
