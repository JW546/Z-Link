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
        VERBS.put("前往|行驶|到达|去", "NAVIGATE");
        VERBS.put("广播|发布|共享", "SHARE_OBSERVATION");
    }
    static List<Map<String,Object>> parse(String text, List<String> roles, String destination, String deadline) {
        List<Map<String,Object>> result = new ArrayList<>();
        for (String clause : text.split("[，。；,;]")) {
            Matcher ids = Pattern.compile("(?:UAV|PEER-CAR|CAR|RSU)-[A-Za-z0-9-]+").matcher(clause);
            List<String> actors = new ArrayList<>(); List<Integer> starts = new ArrayList<>();
            while(ids.find()){actors.add(ids.group());starts.add(ids.start());}
            Matcher mentions=Pattern.compile("无人机|无人车|自车|邻车|路侧单元|RSU").matcher(clause);
            while(mentions.find()){
                boolean named=false;
                for(int n=0;n<actors.size();n++)if(starts.get(n)>=mentions.end()&&clause.substring(mentions.end(),starts.get(n)).matches("[\\s（(]*")){named=true;break;}
                if(!named){actors.add(mentions.group().equals("路侧单元")?"RSU":mentions.group());starts.add(mentions.start());}
            }
            List<Integer> order=new ArrayList<>();for(int n=0;n<actors.size();n++)order.add(n);order.sort(Comparator.comparingInt(starts::get));
            List<String> sortedActors=new ArrayList<>();List<Integer> sortedStarts=new ArrayList<>();for(int n:order){sortedActors.add(actors.get(n));sortedStarts.add(starts.get(n));}actors=sortedActors;starts=sortedStarts;
            for (int i=0;i<actors.size();i++) {
                String actor=actors.get(i), segment=clause.substring(starts.get(i),i+1<actors.size()?starts.get(i+1):clause.length());
                String action = "UNRESOLVED";
                boolean negative=Pattern.compile("不(?:要)?|禁止|无需").matcher(segment).find();
                if(!negative) for (Map.Entry<String,String> verb : VERBS.entrySet())
                    if (Pattern.compile(verb.getKey()).matcher(segment).find()) { action = verb.getValue(); break; }
                Map<String,Object> item = new LinkedHashMap<>();
                item.put("actor", actor); item.put("action", action);
                Matcher area = Pattern.compile("([A-Za-z0-9]+\\s*区|前方|道路|路况)").matcher(segment);
                String target;
                if(action.equals("YIELD"))target="LOCAL_TRAFFIC";
                else if(action.equals("RECONNOITER")||action.equals("SHARE_OBSERVATION"))target=area.find()?area.group(1):"UNSPECIFIED";
                else target=destination;
                item.put("target", target); item.put("deadlineIso8601", deadline);
                item.put("sourceClause", segment.trim());
                item.put("requiresClarification", "UNRESOLVED".equals(action)||"UNSPECIFIED".equals(target));
                result.add(item);
            }
        }
        return result;
    }
}
