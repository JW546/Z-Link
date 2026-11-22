package collaboration.runtime;

import agent.MissionDslModel;
import java.time.Instant;
import java.util.*;

/** Software-only context and adapter checks, before DDS delivery or route execution. */
public final class SimulatedTaskEvidence {
    private static final String FRAME="ENU:29.56,106.55,0";
    private static final List<String> PROTOCOLS=List.of("DJI-STYLE","ROS2-DDS","GENERIC-PRIVATE-JSON","AEP84-STANAG4586");
    private static final List<String> CHECKED=List.of("agentId","role","protocol","route","x","y","z","speed","battery","rateHz","missionStatus");

    public static Map<String,Object> context() {
        return Map.of("sourceType","SIMULATED_CONTEXT","origin","模拟设备当前位置",
            "latitude",29.56,"longitude",106.55,"agentId","CAR-SIM-001",
            "defaultTimeLimitMinutes",10,"deadlinePolicy","SIMULATION_POLICY_10_MINUTES",
            "coordinateFrame",FRAME,"telemetrySource","DETERMINISTIC_SOFTWARE_SNAPSHOT");
    }

    public static String bindActor(String actor) {
        return switch(actor) {
            case "SELF","自车","无人车" -> "CAR-SIM-001";
            case "无人机" -> "UAV-SIM-001";
            case "邻车" -> "PEER-CAR-SIM-001";
            case "路侧单元","RSU" -> "RSU-SIM-001";
            default -> actor;
        };
    }

    public static Map<String,Object> build(MissionDslModel contract) {
        ProtocolAdapterRegistry registry=new ProtocolAdapterRegistry();
        List<Map<String,Object>> devices=new ArrayList<>();
        Set<String> seen=new LinkedHashSet<>();
        int uav=0;
        for(Map<String,Object> action:contract.deviceActions) {
            String actor=(String)action.get("actor");
            if(!seen.add(actor))continue;
            String protocol=actor.startsWith("UAV-") ? (actor.contains("AEP84") || uav++%2==1 ? PROTOCOLS.get(3):PROTOCOLS.get(0))
                : actor.startsWith("CAR-")?PROTOCOLS.get(1):PROTOCOLS.get(2);
            Map<String,Object> record=record(registry,actor,protocol,contract,devices.size());
            record.put("taskAction",action);
            record.put("purpose","TASK_PARTICIPANT_STATE");
            devices.add(record);
        }
        // Coverage examples do not add participants or invent additional task actions.
        List<Map<String,Object>> examples=new ArrayList<>();
        for(int index=0;index<PROTOCOLS.size();index++) {
            String protocol=PROTOCOLS.get(index);
            String actor=(index==0||index==3?"UAV-":index==1?"CAR-":"PEER-CAR-")+"ADAPTER-"+(index+1);
            Map<String,Object> record=record(registry,actor,protocol,contract,index);
            record.put("purpose","ADAPTER_COVERAGE_ONLY_NOT_A_TASK_PARTICIPANT");
            examples.add(record);
        }
        return Map.of("devices",devices,"protocolExamples",examples,"fieldMapping",mapping(),
            "validationScope","Software adapter JSON/IDL field and coordinate round trips; no DDS wire delivery, hardware execution or protocol certification.");
    }

