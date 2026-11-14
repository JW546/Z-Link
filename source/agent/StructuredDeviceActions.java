package agent;

import java.util.*;
import java.util.regex.*;

/** Contract extraction only; these actions describe intent, not the agents' decision policy. */
final class StructuredDeviceActions {
    private static final Map<String,String> VERBS = new LinkedHashMap<>();
    static {
        VERBS.put("侦察|巡检|巡查", "RECONNOITER");
        VERBS.put("转运|送到|送往|送达|将患者|把患者", "TRANSPORT");
        VERBS.put("避让|让行", "YIELD");
        VERBS.put("前往|行驶|到达", "NAVIGATE");
    }
    static List<Map<String,Object>> parse(String text, List<String> roles, String destination, String deadline) {
        List<Map<String,Object>> result = new ArrayList<>();
        for (String clause : text.split("[，。；,;]")) {
            Matcher ids = Pattern.compile("(?:UAV|CAR|PEER-CAR|RSU)-[A-Za-z0-9-]+").matcher(clause);
            List<String> actors = new ArrayList<>();
            while (ids.find()) actors.add(ids.group());
            if (actors.isEmpty()) for (String role : roles) if (clause.contains(role)) actors.add(role);
            for (String actor : actors) {
                String action = "UNRESOLVED";
                for (Map.Entry<String,String> verb : VERBS.entrySet())
                    if (Pattern.compile(verb.getKey()).matcher(clause).find()) { action = verb.getValue(); break; }
                Map<String,Object> item = new LinkedHashMap<>();
                item.put("actor", actor); item.put("action", action);
                Matcher area = Pattern.compile("([A-Za-z0-9]+\\s*区)").matcher(clause);
                String target = area.find() ? area.group(1) : ("YIELD".equals(action) ? "LOCAL_TRAFFIC" : destination);
                item.put("target", target); item.put("deadlineIso8601", deadline);
                item.put("sourceClause", clause.trim());
                item.put("requiresClarification", "UNRESOLVED".equals(action));
                result.add(item);
            }
        }
        return result;
    }
}
