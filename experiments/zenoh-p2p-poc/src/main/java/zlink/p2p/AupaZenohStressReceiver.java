package zlink.p2p;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import io.zenoh.Config;
import io.zenoh.Session;
import io.zenoh.Zenoh;
import io.zenoh.keyexpr.KeyExpr;
import io.zenoh.pubsub.HandlerSubscriber;
import io.zenoh.sample.Sample;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;

/** Computer B receiver and statistics collector for the AUPA + Zenoh stress test. */
public final class AupaZenohStressReceiver {

    private static final Gson GSON = new Gson();
    private static final String KEY_PREFIX = "zlink/runtime/agent/status/";
    private static final String SUBSCRIBE_KEY = KEY_PREFIX + "**";
    private static final Set<String> DEVICES = Set.of("VENDOR-A-001", "VENDOR-B-001");
    private static final Set<String> IDL_FIELDS = Set.of(
        "header", "agent_id", "role", "protocol", "route",
        "position_x_m", "position_y_m", "position_z_m", "speed_mps",
        "battery_pct", "publish_rate_hz", "mission_status", "link_id",
        "message_type", "message_instance_id", "stream_id", "ack_required",
        "valid_time_ms", "latency_ms", "checksum"
    );
    private static final Set<String> HEADER_FIELDS = Set.of(
        "message_id", "source_id", "target_id", "timestamp_iso8601",
        "frame_id", "sample_sequence"
    );

    private AupaZenohStressReceiver() {
    }

    public static void main(String[] args) throws Exception {
        Map<String, String> options = options(args);
        if (options.containsKey("help")) {
            usage();
            return;
        }

        long durationSec = positiveLong(options, "duration-sec", 600);
        long graceSec = nonNegativeLong(options, "grace-sec", 10);
        double frequencyHz = positiveDouble(options, "frequency-hz", 10.0);
        long expectedPerDevice = positiveLong(
            options, "expected-per-device", Math.max(1L, Math.round(durationSec * frequencyHz))
        );
        String testId = options.getOrDefault("test-id", "UNSPECIFIED");
        Path reportPath = Paths.get(options.getOrDefault(
            "report", "artifacts/aupa-zenoh-stress/" + testId + "-receiver.json"
        ));
        Path recordsPath = Paths.get(options.getOrDefault(
            "records", "artifacts/aupa-zenoh-stress/" + testId + "-receiver.csv"
        ));
        Double clockOffsetMs = options.containsKey("clock-offset-ms")
            ? Double.parseDouble(options.get("clock-offset-ms")) : null;
        ReceiverStats stats = new ReceiverStats(
            testId, durationSec, frequencyHz, expectedPerDevice, clockOffsetMs,
            null, null
        );
        Path recordsParent = recordsPath.toAbsolutePath().getParent();
        if (recordsParent != null) Files.createDirectories(recordsParent);
        try (BufferedWriter records = Files.newBufferedWriter(
                recordsPath, StandardCharsets.UTF_8);
             Session session = Zenoh.open(Config.fromJson5("{ mode: 'peer' }"));
             HandlerSubscriber<BlockingQueue<Optional<Sample>>> subscriber =
                 session.declareSubscriber(KeyExpr.tryFrom(SUBSCRIBE_KEY))) {

            records.write("test_id,received_at_ms,key,device_id,sample_sequence,"
                + "source_timestamp_ms,valid_idl,duplicate,out_of_order,error,raw_payload");
            records.newLine();
            BlockingQueue<Optional<Sample>> queue = subscriber.getReceiver();
            long deadline = System.nanoTime()
                + TimeUnit.SECONDS.toNanos(durationSec + graceSec);
            System.out.println("[RECEIVER] subscribed=" + SUBSCRIBE_KEY);
            System.out.println("[RECEIVER] test_id=" + testId);

            while (System.nanoTime() < deadline) {
                Optional<Sample> item = queue.poll(500, TimeUnit.MILLISECONDS);
                if (item == null) continue;
                if (item.isEmpty()) break;
                stats.accept(item.get(), records);
            }
        }

        stats.setReports(
            loadReport(options.get("sender-report")),
            loadReport(options.get("bridge-report"))
        );
        Map<String, Object> report = stats.report();
        Path reportParent = reportPath.toAbsolutePath().getParent();
        if (reportParent != null) Files.createDirectories(reportParent);
        Files.writeString(reportPath, GSON.toJson(report), StandardCharsets.UTF_8);
        System.out.println(GSON.toJson(report));
        System.out.println("[RECEIVER] report=" + reportPath.toAbsolutePath());
        System.out.println("[RECEIVER] records=" + recordsPath.toAbsolutePath());
    }

