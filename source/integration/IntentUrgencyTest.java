package integration;
import agent.IntentUrgency;
import agent.MissionDslModel;
public class IntentUrgencyTest {
 public static void main(String[] args) {
  check("尽快去西南大学附属医院","HIGH");check("去天奇广场，不着急","LOW");check("去学校","MEDIUM");check("患者急救，不着急","HIGH");
  if(!"HIGH".equals(MissionDslModel.fromText("尽快去西南大学附属医院","URGENCY").priority))throw new AssertionError("DSL priority mismatch");
  System.out.println("[PASS] natural language urgency and DSL priority");
 }
 static void check(String text,String expected){if(!expected.equals(IntentUrgency.infer(text)))throw new AssertionError(text);}
}
