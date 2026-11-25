package collaboration.runtime.aupa.runtime;

import collaboration.runtime.DeviceProtocolAdapter;
import collaboration.runtime.RuntimeStatusIdl;

import com.google.gson.Gson;

import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

public final class AupaProtocolAdapter implements DeviceProtocolAdapter {

    private static final Gson GSON = new Gson();

    private final Path descriptorPath;
    private final String protocolName;
    private final String descriptorId;
    private final String protocolVersion;

    private final DynamicMappingEngine engine;
    private final AtomicLong sequence = new AtomicLong(0);

    public AupaProtocolAdapter(Path descriptorPath) throws java.io.IOException {

        if (descriptorPath == null) {
            throw new IllegalArgumentException(
                "Descriptor path is required"
            );
        }

        this.descriptorPath =
            descriptorPath.toAbsolutePath().normalize();

        // The engine loads the descriptor and mapping profile once.
        this.engine = new DynamicMappingEngine(this.descriptorPath);

        this.protocolName = engine.protocolName();
        this.descriptorId = engine.descriptorId();
        this.protocolVersion = engine.protocolVersion();
    }

    @Override
    public String protocolName() {
        return protocolName;
    }

    @Override
    public Map<String, Object> fromNativeStatus(
            Map<String, Object> nativeStatus) {

        if (nativeStatus == null || nativeStatus.isEmpty()) {
            throw new IllegalArgumentException(
                "Native status must not be empty"
            );
        }

        long currentSequence = sequence.getAndIncrement();

        if (currentSequence > 0xffff_ffffL) {
            throw new IllegalStateException(
                "IDL sequence exhausted; adapter must be recreated"
            );
        }

        String json = GSON.toJson(nativeStatus);

        Map<String, Object> encoded =
            engine.adapt(json, currentSequence);

        Map<String, Object> unified =
            RuntimeStatusIdl.decode(encoded);

        Object headerObject = encoded.get("header");

        if (!(headerObject instanceof Map<?, ?>)) {
            throw new IllegalStateException(
                "AUPA IDL header is missing"
            );
        }

        Object frameId =
            ((Map<?, ?>) headerObject).get("frame_id");

        if (!(frameId instanceof String)
                || ((String) frameId).isBlank()) {
            throw new IllegalStateException(
                "AUPA coordinate frame is missing"
            );
        }

        unified.put("frameId", frameId);

        return unified;
    }

    @Override
    public Map<String, Object> toNativeStatus(
            Map<String, Object> unifiedStatus) {

        throw new UnsupportedOperationException(
            "AUPA outbound status conversion is not implemented"
        );
    }

    @Override
    public Map<String, Object> toNativeCommand(
            Map<String, Object> unifiedCommand) {

        throw new UnsupportedOperationException(
            "AUPA outbound command conversion is not implemented"
        );
    }

    @Override
    public Map<String, Object> fromNativeCommand(
            Map<String, Object> nativeCommand) {

        throw new UnsupportedOperationException(
            "AUPA inbound command conversion is not implemented"
        );
    }

    public Path descriptorPath() {
        return descriptorPath;
    }

    public String descriptorId() {
        return descriptorId;
    }

    public String protocolVersion() {
        return protocolVersion;
    }

    public boolean isEngineCached() {
        return engine.isCached();
    }
}