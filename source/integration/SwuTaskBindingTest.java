package integration;
import simulation.*;import java.util.*;
public class SwuTaskBindingTest {
 @SuppressWarnings("unchecked") public static void main(String[] args){
  VirtualTrafficSimulationService service=new VirtualTrafficSimulationService();
  Map<String,Object> state=service.start("beibei-district","从天生丽街到吾悦广场，优先安全并让无人机和路侧单元协同");
  Map<String,Object> world=(Map<String,Object>)state.get("world"),network=(Map<String,Object>)world.get("roadNetwork");
  check("lijie".equals(network.get("originNodeId")),"explicit task origin is bound to Lijie");
  check("mall".equals(network.get("destinationNodeId")),"task destination is bound to mall");
  for(Map<String,Object> route:(List<Map<String,Object>>)network.get("routes")){List<?> path=(List<?>)route.get("nodeIds");check("lijie".equals(path.get(0))&&"mall".equals(path.get(path.size()-1)),"every candidate matches this task's endpoints");}
  Map<String,Object> first=null;
  for(int tick=1;tick<=8;tick++){SimulationTickResult result=service.tick();Map<String,Object> car=(Map<String,Object>)result.worldState.get("vehicle");if(first==null)first=car;else{double delta=Math.hypot(((Number)first.get("lat")).doubleValue()-((Number)car.get("lat")).doubleValue(),((Number)first.get("lng")).doubleValue()-((Number)car.get("lng")).doubleValue());check(delta<.002,"vehicle never teleports between candidate paths");first=car;}check(!result.agentAdvice.isEmpty(),"devices advise during travel");}
  boolean arrived=false;for(int i=9;i<=400;i++){SimulationTickResult tick=service.tick();Map<String,Object> car=(Map<String,Object>)tick.worldState.get("vehicle");if("ARRIVED".equals(car.get("missionStatus"))){arrived=true;System.out.println("[PASS] task reaches destination at tick "+tick.tick);break;}}check(arrived,"continuous execution eventually reaches the bound destination");
  boolean rejected=false;try{service.start("beibei-district","从天生丽街到北京天安门");}catch(IllegalArgumentException expected){rejected=true;}check(rejected,"outside scene destination is rejected instead of a canned route");
  System.out.println("[PASS] task endpoints -> independent scene -> continuous motion and communication");
 }
 static void check(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
}