    private static final class ReceiverStats {
        private final String testId;
        private final long durationSec;
        private final double frequencyHz;
        private final long expectedPerDevice;
        private final Double clockOffsetMs;
        private Map<String, Object> senderReport;
        private Map<String, Object> bridgeReport;
        private final Map<String, DeviceStats> devices = new LinkedHashMap<>();
        private long totalReceived;
        private long foreignTestMessages;
        private long validIdlMessages;
        private long invalidIdlMessages;
        private long unexpectedDeviceMessages;
        private long firstReceivedMs = Long.MAX_VALUE;
        private long lastReceivedMs = Long.MIN_VALUE;
        private final List<Double> latencies = new ArrayList<>();
        private long invalidLatencySamples;

        private ReceiverStats(
                String testId, long durationSec, double frequencyHz,
                long expectedPerDevice, Double clockOffsetMs,
                Map<String, Object> senderReport, Map<String, Object> bridgeReport) {
            this.testId = testId;
            this.durationSec = durationSec;
            this.frequencyHz = frequencyHz;
            this.expectedPerDevice = expectedPerDevice;
            this.clockOffsetMs = clockOffsetMs;
            this.senderReport = senderReport;
            this.bridgeReport = bridgeReport;
            for (String device : DEVICES) devices.put(device, new DeviceStats());
        }

        private void accept(Sample sample, BufferedWriter records) throws IOException {
            long receivedAt = System.currentTimeMillis();
            firstReceivedMs = Math.min(firstReceivedMs, receivedAt);
            lastReceivedMs = Math.max(lastReceivedMs, receivedAt);
            String key = String.valueOf(sample.getKeyExpr());
            String device = key.startsWith(KEY_PREFIX)
                ? key.substring(KEY_PREFIX.length()) : "UNKNOWN";
            DeviceStats state = devices.get(device);
            String error = "";
            long sequence = -1L;
            long sourceTimestamp = -1L;
            boolean valid = false;
            boolean duplicate = false;
            boolean outOfOrder = false;

            try {
                Map<String, Object> payload = GSON.fromJson(
                    sample.getPayload().tryToString(),
                    new TypeToken<Map<String, Object>>() { }.getType()
                );
                if (!testId.equals(String.valueOf(payload.get("testId")))) {
                    foreignTestMessages++;
                    return;
                }
                totalReceived++;
                if (state != null) state.rawReceived++;
                Map<String, Object> idl = map(payload.get("idlMessage"), "missing idlMessage");
                Map<String, Object> header = map(idl.get("header"), "missing IDL header");
                validateIdl(idl, header, device);
                sequence = integer(header.get("sample_sequence"), "sample_sequence");
                sourceTimestamp = Instant.parse(string(header.get("timestamp_iso8601"), "timestamp_iso8601"))
                    .toEpochMilli();
                valid = true;
                if (state == null) {
                    unexpectedDeviceMessages++;
                } else {
                    duplicate = !state.sequences.add(sequence);
                    outOfOrder = state.lastSequence >= 0 && sequence < state.lastSequence;
                    if (duplicate) state.duplicateCount++;
                    if (outOfOrder) state.outOfOrderCount++;
                    state.lastSequence = sequence;
                    if (clockOffsetMs != null) {
                        double latency = receivedAt - clockOffsetMs - sourceTimestamp;
                        if (latency < 0) invalidLatencySamples++;
                        else latencies.add(latency);
                    }
                }
                validIdlMessages++;
            } catch (RuntimeException e) {
                if (state != null) state.invalidMessages++;
                invalidIdlMessages++;
                error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            }

            records.write(csv(testId) + "," + receivedAt + "," + csv(key) + ","
                + csv(device) + "," + sequence + "," + sourceTimestamp + "," + valid
                + "," + duplicate + "," + outOfOrder + "," + csv(error) + ","
                + csv(sample.getPayload().tryToString()));
            records.newLine();
        }

