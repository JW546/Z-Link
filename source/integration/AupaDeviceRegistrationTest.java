package integration;

import collaboration.runtime.RuntimeAgentRole;
import collaboration.runtime.RuntimeStatusIdl;
import collaboration.runtime.aupa.runtime.DeviceRegistrationService;
import collaboration.runtime.aupa.runtime.AupaProtocolAdapter;

import java.nio.file.Path;
import java.util.Map;

import com.google.gson.Gson;

public class AupaDeviceRegistrationTest {

    private static final Gson GSON = new Gson();

    public static void main(String[] args) throws Exception {

        System.out.println("==========================================");
        System.out.println(" AUPA Device Registration Test");
        System.out.println("==========================================");

        DeviceRegistrationService service =
            new DeviceRegistrationService();

        var registrationA = service.register(
            "VENDOR-A-001",
            RuntimeAgentRole.PEER_CAR,
            "route_A_main_road",
            "Vendor-A",
            Path.of("config/aupa/descriptors/vendor-a-ugv.json")
        );

        var registrationB = service.register(
            "VENDOR-B-001",
            RuntimeAgentRole.PEER_CAR,
            "route_A_main_road",
            "Vendor-B",
            Path.of("config/aupa/descriptors/vendor-b-ugv.json")
        );

        check(service.isRegistered("VENDOR-A-001"),
            "Vendor A registered");

        check(service.isRegistered("VENDOR-B-001"),
            "Vendor B registered");

        check(service.registeredDeviceCount() == 2,
            "Two devices registered");

        check(service.adapterRegistry().size() == 2,
            "Two independent adapter instances registered");

        System.out.println("\n[TEST 1] Registration metadata");

        System.out.println(
            registrationA.descriptorId + " / "
            + registrationA.descriptorVersion
        );

        System.out.println(
            registrationB.descriptorId + " / "
            + registrationB.descriptorVersion
        );

        System.out.println("\n[TEST 2] Vendor A runtime adaptation");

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

        AupaProtocolAdapter adapterA =
            service.adapterFor("VENDOR-A-001");

        Map<String, Object> unifiedA =
            adapterA.fromNativeStatus(
                GSON.fromJson(payloadA, Map.class)
            );

        check(
            "VENDOR-A-001".equals(unifiedA.get("agentId")),
            "Vendor A identity preserved"
        );

        check(
            Math.abs(((Number)unifiedA.get("speed")).doubleValue()
                - 10.0) < 1e-6,
            "Vendor A speed normalized"
        );

        RuntimeStatusIdl.validate(
            RuntimeStatusIdl.encode(
                unifiedA,
                "ENU:29.560000,106.550000,0.000",
                1
            )
        );

        check(true, "Vendor A IDL validation");

        System.out.println("\n[TEST 3] Vendor B runtime adaptation");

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

        AupaProtocolAdapter adapterB =
            service.adapterFor("VENDOR-B-001");

        Map<String, Object> unifiedB =
            adapterB.fromNativeStatus(
                GSON.fromJson(payloadB, Map.class)
            );

        check(
            "VENDOR-B-001".equals(unifiedB.get("agentId")),
            "Vendor B identity preserved"
        );

        check(
            Math.abs(((Number)unifiedB.get("speed")).doubleValue()
                - 10.0) < 1e-6,
            "Vendor B speed normalized"
        );

        RuntimeStatusIdl.validate(
            RuntimeStatusIdl.encode(
                unifiedB,
                "ENU:29.560000,106.550000,0.000",
                1
            )
        );

        check(true, "Vendor B IDL validation");

        System.out.println("\n[TEST 4] Duplicate registration rejection");

        boolean duplicateRejected = false;

        try {
            service.register(
                "VENDOR-A-001",
                RuntimeAgentRole.PEER_CAR,
                "route_A_main_road",
                "Vendor-A",
                Path.of("config/aupa/descriptors/vendor-a-ugv.json")
            );
        } catch (IllegalStateException expected) {
            duplicateRejected = true;
        }

        check(duplicateRejected, "Duplicate device registration rejected");

        System.out.println("\n[TEST 5] Device removal");

        check(
            service.unregister("VENDOR-A-001"),
            "Vendor A unregistered"
        );

        check(
            !service.isRegistered("VENDOR-A-001"),
            "Vendor A no longer registered"
        );

        check(
            service.isRegistered("VENDOR-B-001"),
            "Vendor B remains registered"
        );

        System.out.println("\n==========================================");
        System.out.println("[PASS] AUPA device registration completed");
        System.out.println("==========================================");
    }

    private static void check(boolean condition, String name) {
        if (!condition) {
            throw new AssertionError(name + " failed");
        }

        System.out.println("[PASS] " + name);
    }
}