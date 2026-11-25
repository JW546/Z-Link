package collaboration.runtime.aupa.semantic;

import collaboration.runtime.aupa.descriptor.DeviceDescriptor;
import collaboration.runtime.aupa.descriptor.FieldDescriptor;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

public final class SemanticMatcher {

    private static final Set<String> SUPPORTED = Set.of(
        "device.identity",
        "device.role",
        "route.id",
        "time.unix_ms",
        "geo.latitude",
        "geo.longitude",
        "geo.altitude",
        "motion.speed",
        "energy.battery",
        "motion.publish_rate",
        "mission.status"
    );

    private static final Set<String> REQUIRED = Set.of(
        "device.identity",
        "device.role",
        "route.id",
        "time.unix_ms",
        "geo.latitude",
        "geo.longitude",
        "geo.altitude",
        "motion.speed",
        "energy.battery",
        "motion.publish_rate",
        "mission.status"
    );

    public Map<String, FieldDescriptor> match(
            DeviceDescriptor descriptor) {

        if (descriptor == null || descriptor.fields == null) {
            throw new IllegalArgumentException(
                "Device descriptor is required"
            );
        }

        Map<String, FieldDescriptor> matched =
            new LinkedHashMap<>();

        for (Map.Entry<String, FieldDescriptor> entry
                : descriptor.fields.entrySet()) {

            String semantic = entry.getKey();
            FieldDescriptor field = entry.getValue();

            if (field == null) {
                throw new IllegalArgumentException(
                    "Null field descriptor: " + semantic
                );
            }

            if (!semantic.equals(field.semantic)) {
                throw new IllegalArgumentException(
                    "Semantic declaration mismatch: " + semantic
                );
            }

            if (!SUPPORTED.contains(semantic)) {
                throw new IllegalArgumentException(
                    "Unsupported semantic: " + semantic
                );
            }

            if (matched.containsKey(semantic)) {
                throw new IllegalArgumentException(
                    "Duplicate semantic: " + semantic
                );
            }

            matched.put(semantic, field);
        }

        for (String semantic : REQUIRED) {
            if (!matched.containsKey(semantic)) {
                throw new IllegalArgumentException(
                    "Required semantic missing: " + semantic
                );
            }
        }

        return matched;
    }
}