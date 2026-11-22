package collaboration.runtime;

import agent.MissionDslModel;
import com.google.gson.Gson;
import java.util.*;

/** Concrete task message, using the project's existing RuntimeIntentContract IDL. */
public final class RuntimeContractIdl {
    public static Map<String,Object> encode(MissionDslModel contract,List<String> agents) {
        Map<String,Object> point=contract.sourceCoordinates;
        if(!(point.get("latitude") instanceof Number)||!(point.get("longitude") instanceof Number))throw new IllegalArgumentException("Task instance needs explicit origin coordinates");
        double latitude=((Number)point.get("latitude")).doubleValue(),longitude=((Number)point.get("longitude")).doubleValue();
        if(!Double.isFinite(latitude)||!Double.isFinite(longitude)||Math.abs(latitude)>90||Math.abs(longitude)>180)throw new IllegalArgumentException("Invalid WGS84 task origin");
        if(agents.isEmpty()||agents.size()>16||new HashSet<>(agents).size()!=agents.size())throw new IllegalArgumentException("Invalid required_agents");
        Map<String,Object> header=new LinkedHashMap<>();
        header.put("message_id",contract.missionId+"-intent-1");header.put("source_id","NLU-ADAPTER");header.put("target_id","ALL");
        header.put("timestamp_iso8601",contract.issuedAtIso8601);header.put("frame_id","WGS84");header.put("sample_sequence",1);
        Map<String,Object> message=new LinkedHashMap<>();
        message.put("header",header);message.put("mission_id",contract.missionId);
        message.put("natural_language",contract.originalText);message.put("task_type",contract.taskType);
        message.put("time_limit_minutes",contract.timeLimitMinutes);message.put("deadline_iso8601",contract.deadlineIso8601);
        message.put("device_actions_json",new Gson().toJson(contract.deviceActions));
        message.put("origin_latitude",latitude);message.put("origin_longitude",longitude);
        message.put("dsl_contract",new Gson().toJson(contract.toMap()));message.put("required_agents",List.copyOf(agents));
        message.put("default_status_interval_ms",500);
        for(var entry:header.entrySet())if(entry.getValue() instanceof String)bounded((String)entry.getValue(),64,entry.getKey());
        bounded(contract.missionId,64,"mission_id");bounded(contract.originalText,256,"natural_language");bounded(contract.taskType,64,"task_type");
        bounded(contract.deadlineIso8601,64,"deadline_iso8601");bounded((String)message.get("device_actions_json"),16384,"device_actions_json");
        bounded((String)message.get("dsl_contract"),16384,"dsl_contract");for(String agent:agents)bounded(agent,64,"required_agents");
        if(contract.timeLimitMinutes<=0)throw new IllegalArgumentException("Task duration must be positive");
        return message;
    }
    private static void bounded(String value,int limit,String field){if(value==null||value.isBlank()||value.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>limit)throw new IllegalArgumentException("IDL field length invalid: "+field);}
}