        private Map<String, Object> report() {
            long unique = devices.values().stream().mapToLong(s -> s.sequences.size()).sum();
            long duplicate = devices.values().stream().mapToLong(s -> s.duplicateCount()).sum();
            long outOfOrder = devices.values().stream().mapToLong(s -> s.outOfOrderCount()).sum();
            long expectedTotal = expectedPerDevice * devices.size();
            double measurementWindowSec = expectedPerDevice / frequencyHz;
            Object missingVsPlanned = safeDifference(expectedTotal, unique);
            Long actualSent = reportTotal(senderReport, "actual_sent");
            long deliveryReference = actualSent == null ? expectedTotal : actualSent;
            Object deliveryMissing = safeDifference(deliveryReference, totalReceived);

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("test_id", testId);
            result.put("receiver_host", "192.168.1.160");
            result.put("subscribe_key", SUBSCRIBE_KEY);
            result.put("duration_sec", durationSec);
            result.put("expected_per_device", expectedPerDevice);
            result.put("expected_total", expectedTotal);
            result.put("total_received", totalReceived);
            result.put("planned", expectedTotal);
            result.put("actual_sent", numberOrUnavailable(reportTotal(senderReport, "actual_sent")));
            result.put("local_broker_received", numberOrUnavailable(reportTotal(senderReport, "local_broker_received")));
            result.put("bridge_published", numberOrUnavailable(reportTotal(bridgeReport, "bridge_published")));
            result.put("remote_received", totalReceived);
            result.put("foreign_test_messages", foreignTestMessages);
            result.put("valid_idl_messages", validIdlMessages);
            result.put("invalid_idl_messages", invalidIdlMessages);
            result.put("unexpected_device_messages", unexpectedDeviceMessages);
            result.put("unique_messages", unique);
            result.put("unique_remote_received", unique);
            // missing_messages measures transport delivery against raw arrivals.
            // missing_vs_planned measures the valid, de-duplicated message gap.
            result.put("missing_messages", deliveryMissing);
            result.put("missing_vs_planned", missingVsPlanned);
            result.put("missing_vs_actual_sent", stageMetric("actual_sent", unique));
            result.put("ingress_to_broker_missing", stageDifference("actual_sent", "local_broker_received"));
            result.put("broker_to_bridge_missing", stageDifferenceFromReports(
                bridgeReport, "bridge_published", reportTotal(senderReport, "local_broker_received")));
            result.put("bridge_to_remote_missing", stageDifferenceForward(bridgeReport, "bridge_published", totalReceived));
            result.put("duplicate_messages", duplicate);
            result.put("out_of_order_messages", outOfOrder);
            result.put("delivery_loss_rate", rate(deliveryMissing, deliveryReference));
            result.put("invalid_message_rate", totalReceived == 0
                ? 0.0 : ((double) invalidIdlMessages / totalReceived));
            result.put("valid_delivery_rate", expectedTotal == 0
                ? "UNAVAILABLE" : ((double) unique / expectedTotal));
            result.put("packet_loss_rate", rate(deliveryMissing, deliveryReference));
            result.put("measurement_window_sec", measurementWindowSec);
            result.put("aggregate_receive_throughput", totalReceived / measurementWindowSec);
            result.put("vendor_a_receive_throughput",
                devices.get("VENDOR-A-001").sequences.size() / measurementWindowSec);
            result.put("vendor_b_receive_throughput",
                devices.get("VENDOR-B-001").sequences.size() / measurementWindowSec);
            result.put("receive_throughput", totalReceived / measurementWindowSec);
            result.put("devices", deviceReport());
            result.put("latency_clock_status", clockOffsetMs == null
                ? "unavailable_without_clock_offset" : "offset_supplied_by_operator");
            result.put("clock_offset_ms_used", clockOffsetMs == null ? "UNAVAILABLE" : clockOffsetMs);
            result.put("invalid_latency_samples", invalidLatencySamples);
            result.put("average_latency", latencies.isEmpty() ? "UNAVAILABLE"
                : latencies.stream().mapToDouble(Double::doubleValue).average().orElseThrow());
            result.put("p50_latency", latencyOrUnavailable(50));
            result.put("p95_latency", latencyOrUnavailable(95));
            result.put("p99_latency", latencyOrUnavailable(99));
            result.put("max_latency", latencies.isEmpty() ? "UNAVAILABLE" : Collections.max(latencies));
            result.put("measurement_layer", "remote Zenoh subscriber; broker and bridge counts are not inferred");
            return result;
        }

