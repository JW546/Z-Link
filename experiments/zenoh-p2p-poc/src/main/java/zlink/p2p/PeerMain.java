package zlink.p2p;

import io.zenoh.Config;
import io.zenoh.Session;
import io.zenoh.Zenoh;
import io.zenoh.keyexpr.KeyExpr;
import io.zenoh.pubsub.Publisher;
import io.zenoh.pubsub.HandlerSubscriber;
import io.zenoh.sample.Sample;

import java.util.Optional;
import java.util.concurrent.BlockingQueue;

public class PeerMain {

    public static void main(String[] args) throws Exception {

        if (args.length != 1) {
            System.out.println("Usage: PeerMain uav|ugv");
            return;
        }

        String role = args[0].toLowerCase();

        if (!role.equals("uav") && !role.equals("ugv")) {
            throw new IllegalArgumentException(
                "Role must be uav or ugv"
            );
        }

        String deviceId = role.equals("uav")
            ? "UAV-001" : "UGV-001";

        String publishKey = role.equals("uav")
            ? "zlink/poc/uav/telemetry"
            : "zlink/poc/ugv/telemetry";

        String subscribeKey = role.equals("uav")
            ? "zlink/poc/ugv/telemetry"
            : "zlink/poc/uav/telemetry";

        System.out.println("==================================");
        System.out.println(" Z-Link Zenoh P2P Experiment");
        System.out.println(" Device: " + deviceId);
        System.out.println(" Role: " + role.toUpperCase());
        System.out.println("==================================");

        // Peer 模式：不指定中央业务 Broker
        Config config = Config.fromJson5(
            "{ mode: 'peer' }"
        );

        try (Session session = Zenoh.open(config)) {

            KeyExpr pubExpr = KeyExpr.tryFrom(publishKey);
            KeyExpr subExpr = KeyExpr.tryFrom(subscribeKey);

            // 先订阅对方的数据
            try (HandlerSubscriber<BlockingQueue<Optional<Sample>>> subscriber =
                     session.declareSubscriber(subExpr)) {

                BlockingQueue<Optional<Sample>> receiver =
                    subscriber.getReceiver();

                // 独立接收线程
                Thread receiveThread = new Thread(() -> {
                    try {
                        while (!Thread.currentThread().isInterrupted()) {
                            Optional<Sample> item = receiver.take();

                            if (item.isEmpty()) {
                                break;
                            }

                            Sample sample = item.get();

                            System.out.println(
                                "\n[RECEIVED] "
                                + sample.getKeyExpr()
                                + " => "
                                + sample.getPayload().tryToString()
                            );
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                });

                receiveThread.setName(role + "-receiver");
                receiveThread.setDaemon(true);
                receiveThread.start();

                try (Publisher publisher =
                         session.declarePublisher(pubExpr)) {

                    System.out.println("[READY] Peer session opened");
                    System.out.println("[READY] Publisher: " + publishKey);
                    System.out.println("[READY] Subscriber: " + subscribeKey);

                    System.out.println("[INFO] Waiting for peer discovery...");

                    // 给另一台模拟设备时间启动
                    Thread.sleep(3000);

                    for (int i = 1; i <= 20; i++) {

                        long timestamp = System.currentTimeMillis();

                        String payload;

                        if (role.equals("uav")) {
                            double latitude = 29.5600 + i * 0.0001;
                            double longitude = 106.5500 + i * 0.0001;

                            payload = String.format(
                                java.util.Locale.US,
                                "{\"device_id\":\"%s\",\"device_type\":\"UAV\",\"latitude\":%.7f,\"longitude\":%.7f,\"altitude_m\":120.0,\"speed_mps\":12.5,\"timestamp_ms\":%d}",
                                deviceId,
                                latitude,
                                longitude,
                                timestamp
                            );

                        } else {
                            double x = 100.0 + i;
                            double y = 50.0 + i;

                            payload = String.format(
                                java.util.Locale.US,
                                "{\"device_id\":\"%s\",\"device_type\":\"UGV\",\"position_x_m\":%.2f,\"position_y_m\":%.2f,\"speed_mps\":3.5,\"battery_pct\":85,\"timestamp_ms\":%d}",
                                deviceId,
                                x,
                                y,
                                timestamp
                            );
                        }

                        publisher.put(payload);

                        System.out.println(
                            "[SENT] " + deviceId
                            + " message #" + i
                        );

                        Thread.sleep(1000);
                    }

                    System.out.println(
                        "[DONE] Published 20 messages from " + deviceId
                    );

                    Thread.sleep(3000);
                }
            }
        }

        System.out.println("[CLOSED] " + deviceId + " session closed");
    }
}
