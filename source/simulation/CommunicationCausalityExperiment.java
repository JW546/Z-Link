package simulation;

import agent.MissionDslModel;
import dds.*;
import planner.*;
import java.util.*;
import java.time.Instant;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;

/** Isolated intersection testbed. World truth is deliberately absent from the vehicle interface. */
public final class CommunicationCausalityExperiment {
 private static Map<String,Object> map(Object... pairs){Map<String,Object> m=new LinkedHashMap<>();for(int i=0;i<pairs.length;i+=2)m.put((String)pairs[i],pairs[i+1]);return m;}
 public Map<String,Object> compare(long seed,String closedRoute,double confidence,int releaseTick,int ttlTicks){
  if(!List.of("A","B","C").contains(closedRoute)||!Double.isFinite(confidence)||confidence<0||confidence>1||releaseTick<2||releaseTick>6||ttlTicks<1||ttlTicks>20)throw new IllegalArgumentException("Invalid experiment parameters");
  Random random=new Random(seed);
  List<RouteCandidate> prior=List.of(candidate("A",5,0.10),candidate("B",9+random.nextDouble(),0.12),candidate("C",13+random.nextDouble(),0.20));
  var conditions=map("seed",seed,"closedRoute",closedRoute,"observationTick",1,"confidence",confidence,"ttlTicks",ttlTicks,"delayedReleaseTick",releaseTick,"selfDetectionTick",7,"routes",prior.stream().map(RouteCandidate::toMap).toList(),"worldEvent","无人机视野内、车辆自身感知范围外的道路封闭","vehicleStart","决策路口 J（在观察窗口内等待，避免中途瞬移换路）","contract",contract());
  String hash=hash(new com.google.gson.Gson().toJson(conditions));
  List<Object> runs=new ArrayList<>();
  for(String mode:List.of("NORMAL","BLOCKED","DELAYED"))runs.add(run(mode,conditions,hash,prior,closedRoute,confidence,releaseTick,ttlTicks,seed));
  return map("ok",true,"schemaVersion","communication-causality/v1","conditions",conditions,"conditionsHash",hash,"contract",contract(),"scope","独立路口实验，复用虚拟 DDS 和风险感知规划器；不代表校园地图已完成局部认知隔离，也不代表实体 DDS 或设备验证。","runs",runs);
 }
 private static Map<String,Object> contract(){return MissionDslModel.fromText("无人机侦察前方，无人车在5分钟内安全到达目标", "CAUSAL-TASK",null,null,Instant.parse("2026-01-01T00:00:00Z")).toMap();}
 private static RouteCandidate candidate(String id,double time,double risk){return new RouteCandidate(id,time,risk,.1,0,.95,.9,1,0,0,0);}
 private Map<String,Object> run(String mode,Map<String,Object> conditions,String hash,List<RouteCandidate> prior,String closed,double confidence,int releaseTick,int ttl,long seed){
  var vehicle=new VehicleKnowledge(prior); // No world object, closure parameter, or transport mode.
  List<Map<String,Object>> events=new ArrayList<>(),steps=new ArrayList<>();
  int[] clock={0};Map<String,Object> execution=new LinkedHashMap<>();
  VirtualDDSMessageBus bus=new VirtualDDSMessageBus(seed);
  try {
   bus.subscribe(VirtualDDSMessageBus.TOPIC_RUNTIME_INTENT_CONTRACT,"CAR",message->{vehicle.receiveContract(message.payload);events.add(map("tick",clock[0],"operation","SUBSCRIBE","messageId",message.messageId,"topic",message.topic,"status","DELIVERED","subscriberId","CAR","payload",message.payload));});
   DDSMessage taskMessage=bus.publishTo(VirtualDDSMessageBus.TOPIC_RUNTIME_INTENT_CONTRACT,"DSL-IDL-ADAPTER","CAR",contract(),DDSQoS.reliable());
   events.add(0,map("tick",0,"operation","PUBLISH","messageId",taskMessage.messageId,"topic",taskMessage.topic,"sourceId","DSL-IDL-ADAPTER","status","DELIVERED","payload",taskMessage.payload));
   bus.subscribe(VirtualDDSMessageBus.TOPIC_DRONE_OBSERVATION,"CAR",message->{
    String rejection=vehicle.receive(message,clock[0]);
    events.add(map("tick",clock[0],"operation","SUBSCRIBE","messageId",message.messageId,"topic",message.topic,"subscriberId","CAR","status","DELIVERED","disposition",rejection,"payload",message.payload));
   });
   bus.subscribe(VirtualDDSMessageBus.TOPIC_FINAL_DECISION,"EXECUTOR",message->{
    execution.clear(); execution.putAll(map("decisionId",message.payload.get("decisionId"),"routeId",message.payload.get("routeId"),"messageId",message.messageId,"tick",clock[0],"position",clock[0]<=6?"J":clock[0]==7?message.payload.get("routeId")+"-MID":"GOAL","status",clock[0]<=6?"WAITING_AT_JUNCTION":clock[0]==7?"MOVING":"ARRIVED"));
    events.add(map("tick",clock[0],"operation","SUBSCRIBE","messageId",message.messageId,"topic",message.topic,"subscriberId","EXECUTOR","status","DELIVERED","payload",new LinkedHashMap<>(execution)));
   });
   String previous="";Integer firstChange=null;DDSMessage observation=null;
   for(int tick=0;tick<=8;tick++){
    clock[0]=tick;var before=vehicle.snapshot();
    if(tick==1){
     events.add(map("tick",tick,"operation","OBSERVE","observationId","OBS-1","sourceId","UAV","route",closed,"state","CLOSED"));
     if(mode.equals("DELAYED"))events.add(map("tick",tick,"operation","QUEUE","observationId","OBS-1","releaseTick",releaseTick,"sourceId","UAV","status","HELD_BY_VIRTUAL_TRANSPORT"));
    }
    if((tick==1&&!mode.equals("DELAYED"))||(mode.equals("DELAYED")&&tick==releaseTick)){
     int publicationIndex=events.size();
     observation=bus.publishTo(VirtualDDSMessageBus.TOPIC_DRONE_OBSERVATION,"UAV","CAR",map("observationId","OBS-1","route",closed,"state","CLOSED","observedTick",1,"ttlTicks",ttl,"confidence",confidence),DDSQoS.reliable().withDropProbability(mode.equals("BLOCKED")?1:0));
     events.add(publicationIndex,map("tick",tick,"operation","PUBLISH","messageId",observation.messageId,"sourceId","UAV","topic",observation.topic,"status",observation.deliveredSubscribers().contains("CAR")?"DELIVERED":"DROPPED","payload",observation.payload));
    }
    // At tick 7 the vehicle's own sensor finally reaches the closure, independently of radio reception.
    if(tick==7&&previous.equals(closed)) {vehicle.observeLocally(closed,tick);events.add(map("tick",tick,"operation","SELF_OBSERVATION","route",closed,"evidenceId","SELF-7"));}
    PlanningResult result=vehicle.plan();String route=result.routeId;
    String id=mode+"-D-"+tick;
    boolean changed=!previous.isEmpty()&&!Objects.equals(previous,route);if(changed&&firstChange==null)firstChange=tick;
    Map<String,Object> decision=map("decisionId",id,"tick",tick,"previousRoute",previous,"routeId",route,"changed",changed,"evidenceIds",vehicle.evidenceIds(),"candidateScores",result.candidateScores,"algorithm",result.algorithm,"explanation",result.explanation);
    int commandIndex=events.size();
    DDSMessage command=bus.publishTo(VirtualDDSMessageBus.TOPIC_FINAL_DECISION,"CAR","EXECUTOR",decision,DDSQoS.reliable());
    events.add(commandIndex,map("tick",tick,"operation","PUBLISH","messageId",command.messageId,"sourceId","CAR","topic",command.topic,"status",command.deliveredSubscribers().contains("EXECUTOR")?"DELIVERED":"NO_RECEIPT","payload",decision));
    steps.add(map("tick",tick,"knowledgeBefore",before,"knowledgeAfter",vehicle.snapshot(),"decision",decision,"execution",new LinkedHashMap<>(execution)));
    previous=route;
   }
   return map("mode",mode,"conditionsHash",hash,"steps",steps,"events",events,"firstRouteChangeTick",firstChange,"observationMessageId",observation==null?"":observation.messageId,"worldClosure",closed,"transport",mode,"simulatedTimeUnit","tick","delayModel","在虚拟时间释放队列后交给 DDS 总线同步投递；非墙钟延迟");
  }finally{bus.shutdown();}
 }
 private static String hash(String value){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException(e);}}
 /** The sole decision input is this local knowledge store; it has no reference to world truth. */
 private static final class VehicleKnowledge {
  PlanningContext context;
  void receiveContract(Map<String,Object> contract){context=new PlanningContext();context.passengerSafetyFirst="SAFETY_FIRST".equals(contract.get("safetyPreference"));}
  final List<RouteCandidate> prior;final Map<String,Map<String,Object>> closures=new LinkedHashMap<>();
  VehicleKnowledge(List<RouteCandidate> prior){this.prior=List.copyOf(prior);}
  String receive(DDSMessage message,int now){
   var p=message.payload;
   if(now-((Number)p.get("observedTick")).intValue()>((Number)p.get("ttlTicks")).intValue())return "REJECTED_EXPIRED";
   if(message.confidence<.7)return "REJECTED_LOW_CONFIDENCE";
   closures.put((String)p.get("route"),map("state","CLOSED","evidenceId",message.messageId,"receivedTick",now,"source","UAV"));return "ACCEPTED";
  }
  void observeLocally(String route,int tick){closures.put(route,map("state","CLOSED","evidenceId","SELF-7","receivedTick",tick,"source","SELF_SENSOR"));}
  List<String> evidenceIds(){return closures.values().stream().map(value->(String)value.get("evidenceId")).toList();}
  Map<String,Object> snapshot(){return new com.google.gson.Gson().fromJson(new com.google.gson.Gson().toJson(closures),Map.class);}
  PlanningResult plan(){List<RouteCandidate> candidates=new ArrayList<>();for(var route:prior)candidates.add(closures.containsKey(route.routeId)?candidate(route.routeId,route.travelTime,1):route);return new RiskAwareRoutePlanner().plan(candidates,java.util.Objects.requireNonNull(context,"Task contract must arrive before planning"));}
 }
}
