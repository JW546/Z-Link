package collaboration.runtime.aupa.runtime;

import java.io.IOException;
import java.nio.file.Path;

public final class AupaAdapterFactory {

    private AupaAdapterFactory() {
    }

    public static AupaProtocolAdapter create(
            Path descriptorPath) throws IOException {

        return new AupaProtocolAdapter(descriptorPath);
    }
}