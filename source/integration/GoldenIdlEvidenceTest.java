package integration;
import collaboration.runtime.*;
import com.google.gson.Gson;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

public class GoldenIdlEvidenceTest {
    @SuppressWarnings("unchecked")
    public static void main(String[] args) throws Exception {
        GoldenInstanceDemoMain.main(args);
        Map<String,Object> bundle = new Gson().fromJson(Files.readString(Paths.get("artifacts/golden-instance-evidence.json")), Map.class);
        Map<String,Object> contract = (Map<String,Object>)bundle.get("contract");
        if (((List<?>)contract.get("deviceActions")).size()!=4) throw new AssertionError("four device actions");
        String idl = Files.readString(Paths.get("idl/urban_intent_collaboration.idl"));
        String body = idl.split("struct RuntimeAgentStatus \\{")[1].split("};")[0];
        Set<String> fields = new HashSet<>();
        Matcher matcher = Pattern.compile("\\w+\\s+(\\w+)\\s*;").matcher(body);
        while (matcher.find()) fields.add(matcher.group(1));
        ProtocolAdapterRegistry registry = ProtocolAdapterRegistry.loadDefault();
        for (Object item : (List<?>)bundle.get("devices")) {
            Map<String,Object> record = (Map<String,Object>)item;
            Map<String,Object> message = (Map<String,Object>)record.get("idlMessage");
            collaboration.runtime.RuntimeStatusIdl.validate(message);
            if (!message.keySet().equals(fields) || message.containsValue(null)) throw new AssertionError("complete IDL fields");
            Map<String,Object> unified = (Map<String,Object>)record.get("unified");
            if(!Objects.equals(record.get("missionId"),contract.get("missionId"))||!Objects.equals(((Map<String,Object>)record.get("taskAction")).get("actor"),unified.get("agentId")))throw new AssertionError("device status is not bound to its task action");
            Map<String,Object> restored = registry.normalizeStatus((String)record.get("protocol"), (Map<String,Object>)record.get("nativeRestored"));
            for (String key : Arrays.asList("agentId","role","route","x","y","z","speed","battery","rateHz","missionStatus"))
                if (!(unified.get(key) instanceof Number && restored.get(key) instanceof Number
                    ? Math.abs(((Number)unified.get(key)).doubleValue()-((Number)restored.get(key)).doubleValue())<1e-9
                    : Objects.equals(unified.get(key),restored.get(key)))) throw new AssertionError(record.get("protocol")+" round trip "+key);
            Map<String,Object> header = (Map<String,Object>)message.get("header");
            if (header.size()!=6 || header.containsValue(null)) throw new AssertionError("complete header");
        }
        System.out.println("[PASS] Native fixture round trips and complete IDL evidence");
    }
}