        private void setReports(Map<String, Object> senderReport, Map<String, Object> bridgeReport) {
            this.senderReport = senderReport;
            this.bridgeReport = bridgeReport;
        }

        private Object missingMetrics(long expected, long received) {
            return safeDifference(expected, received);
        }

        private Object numberOrUnavailable(Long value) {
            return value == null ? "UNAVAILABLE" : value;
        }

        private Object rate(Object missing, long denominator) {
            return missing instanceof Number && denominator > 0
                ? ((Number) missing).doubleValue() / denominator
                : "UNAVAILABLE_INCONSISTENT_COUNTS";
        }

        private Object stageMetric(String field, long received) {
            Long sent = reportTotal(senderReport, field);
            return sent == null ? "UNAVAILABLE" : safeDifference(sent, received);
        }

        private Object stageDifference(String left, String right) {
            Long a = reportTotal(senderReport, left);
            Long b = reportTotal(senderReport, right);
            return a == null || b == null ? "UNAVAILABLE" : safeDifference(a, b);
        }

        private Object stageDifferenceFromReports(Map<String, Object> report, String left, Long received) {
            Long a = reportTotal(report, left);
            return a == null || received == null ? "UNAVAILABLE" : safeDifference(received, a);
        }

        private Object stageDifferenceForward(Map<String, Object> report, String field, long received) {
            Long sent = reportTotal(report, field);
            return sent == null ? "UNAVAILABLE" : safeDifference(sent, received);
        }

        private Object safeDifference(long upstream, long downstream) {
            long difference = upstream - downstream;
            return difference < 0 ? "UNAVAILABLE_INCONSISTENT_COUNTS" : difference;
        }

        private Long reportTotal(Map<String, Object> report, String field) {
            if (report == null) return null;
            Object value = report.get(field);
            return value instanceof Number ? ((Number) value).longValue() : null;
        }

