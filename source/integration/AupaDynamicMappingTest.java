package integration;

import collaboration.runtime.RuntimeStatusIdl;
import collaboration.runtime.aupa.runtime.DynamicMappingEngine;

import com.google.gson.Gson;
import java.nio.file.Path;
import java.util.Map;

public class AupaDynamicMappingTest {

    private static final Gson GSON = new Gson();

    public static void main(String[] args) throws Exception {

        System.out.println("==========================================");
        System.out.println(" Z-Link AUPA Dynamic Mapping Test");
        System.out.println("==========================================");

        DynamicMappingEngine engine = new DynamicMappingEngine();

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

        Path descriptorA = Path.of(
            "config/aupa/descriptors/vendor-a-ugv.json"
        );

        Path descriptorB = Path.of(
            "config/aupa/descriptors/vendor-b-ugv.json"
        );

        // 使用同一个引擎处理厂家 A
        System.out.println("\n[TEST 1] Vendor A adaptation");

        Map<String, Object> resultA =
            engine.adapt(descriptorA, payloadA, 1);

        RuntimeStatusIdl.validate(resultA);

        System.out.println("[PASS] Vendor A IDL validation");
        System.out.println(GSON.toJson(resultA));

        // 使用同一个引擎处理厂家 B
        System.out.println("\n[TEST 2] Vendor B adaptation");

        Map<String, Object> resultB =
            engine.adapt(descriptorB, payloadB, 1);

        RuntimeStatusIdl.validate(resultB);

        System.out.println("[PASS] Vendor B IDL validation");
        System.out.println(GSON.toJson(resultB));

        // 比较两家厂商的统一物理数据
        System.out.println("\n[TEST 3] Unified data comparison");

        compareNumber(resultA, resultB, "position_x_m");
        compareNumber(resultA, resultB, "position_y_m");
        compareNumber(resultA, resultB, "position_z_m");
        compareNumber(resultA, resultB, "speed_mps");
        compareNumber(resultA, resultB, "battery_pct");

        System.out.println("\n[TEST 4] Device identity");

        compareString(
            resultA, "agent_id", "VENDOR-A-001"
        );

        compareString(
            resultB, "agent_id", "VENDOR-B-001"
        );

        System.out.println("\n==========================================");
        System.out.println("[PASS] AUPA dynamic mapping test completed");
        System.out.println("[PASS] Both vendors generated valid Z-Link IDL");
        System.out.println("[PASS] Unified physical values are consistent");
        System.out.println("==========================================");
    }

    private static void compareNumber(
            Map<String, Object> a,
            Map<String, Object> b,
            String field) {

        double valueA = ((Number)a.get(field)).doubleValue();
        double valueB = ((Number)b.get(field)).doubleValue();

        if (Math.abs(valueA - valueB) > 1e-6) {
            throw new AssertionError(
                field + " mismatch: " + valueA + " vs " + valueB
            );
        }

        System.out.printf(
            "[PASS] %s: A=%.6f, B=%.6f%n",
            field, valueA, valueB
        );
    }

    private static void compareString(
            Map<String, Object> data,
            String field,
            String expected) {

        Object actual = data.get(field);

        if (!expected.equals(actual)) {
            throw new AssertionError(
                field + " mismatch: " + actual
            );
        }

        System.out.println(
            "[PASS] " + field + " = " + actual
        );
    }
}