package integration;
import collaboration.runtime.RuntimeStatusIdl;
import agent.MissionDslModel;
import java.util.*;
public class TaskMessageValidationTest {
 public static void main(String[] args){
  Map<String,Object> status=new LinkedHashMap<>(Map.of("agentId","CAR-1","role","EGO_CAR","protocol","ROS2-DDS","route","A","timestamp",1000L,"x",1.,"y",2.,"z",0.,"speed",1.,"battery",90.));
  status.put("rateHz",2.);status.put("missionStatus","EXECUTING");
  status.put("checksum","");
  RuntimeStatusIdl.validate(RuntimeStatusIdl.encode(status,"ENU:29.56,106.55,0",1));
  for(var invalid:List.of(Map.entry("battery",(Object)101.),Map.entry("speed",(Object)(-1)),Map.entry("x",(Object)Double.NaN),Map.entry("ackRequired",(Object)"true"),Map.entry("streamId",(Object)1.5),Map.entry("agentId",(Object)"x".repeat(70)))){
   var bad=new LinkedHashMap<>(status);bad.put(invalid.getKey(),invalid.getValue());reject(()->RuntimeStatusIdl.encode(bad,"ENU:29.56,106.55,0",1));
  }
  var missing=new LinkedHashMap<>(status);missing.remove("battery");reject(()->RuntimeStatusIdl.encode(missing,"ENU:29.56,106.55,0",1));
  reject(()->RuntimeStatusIdl.encode(status,"ENU:29.56,106.55,0",-1));
  var task=MissionDslModel.fromText("无人机 UAV-1 侦察 A区并由无人车 CAR-1 前往医院，路侧单元广播路况", "TASK-ACTIONS");
  if(!task.deviceActions.get(0).get("action").equals("RECONNOITER")||!task.deviceActions.get(1).get("action").equals("NAVIGATE"))throw new AssertionError("Different device actions mixed in a single clause");
  var mixed=MissionDslModel.fromText("无人机 UAV-1 侦察 A区并让无人车前往医院", "MIXED");
  if(mixed.deviceActions.size()!=2||!mixed.deviceActions.get(1).get("actor").equals("无人车")||!mixed.deviceActions.get(1).get("action").equals("NAVIGATE"))throw new AssertionError("unnamed device lost beside a named actor");
  var negated=MissionDslModel.fromText("无人机 UAV-1 不要侦察 A区", "NEGATED");
  if(!Boolean.TRUE.equals(negated.deviceActions.get(0).get("requiresClarification")))throw new AssertionError("negated task silently executed");
  System.out.println("[PASS] IDL type/range validation and per-actor action binding");
 }
 private static void reject(Runnable action){try{action.run();throw new AssertionError("invalid status accepted");}catch(IllegalArgumentException expected){}}
}
