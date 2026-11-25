
package integration;

import collaboration.runtime.ExternalDeviceStatusIngress;
import collaboration.runtime.ProtocolAdapterRegistry;
import collaboration.runtime.RuntimeAgentRole;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

public class AupaZenohTestProducer {

    public static void main(String[] args) throws Exception {

        System.out.println("==================================");
        System.out.println(" AUPA Zenoh Test Producer");
        System.out.println("==================================");

        ProtocolAdapterRegistry registry =
            ProtocolAdapterRegistry.loadDefault();

        registry.registerAupaDevice(
            "VENDOR-A-001",
            RuntimeAgentRole.PEER_CAR,
            "route_A_main_road",
            "Vendor-A",
            Path.of("config/aupa/descriptors/vendor-a-ugv.json")
        );

        registry.registerAupaDevice(
            "VENDOR-B-001",
            RuntimeAgentRole.PEER_CAR,
            "route_A_main_road",
            "Vendor-B",
            Path.of("config/aupa/descriptors/vendor-b-ugv.json")
        );

        try (ExternalDeviceStatusIngress ingress =
                 new ExternalDeviceStatusIngress(
                     "127.0.0.1",
                     19090,
                     registry
                 )) {

            Map<String, Object> a = new LinkedHashMap<>();

            a.put("device_id", "VENDOR-A-001");
            a.put("role", "PEER_CAR");
            a.put("route", "route_A_main_road");
            a.put("timestamp", System.currentTimeMillis());
            a.put("gps_lat", 29.5601);
            a.put("gps_lon", 106.5501);
            a.put("altitude", 10.0);
            a.put("velocity", 36.0);
            a.put("battery_level", 80.0);
            a.put("publish_rate_hz", 10.0);
            a.put("mission_status", "EXECUTING");

            Map<String, Object> b = new LinkedHashMap<>();

            b.put("vehicleCode", "VENDOR-B-001");
            b.put("vehicleRole", "PEER_CAR");
            b.put("currentRoute", "route_A_main_road");
            b.put("reportTime", System.currentTimeMillis());
            b.put("latitude", 29.5601);
            b.put("longitude", 106.5501);
            b.put("height", 10.0);
            b.put("linearSpeed", 10.0);
            b.put("powerPercent", 80.0);
            b.put("frequency", 10.0);
            b.put("taskState", "EXECUTING");

            ingress.publishNativeStatus("VENDOR-A-001", a);
            System.out.println("[SENT] Vendor A native status entered Z-Link");

            ingress.publishNativeStatus("VENDOR-B-001", b);
            System.out.println("[SENT] Vendor B native status entered Z-Link");
        }

        System.out.println("[DONE] AUPA test messages published");
    }
}
