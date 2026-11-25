package collaboration.runtime.aupa.descriptor;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe registry for validated device descriptors.
 * A descriptor is identified by descriptorId + descriptorVersion.
 */
public final class DescriptorRegistry {

    private final Map<String, Entry> descriptors =
        new ConcurrentHashMap<>();

    public DeviceDescriptor register(Path descriptorPath)
            throws IOException {

        if (descriptorPath == null) {
            throw new IllegalArgumentException(
                "Descriptor path is required"
            );
        }

        Path normalized = descriptorPath.toAbsolutePath().normalize();

        DeviceDescriptor descriptor = DescriptorLoader.load(normalized);

        String key = key(
            descriptor.descriptorId,
            descriptor.descriptorVersion
        );

        Entry candidate = new Entry(normalized, descriptor);
        Entry existing = descriptors.putIfAbsent(key, candidate);

        if (existing != null) {
            if (!existing.path.equals(normalized)) {
                throw new IllegalStateException(
                    "Descriptor version already registered from another path: "
                    + key
                );
            }

            return existing.descriptor;
        }

        return descriptor;
    }

    public DeviceDescriptor get(
            String descriptorId,
            String descriptorVersion) {

        Entry entry = descriptors.get(key(
            descriptorId,
            descriptorVersion
        ));

        if (entry == null) {
            throw new IllegalArgumentException(
                "Descriptor not registered: "
                + descriptorId + "@" + descriptorVersion
            );
        }

        return entry.descriptor;
    }

    public Path pathFor(
            String descriptorId,
            String descriptorVersion) {

        Entry entry = descriptors.get(key(
            descriptorId,
            descriptorVersion
        ));

        if (entry == null) {
            throw new IllegalArgumentException(
                "Descriptor not registered: "
                + descriptorId + "@" + descriptorVersion
            );
        }

        return entry.path;
    }

    public boolean contains(
            String descriptorId,
            String descriptorVersion) {

        return descriptors.containsKey(
            key(descriptorId, descriptorVersion)
        );
    }

    public int size() {
        return descriptors.size();
    }

    private static String key(String id, String version) {
        if (id == null || id.isBlank()
                || version == null || version.isBlank()) {
            throw new IllegalArgumentException(
                "Descriptor ID and version are required"
            );
        }

        return id.trim() + "@" + version.trim();
    }

    private static final class Entry {
        private final Path path;
        private final DeviceDescriptor descriptor;

        private Entry(Path path, DeviceDescriptor descriptor) {
            this.path = path;
            this.descriptor = descriptor;
        }
    }
}