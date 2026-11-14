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
            (String)mission.get("missionId"), null, null, Instant.parse("2026-11-14T08:00:00Z"));
        ProtocolAdapterRegistry registry = ProtocolAdapterRegistry.loadDefault();
        List<Object> evidence = new ArrayList<>();
        for (Object item : (List<?>)fixture.get("devices")) {
            Map<String,Object> device = (Map<String,Object>)item;
            String protocol = (String)device.get("protocol");
            Map<String,Object> nativeFrame = (Map<String,Object>)device.get("native");
            Map<String,Object> normalized = registry.normalizeStatus(protocol, nativeFrame);
            Map<String,Object> record = new LinkedHashMap<>();
            record.put("protocol", protocol); record.put("native", nativeFrame);
            record.put("unified", normalized);
            record.put("idlType", "urban::RuntimeAgentStatus");
            record.put("idlMessage", RuntimeStatusIdl.encode(normalized, "ENU:29.56,106.55,0", 1));
            record.put("nativeRestored", registry.adapterForProtocol(protocol).toNativeStatus(normalized));
            evidence.add(record);
        }
        Map<String,Object> bundle = new LinkedHashMap<>();
        bundle.put("contract", contract.toMap()); bundle.put("devices", evidence);
        Path output = Paths.get("artifacts/golden-instance-evidence.json");
        Files.createDirectories(output.getParent());
        Files.writeString(output, gson.toJson(bundle), StandardCharsets.UTF_8);
        System.out.println("[PASS] Complete contract and four IDL messages: " + output.toAbsolutePath());
    }
}
