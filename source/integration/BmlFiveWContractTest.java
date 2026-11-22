package integration;

import agent.MissionDslModel;
import agent.DdsCommunicationService;
import agent.QosPolicyModel;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;

/**
 * Verifies that the BML-style 5W structure flows from a natural-language utterance into the task
 * contract, and that the IDL and ROS 2 schemas declare the structured What and When fields.
 */
public class BmlFiveWContractTest {

    private static final String UTTERANCE =
        "无人机侦察前方，无人车在5分钟内把患者安全送到西南大学附属医院，避开拥堵。";

    public static void main(String[] args) throws Exception {
        testFiveWParsedFromUtterance();
        testFiveWSurfacesInContractMap();
        testLiveLocationOverridesDefaultOrigin();
        testPublishedDdsEvidenceCarriesLiveOrigin();
        testSchemaDeclaresStructuredWhatAndWhen();
        System.out.println("[PASS] BML-inspired 5W task contract validation (test inputs).");
    }

    @SuppressWarnings("unchecked")
    private static void testFiveWParsedFromUtterance() {
        MissionDslModel model = MissionDslModel.fromText(UTTERANCE, "MSN-BML-001");
        Map<String, Object> fiveW = model.fiveW();

        require(fiveW.size() == 5, "fiveW exposes exactly who, what, where, when, why");
        require(!((List<?>) fiveW.get("who")).isEmpty(), "who is parsed from the utterance");
        require(!String.valueOf(fiveW.get("what")).isBlank(), "what is parsed from the utterance");
        Map<String, Object> where = (Map<String, Object>) fiveW.get("where");
        require("西南大学附属医院".equals(where.get("to")), "where.to is parsed from the utterance");
        require(((Number) fiveW.get("when")).intValue() == 5, "when is parsed as 5 minutes");
        Map<String, Object> why = (Map<String, Object>) fiveW.get("why");
        require("SAFETY_FIRST".equals(why.get("safetyPreference")), "why is parsed from the utterance");
    }

    private static void testFiveWSurfacesInContractMap() {
        Map<String, Object> contract = MissionDslModel.fromText(UTTERANCE, "MSN-BML-002").toMap();
        require(contract.containsKey("taskType"), "contract carries the structured What");
        require(contract.containsKey("timeLimitMinutes"), "contract carries the structured When");
        require(contract.containsKey("safetyPreference"), "contract carries the structured Why");
        require(contract.get("fiveW") instanceof Map, "contract carries the 5W block");
    }

    @SuppressWarnings("unchecked")
    private static void testLiveLocationOverridesDefaultOrigin() {
        Map<String, Object> coordinates = new java.util.LinkedHashMap<String, Object>();
        coordinates.put("latitude", 29.8123);
        coordinates.put("longitude", 106.4012);
        Map<String, Object> contract = MissionDslModel.fromText(
            "我要去西南大学附属医院，避开拥堵", "MSN-GPS-001", "浏览器实时定位", coordinates).toMap();
        require("浏览器实时定位".equals(contract.get("source")), "injected origin replaces the default sample origin in the DSL contract");
        require(coordinates.equals(contract.get("sourceCoordinates")), "DSL contract preserves injected latitude and longitude");
        Map<String, Object> routeRequirement = (Map<String, Object>) contract.get("routeRequirement");
        require(coordinates.equals(routeRequirement.get("sourceCoordinates")), "route requirement carries live source coordinates");
    }

    @SuppressWarnings("unchecked")
    private static void testPublishedDdsEvidenceCarriesLiveOrigin() {
        Map<String, Object> coordinates = new java.util.LinkedHashMap<String, Object>();
        coordinates.put("latitude", 29.8123);
        coordinates.put("longitude", 106.4012);
        Map<String, Object> contract = MissionDslModel.fromText(
            "我要去西南大学附属医院", "MSN-DDS-GPS-001", "浏览器实时定位", coordinates).toMap();
        Map<String, Object> event = DdsCommunicationService.getInstance().publish(
            "MSN-DDS-GPS-001", "cabin/passenger/intent.dsl", contract,
            QosPolicyModel.create("cabin/passenger/intent.dsl", true, "live location contract"));
        Map<String, Object> payload = (Map<String, Object>) event.get("payload");
        require(payload != null && coordinates.equals(payload.get("sourceCoordinates")),
            "publish event payload preserves injected origin coordinates");
    }

    private static void testSchemaDeclaresStructuredWhatAndWhen() throws Exception {
        String idl = read("idl/urban_intent_collaboration.idl");
        String ros2 = read("ros2_ws/src/urban_runtime_msgs/msg/RuntimeIntentContract.msg");
        require(idl.contains("task_type") && idl.contains("time_limit_minutes"),
            "IDL schema declares task_type and time_limit_minutes");
        require(ros2.contains("task_type") && ros2.contains("time_limit_minutes"),
            "ROS2 RuntimeIntentContract declares task_type and time_limit_minutes");
    }

    private static String read(String path) throws Exception {
        return new String(Files.readAllBytes(Paths.get(path)), "UTF-8");
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException("[FAIL] " + message);
        }
        System.out.println("[PASS] " + message);
    }
}
