package server;
import com.google.gson.*;
import agent.MissionDslModel;
import dds.*;
import planner.*;
import decision.ConflictResolver;
import java.util.*;

/** Six deployable business modules. Each process owns its own module state. */
public final class ModuleServices {
 public static final Set<String> ROLES=Set.of("intent","communication","device-state","planning","explanation","evaluation");
 private static final Gson JSON=new Gson();
 private static Map<String,Object> latestDevices=new LinkedHashMap<>();
 private static final LinkedHashMap<String,Map<String,Object>> decisions=new LinkedHashMap<>();
 private static Map<String,Object> latestExplanation=new LinkedHashMap<>();
 private static Map<String,Object> latestEvaluation=new LinkedHashMap<>();
 private static long contractsAdapted;
 public static boolean readOnly(String role,String action){return action.equals("latest")||action.equals("history")||action.equals("catalog");}
 @SuppressWarnings("unchecked") public static synchronized Map<String,Object> handle(String role,String action,JsonObject input){
  if(role.equals("intent")&&action.equals("scene-contract")){
   var model=MissionDslModel.fromText(input.get("text").getAsString(),input.get("missionId").getAsString(),input.get("source").getAsString(),null);
   model.target=input.get("destination").getAsString();model.sourceCoordinates.put("latitude",input.get("lat").getAsDouble());model.sourceCoordinates.put("longitude",input.get("lng").getAsDouble());model.sourceCoordinates.put("coordinateSystem","WGS84");
   return Map.of("dslCode",model.toDslPreview(),"structuredDsl",model.toMap());
  }
  if(role.equals("communication")&&action.equals("adapt-contract")){
   if(!input.has("dsl_contract")||input.get("dsl_contract").getAsString().isBlank())throw new IllegalArgumentException("DSL contract must be received before IDL adaptation");
   Map<String,Object> result=JSON.fromJson(input,Map.class);result.put("idlType","urban.RuntimeIntentContract");result.put("required_agents",List.of("EGO_CAR","UAV","PEER_CAR","RSU"));
   result.put("default_status_interval_ms",500);contractsAdapted++;return result;
  }
  if(role.equals("communication")&&action.equals("catalog"))return Map.of("contractsAdapted",contractsAdapted,"idlType","urban.RuntimeIntentContract","deliveryOwner","simulation DDS bus");
  if(role.equals("device-state")&&action.equals("snapshot")){
   Map<String,Object> incoming=JSON.fromJson(input,Map.class);
   if(Objects.equals(incoming.get("missionId"),latestDevices.get("missionId"))&&num(incoming,"tick")<num(latestDevices,"tick"))throw new IllegalArgumentException("Out-of-order device snapshot");
   latestDevices=incoming;return Map.of("ok",true,"tick",incoming.get("tick"),"missionId",incoming.get("missionId"));
  }
  if(role.equals("device-state")&&action.equals("latest"))return new LinkedHashMap<>(latestDevices);
  if(role.equals("planning")&&action.equals("resolve")){
   List<DDSMessage> messages=new ArrayList<>();for(JsonElement value:input.getAsJsonArray("messages"))messages.add(JSON.fromJson(value,DDSMessage.class));
   return new ConflictResolver().resolveMessages(messages,input.get("intent").getAsString());
  }
  if(role.equals("evaluation")&&action.equals("compare")){
   List<RouteCandidate> routes=new ArrayList<>();for(JsonElement value:input.getAsJsonArray("candidates"))routes.add(JSON.fromJson(value,RouteCandidate.class));
   if(routes.isEmpty())throw new IllegalArgumentException("Candidate routes required");
   var planner=new RoutePlanningService();var context=PlanningContext.safetyFirst();
   var result=new LinkedHashMap<String,Object>();result.put("candidateRoutes",routes.stream().map(RouteCandidate::toMap).toList());
   result.put("dijkstraBaseline",planner.planDijkstraBaseline(routes).toMap());result.put("greedyBaseline",planner.planGreedyBaseline(routes).toMap());
   result.put("riskAware",planner.planRiskAware(routes,context).toMap());result.put("multiObjective",planner.planMultiObjective(routes,context).toMap());
   result.put("explanation","Baseline and risk-aware policies evaluated against the same current candidate snapshot.");
   if(input.has("tick"))result.put("tick",input.get("tick").getAsInt());if(input.has("missionId"))result.put("missionId",input.get("missionId").getAsString());
   latestEvaluation=result;return result;
  }
  if(role.equals("evaluation")&&action.equals("latest"))return new LinkedHashMap<>(latestEvaluation);
  if(role.equals("explanation")&&action.equals("record")){
   Map<String,Object> record=JSON.fromJson(input,Map.class);String key=record.get("missionId")+":"+input.get("tick").getAsInt();
   try{
    String filename=java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(key.getBytes(java.nio.charset.StandardCharsets.UTF_8)))+".json";
    var directory=java.nio.file.Paths.get(System.getProperty("zlink.explanation.archive","artifacts/explanation-archive"));java.nio.file.Files.createDirectories(directory);
    var target=directory.resolve(filename);var temporary=java.nio.file.Files.createTempFile(directory,"record-",".tmp");
    try{java.nio.file.Files.writeString(temporary,JSON.toJson(input));java.nio.file.Files.move(temporary,target,java.nio.file.StandardCopyOption.REPLACE_EXISTING);}finally{java.nio.file.Files.deleteIfExists(temporary);}
    Map<String,Object> index=new LinkedHashMap<>();index.put("missionId",record.get("missionId"));index.put("tick",record.get("tick"));index.put("finalDecision",record.get("finalDecision"));index.put("recordKey",key);index.put("archiveFile",target.toString());
    decisions.put(key,index);latestExplanation=record;
   }catch(Exception failure){throw new IllegalStateException("Cannot archive decision evidence",failure);}
   while(decisions.size()>512)decisions.remove(decisions.keySet().iterator().next());return Map.of("ok",true,"recordKey",key);
  }
  if(role.equals("explanation")&&action.equals("history"))return Map.of("history",new ArrayList<>(decisions.values()),"count",decisions.size());
  if(role.equals("explanation")&&action.equals("latest"))return new LinkedHashMap<>(latestExplanation);
  throw new IllegalArgumentException("Unsupported module operation: "+role+"/"+action);
 }
 private static double num(Map<String,Object> map,String key){return map.get(key) instanceof Number n?n.doubleValue():-1;}
}
