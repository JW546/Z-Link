package integration;

import collaboration.runtime.LocalDDSBroker;
import collaboration.runtime.LocalDDSClient;
import collaboration.runtime.LocalDDSBroker;
import collaboration.runtime.ProtocolAdapterRegistry;
import collaboration.runtime.RuntimeAgentRole;
import collaboration.runtime.RuntimeMessage;
import collaboration.runtime.RuntimeStatusIdl;
import collaboration.runtime.ExternalDeviceStatusIngress;

import com.google.gson.Gson;

import java.nio.file.Path;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Set;
import java.util.HashMap;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

public class AupaExternalIngressEndToEndTest {

    private static final String TOPIC_FRAME =
        LocalDDSBroker.TOPIC_PROTOCOL_FRAME;

    private static final String TOPIC_STATUS =
        LocalDDSBroker.TOPIC_AGENT_STATUS;

    private static final Gson GSON = new Gson();

    public static void main(String[] args) throws Exception {

        System.out.println("==========================================");
        System.out.println(" AUPA External Ingress End-to-End Test");
        System.out.println("==========================================");

        LocalDDSBroker broker = new LocalDDSBroker(0);
        LocalDDSClient subscriber = null;
        ExternalDeviceStatusIngress ingress = null;

        BlockingQueue<RuntimeMessage> received =
            new LinkedBlockingQueue<>();

        try {
            // 1. Start broker.
            broker.start();

            int port = broker.port();

            System.out.println(
                "[PASS] LocalDDSBroker started on port " + port
            );

            // 2. Start subscriber.
            subscriber = new LocalDDSClient(
                "127.0.0.1",
                port,
                "AUPA-E2E-SUBSCRIBER"
            );

            subscriber.onMessage(received::offer);
            subscriber.start();

            subscriber.subscribe(TOPIC_FRAME);
            subscriber.subscribe(TOPIC_STATUS);

            // Wait until broker has actually registered both subscriptions.
            long subscribeDeadline =
                System.nanoTime() + TimeUnit.SECONDS.toNanos(5);

            while (System.nanoTime() < subscribeDeadline) {

                Set<String> topics =
                    Set.copyOf(broker.subscribedTopics());

                if (topics.contains(TOPIC_FRAME)
                        && topics.contains(TOPIC_STATUS)) {
                    break;
                }

                Thread.sleep(20);
            }

            Set<String> subscribed =
                Set.copyOf(broker.subscribedTopics());

            check(
                subscribed.contains(TOPIC_FRAME),
                "Protocol frame subscription registered"
            );

            check(
                subscribed.contains(TOPIC_STATUS),
                "Agent status subscription registered"
            );

            // 3. Create registry and register devices.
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

            check(
                registry.profileForAgent("VENDOR-A-001") != null,
                "Vendor A registered in Z-Link registry"
            );

            check(
                registry.profileForAgent("VENDOR-B-001") != null,
                "Vendor B registered in Z-Link registry"
            );

            // 4. Start the actual ingress.
            ingress = new ExternalDeviceStatusIngress(
                "127.0.0.1",
                port,
                registry
            );

            System.out.println(
                "[PASS] ExternalDeviceStatusIngress connected"
            );

            // 5. Vendor A native payload.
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

            // 6. Vendor B native payload.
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

            // 7. Publish through ExternalDeviceStatusIngress.
            System.out.println("\n[TEST 1] Publish Vendor A");

            ingress.publishNativeStatus(
                "VENDOR-A-001",
                nativeA
            );

            System.out.println("\n[TEST 2] Publish Vendor B");

            ingress.publishNativeStatus(
                "VENDOR-B-001",
                nativeB
            );

            // 8. Receive four actual broker messages.
            System.out.println("\n[TEST 3] Receive broker messages");

            Map<String, Integer> counts = new HashMap<>();

            int receivedCount = 0;

            long receiveDeadline =
                System.nanoTime() + TimeUnit.SECONDS.toNanos(10);

            while (receivedCount < 4
                    && System.nanoTime() < receiveDeadline) {

                RuntimeMessage message =
                    received.poll(200, TimeUnit.MILLISECONDS);

                if (message == null) {
                    continue;
                }

                receivedCount++;

                System.out.println(
                    "[RECEIVED] topic=" + message.topic
                    + ", source=" + message.sourceId
                );

                String key = message.sourceId + "|" + message.topic;

                counts.merge(key, 1, Integer::sum);

                verifyMessage(message);
            }

            check(receivedCount == 4,
                "Four messages received through TCP broker");

            check(
                counts.getOrDefault(
                    "VENDOR-A-001|" + TOPIC_FRAME, 0
                ) == 1,
                "Vendor A protocol frame received"
            );

            check(
                counts.getOrDefault(
                    "VENDOR-A-001|" + TOPIC_STATUS, 0
                ) == 1,
                "Vendor A agent status received"
            );

            check(
                counts.getOrDefault(
                    "VENDOR-B-001|" + TOPIC_FRAME, 0
                ) == 1,
                "Vendor B protocol frame received"
            );

            check(
                counts.getOrDefault(
                    "VENDOR-B-001|" + TOPIC_STATUS, 0
                ) == 1,
                "Vendor B agent status received"
            );

            // 9. Verify broker history.
            long frameHistory = broker.history().stream()
                .filter(m -> TOPIC_FRAME.equals(m.get("topic")))
                .count();

            long statusHistory = broker.history().stream()
                .filter(m -> TOPIC_STATUS.equals(m.get("topic")))
                .count();

            check(frameHistory == 2,
                "Broker history contains two protocol frames");

            check(statusHistory == 2,
                "Broker history contains two agent statuses");

            System.out.println("\n==========================================");
            System.out.println("[PASS] AUPA External Ingress E2E completed");
            System.out.println("[PASS] Native payloads traversed Z-Link ingress");
            System.out.println("[PASS] Broker forwarded all four messages");
            System.out.println("[PASS] Unified IDL messages validated");
            System.out.println("==========================================");

        } finally {

            if (ingress != null) {
                ingress.close();
            }

            if (subscriber != null) {
                subscriber.close();
            }

            broker.close();

            System.out.println(
                "[CLEANUP] Broker and clients closed"
            );
        }
    }

