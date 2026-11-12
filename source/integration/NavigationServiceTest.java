package integration;
import utils.NavigationService;
import com.google.gson.*;
import java.util.*;
public class NavigationServiceTest {
 static JsonObject json(String s){return JsonParser.parseString(s).getAsJsonObject();}
 public static void main(String[] args){
  NavigationService.Transport transport=path->{
   if(path.contains("regeo"))return json("{\"regeocode\":{\"addressComponent\":{\"citycode\":\"023\"}}}");
   if(path.contains("place/text"))return json("{\"pois\":[{\"name\":\"吾悦广场店酒店-停车场\",\"location\":\"106.4101,29.8101\"},{\"name\":\"吾悦广场\",\"location\":\"106.42,29.82\"}]}");
   return json("{\"route\":{\"paths\":[{\"distance\":\"2300\",\"duration\":\"420\",\"steps\":[{\"instruction\":\"前方右转\",\"polyline\":\"106.41,29.81;106.415,29.815;106.42,29.82\"}]}]}}");
  };
  Map<String,Object> result=new NavigationService("fixture",transport).route(106.41,29.81,"吾悦广场");
  require(Boolean.TRUE.equals(result.get("ok")),"route succeeds");require(Double.valueOf(2300).equals(result.get("distanceMeters")),"actual route distance");require(Double.valueOf(420).equals(result.get("durationSeconds")),"actual route duration");
  NavigationService missing=new NavigationService("fixture",path->{if(path.contains("direction"))return json("{\"route\":{\"paths\":[{\"distance\":\"100\",\"duration\":\"10\",\"steps\":[]}]}}");return transport.get(path);});
  Map<String,Object> failed=missing.route(106.41,29.81,"吾悦广场");require(Boolean.FALSE.equals(failed.get("ok")),"no geometry rejected");require(failed.containsKey("destination"),"destination retained when driving fails");require(!failed.containsKey("distanceMeters"),"no fabricated metrics");
  require(Boolean.FALSE.equals(new NavigationService("",transport).route(106.41,29.81,"吾悦广场").get("ok")),"missing key fails");
  require(Boolean.FALSE.equals(new NavigationService("fixture",transport).route(Double.NaN,29,"吾悦广场").get("ok")),"invalid origin fails");
  System.out.println("[PASS] real-navigation response geometry, metrics and explicit failure paths");
 }
 static void require(boolean value,String message){if(!value)throw new AssertionError(message);}
}
