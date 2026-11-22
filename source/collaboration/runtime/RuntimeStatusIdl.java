package collaboration.runtime;

import java.util.*;
import java.time.Instant;

/** Complete IDL JSON representation. Missing protocol metadata is explicit, not fabricated telemetry. */
public final class RuntimeStatusIdl {
    private static final String[][] FIELDS = {
        {"agent_id","agentId"},{"role","role"},{"protocol","protocol"},{"route","route"},
        {"position_x_m","x"},{"position_y_m","y"},{"position_z_m","z"},
        {"speed_mps","speed"},{"battery_pct","battery"},{"publish_rate_hz","rateHz"},
        {"mission_status","missionStatus"},{"link_id","linkId"},{"message_type","messageType"},
        {"message_instance_id","messageInstanceId"},{"stream_id","streamId"},
        {"ack_required","ackRequired"},{"valid_time_ms","validTimeMs"},
        {"latency_ms","latencyMs"},{"checksum","checksum"}
    };
    public static Map<String,Object> encode(Map<String,Object> status, String frameId, long sequence) {
        for(String required:List.of("agentId","role","protocol","route","timestamp","x","y","z","speed","battery","rateHz","missionStatus"))
            if(!status.containsKey(required)||status.get(required)==null)throw new IllegalArgumentException("Missing observed status field: "+required);
        if(!(status.get("timestamp") instanceof Number)||!Double.isFinite(((Number)status.get("timestamp")).doubleValue())||((Number)status.get("timestamp")).doubleValue()<0||((Number)status.get("timestamp")).doubleValue()!=((Number)status.get("timestamp")).longValue())throw new IllegalArgumentException("Invalid millisecond timestamp");
        if(sequence<0||sequence>0xffff_ffffL)throw new IllegalArgumentException("sample_sequence outside IDL uint32");
        for(String key:List.of("x","y","z"))if(!(status.get(key) instanceof Number)||!Double.isFinite(((Number)status.get(key)).doubleValue()))throw new IllegalArgumentException("Non-finite position: "+key);
        Map<String,Object> out = new LinkedHashMap<>(), header = new LinkedHashMap<>();
        long timestamp = ((Number)status.get("timestamp")).longValue();
        header.put("message_id", status.get("agentId") + "-" + sequence);
        header.put("source_id", status.get("agentId")); header.put("target_id", "ALL");
        header.put("timestamp_iso8601", Instant.ofEpochMilli(timestamp).toString());
        header.put("frame_id", frameId); header.put("sample_sequence", sequence);
        out.put("header", header);
        // AEP84's x/y are degrees. Project to a documented local ENU origin before labelling metres.
        for (String[] field : FIELDS) {
            Object value = status.get(field[1]);
            if (value == null || value instanceof String && ((String)value).isBlank() && !List.of("agent_id","role","protocol","route","mission_status").contains(field[0])) value = field[0].equals("ack_required") ? false
                : field[0].matches("position_.*|speed_mps|battery_pct|publish_rate_hz|message_instance_id|stream_id|valid_time_ms|latency_ms") ? 0 : "UNAVAILABLE";
            out.put(field[0], value);
        }
        if ("AEP84-STANAG4586".equals(status.get("protocol"))) {
            if(!"ENU:29.56,106.55,0".equals(frameId))throw new IllegalArgumentException("AEP84 projection origin must match the documented frame");
            double lat = ((Number)status.get("x")).doubleValue(), lon = ((Number)status.get("y")).doubleValue();
            if(Math.abs(lat)>90||Math.abs(lon)>180)throw new IllegalArgumentException("Invalid WGS84 latitude/longitude");
            out.put("position_x_m", Math.toRadians(lon - 106.55) * 6378137 * Math.cos(Math.toRadians(29.56)));
            out.put("position_y_m", Math.toRadians(lat - 29.56) * 6378137);
        }
        validate(out);
        return out;
    }

    /** Checks IDL fields, types and semantic units; does not claim a wire-format DDS round trip. */
    @SuppressWarnings("unchecked") public static void validate(Map<String,Object> message) {
        Set<String> expected=new HashSet<>();expected.add("header");for(String[] field:FIELDS)expected.add(field[0]);
        if(!message.keySet().equals(expected))throw new IllegalArgumentException("IDL status field set mismatch");
        if(!(message.get("header") instanceof Map<?,?>))throw new IllegalArgumentException("Missing Header");
        Map<String,Object> header=(Map<String,Object>)message.get("header");
        if(!header.keySet().equals(Set.of("message_id","source_id","target_id","timestamp_iso8601","frame_id","sample_sequence")))throw new IllegalArgumentException("Header field set mismatch");
        for(var field:header.entrySet())if(field.getKey().equals("sample_sequence"))uint32(field.getValue(),field.getKey());else boundedString(field.getValue(),field.getKey());
        try{Instant.parse((String)header.get("timestamp_iso8601"));}catch(Exception e){throw new IllegalArgumentException("Invalid ISO8601 timestamp",e);}
        for(String[] field:FIELDS){String key=field[0];Object value=message.get(key);
            if(key.equals("ack_required")){if(!(value instanceof Boolean))throw new IllegalArgumentException("ack_required must be boolean");}
            else if(Set.of("message_instance_id","stream_id","valid_time_ms").contains(key))uint32(value,key);
            else if(key.matches("position_.*|speed_mps|battery_pct|publish_rate_hz|latency_ms")){
                if(!(value instanceof Number)||!Double.isFinite(((Number)value).doubleValue()))throw new IllegalArgumentException("Invalid finite numeric field: "+key);
                double number=((Number)value).doubleValue();
                if(!key.startsWith("position_")&&number<0||key.equals("battery_pct")&&number>100)throw new IllegalArgumentException("Invalid field range: "+key);
            } else boundedString(value,key);
        }
    }
    private static void boundedString(Object value,String key){if(!(value instanceof String)||((String)value).isBlank()||((String)value).getBytes(java.nio.charset.StandardCharsets.UTF_8).length>64)throw new IllegalArgumentException("Invalid IDL string<64>: "+key);}
    private static void uint32(Object value,String key){if(!(value instanceof Number)||!Double.isFinite(((Number)value).doubleValue())||((Number)value).doubleValue()<0||((Number)value).doubleValue()>0xffff_ffffL||((Number)value).doubleValue()!=((Number)value).longValue())throw new IllegalArgumentException("Invalid IDL uint32: "+key);}

    /** Inverse IDL projection for adapter round trips; absent vendor extensions stay unavailable. */
    @SuppressWarnings("unchecked") public static Map<String,Object> decode(Map<String,Object> message) {
        validate(message);
        Map<String,Object> result=new LinkedHashMap<>();
        for(String[] field:FIELDS)result.put(field[1],message.get(field[0]));
        Map<String,Object> header=(Map<String,Object>)message.get("header");
        result.put("timestamp",Instant.parse((String)header.get("timestamp_iso8601")).toEpochMilli());
        if("AEP84-STANAG4586".equals(result.get("protocol"))){
            if(!"ENU:29.56,106.55,0".equals(header.get("frame_id")))throw new IllegalArgumentException("Unsupported inverse projection frame");
            result.put("x",29.56+Math.toDegrees(((Number)message.get("position_y_m")).doubleValue()/6378137));
            result.put("y",106.55+Math.toDegrees(((Number)message.get("position_x_m")).doubleValue()/(6378137*Math.cos(Math.toRadians(29.56)))));
        }
        return result;
    }
}
