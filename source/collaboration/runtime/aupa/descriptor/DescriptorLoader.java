package collaboration.runtime.aupa.descriptor;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class DescriptorLoader {

    private static final Gson GSON = new GsonBuilder()
        .setPrettyPrinting()
        .create();

    private DescriptorLoader() {
    }

    public static DeviceDescriptor load(Path path) throws IOException {
        if (path == null || !Files.isRegularFile(path)) {
            throw new IOException("Descriptor file does not exist: " + path);
        }

        String json = Files.readString(path, StandardCharsets.UTF_8);

        DeviceDescriptor descriptor =
            GSON.fromJson(json, DeviceDescriptor.class);

        validate(descriptor);

        return descriptor;
    }

    private static void validate(DeviceDescriptor d) {
        if (d == null) {
            throw new IllegalArgumentException("Empty device descriptor");
        }

        require(d.descriptorId, "descriptorId");
        require(d.descriptorVersion, "descriptorVersion");
        require(d.manufacturer, "manufacturer");
        require(d.model, "model");
        require(d.deviceType, "deviceType");
        require(d.protocolName, "protocolName");
        require(d.protocolVersion, "protocolVersion");
        require(d.encoding, "encoding");

        if (!"JSON".equalsIgnoreCase(d.encoding)) {
            throw new IllegalArgumentException(
                "First version only supports JSON encoding: " + d.encoding
            );
        }

        if (d.fields == null || d.fields.isEmpty()) {
            throw new IllegalArgumentException("Descriptor fields are empty");
        }

        for (var entry : d.fields.entrySet()) {
            FieldDescriptor field = entry.getValue();

            if (field == null) {
                throw new IllegalArgumentException(
                    "Null field descriptor: " + entry.getKey()
                );
            }

            require(field.sourceField, "sourceField");
            require(field.semantic, "semantic");
            require(field.dataType, "dataType");
            require(field.unit, "unit");
        }

        if ("WGS84".equalsIgnoreCase(d.coordinateSystem)) {
            if (d.originLatitude == null || d.originLongitude == null
                    || d.originAltitude == null) {
                throw new IllegalArgumentException(
                    "WGS84 descriptor requires a complete ENU origin"
                );
            }

            if (Math.abs(d.originLatitude) > 90
                    || Math.abs(d.originLongitude) > 180) {
                throw new IllegalArgumentException(
                    "Invalid WGS84 ENU origin"
                );
            }
        }
    }

    private static void require(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(
                "Missing descriptor property: " + name
            );
        }
    }
}