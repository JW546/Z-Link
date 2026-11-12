package integration;
import server.*;import com.google.gson.*;import planner.*;import java.util.*;
public class ModuleServicesTest {
 static final Gson JSON=new Gson();
 static Map<String,Object> call(String role,String action,Object input){return ModuleServices.handle(role,action,JSON.toJsonTree(input).getAsJsonObject());}
 public static void main(String[] args){
  Map<String,Object> contract=call("intent","scene-contract",Map.of("text","从西南大学到吾悦广场，优先安全","missionId","TEST-MODULE","source","西南大学","destination","吾悦广场","lat",29.8245,"lng",106.419267));
  if(!String.valueOf(contract.get("dslCode")).contains("吾悦广场"))throw new AssertionError("intent service lost destination");
  boolean rejected=false;try{call("communication","adapt-contract",Map.of());}catch(IllegalArgumentException expected){rejected=true;}if(!rejected)throw new AssertionError("missing DSL accepted");
  var adapted=call("communication","adapt-contract",Map.of("dsl_contract",contract.get("dslCode"),"mission_id","TEST-MODULE"));
  if(!"urban.RuntimeIntentContract".equals(adapted.get("idlType")))throw new AssertionError("IDL not adapted");
  call("device-state","snapshot",Map.of("missionId","TEST-MODULE","tick",2,"devices",List.of(Map.of("deviceId","CAR","speedMps",0))));
  rejected=false;try{call("device-state","snapshot",Map.of("missionId","TEST-MODULE","tick",1,"devices",List.of()));}catch(IllegalArgumentException expected){rejected=true;}
  if(!rejected||((Number)call("device-state","latest",Map.of()).get("tick")).intValue()!=2)throw new AssertionError("stale state overwrote current state");
  var routes=List.of(new RouteCandidate("short",2,.95,.8,0,.9,.8,1,0,0,0),new RouteCandidate("safe",5,.1,.1,0,.9,.8,1,0,0,0));
  var evaluation=call("evaluation","compare",Map.of("candidates",routes,"missionId","TEST-MODULE","tick",2));
  if(!"short".equals(((Map<?,?>)evaluation.get("dijkstraBaseline")).get("routeId"))||!"safe".equals(((Map<?,?>)evaluation.get("riskAware")).get("routeId")))throw new AssertionError("baseline and policy not evaluated separately on supplied candidates");
  var record=Map.of("missionId","TEST-MODULE","tick",2,"finalDecision",Map.of("route","safe"));call("explanation","record",record);call("explanation","record",record);
  var history=call("explanation","history",Map.of());if(((Number)history.get("count")).intValue()!=1)throw new AssertionError("duplicate mission/tick evidence");
  for(String role:ModuleServices.ROLES)if(!ServiceRouting.owner("/api/modules/"+role+"/latest").equals(role))throw new AssertionError("module ownership");
  System.out.println("PASS actual contract adaptation, state ordering, common-input baseline comparison, idempotent evidence and module ownership");
 }
}
