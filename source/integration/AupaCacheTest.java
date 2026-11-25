package integration;

import collaboration.runtime.aupa.runtime.AupaAdapterFactory;
import collaboration.runtime.aupa.runtime.AupaProtocolAdapter;

import java.nio.file.Path;

public class AupaCacheTest {

    public static void main(String[] args) throws Exception {

        String[] descriptors = {
            "config/aupa/descriptors/vendor-a-ugv.json",
            "config/aupa/descriptors/vendor-b-ugv.json"
        };

        for (String descriptor : descriptors) {

            AupaProtocolAdapter adapter =
                AupaAdapterFactory.create(Path.of(descriptor));

            if (!adapter.isEngineCached()) {
                throw new AssertionError(
                    "Engine cache initialization failed: " + descriptor
                );
            }

            System.out.println("[PASS] Descriptor ID: "
                + adapter.descriptorId());

            System.out.println("[PASS] Protocol: "
                + adapter.protocolName());

            System.out.println("[PASS] Version: "
                + adapter.protocolVersion());

            System.out.println("[PASS] Mapping engine initialized and cached");
        }

        System.out.println("[PASS] AUPA cache test completed");
    }
}