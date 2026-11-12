package integration;
import simulation.*;
import java.util.*;
public class SwuSceneTest {
 @SuppressWarnings("unchecked") public static void main(String[] args){
  VirtualTrafficSimulationService service=new VirtualTrafficSimulationService();
  Map<String,Object> initial=service.start("beibei-district","无人车从西南大学出发前往吾悦广场，避开拥堵并请求无人机和路侧单元协同");
  Map<String,Object> world=(Map<String,Object>)initial.get("world"),network=(Map<String,Object>)world.get("roadNetwork");
  require(network.containsKey("geographicSource"),"scene publishes actual geography source");
  require(((List<?>)network.get("routes")).size()>=2,"actual road graph supplies multiple route candidates for Agent evaluation");
  List<Map<String,Object>> nodes=(List<Map<String,Object>>)network.get("nodes"),edges=(List<Map<String,Object>>)network.get("edges");
  require(nodes.stream().anyMatch(n->String.valueOf(n.get("label")).contains("西南大学")),"university landmark exists");
  require(nodes.stream().anyMatch(n->String.valueOf(n.get("label")).contains("天生丽街")),"Lijie landmark exists");
  require(edges.stream().allMatch(e->e.get("geometry") instanceof List && ((List<?>)e.get("geometry")).size()>1),"every road carries OSM geometry");
  require(edges.stream().allMatch(e->e.get("osmWayIds") instanceof List && !((List<?>)e.get("osmWayIds")).isEmpty()),"every road is traceable to actual OSM ways");
  require(((Number)initial.get("currentTick")).intValue()==0,"scene starts without advancing time");
  Map<String,Map<String,Object>> index=new HashMap<>();for(Map<String,Object> n:nodes)index.put(String.valueOf(n.get("nodeId")),n);
  for(Map<String,Object> e:edges){List<List<Double>> shape=(List<List<Double>>)e.get("geometry");Map<String,Object> a=index.get(e.get("fromNodeId")),b=index.get(e.get("toNodeId"));require(a!=null&&b!=null,"road endpoints refer to actual scene nodes");require(((Number)a.get("lng")).doubleValue()==shape.get(0).get(0),"OSM geometry starts at the road node");require(((Number)b.get("lng")).doubleValue()==shape.get(shape.size()-1).get(0),"OSM geometry ends at the road node");}
  for(int i=1;i<=4;i++){
   SimulationTickResult tick=service.tick();require(tick.tick==i,"manual ticks advance exactly once");
   if(i==3){Map<String,Object> roads=(Map<String,Object>)tick.worldState.get("roadNetwork");require(((List<Map<String,Object>>)roads.get("edges")).stream().anyMatch(e->String.valueOf(e.get("event")).startsWith("模拟事故")),"scheduled accident is present on the actual road at tick 3");}
   require(!tick.agentAdvice.isEmpty()&&!tick.conflictResolution.isEmpty(),"scene still runs device advice and conflict resolution");
   require(tick.ddsMessages.stream().allMatch(e->Integer.valueOf(tick.tick).equals(e.get("tick"))),"DDS evidence belongs to the scene tick");
  }
  System.out.println("[PASS] SWU geography -> simulation road graph -> devices/traffic -> DDS/advice/decision");
 }
 static void require(boolean b,String s){if(!b)throw new AssertionError(s);}
}
