package integration;
import simulation.*;import java.util.*;
public class SceneTopicEvidenceTest {
 @SuppressWarnings("unchecked") public static void main(String[] args){
  VirtualTrafficSimulationService service=new VirtualTrafficSimulationService();service.start("beibei-district","从西南大学到吾悦广场，优先安全，遇到拥堵请无人机和路侧单元协同");
  Map<String,Object> firstEvidence=null;double initial=0;boolean incident=false;Set<String> ids=new HashSet<>();
  for(int tick=1;tick<=10;tick++){
   SimulationTickResult result=service.tick();Map<String,Object> network=(Map<String,Object>)result.worldState.get("roadNetwork");List<Map<String,Object>> edges=(List<Map<String,Object>>)network.get("edges");
   Map<String,Map<String,Object>> byId=new HashMap<>();for(Map<String,Object> edge:edges)byId.put((String)edge.get("edgeId"),edge);
   for(Map<String,Object> event:result.ddsMessages){
    if(!"PUBLISH".equals(event.get("operation")))continue;
    if(!ids.add((String)event.get("messageId")))throw new AssertionError("message identity reused");
    Map<String,Object> payload=(Map<String,Object>)event.get("payload"),context=(Map<String,Object>)payload.get("sceneContext");
    if("vehicle/status/telemetry".equals(event.get("topic"))&&"AFTER_DECISION".equals(payload.get("phase"))){
     Map<String,Object> vehicle=(Map<String,Object>)result.worldState.get("vehicle");
     if(!(payload.get("speedMps") instanceof Number)||Math.abs(((Number)payload.get("speedMps")).doubleValue()-((Number)vehicle.get("speedMps")).doubleValue())>.001)throw new AssertionError("published speed differs from actual execution");
     if(!payload.containsKey("positionLabel")||!payload.containsKey("totalTravelMeters"))throw new AssertionError("missing concrete movement facts");
    }
    if("drone/traffic/observation".equals(event.get("topic"))&&!(payload.get("observationRoadIds") instanceof List))throw new AssertionError("observation roads not distinguished from recommended roads");
    if(context==null||((Number)context.get("tick")).intValue()!=tick||!"PROJECT_SIMULATION".equals(context.get("trafficSource")))throw new AssertionError("missing matching scene tick/source");
    List<Map<String,Object>> roads=(List<Map<String,Object>>)payload.get("roadEvidence");if(roads==null||roads.isEmpty())throw new AssertionError("topic without road evidence "+event.get("topic"));
    for(Map<String,Object> road:roads){Map<String,Object> edge=byId.get(road.get("edgeId"));if(edge==null||!Objects.equals(road.get("roadName"),edge.get("label"))||Math.abs(((Number)road.get("congestionLevel")).doubleValue()-((Number)edge.get("congestionLevel")).doubleValue())>.001)throw new AssertionError("message road differs from this tick snapshot");
     if(String.valueOf(road.get("event")).startsWith("模拟事故："))incident=true;
     if(firstEvidence==null){firstEvidence=road;initial=((Number)road.get("congestionLevel")).doubleValue();}
    }
    if("roadside/risk/event".equals(event.get("topic"))){double risk=roads.stream().mapToDouble(r->((Number)r.get("riskScore")).doubleValue()).max().orElse(0);if(Math.abs(risk-((Number)payload.get("riskScore")).doubleValue())>.0001)throw new AssertionError("RSU risk must match controlled roads");}
   }
  }
  if(!incident)throw new AssertionError("stage missed incident road snapshot");
  if(((Number)firstEvidence.get("tick")).intValue()!=1||((Number)firstEvidence.get("congestionLevel")).doubleValue()!=initial)throw new AssertionError("history mutated with current world");
  service.stop();System.out.println("PASS 10-tick road/topic consistency, RSU risk, incident evidence, immutable history and message IDs");
 }
}