    private static Map<String,Object> record(ProtocolAdapterRegistry registry,String actor,String protocol,MissionDslModel contract,int index) {
        DeviceProtocolAdapter adapter=registry.adapterForProtocol(protocol);
        boolean aep=protocol.equals(PROTOCOLS.get(3));
        String role=actor.startsWith("UAV-")?"UAV":actor.startsWith("CAR-")?"EGO_CAR":actor.startsWith("RSU-")?"RSU":"PEER_CAR";
        Map<String,Object> state=new LinkedHashMap<>();
        state.put("agentId",actor);state.put("protocol",protocol);state.put("role",role);
        Instant issued=Instant.parse(contract.issuedAtIso8601);
        state.put("timestamp",issued.toEpochMilli()+(issued.getNano()%1_000_000==0?0:1));
        double east=role.equals("EGO_CAR")?0:5.0*(index+1),north=role.equals("EGO_CAR")?0:3.0*(index+1);
        state.put("x",aep?29.56+Math.toDegrees(north/6378137):east);
        state.put("y",aep?106.55+Math.toDegrees(east/(6378137*Math.cos(Math.toRadians(29.56)))):north);
        state.put("z",0.0);
        state.put("speed",0.0);state.put("battery",100.0);state.put("rateHz",2.0);
        state.put("route","UNPLANNED");state.put("missionStatus","IDLE");
        Map<String,Object> nativeFrame=adapter.toNativeStatus(state);
        Map<String,Object> normalized=adapter.fromNativeStatus(nativeFrame);
        boolean receivedTimestamp=protocol.equals(PROTOCOLS.get(0))||aep;
        if(receivedTimestamp)normalized.put("timestamp",state.get("timestamp"));
        Map<String,Object> message=RuntimeStatusIdl.encode(normalized,FRAME,index+1);
        Map<String,Object> restored=adapter.toNativeStatus(RuntimeStatusIdl.decode(message));
        Map<String,Object> back=adapter.fromNativeStatus(restored);
        List<Map<String,Object>> checks=new ArrayList<>();
        List<String> fields=new ArrayList<>(CHECKED);
        if(aep)fields.addAll(List.of("messageType","messageInstanceId","streamId","ackRequired","validTimeMs","latencyMs","checksum"));
        for(String field:fields) {
            Object expected=normalized.get(field),actual=back.get(field);
            boolean equal=expected instanceof Number && actual instanceof Number
                ? Math.abs(((Number)expected).doubleValue()-((Number)actual).doubleValue())<=1e-7:Objects.equals(expected,actual);
            checks.add(Map.of("field",field,"expected",expected,"actual",actual,"passed",equal));
        }
        if(!receivedTimestamp) {
            boolean same=Objects.equals(((Number)normalized.get("timestamp")).longValue(),((Number)back.get("timestamp")).longValue());
            checks.add(Map.of("field","timestamp","expected",normalized.get("timestamp"),"actual",back.get("timestamp"),"passed",same));
        }
        boolean passed=checks.stream().allMatch(check->Boolean.TRUE.equals(check.get("passed")));
        Map<String,Object> result=new LinkedHashMap<>();
        result.put("dataSource","SIMULATED_CONTEXT");result.put("missionId",contract.missionId);
        result.put("protocol",protocol);result.put("native",nativeFrame);result.put("unified",normalized);
        result.put("idlType","urban::RuntimeAgentStatus");result.put("idlMessage",message);result.put("nativeRestored",restored);
        result.put("timestampSource",receivedTimestamp?"SIMULATED_RECEPTION_TIME":"SIMULATED_NATIVE_TIMESTAMP");
        result.put("units",Map.of("position","metres in "+FRAME,"speed","m/s","battery","percent","timestamp","ISO8601 UTC"));
        result.put("defaultedProtocolFields",List.of("link_id","message_type","message_instance_id","stream_id","ack_required","valid_time_ms","latency_ms","checksum").stream()
            .filter(field->!aep || field.equals("link_id")).toList());
        result.put("metadataNote","Absent protocol metadata uses IDL defaults (UNAVAILABLE/0/false), not measurements; AEP84 checksum is an adapter placeholder, not a verified checksum. This is an idle, unplanned snapshot, not execution evidence.");
        result.put("roundTrip",Map.of("path","native -> unified IDL JSON -> adapter state -> native -> normalized state",
            "passed",passed,"checks",checks,"timestampCompared",!receivedTimestamp));
        if(!passed)throw new IllegalStateException("Adapter round-trip mismatch: "+protocol+" "+checks);
        return result;
    }

    public static List<Map<String,Object>> mapping() {
        String[][] rows={
            {"agent_id","uavId","node","vendor_payload.agentId","vehicleId"},
            {"role","adapter: UAV","role","vendor_payload.role","vehicleType"},
            {"protocol","adapter protocol","adapter protocol","vendor_payload.protocol","adapter protocol"},
            {"route","activeRoute","route_id","vendor_payload.route","activeRoute"},
            {"position_x_m","position.x (m)","pose.x (m)","vendor_payload.x (m)","position.lon (deg) -> local east (m)"},
            {"position_y_m","position.y (m)","pose.y (m)","vendor_payload.y (m)","position.lat (deg) -> local north (m)"},
            {"position_z_m","position.z (m)","pose.z (m)","vendor_payload.z (m)","position.alt_m (m)"},
            {"speed_mps","speedMps","speed_mps","vendor_payload.speed","speedMps"},
            {"battery_pct","batteryPercent","battery_percent","vendor_payload.battery","batteryPercent"},
            {"publish_rate_hz","sampleRateHz","rate_hz","vendor_payload.rateHz","publishRateHz"},
            {"mission_status","flightMode","mission_status","vendor_payload.missionStatus","missionStatus"},
            {"link_id","UNAVAILABLE","UNAVAILABLE","UNAVAILABLE","UNAVAILABLE"},
            {"message_type","UNAVAILABLE","UNAVAILABLE","UNAVAILABLE","messageType (subset sample 20)"},
            {"message_instance_id","0 (default)","0 (default)","0 (default)","messageInstanceId"},
            {"stream_id","0 (default)","0 (default)","0 (default)","streamId"},
            {"ack_required","false (default)","false (default)","false (default)","ackRequired"},
            {"valid_time_ms","0 (default)","0 (default)","0 (default)","validTimeMs"},
            {"latency_ms","0 (default)","0 (default)","0 (default)","latencyMs"},
            {"checksum","UNAVAILABLE","UNAVAILABLE","UNAVAILABLE","checksum (placeholder)"},
            {"header.timestamp_iso8601","simulated reception time","stamp (ms) -> ISO8601","vendor_payload.timestamp (ms) -> ISO8601","simulated reception time"},
            {"header.message_id","generated agent + sequence","generated agent + sequence","generated agent + sequence","generated agent + sequence"},
            {"header.source_id","uavId","node","vendor_payload.agentId","vehicleId"},
            {"header.target_id","ALL","ALL","ALL","ALL"},
            {"header.frame_id",FRAME,FRAME,FRAME,FRAME},
            {"header.sample_sequence","generated sequence","generated sequence","generated sequence","generated sequence"}
        };
        List<Map<String,Object>> table=new ArrayList<>();
        for(String[] row:rows) {
            Map<String,Object> entry=new LinkedHashMap<>();entry.put("idlField",row[0]);
            for(int i=0;i<PROTOCOLS.size();i++)entry.put(PROTOCOLS.get(i),row[i+1]);
            table.add(entry);
        }
        return table;
    }
}
