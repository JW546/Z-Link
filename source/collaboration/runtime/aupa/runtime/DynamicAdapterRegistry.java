package collaboration.runtime.aupa.runtime;

import collaboration.runtime.DeviceProtocolAdapter;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages AUPA adapters by logical device ID.
 */
public final class DynamicAdapterRegistry {

    private final Map<String, Registration> adapters =
        new ConcurrentHashMap<>();

    public void register(
            String agentId,
            AupaProtocolAdapter adapter) {

        requireAgentId(agentId);

        if (adapter == null) {
            throw new IllegalArgumentException(
                "Adapter is required"
            );
        }

        Registration candidate = new Registration(
            agentId,
            adapter,
            adapter.descriptorId(),
            adapter.protocolVersion(),
            adapter.protocolName()
        );

        Registration existing =
            adapters.putIfAbsent(agentId, candidate);

        if (existing != null) {
            throw new IllegalStateException(
                "Adapter already registered for device: " + agentId
            );
        }
    }

    public DeviceProtocolAdapter get(String agentId) {
        Registration registration = adapters.get(agentId);

        if (registration == null) {
            throw new IllegalArgumentException(
                "No AUPA adapter registered for device: " + agentId
            );
        }

        return registration.adapter;
    }

    public AupaProtocolAdapter getAupaAdapter(String agentId) {
        Registration registration = adapters.get(agentId);

        if (registration == null) {
            throw new IllegalArgumentException(
                "No AUPA adapter registered for device: " + agentId
            );
        }

        return registration.adapter;
    }

    public Registration registrationFor(String agentId) {
        Registration registration = adapters.get(agentId);

        if (registration == null) {
            throw new IllegalArgumentException(
                "No registration found for device: " + agentId
            );
        }

        return registration;
    }

    public boolean contains(String agentId) {
        return adapters.containsKey(agentId);
    }

    public boolean unregister(String agentId) {
        return adapters.remove(agentId) != null;
    }

    public int size() {
        return adapters.size();
    }

    private static void requireAgentId(String agentId) {
        if (agentId == null || agentId.isBlank()) {
            throw new IllegalArgumentException(
                "Agent ID is required"
            );
        }
    }

    public static final class Registration {

        public final String agentId;
        public final AupaProtocolAdapter adapter;
        public final String descriptorId;
        public final String descriptorVersion;
        public final String protocolName;

        private Registration(
                String agentId,
                AupaProtocolAdapter adapter,
                String descriptorId,
                String descriptorVersion,
                String protocolName) {

            this.agentId = agentId;
            this.adapter = adapter;
            this.descriptorId = descriptorId;
            this.descriptorVersion = descriptorVersion;
            this.protocolName = protocolName;
        }
    }
}