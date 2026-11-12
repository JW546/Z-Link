package integration;
import agent.IntentDestination;
import agent.MissionDslModel;
public class IntentDestinationTest {
 public static void main(String[] args) {
  check("我在观音桥，尽快去西南大学附属医院，路上拥堵让无人机看一下", "西南大学附属医院");
  check("我要去天奇广场，尽量安全", "天奇广场");
  check("无人车在5分钟内把患者安全送到西南大学附属医院，避开拥堵。", "西南大学附属医院");
  check("前往吾悦广场", "吾悦广场");
  check("我想去吾悦广场", "吾悦广场");
  check("请无人机侦察前方拥堵", "");
  if(!"天奇广场".equals(MissionDslModel.fromText("我要去天奇广场", "DEST").target)) throw new AssertionError("DSL target mismatch");
  if(!"吾悦广场".equals(MissionDslModel.fromText("我想去吾悦广场", "DEST-WUYUE").toMap().get("target"))) throw new AssertionError("Wuyue contract target mismatch");
  System.out.println("[PASS] destination extraction preserves requested place without default substitution");
 }
 static void check(String text,String expected){if(!expected.equals(IntentDestination.infer(text)))throw new AssertionError(text+" -> "+IntentDestination.infer(text));}
}
