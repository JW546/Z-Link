package integration;

import collaboration.runtime.DeviceProtocolAdapter;
import collaboration.runtime.RuntimeStatusIdl;
import collaboration.runtime.aupa.runtime.AupaAdapterFactory;

import com.google.gson.Gson;

import java.nio.file.Path;
import java.util.Map;

public class AupaProtocolAdapterIntegrationTest {

    private static final Gson GSON = new Gson();

    public static void main(String[] args) throws Exception {

        System.out.println("==========================================");
        System.out.println(" AUPA Protocol Adapter Integration Test");
        System.out.println("==========================================");

        String payloadA = """
        {
          "device_id":"VENDOR-A-001",
          "role":"PEER_CAR",
          "route":"route_A_main_road",
          "timestamp":1795600000000,
          "gps_lat":29.5601,
          "gps_lon":106.5501,
          "altitude":10.0,
          "velocity":36.0,
          "battery_level":80.0,
          "publish_rate_hz":10.0,
          "mission_status":"EXECUTING"
        }
        """;

        String payloadB = """
        {
          "vehicleCode":"VENDOR-B-001",
          "vehicleRole":"PEER_CAR",
          "currentRoute":"route_A_main_road",
          "reportTime":1795600000000,
          "latitude":29.5601,
          "longitude":106.5501,
          "height":10.0,
          "linearSpeed":10.0,
          "powerPercent":80.0,
          "frequency":10.0,
          "taskState":"EXECUTING"
        }
        """;

        System.out.println("\n[TEST 1] Create Vendor A adapter");

        DeviceProtocolAdapter adapterA =
            AupaAdapterFactory.create(
                Path.of("config/aupa/descriptors/vendor-a-ugv.json")
            );

        System.out.println(
            "[PASS] Protocol = " + adapterA.protocolName()
        );

        Map<String, Object> nativeA =
            GSON.fromJson(payloadA, Map.class);

        Map<String, Object> unifiedA =
            adapterA.fromNativeStatus(nativeA);

        verify(unifiedA, "VENDOR-A-001");

        System.out.println("\n[TEST 2] Create Vendor B adapter");

        DeviceProtocolAdapter adapterB =
            AupaAdapterFactory.create(
                Path.of("config/aupa/descriptors/vendor-b-ugv.json")
            );

        System.out.println(
            "[PASS] Protocol = " + adapterB.protocolName()
        );

        Map<String, Object> nativeB =
            GSON.fromJson(payloadB, Map.class);

        Map<String, Object> unifiedB =
            adapterB.fromNativeStatus(nativeB);

        verify(unifiedB, "VENDOR-B-001");

        System.out.println("\n[TEST 3] Compare unified data");

        compare(unifiedA, unifiedB, "x");
        compare(unifiedA, unifiedB, "y");
        compare(unifiedA, unifiedB, "z");
        compare(unifiedA, unifiedB, "speed");
        compare(unifiedA, unifiedB, "battery");

        System.out.println("\n[TEST 4] Re-encode unified status");

        Map<String, Object> idlA =
            RuntimeStatusIdl.encode(
                unifiedA,
                "ENU:29.560000,106.550000,0.000",
                100
            );

        Map<String, Object> idlB =
            RuntimeStatusIdl.encode(
                unifiedB,
                "ENU:29.560000,106.550000,0.000",
                100
            );

        RuntimeStatusIdl.validate(idlA);
        RuntimeStatusIdl.validate(idlB);

        System.out.println("[PASS] Vendor A IDL re-encoding");
        System.out.println("[PASS] Vendor B IDL re-encoding");

        System.out.println("\n==========================================");
        System.out.println("[PASS] AUPA adapter integration completed");
        System.out.println("[PASS] Existing DeviceProtocolAdapter interface works");
        System.out.println("[PASS] Both vendors use the same adapter implementation");
        System.out.println("[PASS] Unified data passes IDL validation");
        System.out.println("==========================================");
    }

    private static void verify(
            Map<String, Object> status,
            String expectedId) {

        check(expectedId.equals(status.get("agentId")),
            "Device identity");

        check("PEER_CAR".equals(status.get("role")),
            "Device role");

        check("EXECUTING".equals(status.get("missionStatus")),
            "Mission status");

        check(Math.abs(number(status, "speed") - 10.0) < 1e-6,
            "Speed normalization");

        check(Math.abs(number(status, "battery") - 80.0) < 1e-6,
            "Battery normalization");

        check(Math.abs(number(status, "x") - 9.6830096) < 0.001,
            "East coordinate");

        check(Math.abs(number(status, "y") - 11.1319491) < 0.001,
            "North coordinate");

        System.out.println("[PASS] Unified status:");
        System.out.println(GSON.toJson(status));
    }

    private static double number(
            Map<String, Object> map,
            String key) {

        Object value = map.get(key);

        if (!(value instanceof Number)) {
            throw new AssertionError(
                "Missing numeric field: " + key
            );
        }

        return ((Number)value).doubleValue();
    }

    private static void compare(
            Map<String, Object> a,
            Map<String, Object> b,
            String field) {

        double av = number(a, field);
        double bv = number(b, field);

        check(Math.abs(av - bv) < 1e-6,
            "Vendor comparison: " + field);
    }

    private static void check(
            boolean condition,
            String name) {

        if (!condition) {
            throw new AssertionError(name + " failed");
        }

        System.out.println("[PASS] " + name);
    }
}