package integration;
import server.ServiceRouting;
import com.sun.net.httpserver.*;
import java.net.*;import java.net.http.*;import java.util.*;import java.nio.charset.StandardCharsets;
public class ServiceRoutingTest {
 public static void main(String[] args)throws Exception{
  if(!ServiceRouting.owner("/api/simulation/tick").equals("simulation")||!ServiceRouting.owner("/api/navigation/route").equals("navigation")||!ServiceRouting.owner("/api/agent/plan").equals("intent"))throw new AssertionError("wrong ownership");
  boolean[] fail={false};int[] calls={0};
  HttpServer worker=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);worker.createContext("/api/simulation/tick",e->{calls[0]++;byte[] body=e.getRequestBody().readAllBytes();e.getResponseHeaders().set("Content-Type","application/json");e.sendResponseHeaders(fail[0]?500:400,body.length);e.getResponseBody().write(body);e.close();});worker.start();
  boolean[] healthy={true};
  HttpServer registry=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);registry.createContext("/nacos/v1/ns/instance/list",e->{String json="{\"hosts\":[{\"ip\":\"127.0.0.1\",\"port\":"+worker.getAddress().getPort()+",\"healthy\":"+healthy[0]+",\"enabled\":true}]}";byte[] bytes=json.getBytes(StandardCharsets.UTF_8);e.sendResponseHeaders(200,bytes.length);e.getResponseBody().write(bytes);e.close();});registry.start();
  String address="http://127.0.0.1:"+registry.getAddress().getPort()+"/nacos";
  HttpServer gateway=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);gateway.createContext("/api/simulation/tick",e->ServiceRouting.forward(e,address,"simulation"));gateway.start();
  try{
   URI uri=URI.create("http://127.0.0.1:"+gateway.getAddress().getPort()+"/api/simulation/tick");HttpClient client=HttpClient.newHttpClient();
   HttpRequest request=HttpRequest.newBuilder(uri).POST(HttpRequest.BodyPublishers.ofString("{\"tick\":3}")).build();
   HttpResponse<String> res=client.send(request,HttpResponse.BodyHandlers.ofString());if(res.statusCode()!=400||!res.body().equals("{\"tick\":3}")||!res.headers().firstValue("X-ZLink-Service").orElse("").equals("zlink-simulation"))throw new AssertionError("request/status/evidence not preserved");
   healthy[0]=false;res=client.send(request,HttpResponse.BodyHandlers.ofString());if(res.statusCode()!=503||!res.body().contains("No healthy Nacos instance"))throw new AssertionError("unavailable service falsely succeeds");
   healthy[0]=true;fail[0]=true;
   var rule=new com.alibaba.csp.sentinel.slots.block.degrade.DegradeRule("downstream:simulation");rule.setGrade(com.alibaba.csp.sentinel.slots.block.RuleConstant.DEGRADE_GRADE_EXCEPTION_RATIO);rule.setCount(.5);rule.setMinRequestAmount(1);rule.setTimeWindow(1);rule.setStatIntervalMs(10000);com.alibaba.csp.sentinel.slots.block.degrade.DegradeRuleManager.loadRules(List.of(rule));
   res=client.send(request,HttpResponse.BodyHandlers.ofString());if(res.statusCode()!=500)throw new AssertionError("worker error not preserved");
   int before=calls[0];res=client.send(request,HttpResponse.BodyHandlers.ofString());if(res.statusCode()!=503||!res.body().contains("SENTINEL_CIRCUIT_OPEN")||calls[0]!=before)throw new AssertionError("open breaker still called downstream");
   Thread.sleep(1100);fail[0]=false;res=client.send(request,HttpResponse.BodyHandlers.ofString());if(res.statusCode()!=400||calls[0]!=before+1)throw new AssertionError("breaker did not recover through actual forwarding");
  }finally{gateway.stop(0);registry.stop(0);worker.stop(0);}
  System.out.println("PASS discovery, ownership, forwarding, status preservation and no local fallback");
 }
}
