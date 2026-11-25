package integration;

import collaboration.runtime.aupa.descriptor.*;
import collaboration.runtime.aupa.schema.SchemaParser;
import collaboration.runtime.aupa.semantic.UnitConverter;
import collaboration.runtime.aupa.semantic.CoordinateConverter;

import java.nio.file.Path;
import java.util.Map;

public class AupaDescriptorSmokeTest {

    public static void main(String[] args) throws Exception {

        String base = "config/aupa/descriptors/";

        DeviceDescriptor vendorA =
            DescriptorLoader.load(Path.of(base + "vendor-a-ugv.json"));

        DeviceDescriptor vendorB =
            DescriptorLoader.load(Path.of(base + "vendor-b-ugv.json"));

        System.out.println("========== AUPA DESCRIPTOR TEST ==========");

        System.out.println("Vendor A: " + vendorA.manufacturer);
        System.out.println("Vendor A fields: " + vendorA.fields.size());

        System.out.println("Vendor B: " + vendorB.manufacturer);
        System.out.println("Vendor B fields: " + vendorB.fields.size());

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

        SchemaParser parser = new SchemaParser();

        Map<String, Object> dataA =
            parser.parse(vendorA, payloadA);

        Map<String, Object> dataB =
            parser.parse(vendorB, payloadB);

        System.out.println("\nVendor A parsed:");
        dataA.forEach((k, v) ->
            System.out.println(k + " = " + v));

        System.out.println("\nVendor B parsed:");
        dataB.forEach((k, v) ->
            System.out.println(k + " = " + v));

        double speedA = UnitConverter.speedToMetersPerSecond(
            36.0, "km/h"
        );

        double speedB = UnitConverter.speedToMetersPerSecond(
            10.0, "m/s"
        );

        if (Math.abs(speedA - speedB) > 1e-9) {
            throw new AssertionError("Speed conversion mismatch");
        }

        double[] enu = CoordinateConverter.wgs84ToEnu(
            29.5601, 106.5501, 10.0,
            29.56, 106.55, 0.0
        );

        System.out.printf(
            "\nENU: east=%.3f m, north=%.3f m, up=%.3f m%n",
            enu[0], enu[1], enu[2]
        );

        System.out.printf(
            "Vendor A speed: %.3f m/s%n", speedA
        );

        System.out.printf(
            "Vendor B speed: %.3f m/s%n", speedB
        );

        System.out.println(
            "\n[PASS] Descriptor, schema and unit conversion tests passed."
        );
    }
}