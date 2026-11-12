package integration;

import simulation.*;
import java.util.*;

/** Full mission regression: do not reverse an edge just traversed or change the plan mid-edge. */
public class SceneRouteStabilityTest {
 @SuppressWarnings("unchecked") public static void main(String[] args) {
  for(String task:List.of("从西南大学到吾悦广场，优先安全，遇到拥堵请无人机和路侧单元协同", "从天生丽街到吾悦广场，尽快到达", "从吾悦广场到西南大学，优先安全", "从西南大学到天生丽街，尽快到达", "从天生丽街到西南大学，优先安全", "从吾悦广场到天生丽街，尽快到达")) {
   VirtualTrafficSimulationService service=new VirtualTrafficSimulationService();service.start("beibei-district",task);
   String previousEdge="",previousNode="",previousRoute="",lastCompletedEdge="";int switches=0;boolean arrived=false;
   boolean sawCommitment=false;
   for(int i=1;i<=350;i++) {
    SimulationTickResult tick=service.tick();Map<String,Object> car=(Map<String,Object>)tick.worldState.get("vehicle");
    String edge=String.valueOf(car.get("roadEdgeId")),node=String.valueOf(car.get("roadNodeId")),route=String.valueOf(car.get("currentRouteId"));
    Map<String,Object> stability=(Map<String,Object>)tick.conflictResolution.get("executionStability");
    if(stability==null||!route.equals(stability.get("executedRoute"))||!route.equals(tick.finalDecision.get("route")))throw new AssertionError("execution, explanation and decision disagree");
    if(!previousEdge.isEmpty())sawCommitment=true;
    if(!previousEdge.isEmpty()&&!previousNode.equals(node))lastCompletedEdge=previousEdge;
    if(previousEdge.isEmpty()&&!edge.isEmpty()&&edge.equals(lastCompletedEdge))throw new AssertionError(task+" tick="+i+" immediately reverses completed edge "+edge);
    if(!previousEdge.isEmpty()&&previousEdge.equals(edge)&&!previousRoute.equals(route))throw new AssertionError(task+" tick="+i+" changes route mid-edge: "+previousRoute+" -> "+route);
    if(!previousRoute.isEmpty()&&!previousRoute.equals(route))switches++;
    previousEdge=edge;previousNode=node;previousRoute=route;
    if("ARRIVED".equals(car.get("missionStatus"))){arrived=true;System.out.println("Arrived tick="+i+" switches="+switches+" task="+task);break;}
   }
   service.stop();if(!arrived||!sawCommitment)throw new AssertionError("Mission did not execute a complete stable trip: "+task);
  }
  System.out.println("[PASS] stable execution across full missions");
 }
}
