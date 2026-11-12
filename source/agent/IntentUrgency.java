package agent;
/** Shared natural-language urgency extraction for the DSL contract and intent profile. */
public final class IntentUrgency {
 private IntentUrgency() {}
 public static String infer(String text) {
  String value=text==null?"":text;
  for(String word:new String[]{"急救","救援","患者","120","生命危险"}) if(value.contains(word))return "HIGH";
  for(String word:new String[]{"不着急","不紧急","不急","不赶时间","无需加急"}) if(value.contains(word))return "LOW";
  for(String word:new String[]{"紧急","急","马上","最快","尽快","加急"}) if(value.contains(word))return "HIGH";
  return "MEDIUM";
 }
}
