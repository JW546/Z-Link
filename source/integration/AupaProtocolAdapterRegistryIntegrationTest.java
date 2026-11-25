package integration;

import collaboration.runtime.DeviceProtocolAdapter;
import collaboration.runtime.ProtocolAdapterRegistry;
import collaboration.runtime.RuntimeAgentRole;
import collaboration.runtime.RuntimeStatusIdl;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

public class AupaProtocolAdapterRegistryIntegrationTest {

    public static void main(String[] args) throws Exception {

        System.out.println("==========================================");
        System.out.println(" Z-Link AUPA Registry Integration Test");
        System.out.println("==========================================");

        ProtocolAdapterRegistry registry =
            ProtocolAdapterRegistry.loadDefault();

        // Test legacy adapter compatibility
        System.out.println("\n[TEST 1] Legacy adapter");

        DeviceProtocolAdapter legacy =
            registry.adapterForProtocol("DJI-STYLE");

        check(legacy != null, "Legacy DJI adapter available");

        check(
            registry.profileForAgent("UAV-CQ-007") != null,
            "Legacy UAV profile available"
        );

        // Register Vendor A
        System.out.println("\n[TEST 2] Register Vendor A");

        registry.registerAupaDevice(
            "VENDOR-A-001",
            RuntimeAgentRole.PEER_CAR,
            "route_A_main_road",
            "Vendor-A",
            Path.of("config/aupa/descriptors/vendor-a-ugv.json")
        );

        // Register Vendor B
        System.out.println("\n[TEST 3] Register Vendor B");

        registry.registerAupaDevice(
            "VENDOR-B-001",
            RuntimeAgentRole.PEER_CAR,
            "route_A_main_road",
            "Vendor-B",
            Path.of("config/aupa/descriptors/vendor-b-ugv.json")
        );

        check(
            registry.adapterForAgent("VENDOR-A-001")
                != registry.adapterForAgent("VENDOR-B-001"),
            "Independent adapters by device ID"
        );

        // Vendor A payload
        System.out.println("\n[TEST 4] Vendor A normalization");

        Map<String, Object> nativeA = new LinkedHashMap<>();

        nativeA.put("device_id", "VENDOR-A-001");
        nativeA.put("role", "PEER_CAR");
        nativeA.put("route", "route_A_main_road");
        nativeA.put("timestamp", 1795600000000L);
        nativeA.put("gps_lat", 29.5601);
        nativeA.put("gps_lon", 106.5501);
        nativeA.put("altitude", 10.0);
        nativeA.put("velocity", 36.0);
        nativeA.put("battery_level", 80.0);
        nativeA.put("publish_rate_hz", 10.0);
        nativeA.put("mission_status", "EXECUTING");

        Map<String, Object> unifiedA =
            registry.normalizeStatusForAgent(
                "VENDOR-A-001", nativeA
            );

        check(
            "VENDOR-A-001".equals(unifiedA.get("agentId")),
            "Vendor A identity"
        );

        check(
            Math.abs(number(unifiedA, "speed") - 10.0) < 1e-6,
            "Vendor A speed conversion"
        );

        // Vendor B payload
        System.out.println("\n[TEST 5] Vendor B normalization");

        Map<String, Object> nativeB = new LinkedHashMap<>();

        nativeB.put("vehicleCode", "VENDOR-B-001");
        nativeB.put("vehicleRole", "PEER_CAR");
        nativeB.put("currentRoute", "route_A_main_road");
        nativeB.put("reportTime", 1795600000000L);
        nativeB.put("latitude", 29.5601);
        nativeB.put("longitude", 106.5501);
        nativeB.put("height", 10.0);
        nativeB.put("linearSpeed", 10.0);
        nativeB.put("powerPercent", 80.0);
        nativeB.put("frequency", 10.0);
        nativeB.put("taskState", "EXECUTING");

        Map<String, Object> unifiedB =
            registry.normalizeStatusForAgent(
                "VENDOR-B-001", nativeB
            );

        check(
            "VENDOR-B-001".equals(unifiedB.get("agentId")),
            "Vendor B identity"
        );

        check(
            Math.abs(number(unifiedB, "speed") - 10.0) < 1e-6,
            "Vendor B speed conversion"
        );

        check(
            Math.abs(number(unifiedA, "x")
                - number(unifiedB, "x")) < 1e-6,
            "Unified coordinates consistent"
        );

        check(
            Math.abs(number(unifiedA, "battery")
                - number(unifiedB, "battery")) < 1e-6,
            "Unified battery consistent"
        );

        // IDL validation
        System.out.println("\n[TEST 6] IDL validation");

        RuntimeStatusIdl.validate(
            RuntimeStatusIdl.encode(
                unifiedA,
                String.valueOf(unifiedA.get("frameId")),
                1
            )
        );

        RuntimeStatusIdl.validate(
            RuntimeStatusIdl.encode(
                unifiedB,
                String.valueOf(unifiedB.get("frameId")),
                1
            )
        );

        check(true, "Both vendors pass IDL validation");

        // Legacy and AUPA devices remain independent
        System.out.println("\n[TEST 7] Device removal");

        check(
            registry.unregisterAupaDevice("VENDOR-A-001"),
            "Vendor A removed"
        );

        check(
            registry.profileForAgent("UAV-CQ-007") != null,
            "Legacy UAV remains available"
        );

        check(
            registry.profileForAgent("VENDOR-B-001") != null,
            "Vendor B remains available"
        );

        System.out.println("\n==========================================");
        System.out.println("[PASS] Z-Link AUPA Registry Integration completed");
        System.out.println("==========================================");
    }

    private static double number(
            Map<String, Object> data,
            String field) {

        Object value = data.get(field);

        if (!(value instanceof Number)) {
            throw new AssertionError(
                "Missing numeric field: " + field
            );
        }

        return ((Number)value).doubleValue();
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