    @SuppressWarnings("unchecked")
    private static void verifyMessage(RuntimeMessage message) {

        check(
            "publish".equalsIgnoreCase(message.type),
            "Message type is publish"
        );

        check(
            message.payload != null,
            "Message payload exists"
        );

        if (TOPIC_FRAME.equals(message.topic)) {

            check(
                message.payload.containsKey("native"),
                "Native frame retained"
            );

            check(
                message.payload.containsKey("normalized"),
                "Normalized frame retained"
            );

        } else if (TOPIC_STATUS.equals(message.topic)) {

            String expectedId = message.sourceId;

            check(
                expectedId.equals(message.payload.get("agentId")),
                "Status device identity preserved"
            );

            check(
                Math.abs(number(message.payload, "speed") - 10.0) < 1e-6,
                "Status speed is normalized to m/s"
            );

            check(
                Math.abs(number(message.payload, "battery") - 80.0) < 1e-6,
                "Status battery is normalized"
            );

            Object idlObject = message.payload.get("idlMessage");

            check(
                idlObject instanceof Map<?, ?>,
                "IDL message included in status payload"
            );

            Map<String, Object> idl =
                (Map<String, Object>) idlObject;

            RuntimeStatusIdl.validate(idl);

            Map<String, Object> header =
                (Map<String, Object>) idl.get("header");

            check(
                expectedId.equals(header.get("source_id")),
                "IDL source identity is correct"
            );

            String frameId = String.valueOf(
                header.get("frame_id")
            );

            check(
                frameId.startsWith("ENU:"),
                "IDL coordinate frame is present"
            );

            check(
                frameId.equals(message.payload.get("frameId")),
                "Coordinate frame metadata is consistent"
            );

        } else {
            throw new AssertionError(
                "Unexpected topic: " + message.topic
            );
        }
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