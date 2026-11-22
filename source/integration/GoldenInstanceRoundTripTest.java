package integration;

import com.google.gson.Gson;
import collaboration.runtime.ProtocolAdapterRegistry;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Fixture-based validation of supported protocol adapter fields.
 *
 * <p>One mission is expressed as four vendor-native frames and one unified message. For each of
 * the four runtime protocols this test turns the unified status into the native frame and back,
 * then checks that the same fact survives. The fixture lives in
 * {@code test-fixtures/golden_mission_instance.json}.
 */
public class GoldenInstanceRoundTripTest {

    private static final String FIXTURE = "test-fixtures/golden_mission_instance.json";
    private static final String[] SURVIVING_KEYS = {
        "agentId", "role", "route", "x", "y", "z", "speed", "battery", "rateHz"
    };

    public static void main(String[] args) throws Exception {
        Gson gson = new Gson();
        String raw = new String(Files.readAllBytes(Paths.get(FIXTURE)), "UTF-8");
        Map<String, Object> root = gson.fromJson(raw, Map.class);
        Map<String, Object> mission = map(root.get("mission"));
        List<?> devices = (List<?>) root.get("devices");

        require(!mission.isEmpty(), "golden mission is present");
        require(devices != null && devices.size() == 4, "golden instance covers four devices");

        ProtocolAdapterRegistry registry = ProtocolAdapterRegistry.loadDefault();
        for (Object item : devices) {
            Map<String, Object> device = map(item);
            String agentId = string(device.get("agentId"));
            String protocol = string(device.get("protocol"));
            Map<String, Object> unified = map(device.get("unified"));

            Map<String, Object> nativeFrame = registry.nativeStatus(agentId, unified);
            assertNativeSignature(protocol, agentId, unified, nativeFrame);

            Map<String, Object> restored = registry.normalizeStatus(protocol, nativeFrame);
            assertUnifiedFieldsSurvive(protocol, unified, restored);
        }

        printEvidence(mission, devices, registry);
        System.out.println("[PASS] Golden instance round-trip test passed.");
    }

    private static void assertNativeSignature(String protocol, String agentId,
                                              Map<String, Object> unified, Map<String, Object> nativeFrame) {
        if ("DJI-STYLE".equals(protocol)) {
            require("DJI_OSDK_TELEMETRY".equals(nativeFrame.get("frameType")),
                "DJI-style fixture carries the adapter telemetry frame marker");
            require(agentId.equals(nativeFrame.get("uavId")), "DJI native frame carries UAV id");
            require(numEquals(nativeFrame.get("speedMps"), unified.get("speed")),
                "DJI native frame carries speed");
        } else if ("ROS2-DDS".equals(protocol)) {
            require("/urban/vehicle/telemetry".equals(nativeFrame.get("topic")),
                "ROS2 native frame uses vehicle telemetry topic");
            require("urban::VehicleTelemetry".equals(nativeFrame.get("idlType")),
                "ROS2 native frame declares IDL type");
            require(agentId.equals(nativeFrame.get("node")), "ROS2 native frame carries node id");
        } else if ("GENERIC-PRIVATE-JSON".equals(protocol)) {
            require("peer_status_v1".equals(nativeFrame.get("message")),
                "generic native frame uses peer status message");
            require(agentId.equals(nativeFrame.get("device_id")),
                "generic native frame carries device id");
        } else if ("AEP84-STANAG4586".equals(protocol)) {
            require("20".equals(nativeFrame.get("messageType")), "AEP84 subset fixture carries messageType 20");
            require(agentId.equals(nativeFrame.get("vehicleId")), "AEP84 native frame carries vehicle id");
        } else {
            throw new IllegalStateException("Unknown protocol in golden instance: " + protocol);
        }
    }

    private static void assertUnifiedFieldsSurvive(String protocol,
                                                   Map<String, Object> before,
                                                   Map<String, Object> after) {
        for (String key : SURVIVING_KEYS) {
            if (!before.containsKey(key)) {
                continue;
            }
            Object expected = before.get(key);
            Object actual = after.get(key);
            boolean equal = expected instanceof Number && actual instanceof Number
                ? numEquals(expected, actual)
                : java.util.Objects.equals(String.valueOf(expected), String.valueOf(actual));
            require(equal, protocol + " round-trips unified field " + key);
        }
        // DJI maps the unified mission status onto its flight mode, so the round-trip is MISSION.
        String expectedMissionStatus = "DJI-STYLE".equals(protocol) ? "MISSION" : string(before.get("missionStatus"));
        require(expectedMissionStatus.equals(string(after.get("missionStatus"))),
            protocol + " round-trips mission status");
    }

    private static void printEvidence(Map<String, Object> mission,
                                      List<?> devices,
                                      ProtocolAdapterRegistry registry) {
        System.out.println("===== Adapter round-trip fixture data =====");
        System.out.println("Scope: supported adapter fields; fixture coordinates shown in adapter representation. IDL coordinate normalization is checked separately.");
        System.out.println("mission  : " + string(mission.get("missionId"))
            + " " + string(mission.get("naturalLanguage")));
        for (Object item : devices) {
            Map<String, Object> device = map(item);
            String agentId = string(device.get("agentId"));
            String protocol = string(device.get("protocol"));
            Map<String, Object> unified = map(device.get("unified"));
            Map<String, Object> nativeFrame = registry.nativeStatus(agentId, unified);
            System.out.println("device   : " + agentId + " (" + protocol + ")");
            System.out.println("  unified: " + unified);
            System.out.println("  native : " + nativeFrame);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object value) {
        return value instanceof Map ? (Map<String, Object>) value : new LinkedHashMap<String, Object>();
    }

    private static String string(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private static boolean numEquals(Object a, Object b) {
        if (!(a instanceof Number) || !(b instanceof Number)) {
            return false;
        }
        return Math.abs(((Number) a).doubleValue() - ((Number) b).doubleValue()) < 1e-9;
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException("[FAIL] " + message);
        }
        System.out.println("[PASS] " + message);
    }
}
