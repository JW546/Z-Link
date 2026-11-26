package collaboration.runtime;

import java.io.Closeable;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Accepts vendor-native device status frames and publishes normalized
 * runtime status into the existing collaboration fabric.
 *
 * Legacy devices use protocol-based adapters.
 * AUPA devices use device-specific dynamic adapters.
 */
public class ExternalDeviceStatusIngress implements Closeable {

    private final ProtocolAdapterRegistry registry;
    private final LocalDDSClient client;
    private final String testId;
    /**
     * The sequence is scoped to the logical device, not to the ingress socket
     * or to the descriptor. The AtomicLong instance is also used as the
     * per-device monitor so allocation and IDL generation are atomic together.
     */
    private final ConcurrentHashMap<String, AtomicLong> sequenceByAgent =
        new ConcurrentHashMap<>();

    public ExternalDeviceStatusIngress(
            String host,
            int port,
            ProtocolAdapterRegistry registry) throws IOException {

        this(host, port, registry, null);
    }

    /** Optional stress-test metadata. The default constructor keeps normal messages unchanged. */
    public ExternalDeviceStatusIngress(
            String host,
            int port,
            ProtocolAdapterRegistry registry,
            String testId) throws IOException {

        this.registry = registry == null
            ? ProtocolAdapterRegistry.loadDefault()
            : registry;
        this.testId = testId == null || testId.isBlank() ? null : testId;

        this.client = new LocalDDSClient(
            host,
            port,
            "EXTERNAL-DEVICE-INGRESS"
        );

        this.client.start();
    }

    public void publishNativeStatus(
            String logicalAgentId,
            Map<String, Object> nativeStatus) {

        if (logicalAgentId == null || logicalAgentId.isBlank()) {
            throw new IllegalArgumentException(
                "Logical agent ID is required"
            );
        }

        if (nativeStatus == null || nativeStatus.isEmpty()) {
            throw new IllegalArgumentException(
                "Native device status is required"
            );
        }

        DeviceProfile profile =
            registry.profileForAgent(logicalAgentId);

        // Resolve the adapter by device ID.
        // AUPA devices use their own descriptor-specific mapping.
        Map<String, Object> normalized =
            registry.normalizeStatusForAgent(
                logicalAgentId,
                nativeStatus
            );

        Object externalAgentId = normalized.get("agentId");

        normalized.put("agentId", profile.agentId);
        normalized.put("logicalAgentId", profile.agentId);

        normalized.put(
            "externalAgentId",
            externalAgentId == null
                ? profile.agentId
                : externalAgentId
        );

        normalized.put("role", profile.role.name());
        normalized.put("protocol", profile.protocol);
        if (testId != null) {
            normalized.put("testId", testId);
        }

        if (!normalized.containsKey("route")
                || normalized.get("route") == null
                || "unknown".equals(
                    String.valueOf(normalized.get("route"))
                )) {

            normalized.put("route", profile.initialRoute);
        }

        if (!normalized.containsKey("timestamp")
                || normalized.get("timestamp") == null) {

            normalized.put(
                "timestamp",
                System.currentTimeMillis()
            );
        }

        Object frameValue = normalized.get("frameId");

        String frameId = frameValue instanceof String
                && !((String) frameValue).isBlank()
            ? (String) frameValue
            : "ENU:29.56,106.55,0";

        Map<String, Object> frame = new LinkedHashMap<>();

        frame.put("logicalAgentId", profile.agentId);
        frame.put("externalAgentId", normalized.get("externalAgentId"));
        frame.put("role", profile.role.name());
        frame.put("protocol", profile.protocol);
        frame.put("unifiedTopic", LocalDDSBroker.TOPIC_AGENT_STATUS);
        frame.put("native", nativeStatus);
        frame.put("normalized", normalized);

        // Publish original and normalized protocol frame.
        client.publishFrom(
            LocalDDSBroker.TOPIC_PROTOCOL_FRAME,
            profile.agentId,
            frame
        );

        // Generate the final unified IDL message.
        normalized.put(
            "idlMessage",
            encodeWithDeviceSequence(
                profile.agentId,
                normalized,
                frameId
            )
        );

        // Publish unified runtime status.
        client.publishFrom(
            LocalDDSBroker.TOPIC_AGENT_STATUS,
            profile.agentId,
            normalized
        );
    }

    public void close() {
        client.close();
    }

    private Map<String, Object> encodeWithDeviceSequence(
            String logicalAgentId,
            Map<String, Object> normalized,
            String frameId) {

        AtomicLong counter = sequenceByAgent.computeIfAbsent(
            logicalAgentId,
            ignored -> new AtomicLong(0)
        );

        synchronized (counter) {
            long sequence = counter.get();

            if (sequence > 0xffff_ffffL) {
                throw new IllegalStateException(
                    "IDL sequence exhausted for device: " + logicalAgentId
                );
            }

            Map<String, Object> idl = RuntimeStatusIdl.encode(
                normalized,
                frameId,
                sequence
            );

            // Advance only after encode succeeds. There is no silent uint32
            // wrap: the next call observes UINT32_MAX + 1 and is rejected.
            counter.incrementAndGet();
            return idl;
        }
    }
}
