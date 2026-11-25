package zlink.p2p;

import com.google.gson.Gson;

import io.zenoh.Config;
import io.zenoh.Session;
import io.zenoh.Zenoh;
import io.zenoh.keyexpr.KeyExpr;
import io.zenoh.pubsub.Publisher;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

public class AupaZenohBridge {

    private static final Gson GSON = new Gson();

    private static final String SOURCE_TOPIC =
        "runtime/agent/status";

    private static final String ZENOH_PREFIX =
        "zlink/runtime/agent/status/";

    public static void main(String[] args) throws Exception {

        String host = args.length > 0 ? args[0] : "127.0.0.1";
        int port = args.length > 1
            ? Integer.parseInt(args[1]) : 19090;

        System.out.println("==================================");
        System.out.println(" Z-Link AUPA - Zenoh Bridge");
        System.out.println(" Local broker: " + host + ":" + port);
        System.out.println(" Source topic: " + SOURCE_TOPIC);
        System.out.println("==================================");

        Config config = Config.fromJson5(
            "{ mode: 'peer' }"
        );

        try (Session session = Zenoh.open(config);
             Socket socket = new Socket(host, port);
             BufferedReader reader = new BufferedReader(
                 new InputStreamReader(
                     socket.getInputStream(),
                     StandardCharsets.UTF_8
                 )
             );
             BufferedWriter writer = new BufferedWriter(
                 new OutputStreamWriter(
                     socket.getOutputStream(),
                     StandardCharsets.UTF_8
                 )
             )) {

            Map<String, Publisher> publishers = new HashMap<>();

            try {
                Map<String, Object> subscribe =
                    new HashMap<>();

                subscribe.put("type", "subscribe");
                subscribe.put("topic", SOURCE_TOPIC);
                subscribe.put("sourceId", "AUPA-ZENOH-BRIDGE");
                subscribe.put("targetId", "BROKER");
                subscribe.put("timestamp", System.currentTimeMillis());
                subscribe.put("payload", new HashMap<String, Object>());

                writer.write(GSON.toJson(subscribe));
                writer.newLine();
                writer.flush();

                System.out.println(
                    "[READY] Subscribed to " + SOURCE_TOPIC
                );

                String line;

                while ((line = reader.readLine()) != null) {

                    Map<String, Object> message =
                        GSON.fromJson(line, Map.class);

                    if (message == null
                            || !"publish".equalsIgnoreCase(
                                String.valueOf(message.get("type"))
                            )
                            || !SOURCE_TOPIC.equals(message.get("topic"))) {
                        continue;
                    }

                    Object payloadObject = message.get("payload");

                    if (!(payloadObject instanceof Map<?, ?>)) {
                        System.err.println(
                            "[DROP] Invalid status payload"
                        );
                        continue;
                    }

                    Map<String, Object> payload =
                        (Map<String, Object>) payloadObject;

                    if (!(payload.get("idlMessage") instanceof Map<?, ?>)) {
                        System.err.println(
                            "[DROP] Missing unified IDL message"
                        );
                        continue;
                    }

                    Object sourceObject = message.get("sourceId");

                    if (!(sourceObject instanceof String)) {
                        System.err.println(
                            "[DROP] Missing source device ID"
                        );
                        continue;
                    }

                    String deviceId = (String) sourceObject;

                    if (!deviceId.matches("[A-Za-z0-9._-]+")) {
                        System.err.println(
                            "[DROP] Invalid device ID: " + deviceId
                        );
                        continue;
                    }

                    String key = ZENOH_PREFIX + deviceId;

                    Publisher publisher = publishers.get(deviceId);

                    if (publisher == null) {
                        publisher = session.declarePublisher(
                            KeyExpr.tryFrom(key)
                        );

                        publishers.put(deviceId, publisher);

                        System.out.println(
                            "[READY] Zenoh publisher created: " + key
                        );
                    }

                    // Publish the complete unified Z-Link status,
                    // including the validated IDL representation.
                    String json = GSON.toJson(payload);

                    publisher.put(json);

                    System.out.println(
                        "[ZENOH-SENT] device=" + deviceId
                        + " key=" + key
                    );
                }

            } finally {

                for (Publisher publisher : publishers.values()) {
                    publisher.close();
                }
            }
        }

        System.out.println("[CLOSED] AUPA Zenoh bridge closed");
    }
}