package integration;

import agent.MissionDslModel;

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
        testSchemaDeclaresStructuredWhatAndWhen();
        System.out.println("[PASS] BML 5W contract test passed.");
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
