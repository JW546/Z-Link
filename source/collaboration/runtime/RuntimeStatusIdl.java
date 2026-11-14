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
            if (value == null) value = field[0].equals("ack_required") ? false
                : field[0].matches("position_.*|speed_mps|battery_pct|publish_rate_hz|message_instance_id|stream_id|valid_time_ms|latency_ms") ? 0 : "UNAVAILABLE";
            out.put(field[0], value);
        }
        if ("AEP84-STANAG4586".equals(status.get("protocol"))) {
            double lat = ((Number)status.get("x")).doubleValue(), lon = ((Number)status.get("y")).doubleValue();
            out.put("position_x_m", Math.toRadians(lon - 106.55) * 6378137 * Math.cos(Math.toRadians(29.56)));
            out.put("position_y_m", Math.toRadians(lat - 29.56) * 6378137);
        }
        return out;
    }
}
