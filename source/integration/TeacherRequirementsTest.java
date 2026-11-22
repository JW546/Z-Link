package integration;

import collaboration.runtime.*;
import agent.MissionDslModel;
import com.google.gson.Gson;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.regex.Pattern;

public class TeacherRequirementsTest {
 @SuppressWarnings("unchecked") public static void main(String[] args)throws Exception {
  GoldenInstanceDemoMain.main(args);
  var gson=new Gson();
  Map<String,Object> bundle=gson.fromJson(Files.readString(Path.of("artifacts/teacher-delivery/01-complete-instance.json")),Map.class);
  Map<String,Object> contract=(Map<String,Object>)bundle.get("contract");
  Map<String,Object> task=(Map<String,Object>)((Map<String,Object>)bundle.get("unifiedTask")).get("idlMessage");
  String idl=Files.readString(Path.of("idl/urban_intent_collaboration.idl"));
  String body=idl.split("struct RuntimeIntentContract \\{")[1].split("};")[0];
  Set<String> fields=new HashSet<>();var matcher=Pattern.compile("\\b(\\w+)\\s*;").matcher(body);
  while(matcher.find())fields.add(matcher.group(1));
  check(task.keySet().equals(fields)&&!task.containsValue(null),"full task instance must match every IDL member");
  Instant issued=Instant.parse((String)contract.get("issuedAtIso8601")),deadline=Instant.parse((String)task.get("deadline_iso8601"));
  check(deadline.equals(issued.plusSeconds(300)),"concrete deadline resolves from five minutes");
  List<Map<String,Object>> actions=gson.fromJson((String)task.get("device_actions_json"),List.class);
  Set<String> actors=new HashSet<>();for(var action:actions){actors.add((String)action.get("actor"));check(!Boolean.TRUE.equals(action.get("requiresClarification")),"golden task actions must be concrete");check(deadline.toString().equals(action.get("deadlineIso8601")),"action deadline matches task");}
  check(actors.equals(new HashSet<>((List<String>)task.get("required_agents"))),"required agents match action actors");
  check(actors.equals(new HashSet<>((List<String>)((Map<String,Object>)contract.get("fiveW")).get("who"))),"5W Who must identify the same concrete task actors");
  for(var device:(List<Map<String,Object>>)bundle.get("devices")){
   var status=(Map<String,Object>)device.get("idlMessage");RuntimeStatusIdl.validate(status);
   Instant observed=Instant.parse((String)((Map<String,Object>)status.get("header")).get("timestamp_iso8601"));
   check(!observed.isBefore(issued)&&!observed.isAfter(deadline),"status belongs to the declared mission time window");
   check(Objects.equals(device.get("missionId"),task.get("mission_id"))&&actors.contains(status.get("agent_id")),"device status bound to this mission and actor");
  }
  var missingOrigin=MissionDslModel.fromText("无人车前往医院","MISSING");
  try{RuntimeContractIdl.encode(missingOrigin,List.of("CAR-1"));throw new AssertionError("missing origin accepted");}catch(IllegalArgumentException expected){}
  check(Files.exists(Path.of("artifacts/teacher-delivery/03-field-mapping.md")),"field mapping delivered");
  System.out.println("[PASS] Teacher requirements: complete task/status IDL instances, 5W actions, deadline and consistent mission binding");
 }
 private static void check(boolean valid,String reason){if(!valid)throw new AssertionError(reason);}
}
