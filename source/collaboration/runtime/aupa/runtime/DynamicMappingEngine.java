package collaboration.runtime.aupa.runtime;

import collaboration.runtime.RuntimeStatusIdl;
import collaboration.runtime.aupa.descriptor.DeviceDescriptor;
import collaboration.runtime.aupa.descriptor.DescriptorLoader;
import collaboration.runtime.aupa.mapping.MappingGenerator;
import collaboration.runtime.aupa.schema.SchemaParser;
import collaboration.runtime.aupa.semantic.CoordinateConverter;
import collaboration.runtime.aupa.semantic.UnitConverter;

import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

public final class DynamicMappingEngine {

    private final SchemaParser schemaParser;
    private final MappingGenerator mappingGenerator;

    private final DeviceDescriptor cachedDescriptor;
    private final MappingGenerator.MappingProfile cachedProfile;
    private final Path cachedDescriptorPath;

    /**
     * Compatibility constructor.
     * Descriptor will be loaded by the legacy adapt(Path,...) method.
     */
    public DynamicMappingEngine() {
        this.schemaParser = new SchemaParser();
        this.mappingGenerator = new MappingGenerator();
        this.cachedDescriptor = null;
        this.cachedProfile = null;
        this.cachedDescriptorPath = null;
    }

    /**
     * Optimized constructor.
     * Descriptor and mapping profile are loaded exactly once.
     */
    public DynamicMappingEngine(Path descriptorPath) throws IOException {
        if (descriptorPath == null) {
            throw new IllegalArgumentException(
                "Descriptor path is required"
            );
        }

        this.schemaParser = new SchemaParser();
        this.mappingGenerator = new MappingGenerator();

        this.cachedDescriptorPath =
            descriptorPath.toAbsolutePath().normalize();

        this.cachedDescriptor =
            DescriptorLoader.load(this.cachedDescriptorPath);

        this.cachedProfile =
            mappingGenerator.generate(this.cachedDescriptor);
    }

    /**
     * Optimized runtime entry point.
     * Uses cached descriptor and mapping profile.
     */
    public Map<String, Object> adapt(
            String rawPayload,
            long sequence) {

        if (cachedDescriptor == null || cachedProfile == null) {
            throw new IllegalStateException(
                "This engine was not initialized with a descriptor path"
            );
        }

        return adaptInternal(
            cachedDescriptor,
            cachedProfile,
            rawPayload,
            sequence
        );
    }

    /**
     * Backward-compatible entry point.
     *
     * When the requested path matches the cached path,
     * the cached descriptor and mapping profile are reused.
     *
     * Otherwise a temporary descriptor is loaded for compatibility.
     */
    public Map<String, Object> adapt(
            Path descriptorPath,
            String rawPayload,
            long sequence) throws IOException {

        if (descriptorPath == null) {
            throw new IllegalArgumentException(
                "Descriptor path is required"
            );
        }

        Path normalized =
            descriptorPath.toAbsolutePath().normalize();

        if (cachedDescriptor != null
                && normalized.equals(cachedDescriptorPath)) {

            return adaptInternal(
                cachedDescriptor,
                cachedProfile,
                rawPayload,
                sequence
            );
        }

        DeviceDescriptor descriptor =
            DescriptorLoader.load(normalized);

        MappingGenerator.MappingProfile profile =
            mappingGenerator.generate(descriptor);

        return adaptInternal(
            descriptor,
            profile,
            rawPayload,
            sequence
        );
    }

