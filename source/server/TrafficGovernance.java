package server;

import com.alibaba.csp.sentinel.*;
import com.alibaba.csp.sentinel.slots.block.*;
import com.alibaba.csp.sentinel.slots.block.flow.*;
import com.alibaba.csp.sentinel.slots.block.degrade.*;
import com.google.gson.*;
import java.nio.file.*;
import java.util.*;

/** Protects actual HTTP resources; rule defaults are loaded from a versioned local file. */
public final class TrafficGovernance {
 private static boolean initialized;
 public static synchronized void initialize(){
  if(initialized)return;
  try {
   JsonObject config=JsonParser.parseString(Files.readString(Paths.get(System.getProperty("zlink.governance.config","config/governance.json")))).getAsJsonObject();
   List<FlowRule> rules=new ArrayList<>();
   for(var item:config.getAsJsonObject("qps").entrySet()){
    FlowRule rule=new FlowRule(item.getKey());rule.setGrade(RuleConstant.FLOW_GRADE_QPS);rule.setCount(item.getValue().getAsDouble());rules.add(rule);
   }
   FlowRuleManager.loadRules(rules);
   List<DegradeRule> breakers=new ArrayList<>();
   for(String role:List.of("navigation","simulation","intent","communication","device-state","planning","explanation","evaluation")){
    DegradeRule rule=new DegradeRule("downstream:"+role);rule.setGrade(RuleConstant.DEGRADE_GRADE_EXCEPTION_RATIO);rule.setCount(.5);rule.setMinRequestAmount(5);rule.setStatIntervalMs(10000);rule.setTimeWindow(10);breakers.add(rule);
   }
   DegradeRuleManager.loadRules(breakers);initialized=true;
  }catch(Exception failure){throw new IllegalStateException("Cannot load Sentinel governance rules",failure);}
 }
 public static Entry enter(String resource)throws BlockException{return SphU.entry(resource,EntryType.IN);}
 public static Entry downstream(String role)throws BlockException{return SphU.entry("downstream:"+role,EntryType.OUT);}
 public static void failed(Throwable error,Entry entry){Tracer.traceEntry(error,entry);}
 public static Map<String,Object> status(){return Map.of("sentinel",true,"flowRules",FlowRuleManager.getRules().size(),"breakerRules",DegradeRuleManager.getRules().size());}
}