        private List<Map<String, Object>> deviceReport() {
            List<Map<String, Object>> result = new ArrayList<>();
            for (Map.Entry<String, DeviceStats> entry : devices.entrySet()) {
                Map<String, Object> device = new LinkedHashMap<>();
                DeviceStats state = entry.getValue();
                device.put("device_id", entry.getKey());
                device.put("remote_received", state.rawReceived);
                device.put("unique_messages", state.sequences.size());
                device.put("unique_remote_received", state.sequences.size());
                device.put("max_sequence", state.maxSequence());
                device.put("duplicate_messages", state.duplicateCount());
                device.put("out_of_order_messages", state.outOfOrderCount());
                long unique = state.sequences.size();
                device.put("missing_vs_planned", safeDifference(expectedPerDevice, unique));
                device.put("missing_vs_actual_sent", difference(reportDevice(senderReport, entry.getKey(), "actual_sent"), unique));
                Long actualSent = reportDevice(senderReport, entry.getKey(), "actual_sent");
                long deliveryReference = actualSent == null ? expectedPerDevice : actualSent;
                Object deliveryMissing = safeDifference(deliveryReference, state.rawReceived);
                device.put("missing_messages", deliveryMissing);
                device.put("delivery_loss_rate", rate(deliveryMissing, deliveryReference));
                device.put("invalid_message_rate", state.rawReceived == 0
                    ? 0.0 : ((double) state.invalidMessages / state.rawReceived));
                device.put("valid_delivery_rate", expectedPerDevice == 0
                    ? "UNAVAILABLE" : ((double) unique / expectedPerDevice));
                device.put("ingress_to_broker_missing", difference(
                    reportDevice(senderReport, entry.getKey(), "actual_sent"),
                    reportDevice(senderReport, entry.getKey(), "local_broker_status_received")));
                device.put("broker_to_bridge_missing", difference(
                    reportDevice(senderReport, entry.getKey(), "local_broker_status_received"),
                    reportDevice(bridgeReport, entry.getKey(), "bridge_published")));
                device.put("bridge_to_remote_missing", difference(
                    reportDevice(bridgeReport, entry.getKey(), "bridge_published"), state.rawReceived));
                result.add(device);
            }
            return result;
        }

        private Double percentile(int percentile) {
            List<Double> sorted = new ArrayList<>(latencies);
            Collections.sort(sorted);
            int index = Math.max(0, (int) Math.ceil(percentile / 100.0 * sorted.size()) - 1);
            return sorted.get(index);
        }

        private Object latencyOrUnavailable(int percentile) {
            return latencies.isEmpty() ? "UNAVAILABLE" : percentile(percentile);
        }

        private Object difference(Long sent, Long received) {
            if (sent == null || received == null) {
                return "UNAVAILABLE";
            }
            return safeDifference(sent, received);
        }

        private Long reportDevice(Map<String, Object> report, String deviceId, String field) {
            if (report == null || !(report.get("devices") instanceof List<?>)) return null;
            for (Object item : (List<?>) report.get("devices")) {
                if (!(item instanceof Map<?, ?>)) continue;
                Map<?, ?> device = (Map<?, ?>) item;
                if (deviceId.equals(String.valueOf(device.get("device_id")))) {
                    Object value = device.get(field);
                    return value instanceof Number ? ((Number) value).longValue() : null;
                }
            }
            return null;
        }
    }

    private static final class DeviceStats {
        private long rawReceived;
        private long invalidMessages;
        private final Set<Long> sequences = new HashSet<>();
        private long lastSequence = -1L;
        private long duplicateCount;
        private long outOfOrderCount;

        private long duplicateCount() {
            return duplicateCount;
        }

        private long outOfOrderCount() {
            return outOfOrderCount;
        }

        private long maxSequence() {
            return sequences.stream().mapToLong(Long::longValue).max().orElse(-1L);
        }
    }

    private static void validateIdl(
            Map<String, Object> idl, Map<String, Object> header, String keyDevice) {
        if (!idl.keySet().equals(IDL_FIELDS)) throw new IllegalArgumentException("IDL field set mismatch");
        if (!header.keySet().equals(HEADER_FIELDS)) throw new IllegalArgumentException("IDL header field set mismatch");
        if (!keyDevice.equals(string(header.get("source_id"), "source_id"))) {
            throw new IllegalArgumentException("Key/source identity mismatch");
        }
        integer(header.get("sample_sequence"), "sample_sequence");
        Instant.parse(string(header.get("timestamp_iso8601"), "timestamp_iso8601"));
        for (String key : List.of("position_x_m", "position_y_m", "position_z_m",
                "speed_mps", "battery_pct", "publish_rate_hz", "latency_ms")) {
            double value = number(idl.get(key), key);
            if (!key.startsWith("position_") && value < 0) {
                throw new IllegalArgumentException("Negative IDL value: " + key);
            }
            if ("battery_pct".equals(key) && value > 100) {
                throw new IllegalArgumentException("Battery outside [0,100]");
            }
        }
        if (!(idl.get("ack_required") instanceof Boolean)) {
            throw new IllegalArgumentException("ack_required must be boolean");
        }
    }

