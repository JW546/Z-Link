package collaboration.runtime;

import agent.MissionDslModel;
import com.google.gson.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;

/** Reproducible four-protocol evidence bundle; no claim of hardware/standard certification. */
public class GoldenInstanceDemoMain {
    @SuppressWarnings("unchecked")
    public static void main(String[] args) throws Exception {
        Gson gson = new GsonBuilder().setPrettyPrinting().create();
        Map<String,Object> fixture = gson.fromJson(Files.readString(Paths.get("test-fixtures/golden_mission_instance.json")), Map.class);
        Map<String,Object> mission = (Map<String,Object>) fixture.get("mission");
        MissionDslModel contract = MissionDslModel.fromText((String)mission.get("naturalLanguage"),
            (String)mission.get("missionId"), (String)mission.get("source"), (Map<String,Object>)mission.get("sourceCoordinates"), Instant.parse("2026-11-14T08:00:00Z"));
        ProtocolAdapterRegistry registry = ProtocolAdapterRegistry.loadDefault();
        List<Object> evidence = new ArrayList<>();
        for (Object item : (List<?>)fixture.get("devices")) {
            Map<String,Object> device = (Map<String,Object>)item;
            String protocol = (String)device.get("protocol");
            Map<String,Object> nativeFrame = (Map<String,Object>)device.get("native");
            Map<String,Object> normalized = registry.normalizeStatus(protocol, nativeFrame);
            boolean receptionTimestamp=protocol.equals("DJI-STYLE")||protocol.equals("AEP84-STANAG4586");
            if(receptionTimestamp)normalized.put("timestamp",mission.get("sampleStatusTimestampMs"));
            Map<String,Object> record = new LinkedHashMap<>();
            record.put("timestampSource",receptionTimestamp?"DECLARED_SAMPLE_RECEPTION_TIME: native frame has no timestamp":"NATIVE_SAMPLE_TIMESTAMP");
            String agent=(String)device.get("agentId");
            Map<String,Object> action=contract.deviceActions.stream().filter(entry->agent.equals(entry.get("actor"))).findFirst().orElseThrow(()->new IllegalStateException("Device status has no matching contract action: "+agent));
            record.put("missionId",contract.missionId);record.put("taskAction",action);
            record.put("units",Map.of("position","metres in ENU:29.56,106.55,0","speed","m/s","battery","percent","publishRate","Hz","timestamp","ISO8601 UTC"));
            record.put("defaultedProtocolFields",List.of("link_id","message_type","message_instance_id","stream_id","ack_required","valid_time_ms","latency_ms","checksum").stream().filter(key->!normalized.containsKey(Map.of("link_id","linkId","message_type","messageType","message_instance_id","messageInstanceId","stream_id","streamId","ack_required","ackRequired","valid_time_ms","validTimeMs","latency_ms","latencyMs","checksum","checksum").get(key))).toList());
            record.put("protocol", protocol); record.put("native", nativeFrame);
            record.put("unified", normalized);
            record.put("idlType", "urban::RuntimeAgentStatus");
            record.put("idlMessage", RuntimeStatusIdl.encode(normalized, "ENU:29.56,106.55,0", 1));
            record.put("nativeRestored", registry.adapterForProtocol(protocol).toNativeStatus(RuntimeStatusIdl.decode((Map<String,Object>)record.get("idlMessage"))));
            record.put("roundTripPath","native -> unified IDL JSON -> adapter state -> native");
            evidence.add(record);
        }
        Map<String,Object> bundle = new LinkedHashMap<>();
        bundle.put("contract", contract.toMap()); bundle.put("devices", evidence);
        List<String> requiredAgents=evidence.stream().map(item->(String)((Map<String,Object>)((Map<String,Object>)item).get("unified")).get("agentId")).toList();
        bundle.put("unifiedTask",Map.of("idlType","urban::RuntimeIntentContract","idlMessage",RuntimeContractIdl.encode(contract,requiredAgents)));
        TeacherDeliveryWriter.write(bundle);
        Path output = Paths.get("artifacts/golden-instance-evidence.json");
        Files.createDirectories(output.getParent());
        Files.writeString(output, gson.toJson(bundle), StandardCharsets.UTF_8);
        System.out.println("[PASS] Complete contract and four IDL messages: " + output.toAbsolutePath());
    }
}
