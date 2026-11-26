package integration;

import collaboration.runtime.ExternalDeviceStatusIngress;
import collaboration.runtime.LocalDDSBroker;
import collaboration.runtime.LocalDDSClient;
import collaboration.runtime.ProtocolAdapterRegistry;
import collaboration.runtime.RuntimeAgentRole;
import collaboration.runtime.RuntimeMessage;
import collaboration.runtime.RuntimeStatusIdl;

import com.google.gson.Gson;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Computer A sender for the AUPA + Zenoh cross-host stress test.
 *
 * The program deliberately enters through ExternalDeviceStatusIngress. It
 * starts a local broker for AupaZenohBridge to consume, but it does not publish
 * a pre-built unified IDL message itself.
 */
public final class AupaZenohStressSender {

    private static final Gson GSON = new Gson();
    private static final String STATUS_TOPIC = LocalDDSBroker.TOPIC_AGENT_STATUS;
    private static final String VENDOR_A = "VENDOR-A-001";
    private static final String VENDOR_B = "VENDOR-B-001";

    private AupaZenohStressSender() {
    }

    public static void main(String[] args) throws Exception {
        Map<String, String> options = options(args);
        if (options.containsKey("help")) {
            usage();
            return;
        }

        long durationSec = positiveLong(options, "duration-sec", 600);
        double frequencyHz = positiveDouble(options, "frequency-hz", 10.0);
        long startupDelaySec = nonNegativeLong(options, "startup-delay-sec", 0);
        int brokerPort = (int) positiveLong(options, "broker-port", 19090);
        String testId = options.getOrDefault("test-id", "AUPA-ZENOH-" + Instant.now().toEpochMilli());
        Path reportPath = Paths.get(options.getOrDefault(
            "report", "artifacts/aupa-zenoh-stress/" + testId + "-sender.json"
        ));
        Path recordsPath = Paths.get(options.getOrDefault(
            "records", "artifacts/aupa-zenoh-stress/" + testId + "-sender.csv"
        ));

        long plannedPerDevice = Math.max(1L, Math.round(durationSec * frequencyHz));
        long periodNanos = Math.max(1L, Math.round(1_000_000_000.0 / frequencyHz));
        long sourceStartMs = System.currentTimeMillis();

        LocalDDSBroker broker = new LocalDDSBroker(brokerPort);
        LocalDDSClient observer = null;
        ExternalDeviceStatusIngress ingress = null;
        ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(2);
        Map<String, DeviceCounters> counters = new LinkedHashMap<>();
        counters.put(VENDOR_A, new DeviceCounters());
        counters.put(VENDOR_B, new DeviceCounters());
        List<String> records = new ArrayList<>();

        try {
            broker.start();
            BlockingObserver blockingObserver = new BlockingObserver();
            observer = new LocalDDSClient(
                "127.0.0.1", broker.port(), "AUPA-STRESS-SENDER-OBSERVER"
            );
            observer.onMessage(blockingObserver::accept);
            observer.start();
            observer.subscribe(STATUS_TOPIC);
            blockingObserver.awaitSubscription(broker);

            ProtocolAdapterRegistry registry = ProtocolAdapterRegistry.loadDefault();
            registry.registerAupaDevice(
                VENDOR_A, RuntimeAgentRole.PEER_CAR, "route_A_main_road",
                "Vendor-A", Path.of("config/aupa/descriptors/vendor-a-ugv.json")
            );
            registry.registerAupaDevice(
                VENDOR_B, RuntimeAgentRole.PEER_CAR, "route_A_main_road",
                "Vendor-B", Path.of("config/aupa/descriptors/vendor-b-ugv.json")
            );
            ingress = new ExternalDeviceStatusIngress(
                "127.0.0.1", broker.port(), registry, testId
            );
            if (startupDelaySec > 0) {
                System.out.println("[SENDER] waiting " + startupDelaySec
                    + " seconds for bridge and receiver startup");
                Thread.sleep(TimeUnit.SECONDS.toMillis(startupDelaySec));
            }

            CountDownLatch completed = new CountDownLatch(2);
            scheduleDevice(
                scheduler, ingress, VENDOR_A, true, frequencyHz, periodNanos,
                plannedPerDevice, sourceStartMs, counters.get(VENDOR_A), records, completed
            );
            scheduleDevice(
                scheduler, ingress, VENDOR_B, false, frequencyHz, periodNanos,
                plannedPerDevice, sourceStartMs, counters.get(VENDOR_B), records, completed
            );

            boolean completedInTime = completed.await(
                durationSec + Math.max(10L, durationSec / 10L), TimeUnit.SECONDS
            );
            scheduler.shutdownNow();
            scheduler.awaitTermination(10, TimeUnit.SECONDS);
            Thread.sleep(250L);

            Map<String, Object> report = new LinkedHashMap<>();
            report.put("test_id", testId);
            report.put("sender_host", "192.168.1.181");
            report.put("started_at", Instant.ofEpochMilli(sourceStartMs).toString());
            report.put("ended_at", Instant.now().toString());
            report.put("duration_sec", durationSec);
            report.put("frequency_hz", frequencyHz);
            report.put("planned_per_device", plannedPerDevice);
            report.put("planned", plannedPerDevice * counters.size());
            report.put("actual_sent", counters.values().stream()
                .mapToLong(counter -> counter.actualSent.get()).sum());
            report.put("local_broker_received",
                blockingObserver.count(VENDOR_A) + blockingObserver.count(VENDOR_B));
            report.put("bridge_published", "MEASURED_IN_BRIDGE_LOG");
            report.put("remote_received", "MEASURED_BY_RECEIVER");
            report.put("completed_in_time", completedInTime);
            report.put("broker_port", broker.port());
            report.put("devices", deviceReport(counters, blockingObserver));
            report.put("note", "actual_sent means publishNativeStatus returned successfully; remote Zenoh delivery is measured by the receiver");

            writeJson(reportPath, report);
            writeRecords(recordsPath, testId, records);

            System.out.println(GSON.toJson(report));
            System.out.println("[SENDER] broker=127.0.0.1:" + broker.port());
            System.out.println("[SENDER] report=" + reportPath.toAbsolutePath());
            System.out.println("[SENDER] records=" + recordsPath.toAbsolutePath());
        } finally {
            scheduler.shutdownNow();
            if (ingress != null) ingress.close();
            if (observer != null) observer.close();
            broker.close();
        }
    }