    private static Map<String, Object> map(Object value, String message) {
        if (!(value instanceof Map<?, ?>)) throw new IllegalArgumentException(message);
        @SuppressWarnings("unchecked")
        Map<String, Object> result = (Map<String, Object>) value;
        return result;
    }

    private static String string(Object value, String field) {
        if (!(value instanceof String) || ((String) value).isBlank()) {
            throw new IllegalArgumentException("Invalid " + field);
        }
        return (String) value;
    }

    private static long integer(Object value, String field) {
        if (!(value instanceof Number)) throw new IllegalArgumentException("Invalid " + field);
        double number = ((Number) value).doubleValue();
        if (!Double.isFinite(number) || number < 0 || number > 0xffff_ffffL
                || number != Math.rint(number)) {
            throw new IllegalArgumentException("Invalid uint32 " + field);
        }
        return ((Number) value).longValue();
    }

    private static double number(Object value, String field) {
        if (!(value instanceof Number)) throw new IllegalArgumentException("Invalid " + field);
        double number = ((Number) value).doubleValue();
        if (!Double.isFinite(number)) throw new IllegalArgumentException("Non-finite " + field);
        return number;
    }

    private static String csv(String value) {
        String safe = value == null ? "" : value.replace("\"", "\"\"");
        return "\"" + safe + "\"";
    }

    private static Map<String, Object> loadReport(String path) throws IOException {
        if (path == null || path.isBlank()) return null;
        return GSON.fromJson(Files.readString(Paths.get(path), StandardCharsets.UTF_8),
            new TypeToken<Map<String, Object>>() { }.getType());
    }

    private static Map<String, String> options(String[] args) {
        Map<String, String> result = new LinkedHashMap<>();
        for (int i = 0; i < args.length; i++) {
            if ("--help".equals(args[i])) result.put("help", "true");
            else if (args[i].startsWith("--") && i + 1 < args.length) {
                result.put(args[i].substring(2), args[++i]);
            } else throw new IllegalArgumentException("Unknown argument: " + args[i]);
        }
        return result;
    }

    private static long positiveLong(Map<String, String> options, String key, long fallback) {
        long value = Long.parseLong(options.getOrDefault(key, Long.toString(fallback)));
        if (value <= 0) throw new IllegalArgumentException("--" + key + " must be positive");
        return value;
    }

    private static long nonNegativeLong(Map<String, String> options, String key, long fallback) {
        long value = Long.parseLong(options.getOrDefault(key, Long.toString(fallback)));
        if (value < 0) throw new IllegalArgumentException("--" + key + " must not be negative");
        return value;
    }

    private static double positiveDouble(Map<String, String> options, String key, double fallback) {
        double value = Double.parseDouble(options.getOrDefault(key, Double.toString(fallback)));
        if (!Double.isFinite(value) || value <= 0) {
            throw new IllegalArgumentException("--" + key + " must be positive");
        }
        return value;
    }

    private static void usage() {
        System.out.println("Usage: AupaZenohStressReceiver [--duration-sec N] [--grace-sec N] "
            + "[--frequency-hz H] [--expected-per-device N] [--test-id ID] "
            + "[--clock-offset-ms RECEIVER_MINUS_SENDER] [--sender-report FILE] "
            + "[--bridge-report FILE] [--report FILE] [--records FILE]");
    }
}
