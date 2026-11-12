package integration;
import dds.*;import simulation.*;import java.util.*;
public class SceneDeliveryTest {
 @SuppressWarnings("unchecked") public static void main(String[] args){
  VirtualDDSMessageBus bus=new VirtualDDSMessageBus(1);int[] calls={0,0};bus.subscribe("test","CAR",m->calls[0]++);bus.subscribe("test","UAV",m->calls[1]++);
  DDSMessage targeted=bus.publishTo("test","PLANNER","CAR",Map.of(),DDSQoS.reliable());
  if(calls[0]!=1||calls[1]!=0||!targeted.deliveredSubscribers().equals(List.of("CAR")))throw new AssertionError("targeted delivery was broadcast/fabricated");DDSMessage unmatched=bus.publishTo("test","PLANNER","UNKNOWN",Map.of(),DDSQoS.reliable());if(unmatched.deliveredAt()!=0||!unmatched.deliveredSubscribers().isEmpty()||calls[0]!=1||calls[1]!=0)throw new AssertionError("unmatched target falsely marked delivered");bus.shutdown();
  VirtualTrafficSimulationService service=new VirtualTrafficSimulationService();Map<String,Object> state=service.start("beibei-district","从西南大学到吾悦广场，优先安全，让无人机协同");
  int expected=((Number)state.get("receivedDdsSamples")).intValue();if(expected!=2)throw new AssertionError("DSL and IDL must both be consumed");
  for(int tick=1;tick<=3;tick++){
   SimulationTickResult result=service.tick();Set<String> published=new HashSet<>(),received=new HashSet<>();Map<String,String> ids=new HashMap<>();int deliveries=0;
   for(Map<String,Object> event:result.ddsMessages){if("PUBLISH".equals(event.get("operation"))){published.add((String)event.get("topic"));ids.put((String)event.get("messageId"),(String)event.get("sourceId"));}else if("SUBSCRIBE".equals(event.get("operation"))){received.add((String)event.get("topic"));deliveries++;if(!Objects.equals(ids.get(event.get("messageId")),event.get("publisherId")))throw new AssertionError("receipt has no matching publication");}}
   if(!received.containsAll(published))throw new AssertionError("unconsumed scene topics: "+published+" vs "+received);
   expected+=deliveries;state=service.state();if(((Number)state.get("receivedDdsSamples")).intValue()!=expected)throw new AssertionError("callback count and receipts differ");
   Map<String,Object> world=(Map<String,Object>)result.worldState.get("vehicle");if(!Objects.equals(world.get("currentRouteId"),result.finalDecision.get("route")))throw new AssertionError("executor did not consume decision");
  }
  service.stop();System.out.println("PASS named/targeted delivery, complete scene subscriptions, actual execution and exact cumulative receipts");
 }
}
