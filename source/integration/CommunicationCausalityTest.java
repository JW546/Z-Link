package integration;
import simulation.CommunicationCausalityExperiment;
import java.util.*;
public class CommunicationCausalityTest {
 @SuppressWarnings("unchecked") public static void main(String[] args) throws Exception {
  var experiment=new CommunicationCausalityExperiment();
  Map<String,Object> report=experiment.compare(42,"A",0.95,3,8);
  List<Map<String,Object>> runs=(List<Map<String,Object>>)report.get("runs");
  check(route(runs.get(0),1).equals("B"),"delivered observation excludes closed A");
  check(route(runs.get(1),1).equals("A"),"world truth cannot leak to blocked device");
  check(route(runs.get(2),1).equals("A")&&route(runs.get(2),3).equals("B"),"delayed evidence changes decision only after arrival");
  for(var run:runs) check(run.get("conditionsHash").equals(runs.get(0).get("conditionsHash")),"identical conditions across arms");
  var low=(List<Map<String,Object>>)experiment.compare(42,"A",0.2,3,8).get("runs");
  check(route(low.get(0),1).equals("A"),"low confidence evidence cannot change knowledge");
  var expired=(List<Map<String,Object>>)experiment.compare(42,"A",0.95,3,1).get("runs");
  check(route(expired.get(2),3).equals("A"),"expired delayed message rejected");
  var other=(List<Map<String,Object>>)experiment.compare(42,"B",0.95,3,8).get("runs");
  check(route(other.get(0),1).equals("A"),"delivery is not hardcoded switch-to-B");
  for(var run:runs) for(var step:(List<Map<String,Object>>)run.get("steps")) {
   var decision=(Map<String,Object>)step.get("decision");var execution=(Map<String,Object>)step.get("execution");
   check(Objects.equals(decision.get("decisionId"),execution.get("decisionId")),"execution acknowledges actual decision");
   check(Objects.equals(decision.get("routeId"),execution.get("routeId")),"execution route follows decision message");
   for(String evidence:(List<String>)decision.get("evidenceIds")) {
    if(evidence.equals("SELF-7")){check(((Number)step.get("tick")).intValue()>=7,"own sensor cannot see future");continue;}
    check(((List<Map<String,Object>>)run.get("events")).stream().anyMatch(event->evidence.equals(event.get("messageId"))&&"ACCEPTED".equals(event.get("disposition"))&&((Number)event.get("tick")).intValue()<=((Number)step.get("tick")).intValue()),"every used message has an accepted receipt before decision");
   }
  }
  var repeated=experiment.compare(42,"A",0.95,3,8);
  check(report.get("conditionsHash").equals(repeated.get("conditionsHash")),"conditions reproduce with same seed");
  check(route(((List<Map<String,Object>>)repeated.get("runs")).get(0),1).equals(route(runs.get(0),1)),"same seed reproduces selected route");
  java.nio.file.Files.createDirectories(java.nio.file.Path.of("artifacts"));
  java.nio.file.Files.writeString(java.nio.file.Path.of("artifacts/communication-causality-report.json"),new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(report),java.nio.charset.StandardCharsets.UTF_8);
  System.out.println("[PASS] Communication causality, isolation, rejection and execution provenance");
 }
 @SuppressWarnings("unchecked") private static String route(Map<String,Object> run,int tick){return (String)((Map<String,Object>)((List<Map<String,Object>>)run.get("steps")).get(tick).get("decision")).get("routeId");}
 private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}
