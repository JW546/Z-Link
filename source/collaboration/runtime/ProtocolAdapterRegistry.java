package collaboration.runtime;

import collaboration.runtime.aupa.runtime.DeviceRegistrationService;

import com.google.gson.Gson;

import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ProtocolAdapterRegistry {

    private static final Gson GSON = new Gson();

    private final Map<String, DeviceProtocolAdapter> adaptersByProtocol =
        new LinkedHashMap<>();

    private final Map<String, DeviceProfile> profilesByAgent =
        new LinkedHashMap<>();

    private final DeviceRegistrationService aupaRegistrationService =
        new DeviceRegistrationService();

    public ProtocolAdapterRegistry() {
        register(new Aep84DroneProtocolAdapter());
        register(new DjiDroneProtocolAdapter());
        register(new Ros2VehicleProtocolAdapter());
        register(new GenericPeerProtocolAdapter());
    }

    public static ProtocolAdapterRegistry loadDefault() {

        ProtocolAdapterRegistry registry =
            new ProtocolAdapterRegistry();

        File config = new File("config/devices.json");

        if (config.exists()) {
            try {
                registry.loadProfiles(config);
            } catch (IOException e) {
                throw new IllegalStateException(
                    "Failed to load device protocol config: "
                    + config.getAbsolutePath(), e
                );
            }
        } else {
            registry.registerProfile(new DeviceProfile(
                "UAV-CQ-007",
                RuntimeAgentRole.UAV,
                "DJI-STYLE",
                "route_A_main_road",
                "DJI-compatible"
            ));

            registry.registerProfile(new DeviceProfile(
                "CAR-CQ-001",
                RuntimeAgentRole.EGO_CAR,
                "ROS2-DDS",
                "route_A_main_road",
                "ROS2 vehicle"
            ));

            registry.registerProfile(new DeviceProfile(
                "PEER-CAR-031",
                RuntimeAgentRole.PEER_CAR,
                "GENERIC-PRIVATE-JSON",
                "route_A_main_road",
                "generic peer car"
            ));
        }

        return registry;
    }

    public synchronized void register(DeviceProtocolAdapter adapter) {

        if (adapter == null || adapter.protocolName() == null
                || adapter.protocolName().isBlank()) {
            throw new IllegalArgumentException(
                "Valid protocol adapter is required"
            );
        }

        adaptersByProtocol.put(adapter.protocolName(), adapter);
    }

    public synchronized void registerProfile(DeviceProfile profile) {

        if (profile == null || profile.agentId == null
                || profile.agentId.isBlank()) {
            throw new IllegalArgumentException(
                "Valid device profile is required"
            );
        }

        if (profilesByAgent.containsKey(profile.agentId)) {
            throw new IllegalStateException(
                "Device profile already exists: " + profile.agentId
            );
        }

        // Preserve legacy behavior: a static profile must reference
        // an already registered protocol adapter.
        adapterForProtocol(profile.protocol);

        profilesByAgent.put(profile.agentId, profile);
    }

    /**
     * Registers a device using an AUPA descriptor.
     */
    public synchronized DeviceRegistrationService.RegistrationResult
            registerAupaDevice(
                String agentId,
                RuntimeAgentRole role,
                String initialRoute,
                String vendor,
                Path descriptorPath) throws IOException {

        if (profilesByAgent.containsKey(agentId)) {
            throw new IllegalStateException(
                "Device profile already exists: " + agentId
            );
        }

        DeviceRegistrationService.RegistrationResult result =
            aupaRegistrationService.register(
                agentId,
                role,
                initialRoute,
                vendor,
                descriptorPath
            );

        profilesByAgent.put(agentId, result.profile);

        return result;
    }

    /**
     * Unregisters an AUPA-managed device.
     * Legacy static profiles cannot be removed through this method.
     */
    public synchronized boolean unregisterAupaDevice(String agentId) {

        if (!aupaRegistrationService.isRegistered(agentId)) {
            return false;
        }

        boolean removed =
            aupaRegistrationService.unregister(agentId);

        if (removed) {
            profilesByAgent.remove(agentId);
        }

        return removed;
    }

    public DeviceProtocolAdapter adapterForProtocol(String protocol) {

        DeviceProtocolAdapter adapter =
            adaptersByProtocol.get(protocol);

        if (adapter == null) {
            throw new IllegalArgumentException(
                "Unsupported device protocol: " + protocol
            );
        }

        return adapter;
    }

    /**
     * Resolves the adapter by device identity.
     * AUPA-managed devices take precedence over static protocol adapters.
     */
    public DeviceProtocolAdapter adapterForAgent(String agentId) {

        if (aupaRegistrationService.isRegistered(agentId)) {
            return aupaRegistrationService.adapterFor(agentId);
        }

        DeviceProfile profile = profileForAgent(agentId);

        return adapterForProtocol(profile.protocol);
    }

    public DeviceProfile profileForAgent(String agentId) {

        DeviceProfile profile = profilesByAgent.get(agentId);

        if (profile == null) {
            throw new IllegalArgumentException(
                "Unknown configured device: " + agentId
            );
        }

        return profile;
    }

    public RuntimeAgentConfig runtimeConfig(
            String agentId,
            long intervalMs,
            int ticks) {

        return runtimeConfig(
            agentId,
            new ArrayList<String>(),
            intervalMs,
            ticks
        );
    }

    public RuntimeAgentConfig runtimeConfig(
            String agentId,
            List<String> subscriptions,
            long intervalMs,
            int ticks) {

        DeviceProfile profile = profileForAgent(agentId);

        // Simulation Agent retains the legacy bidirectional adapter.
        return new RuntimeAgentConfig(
            profile.agentId,
            profile.role,
            adapterForProtocol(profile.protocol),
            profile.initialRoute,
            subscriptions,
            intervalMs,
            ticks
        );
    }

    /**
     * Legacy protocol-based normalization.
     */
    public Map<String, Object> normalizeStatus(
            String protocol,
            Map<String, Object> nativeStatus) {

        return adapterForProtocol(protocol)
            .fromNativeStatus(nativeStatus);
    }

    /**
     * Device-based normalization.
     * AUPA devices use their own descriptor-specific adapter.
     */
    public Map<String, Object> normalizeStatusForAgent(
            String agentId,
            Map<String, Object> nativeStatus) {

        return adapterForAgent(agentId)
            .fromNativeStatus(nativeStatus);
    }

    public Map<String, Object> nativeStatus(
            String agentId,
            Map<String, Object> unifiedStatus) {

        return adapterForAgent(agentId)
            .toNativeStatus(unifiedStatus);
    }

    public List<Map<String, Object>> configuredDevices() {

        List<Map<String, Object>> result = new ArrayList<>();

        for (DeviceProfile profile : profilesByAgent.values()) {
            result.add(profile.toMap());
        }

        return result;
    }

    public DeviceRegistrationService aupaRegistrationService() {
        return aupaRegistrationService;
    }

    @SuppressWarnings("unchecked")
    private void loadProfiles(File file) throws IOException {

        Map<String, Object> root;

        try (FileReader reader = new FileReader(file)) {
            root = GSON.fromJson(reader, Map.class);
        }

        Object devices = root == null ? null : root.get("devices");

        if (!(devices instanceof List<?>)) {
            throw new IllegalArgumentException(
                "devices.json must contain devices array."
            );
        }

        for (Object item : (List<Object>) devices) {

            if (!(item instanceof Map<?, ?>)) {
                continue;
            }

            Map<String, Object> map = (Map<String, Object>) item;

            String agentId = string(map.get("agentId"));

            RuntimeAgentRole role =
                RuntimeAgentRole.valueOf(string(map.get("role")));

            String protocol = string(map.get("protocol"));

            adapterForProtocol(protocol);

            registerProfile(new DeviceProfile(
                agentId,
                role,
                protocol,
                string(map.get("initialRoute")),
                string(map.get("vendor"))
            ));
        }
    }

    private String string(Object value) {
        return value == null ? "" : String.valueOf(value);
    }
}