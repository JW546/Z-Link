package integration;
import simulation.*;
import java.util.*;
public class CampusCausalityTest {
 @SuppressWarnings("unchecked") public static void main(String[] args)throws Exception {
  var report=new CampusCausalityComparison().compare("从西南大学到吾悦广场，优先安全，请无人机和路侧单元协同",3,12);
  var runs=(List<Map<String,Object>>)report.get("runs");
  String normal=route(runs.get(0),1),blocked=route(runs.get(1),1),delayed=route(runs.get(2),1);
  System.out.println("Campus tick1 normal="+normal+" blocked="+blocked+" delayed="+delayed);
  check(!normal.equals(blocked),"actual campus decision ignores unreceived remote truth");
  check(blocked.equals(delayed),"delayed observation is unavailable before release");
  check(route(runs.get(2),4).equals(normal),"actual campus road replans after delayed receipt");
  check(Integer.valueOf(1).equals(runs.get(0).get("firstRouteChangeTick")),"normal receipt triggers first change at tick 1");
  check(Integer.valueOf(4).equals(runs.get(2).get("firstRouteChangeTick")),"background world must not trigger an earlier delayed change");
  check(runs.get(1).get("firstRouteChangeTick")==null||((Number)runs.get(1).get("firstRouteChangeTick")).intValue()>=7,"blocked car cannot replan before moving and observing locally");
  for(var run:runs) {
   check(run.get("conditionsHash").equals(report.get("conditionsHash")),"same experiment conditions");
   var allEvents=new ArrayList<Map<String,Object>>();
   for(var frame:(List<Map<String,Object>>)run.get("frames")) {
    allEvents.addAll((List<Map<String,Object>>)frame.get("ddsMessages"));
    var decision=(Map<String,Object>)frame.get("finalDecision");var trace=(Map<String,Object>)decision.get("decisionTrace");
    var execution=(Map<String,Object>)trace.get("execution");
    check(trace.get("decisionId").equals(execution.get("decisionId")),"executor acknowledges real decision");
    check(decision.get("route").equals(execution.get("route")),"executor and decision agree");
    for(String id:(List<String>)trace.get("evidenceIds"))check(allEvents.stream().anyMatch(event->id.equals(event.get("messageId"))&&"SUBSCRIBE".equals(event.get("operation"))&&"CAR-CQ-001".equals(event.get("subscriberId"))&&"ACCEPTED".equals(event.get("disposition"))),"used evidence must be actually received by this vehicle");
    if(run.get("mode").equals("BLOCKED"))check(allEvents.stream().noneMatch(event->"SUBSCRIBE".equals(event.get("operation"))&&"UAV-CQ-007".equals(event.get("publisherId"))),"blocked UAV creates no receipt");
   }
  }
  java.nio.file.Files.writeString(java.nio.file.Path.of("artifacts/campus-causality-report.json"),new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(report),java.nio.charset.StandardCharsets.UTF_8);
  System.out.println("[PASS] Real campus road, receipt isolation, delayed replan and execution provenance");
 }
 @SuppressWarnings("unchecked")static String route(Map<String,Object> run,int tick){return (String)((Map<String,Object>)((List<Map<String,Object>>)run.get("frames")).get(tick-1).get("finalDecision")).get("route");}
 static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
}
