package integration;

import collaboration.runtime.ExternalDeviceStatusIngress;
import collaboration.runtime.LocalDDSBroker;
import collaboration.runtime.LocalDDSClient;
import collaboration.runtime.ProtocolAdapterRegistry;
import collaboration.runtime.RuntimeAgentRole;
import collaboration.runtime.RuntimeMessage;
import collaboration.runtime.RuntimeStatusIdl;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/** Verifies device-scoped IDL sample sequence allocation through the public ingress. */
public final class AupaTelemetrySequenceTest {

    private static final String STATUS_TOPIC = LocalDDSBroker.TOPIC_AGENT_STATUS;

    public static void main(String[] args) throws Exception {
        LocalDDSBroker broker = new LocalDDSBroker(0);
        LocalDDSClient subscriber = null;
        ExternalDeviceStatusIngress ingress = null;

        try {
            broker.start();
            BlockingQueue<RuntimeMessage> messages = new LinkedBlockingQueue<>();
            subscriber = new LocalDDSClient("127.0.0.1", broker.port(), "AUPA-SEQUENCE-TEST");
            subscriber.onMessage(messages::offer);
            subscriber.start();
            subscriber.subscribe(STATUS_TOPIC);
            awaitSubscription(broker, STATUS_TOPIC);

            ProtocolAdapterRegistry registry = ProtocolAdapterRegistry.loadDefault();
            registry.registerAupaDevice(
                "VENDOR-A-SEQ",
                RuntimeAgentRole.PEER_CAR,
                "route_A_main_road",
                "Vendor-A",
                Path.of("config/aupa/descriptors/vendor-a-ugv.json")
            );
            registry.registerAupaDevice(
                "VENDOR-B-SEQ",
                RuntimeAgentRole.PEER_CAR,
                "route_A_main_road",
                "Vendor-B",
                Path.of("config/aupa/descriptors/vendor-b-ugv.json")
            );

            ingress = new ExternalDeviceStatusIngress(
                "127.0.0.1", broker.port(), registry
            );

            for (int i = 0; i < 100; i++) {
                ingress.publishNativeStatus("VENDOR-A-SEQ", vendorA(i));
                ingress.publishNativeStatus("VENDOR-B-SEQ", vendorB(i));
            }

            Map<String, List<Long>> sequential = collectSequences(messages, 200);
            assertSequence(sequential.get("VENDOR-A-SEQ"), 100, "Vendor A sequential sequence");
            assertSequence(sequential.get("VENDOR-B-SEQ"), 100, "Vendor B sequential sequence");
            check(
                sequential.get("VENDOR-A-SEQ").get(0).equals(0L)
                    && sequential.get("VENDOR-B-SEQ").get(0).equals(0L),
                "Device sequences start independently at zero"
            );

            Map<String, Set<Long>> concurrent = new ConcurrentHashMap<>();
            CountDownLatch start = new CountDownLatch(1);
            Thread a = publishConcurrently(ingress, "VENDOR-A-SEQ", start, 100, true);
            Thread b = publishConcurrently(ingress, "VENDOR-B-SEQ", start, 100, false);
            a.start();
            b.start();
            start.countDown();
            a.join();
            b.join();
            Map<String, List<Long>> concurrentMessages = collectSequences(messages, 200);
            for (String device : List.of("VENDOR-A-SEQ", "VENDOR-B-SEQ")) {
                Set<Long> values = new HashSet<>(concurrentMessages.get(device));
                check(values.size() == 100, device + " concurrent sequences are unique");
                check(values.stream().allMatch(value -> value >= 100 && value < 300),
                    device + " concurrent sequences stay in range");
            }

            rejectOutOfRangeSequence();
            System.out.println("[PASS] AUPA telemetry sequence test passed.");
        } finally {
            if (ingress != null) ingress.close();
            if (subscriber != null) subscriber.close();
            broker.close();
        }
    }

    private static Thread publishConcurrently(
            ExternalDeviceStatusIngress ingress,
            String device,
            CountDownLatch start,
            int count,
            boolean vendorA) {
        return new Thread(() -> {
            try {
                start.await();
                for (int i = 0; i < count; i++) {
                    ingress.publishNativeStatus(device, vendorA ? vendorA(i) : vendorB(i));
                }
            } catch (Exception e) {
                throw new AssertionError("Concurrent publish failed", e);
            }
        }, device + "-sequence-publisher");
    }

