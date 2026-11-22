package integration;
import simulation.*;
import dds.*;
import java.util.*;
public class CampusKnowledgeTest {
 public static void main(String[] args) {
  var world=VirtualRoadNetwork.swuNeighborhood(.72,.35);
  var knowledge=new CampusKnowledge(world,3);
  var edge=world.edges.get(0);edge.riskScore=1;
  knowledge.refresh(1);
  if(knowledge.network().roadEdge(edge.edgeId).riskScore!=.15)throw new AssertionError("global world leaked");
  DDSMessage message=new DDSMessage(VirtualDDSMessageBus.TOPIC_DRONE_OBSERVATION,"UAV","CAR",Map.of("tick",1,"confidence",.9,"roadEvidence",List.of(Map.of("edgeId",edge.edgeId,"riskScore",1,"congestionLevel",.9))),DDSQoS.reliable());
  knowledge.receive(message,1);knowledge.refresh(1);
  if(knowledge.network().roadEdge(edge.edgeId).riskScore!=1||!knowledge.evidenceIds().contains(message.messageId))throw new AssertionError("receipt not used");
  knowledge.refresh(5);
  if(knowledge.network().roadEdge(edge.edgeId).riskScore!=.15||!knowledge.evidenceIds().isEmpty())throw new AssertionError("expired information retained");
  if(!knowledge.receive(message,5).equals("REJECTED_EXPIRED"))throw new AssertionError("delayed stale message accepted");
  var low=new DDSMessage(VirtualDDSMessageBus.TOPIC_DRONE_OBSERVATION,"UAV","CAR",Map.of("tick",5,"confidence",.2,"roadEvidence",List.of(Map.of("edgeId",edge.edgeId,"riskScore",1,"congestionLevel",.9))),DDSQoS.reliable());
  if(!knowledge.receive(low,5).equals("REJECTED_LOW_CONFIDENCE"))throw new AssertionError("low confidence accepted");
  VirtualDDSMessageBus bus=new VirtualDDSMessageBus(42);int[] delivered={0};
  try{bus.subscribe(VirtualDDSMessageBus.TOPIC_DRONE_OBSERVATION,"CAR",sample->delivered[0]++);
   var held=bus.holdPublication(VirtualDDSMessageBus.TOPIC_DRONE_OBSERVATION,"UAV","CAR",Map.of("tick",1),DDSQoS.reliable());
   if(delivered[0]!=0||!held.deliveredSubscribers().isEmpty())throw new AssertionError("queued message received prematurely");
   if(!bus.releasePublication(held)||bus.releasePublication(held)||delivered[0]!=1||!held.deliveredSubscribers().contains("CAR"))throw new AssertionError("held delivery identity or idempotence broken");
  }finally{bus.shutdown();}
  System.out.println("[PASS] Campus local knowledge isolation and expiry");
 }
}