    private Map<String, Object> adaptInternal(
            DeviceDescriptor descriptor,
            MappingGenerator.MappingProfile profile,
            String rawPayload,
            long sequence) {

        if (rawPayload == null || rawPayload.isBlank()) {
            throw new IllegalArgumentException(
                "Raw payload must not be empty"
            );
        }

        Map<String, Object> semanticData =
            schemaParser.parse(descriptor, rawPayload);

        Map<String, Object> status = new LinkedHashMap<>();

        status.put(
            "agentId",
            stringValue(semanticData, "device.identity")
        );

        status.put(
            "role",
            stringValue(semanticData, "device.role")
        );

        status.put(
            "protocol",
            descriptor.protocolName
        );

        status.put(
            "route",
            stringValue(semanticData, "route.id")
        );

        status.put(
            "timestamp",
            longValue(semanticData, "time.unix_ms")
        );

        double latitude =
            numberValue(semanticData, "geo.latitude");

        double longitude =
            numberValue(semanticData, "geo.longitude");

        double altitude =
            numberValue(semanticData, "geo.altitude");

        if (!"WGS84".equalsIgnoreCase(
                descriptor.coordinateSystem)) {

            throw new IllegalArgumentException(
                "Unsupported coordinate system: "
                + descriptor.coordinateSystem
            );
        }

        double[] enu = CoordinateConverter.wgs84ToEnu(
            latitude,
            longitude,
            altitude,
            descriptor.originLatitude,
            descriptor.originLongitude,
            descriptor.originAltitude
        );

        status.put("x", enu[0]);
        status.put("y", enu[1]);
        status.put("z", enu[2]);

        MappingGenerator.MappingRule speedRule =
            profile.rule("motion.speed");

        status.put(
            "speed",
            UnitConverter.speedToMetersPerSecond(
                numberValue(semanticData, "motion.speed"),
                speedRule.unit
            )
        );

        MappingGenerator.MappingRule batteryRule =
            profile.rule("energy.battery");

        status.put(
            "battery",
            UnitConverter.batteryToPercent(
                numberValue(semanticData, "energy.battery"),
                batteryRule.unit
            )
        );

        status.put(
            "rateHz",
            numberValue(semanticData, "motion.publish_rate")
        );

        status.put(
            "missionStatus",
            stringValue(semanticData, "mission.status")
        );

        // These are explicitly unavailable protocol extensions,
        // not observed telemetry.
        status.put("linkId", "UNAVAILABLE");
        status.put("messageType", "UNAVAILABLE");
        status.put("messageInstanceId", 0L);
        status.put("streamId", 0L);
        status.put("ackRequired", false);
        status.put("validTimeMs", 0L);
        status.put("latencyMs", 0.0);
        status.put("checksum", "UNAVAILABLE");

        String frameId = String.format(
            java.util.Locale.US,
            "ENU:%.6f,%.6f,%.3f",
            descriptor.originLatitude,
            descriptor.originLongitude,
            descriptor.originAltitude
        );

        return RuntimeStatusIdl.encode(
            status,
            frameId,
            sequence
        );
    }

    public String descriptorId() {
        return cachedDescriptor == null
            ? null : cachedDescriptor.descriptorId;
    }

    public String protocolName() {
        return cachedDescriptor == null
            ? null : cachedDescriptor.protocolName;
    }

    public String protocolVersion() {
        return cachedDescriptor == null
            ? null : cachedDescriptor.protocolVersion;
    }

    public boolean isCached() {
        return cachedDescriptor != null
            && cachedProfile != null;
    }

    private static String stringValue(
            Map<String, Object> data,
            String semantic) {

        Object value = data.get(semantic);

        if (!(value instanceof String)
                || ((String) value).isBlank()) {

            throw new IllegalArgumentException(
                "Missing or invalid semantic: " + semantic
            );
        }

        return (String) value;
    }

    private static double numberValue(
            Map<String, Object> data,
            String semantic) {

        Object value = data.get(semantic);

        if (!(value instanceof Number)) {
            throw new IllegalArgumentException(
                "Missing numeric semantic: " + semantic
            );
        }

        double number = ((Number) value).doubleValue();

        if (!Double.isFinite(number)) {
            throw new IllegalArgumentException(
                "Non-finite semantic: " + semantic
            );
        }

        return number;
    }

    private static long longValue(
            Map<String, Object> data,
            String semantic) {

        double value = numberValue(data, semantic);

        if (value < 0
                || value >= 0x1.0p63
                || value != Math.rint(value)) {

            throw new IllegalArgumentException(
                "Invalid timestamp: " + semantic
            );
        }

        return (long) value;
    }
}