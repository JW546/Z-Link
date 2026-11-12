package agent;
import java.util.regex.*;
public final class IntentOrigin {
 private IntentOrigin(){}
 public static String infer(String text){
  if(text==null)return "";
  Matcher matcher=Pattern.compile("(?:从|我(?:现在)?在|起点[是为：:]?)\\s*(.+?)(?:出发|前往|送往|送到|去|到|，|,|。|；|;)").matcher(text);
  return matcher.find()?matcher.group(1).trim():"";
 }
}