    private static void scheduleDevice(
            ScheduledExecutorService scheduler,
            ExternalDeviceStatusIngress ingress,
            String device,
            boolean vendorA,
            double frequencyHz,
            long periodNanos,
            long planned,
            long sourceStartMs,
            DeviceCounters counters,
            List<String> records,
            CountDownLatch completed) {

        AtomicLong index = new AtomicLong();
        AtomicBoolean completionRecorded = new AtomicBoolean();
        scheduler.scheduleAtFixedRate(() -> {
            long sequence = index.getAndIncrement();
            if (sequence >= planned) {
                if (completionRecorded.compareAndSet(false, true)) completed.countDown();
                return;
            }

            long timestamp = sourceStartMs + Math.round(sequence * 1000.0 / frequencyHz);
            try {
                ingress.publishNativeStatus(
                    device,
                    vendorA ? vendorA(timestamp, sequence) : vendorB(timestamp, sequence)
                );
                counters.actualSent.incrementAndGet();
                appendRecord(records, device, sequence, timestamp, true, "");
            } catch (RuntimeException e) {
                counters.failed.incrementAndGet();
                appendRecord(records, device, sequence, timestamp, false, e.toString());
            }

            if (sequence + 1 == planned
                    && completionRecorded.compareAndSet(false, true)) {
                completed.countDown();
            }
        }, 0L, periodNanos, TimeUnit.NANOSECONDS);
    }