    private static Map<String, List<Long>> collectSequences(
            BlockingQueue<RuntimeMessage> messages,
            int expected) throws Exception {
        Map<String, List<Long>> result = new HashMap<>();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        int received = 0;
        while (received < expected && System.nanoTime() < deadline) {
            RuntimeMessage message = messages.poll(200, TimeUnit.MILLISECONDS);
            if (message == null || !STATUS_TOPIC.equals(message.topic)) continue;
            @SuppressWarnings("unchecked")
            Map<String, Object> idl = (Map<String, Object>) message.payload.get("idlMessage");
            RuntimeStatusIdl.validate(idl);
            @SuppressWarnings("unchecked")
            Map<String, Object> header = (Map<String, Object>) idl.get("header");
            long sequence = ((Number) header.get("sample_sequence")).longValue();
            result.computeIfAbsent(message.sourceId, ignored -> new ArrayList<>()).add(sequence);
            received++;
        }
        check(received == expected, "Received all expected status messages");
        return result;
    }

    private static void assertSequence(List<Long> values, int expected, String name) {
        check(values != null && values.size() == expected, name + " count");
        for (int i = 0; i < values.size(); i++) {
            check(values.get(i) == i, name + " value " + i);
        }
    }

    private static void rejectOutOfRangeSequence() {
        Map<String, Object> status = baseStatus("BOUNDARY-001");
        Map<String, Object> max = collaboration.runtime.RuntimeStatusIdl.encode(
            status, "ENU:29.560000,106.550000,0.000", 0xffff_ffffL
        );
        RuntimeStatusIdl.validate(max);
        check(
            ((Number)((Map<?, ?>) max.get("header")).get("sample_sequence"))
                .longValue() == 0xffff_ffffL,
            "IDL accepts maximum uint32 sequence"
        );
        boolean rejected = false;
        try {
            collaboration.runtime.RuntimeStatusIdl.encode(
                status, "ENU:29.560000,106.550000,0.000", 0x1_0000_0000L
            );
        } catch (IllegalArgumentException expected) {
            rejected = true;
        }
        check(rejected, "IDL rejects sequence outside uint32 range");
    }

    private static Map<String, Object> vendorA(int index) {
        Map<String, Object> value = baseStatus("VENDOR-A-SEQ");
        value.put("device_id", "VENDOR-A-SEQ");
        value.put("role", "PEER_CAR");
        value.put("route", "route_A_main_road");
        value.put("timestamp", System.currentTimeMillis() + index);
        value.put("gps_lat", 29.5601);
        value.put("gps_lon", 106.5501);
        value.put("altitude", 10.0);
        value.put("velocity", 36.0);
        value.put("battery_level", 80.0);
        value.put("publish_rate_hz", 10.0);
        value.put("mission_status", "EXECUTING");
        return value;
    }

    private static Map<String, Object> vendorB(int index) {
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("vehicleCode", "VENDOR-B-SEQ");
        value.put("vehicleRole", "PEER_CAR");
        value.put("currentRoute", "route_A_main_road");
        value.put("reportTime", System.currentTimeMillis() + index);
        value.put("latitude", 29.5601);
        value.put("longitude", 106.5501);
        value.put("height", 10.0);
        value.put("linearSpeed", 10.0);
        value.put("powerPercent", 80.0);
        value.put("frequency", 10.0);
        value.put("taskState", "EXECUTING");
        return value;
    }

    private static Map<String, Object> baseStatus(String agentId) {
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("agentId", agentId);
        value.put("role", "PEER_CAR");
        value.put("protocol", "VENDOR-A-JSON");
        value.put("route", "route_A_main_road");
        value.put("timestamp", System.currentTimeMillis());
        value.put("x", 1.0);
        value.put("y", 1.0);
        value.put("z", 0.0);
        value.put("speed", 1.0);
        value.put("battery", 80.0);
        value.put("rateHz", 10.0);
        value.put("missionStatus", "EXECUTING");
        return value;
    }

    private static void awaitSubscription(LocalDDSBroker broker, String topic)
            throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline
                && !broker.subscribedTopics().contains(topic)) {
            Thread.sleep(20);
        }
        check(broker.subscribedTopics().contains(topic), "Status subscription registered");
    }

    private static void check(boolean condition, String name) {
        if (!condition) throw new AssertionError(name + " failed");
        System.out.println("[PASS] " + name);
    }
}
