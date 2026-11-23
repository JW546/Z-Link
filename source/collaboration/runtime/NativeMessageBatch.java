package collaboration.runtime;

import com.google.gson.Gson;
import java.time.Instant;
import java.util.*;

/** Parses a heterogeneous JSON batch and translates each frame through its adapter. */
public final class NativeMessageBatch {
    private static final Gson JSON=new Gson();
    private NativeMessageBatch() {}

    @SuppressWarnings("unchecked")
    public static Map<String,Object> translate(String input) {
        Map<String,Object> batch=JSON.fromJson(input,Map.class);
        if(batch==null || !(batch.get("messages") instanceof List<?>))throw new IllegalArgumentException("Input needs a messages array");
        String mission=Objects.toString(batch.get("missionId"),"");
        if(mission.isBlank())throw new IllegalArgumentException("Missing missionId");
        List<?> messages=(List<?>)batch.get("messages");
        if(messages.isEmpty()||messages.size()>256)throw new IllegalArgumentException("Batch size must be 1..256");
        ProtocolAdapterRegistry registry=new ProtocolAdapterRegistry();
        List<Map<String,Object>> translated=new ArrayList<>();
        Set<String> identifiers=new HashSet<>();
        for(Object item:messages) {
            if(!(item instanceof Map<?,?>))throw new IllegalArgumentException("Invalid batch entry");
            Map<String,Object> entry=(Map<String,Object>)item;
            String protocol=Objects.toString(entry.get("protocol"),"");
            String sourceId=Objects.toString(entry.get("sourceMessageId"),"");
            if(sourceId.isBlank()||!identifiers.add(sourceId))throw new IllegalArgumentException("Missing or duplicate sourceMessageId");
            if(!(entry.get("payload") instanceof Map<?,?>))throw new IllegalArgumentException("Missing source payload");
            Map<String,Object> payload=(Map<String,Object>)entry.get("payload");
            boolean documented=DocumentedTelemetryInput.supports(protocol);
            if(!documented)requireSourceFields(protocol,payload);
            Map<String,Object> state=documented?DocumentedTelemetryInput.normalize(protocol,payload,entry):registry.normalizeStatus(protocol,payload);
            if(!protocol.equals(state.get("protocol")))throw new IllegalArgumentException("Protocol/payload mismatch");
            boolean receptionTime=protocol.equals("DJI-STYLE")||protocol.equals("AEP84-STANAG4586");
            Instant received=Instant.parse(Objects.toString(entry.get("receivedAtIso8601"),""));
            if(receptionTime)state.put("timestamp",received.toEpochMilli());
            Map<String,Object> idl=RuntimeStatusIdl.encode(state,Objects.toString(entry.get("coordinateFrame"),""),translated.size()+1);
            Map<String,Object> out=new LinkedHashMap<>();
            out.put("sourceMessageId",sourceId);out.put("missionId",mission);
            out.put("dataSource",Objects.toString(entry.get("dataSource"),"UNVERIFIED_EXTERNAL_INPUT"));
            out.put("timestampSource",receptionTime?"RECEPTION_ENVELOPE":"SOURCE_PAYLOAD");
            if(documented) {
                out.put("conversionEvidence",DocumentedTelemetryInput.evidence(protocol));
                out.put("sourceReferences",entry.getOrDefault("sourceReferences",List.of()));
            }
            out.put("idlType","urban::RuntimeAgentStatus");out.put("idlMessage",idl);
            translated.add(out);
        }
        Map<String,Object> result=new LinkedHashMap<>();
        result.put("missionId",mission);result.put("messages",translated);
        if(batch.containsKey("unverifiedSources"))result.put("unverifiedSources",batch.get("unverifiedSources"));
        result.put("scope","Source-format JSON to unified IDL JSON; no wire-format decoding or DDS delivery asserted. Missing protocol metadata uses encoder defaults.");
        return result;
    }

    private static void requireSourceFields(String protocol,Map<String,Object> payload) {
        String[] paths=switch(protocol) {
            case "DJI-STYLE" -> new String[]{"uavId","flightMode","position.x","position.y","position.z","speedMps","batteryPercent","activeRoute","sampleRateHz"};
            case "ROS2-DDS" -> new String[]{"node","stamp","pose.x","pose.y","pose.z","speed_mps","battery_percent","route_id","rate_hz","mission_status"};
            case "GENERIC-PRIVATE-JSON" -> new String[]{"vendor_payload.agentId","vendor_payload.role","vendor_payload.protocol","vendor_payload.timestamp","vendor_payload.x","vendor_payload.y","vendor_payload.z","vendor_payload.speed","vendor_payload.battery","vendor_payload.rateHz","vendor_payload.route","vendor_payload.missionStatus"};
            case "AEP84-STANAG4586" -> new String[]{"vehicleId","vehicleType","position.lat","position.lon","position.alt_m","speedMps","batteryPercent","publishRateHz","missionStatus","activeRoute"};
            default -> throw new IllegalArgumentException("Unsupported device protocol: "+protocol);
        };
        for(String path:paths) {
            Object value=payload;
            for(String part:path.split("\\."))value=value instanceof Map<?,?>?((Map<?,?>)value).get(part):null;
            if(value==null || value instanceof String && ((String)value).isBlank())throw new IllegalArgumentException("Missing source field: "+protocol+" "+path);
            String leaf=path.substring(path.lastIndexOf('.')+1);
            if(Set.of("x","y","z","lat","lon","alt_m","speedMps","batteryPercent","sampleRateHz","stamp","speed_mps","battery_percent","rate_hz","timestamp","speed","battery","rateHz","publishRateHz").contains(leaf)) {
                if(!(value instanceof Number)||!Double.isFinite(((Number)value).doubleValue()))throw new IllegalArgumentException("Invalid source numeric field: "+path);
            }
        }
    }

    public static Map<String,Object> fromExamples(String mission,List<?> examples) {
        List<Map<String,Object>> messages=new ArrayList<>();
        for(Object item:examples) {
            @SuppressWarnings("unchecked") Map<String,Object> record=(Map<String,Object>)item;
            @SuppressWarnings("unchecked") Map<String,Object> idl=(Map<String,Object>)record.get("idlMessage");
            @SuppressWarnings("unchecked") Map<String,Object> header=(Map<String,Object>)idl.get("header");
            Map<String,Object> entry=new LinkedHashMap<>();
            entry.put("sourceMessageId","SOURCE-"+(messages.size()+1));
            entry.put("protocol",record.get("protocol"));entry.put("dataSource","CONSTRUCTED_ADAPTER_SAMPLE");
            entry.put("receivedAtIso8601",header.get("timestamp_iso8601"));
            entry.put("coordinateFrame",header.get("frame_id"));entry.put("payload",record.get("native"));
            messages.add(entry);
        }
        return Map.of("missionId",mission,"purpose","Four-source adapter examples; not task participant assignments or device captures.","messages",messages);
    }
}