    private static List<Map<String, Object>> deviceReport(
            Map<String, DeviceCounters> counters,
            BlockingObserver observer) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (Map.Entry<String, DeviceCounters> entry : counters.entrySet()) {
            Map<String, Object> device = new LinkedHashMap<>();
            DeviceCounters counter = entry.getValue();
            device.put("device_id", entry.getKey());
            device.put("actual_sent", counter.actualSent.get());
            device.put("failed", counter.failed.get());
            device.put("local_broker_status_received", observer.count(entry.getKey()));
            result.add(device);
        }
        return result;
    }

    private static Map<String, Object> vendorA(long timestamp, long index) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("device_id", VENDOR_A);
        payload.put("role", "PEER_CAR");
        payload.put("route", "route_A_main_road");
        payload.put("timestamp", timestamp);
        payload.put("gps_lat", 29.5601 + index * 0.00000001);
        payload.put("gps_lon", 106.5501 + index * 0.00000001);
        payload.put("altitude", 10.0);
        payload.put("velocity", 36.0);
        payload.put("battery_level", 80.0);
        payload.put("publish_rate_hz", 10.0);
        payload.put("mission_status", "EXECUTING");
        return payload;
    }

    private static Map<String, Object> vendorB(long timestamp, long index) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("vehicleCode", VENDOR_B);
        payload.put("vehicleRole", "PEER_CAR");
        payload.put("currentRoute", "route_A_main_road");
        payload.put("reportTime", timestamp);
        payload.put("latitude", 29.5601 + index * 0.00000001);
        payload.put("longitude", 106.5501 + index * 0.00000001);
        payload.put("height", 10.0);
        payload.put("linearSpeed", 10.0);
        payload.put("powerPercent", 80.0);
        payload.put("frequency", 10.0);
        payload.put("taskState", "EXECUTING");
        return payload;
    }

    private static void appendRecord(
            List<String> records, String device, long index, long timestamp,
            boolean success, String error) {
        synchronized (records) {
            records.add(csv(device) + "," + index + "," + timestamp + ","
                + success + "," + csv(error));
        }
    }

    private static void writeJson(Path path, Map<String, Object> report) throws IOException {
        createParent(path);
        Files.writeString(path, GSON.toJson(report), StandardCharsets.UTF_8);
    }

    private static void writeRecords(Path path, String testId, List<String> records)
            throws IOException {
        createParent(path);
        try (BufferedWriter writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
            writer.write("test_id,device_id,attempt_index,source_timestamp_ms,send_returned,error");
            writer.newLine();
            synchronized (records) {
                for (String record : records) {
                    writer.write(csv(testId));
                    writer.write(",");
                    writer.write(record);
                    writer.newLine();
                }
            }
        }
    }

    private static void createParent(Path path) throws IOException {
        Path parent = path.toAbsolutePath().getParent();
        if (parent != null) Files.createDirectories(parent);
    }

    private static String csv(String value) {
        String safe = value == null ? "" : value.replace("\"", "\"\"");
        return "\"" + safe + "\"";
    }

    private static Map<String, String> options(String[] args) {
        Map<String, String> result = new LinkedHashMap<>();
        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            if ("--help".equals(arg)) {
                result.put("help", "true");
            } else if (arg.startsWith("--") && i + 1 < args.length) {
                result.put(arg.substring(2), args[++i]);
            } else {
                throw new IllegalArgumentException("Unknown argument: " + arg);
            }
        }
        return result;
    }

    private static long positiveLong(Map<String, String> options, String key, long fallback) {
        long value = Long.parseLong(options.getOrDefault(key, Long.toString(fallback)));
        if (value <= 0) throw new IllegalArgumentException("--" + key + " must be positive");
        return value;
    }

    private static double positiveDouble(Map<String, String> options, String key, double fallback) {
        double value = Double.parseDouble(options.getOrDefault(key, Double.toString(fallback)));
        if (!Double.isFinite(value) || value <= 0) {
            throw new IllegalArgumentException("--" + key + " must be positive");
        }
        return value;
    }

    private static long nonNegativeLong(Map<String, String> options, String key, long fallback) {
        long value = Long.parseLong(options.getOrDefault(key, Long.toString(fallback)));
        if (value < 0) throw new IllegalArgumentException("--" + key + " must not be negative");
        return value;
    }

    private static void usage() {
        System.out.println("Usage: AupaZenohStressSender [--duration-sec N] [--frequency-hz H] "
            + "[--startup-delay-sec N] [--broker-port P] [--test-id ID] "
            + "[--report FILE] [--records FILE]");
    }

    private static final class DeviceCounters {
        private final AtomicLong actualSent = new AtomicLong();
        private final AtomicLong failed = new AtomicLong();
    }

    private static final class BlockingObserver {
        private final Map<String, AtomicLong> counts = new LinkedHashMap<>();

        private synchronized void accept(RuntimeMessage message) {
            if (!STATUS_TOPIC.equals(message.topic) || message.payload == null) return;
            Object idlObject = message.payload.get("idlMessage");
            if (!(idlObject instanceof Map<?, ?>)) return;
            @SuppressWarnings("unchecked")
            Map<String, Object> idl = (Map<String, Object>) idlObject;
            RuntimeStatusIdl.validate(idl);
            counts.computeIfAbsent(message.sourceId, ignored -> new AtomicLong())
                .incrementAndGet();
        }

        private synchronized long count(String device) {
            AtomicLong count = counts.get(device);
            return count == null ? 0L : count.get();
        }

        private void awaitSubscription(LocalDDSBroker broker) throws InterruptedException {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (System.nanoTime() < deadline
                    && !broker.subscribedTopics().contains(STATUS_TOPIC)) {
                Thread.sleep(20L);
            }
            if (!broker.subscribedTopics().contains(STATUS_TOPIC)) {
                throw new IllegalStateException("Sender observer subscription was not registered");
            }
        }
    }
}
