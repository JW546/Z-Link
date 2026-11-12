package agent;
import java.util.regex.*;
/** Shared destination extraction: never silently substitutes a default destination. */
public final class IntentDestination {
 private IntentDestination() {}
 public static String infer(String text) {
  if(text==null||text.isBlank())return "";
  Matcher m=Pattern.compile("(?:前往|送往|送到|运往|赶往|抵达|去|到)\\s*([^，。！？,;；\\n]+)").matcher(text);
  while(m.find()){
   String candidate=m.group(1).split("(?:并请求|并让|然后|路上|沿途|尽量|优先|避开|进行|巡检|侦察)",2)[0].trim();
   candidate=candidate.replaceAll("(?:一下|那里|那边)$", "").trim();
   if(!candidate.isBlank()&&!candidate.matches("[0-9]+.*"))return candidate;
  }
  return "";
 }
}
