package collaboration.runtime;
import java.util.*;
import agent.MissionDslModel;
/** Reconstructed from contract-driven runtime callers and their retained integration tests. */
public final class ContractSubscriptionResolver {
 public static final String SEMANTIC_UAV_CORRIDOR="uav/perception/corridor";
 public static final List<String> DEFAULT_SUBSCRIPTIONS=List.of(LocalDDSBroker.TOPIC_INTENT_CONTRACT,LocalDDSBroker.TOPIC_REPLAN_REQUEST);
 public static final Set<String> PUBLISHED_RUNTIME_TOPICS=Set.of(LocalDDSBroker.TOPIC_INTENT_CONTRACT,LocalDDSBroker.TOPIC_AGENT_STATUS,LocalDDSBroker.TOPIC_PROTOCOL_FRAME,LocalDDSBroker.TOPIC_CONFLICT_EVENT,LocalDDSBroker.TOPIC_REPLAN_REQUEST,LocalDDSBroker.TOPIC_FINAL_DECISION,LocalDDSBroker.TOPIC_POLICY_EVALUATION);
 public static Set<String> semanticTopics(String text){
  MissionDslModel contract=MissionDslModel.fromText(text==null?"":text,"SUBSCRIPTION-CONTRACT");
  Set<String> topics=new LinkedHashSet<>(contract.requiredTopics);
  if(contract.devices.contains("无人机")||String.valueOf(text).matches("(?is).*(无人机|侦察|UAV|drone).*"))topics.add(SEMANTIC_UAV_CORRIDOR);
  return topics;
 }
 public static List<String> runtimeSubscriptions(String text,RuntimeAgentRole role){
  String task=text==null?"":text;
  Set<String> result=new LinkedHashSet<>(DEFAULT_SUBSCRIPTIONS);
  if(task.matches("(?is).*(协同|协调|避让|冲突|重规划|无人机|UAV|peer car|cooperat|replan).*")){
   result.add(LocalDDSBroker.TOPIC_AGENT_STATUS);result.add(LocalDDSBroker.TOPIC_CONFLICT_EVENT);
   if(role==RuntimeAgentRole.EGO_CAR)result.add(LocalDDSBroker.TOPIC_FINAL_DECISION);
  }
  return new ArrayList<>(result);
 }
 public static Map<String,List<String>> subscriptionsByRole(String text){Map<String,List<String>> result=new LinkedHashMap<>();for(RuntimeAgentRole role:RuntimeAgentRole.values())result.put(role.name(),runtimeSubscriptions(text,role));return result;}
}
