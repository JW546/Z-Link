package integration;
import server.TrafficGovernance;
import com.alibaba.csp.sentinel.*;
import com.alibaba.csp.sentinel.slots.block.*;
import com.alibaba.csp.sentinel.slots.block.flow.*;
import com.alibaba.csp.sentinel.slots.block.degrade.*;
import java.util.*;
public class TrafficGovernanceTest {
 public static void main(String[] args)throws Exception{
  TrafficGovernance.initialize();
  FlowRule rule=new FlowRule("test:qps");rule.setGrade(RuleConstant.FLOW_GRADE_QPS);rule.setCount(1);FlowRuleManager.loadRules(List.of(rule));
  try(Entry entry=TrafficGovernance.enter("test:qps")){}
  boolean blocked=false;try(Entry entry=TrafficGovernance.enter("test:qps")){}catch(BlockException expected){blocked=true;}
  if(!blocked)throw new AssertionError("Sentinel did not block excess QPS");
  DegradeRule breaker=new DegradeRule("downstream:simulation");breaker.setGrade(RuleConstant.DEGRADE_GRADE_EXCEPTION_RATIO);breaker.setCount(.5);breaker.setMinRequestAmount(1);breaker.setTimeWindow(1);breaker.setStatIntervalMs(10000);DegradeRuleManager.loadRules(List.of(breaker));
  try(Entry entry=TrafficGovernance.downstream("simulation")){TrafficGovernance.failed(new RuntimeException("test downstream failure"),entry);}
  blocked=false;try(Entry entry=TrafficGovernance.downstream("simulation")){}catch(BlockException expected){blocked=true;}
  if(!blocked)throw new AssertionError("breaker did not open after failure");
  Thread.sleep(1100);
  try(Entry entry=TrafficGovernance.downstream("simulation")){}
  System.out.println("PASS Sentinel QPS rejection, failure-triggered circuit opening and half-open recovery");
 }
}
