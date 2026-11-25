package collaboration.runtime.aupa.runtime;

import collaboration.runtime.DeviceProfile;
import collaboration.runtime.RuntimeAgentRole;
import collaboration.runtime.aupa.descriptor.DescriptorRegistry;
import collaboration.runtime.aupa.descriptor.DeviceDescriptor;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Coordinates descriptor registration and per-device adapter registration.
 */
public final class DeviceRegistrationService {

    private final DescriptorRegistry descriptorRegistry;
    private final DynamicAdapterRegistry adapterRegistry;

    private final Map<String, DeviceProfile> profiles =
        new ConcurrentHashMap<>();

    public DeviceRegistrationService() {
        this(
            new DescriptorRegistry(),
            new DynamicAdapterRegistry()
        );
    }

    public DeviceRegistrationService(
            DescriptorRegistry descriptorRegistry,
            DynamicAdapterRegistry adapterRegistry) {

        if (descriptorRegistry == null || adapterRegistry == null) {
            throw new IllegalArgumentException(
                "Both registries are required"
            );
        }

        this.descriptorRegistry = descriptorRegistry;
        this.adapterRegistry = adapterRegistry;
    }

    public synchronized RegistrationResult register(
            String agentId,
            RuntimeAgentRole role,
            String initialRoute,
            String vendor,
            Path descriptorPath) throws IOException {

        validateAgentId(agentId);

        if (role == null) {
            throw new IllegalArgumentException(
                "Device role is required"
            );
        }

        if (profiles.containsKey(agentId)
                || adapterRegistry.contains(agentId)) {
            throw new IllegalStateException(
                "Device already registered: " + agentId
            );
        }

        // Step 1: validate and register the descriptor.
        DeviceDescriptor descriptor =
            descriptorRegistry.register(descriptorPath);

        // Step 2: create a generic AUPA adapter.
        AupaProtocolAdapter adapter =
            AupaAdapterFactory.create(
                descriptorRegistry.pathFor(
                    descriptor.descriptorId,
                    descriptor.descriptorVersion
                )
            );

        // Step 3: bind the adapter to the logical device ID.
        if (!descriptor.descriptorId.equals(adapter.descriptorId())
                || !descriptor.protocolVersion.equals(adapter.protocolVersion())
                || !descriptor.protocolName.equals(adapter.protocolName())) {
            throw new IllegalStateException(
                "Adapter metadata does not match descriptor"
            );
        }

        String resolvedVendor =
            vendor == null || vendor.isBlank()
                ? descriptor.manufacturer : vendor;

        DeviceProfile profile = new DeviceProfile(
            agentId,
            role,
            descriptor.protocolName,
            initialRoute,
            resolvedVendor
        );

        // Step 4: publish registration into runtime registries.
        adapterRegistry.register(agentId, adapter);
        profiles.put(agentId, profile);

        return new RegistrationResult(
            profile,
            descriptor.descriptorId,
            descriptor.descriptorVersion,
            descriptor.protocolName
        );
    }

    public DeviceProfile profileFor(String agentId) {
        DeviceProfile profile = profiles.get(agentId);

        if (profile == null) {
            throw new IllegalArgumentException(
                "Device is not registered: " + agentId
            );
        }

        return profile;
    }

    public AupaProtocolAdapter adapterFor(String agentId) {
        return adapterRegistry.getAupaAdapter(agentId);
    }

    public boolean isRegistered(String agentId) {
        return profiles.containsKey(agentId)
            && adapterRegistry.contains(agentId);
    }

    public synchronized boolean unregister(String agentId) {
        DeviceProfile removed = profiles.remove(agentId);
        boolean adapterRemoved = adapterRegistry.unregister(agentId);

        return removed != null || adapterRemoved;
    }

    public int registeredDeviceCount() {
        return profiles.size();
    }

    public DescriptorRegistry descriptorRegistry() {
        return descriptorRegistry;
    }

    public DynamicAdapterRegistry adapterRegistry() {
        return adapterRegistry;
    }

    private static void validateAgentId(String agentId) {
        if (agentId == null
                || agentId.isBlank()
                || agentId.length() > 64
                || !agentId.matches("[A-Za-z0-9._-]+")) {
            throw new IllegalArgumentException(
                "Invalid agent ID: " + agentId
            );
        }
    }

    public static final class RegistrationResult {

        public final DeviceProfile profile;
        public final String descriptorId;
        public final String descriptorVersion;
        public final String protocolName;

        private RegistrationResult(
                DeviceProfile profile,
                String descriptorId,
                String descriptorVersion,
                String protocolName) {

            this.profile = profile;
            this.descriptorId = descriptorId;
            this.descriptorVersion = descriptorVersion;
            this.protocolName = protocolName;
        }
    }
}