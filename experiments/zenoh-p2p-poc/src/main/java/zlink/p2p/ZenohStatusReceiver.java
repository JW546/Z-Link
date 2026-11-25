package zlink.p2p;

import io.zenoh.Config;
import io.zenoh.Session;
import io.zenoh.Zenoh;
import io.zenoh.keyexpr.KeyExpr;
import io.zenoh.pubsub.HandlerSubscriber;
import io.zenoh.sample.Sample;

import java.util.Optional;
import java.util.concurrent.BlockingQueue;

public class ZenohStatusReceiver {

    public static void main(String[] args) throws Exception {

        String subscribeKey =
            "zlink/runtime/agent/status/**";

        Config config = Config.fromJson5(
            "{ mode: 'peer' }"
        );

        System.out.println("==================================");
        System.out.println(" Z-Link Zenoh Status Receiver");
        System.out.println(" Subscribe: " + subscribeKey);
        System.out.println("==================================");

        try (Session session = Zenoh.open(config);
             HandlerSubscriber<BlockingQueue<Optional<Sample>>> subscriber =
                 session.declareSubscriber(
                     KeyExpr.tryFrom(subscribeKey)
                 )) {

            BlockingQueue<Optional<Sample>> receiver =
                subscriber.getReceiver();

            System.out.println("[READY] Zenoh subscriber started");

            while (true) {

                Optional<Sample> item = receiver.take();

                if (item.isEmpty()) {
                    break;
                }

                Sample sample = item.get();

                System.out.println("\n[ZENOH-RECEIVED]");
                System.out.println("Key: " + sample.getKeyExpr());
                System.out.println(
                    "Payload: " + sample.getPayload().tryToString()
                );
            }
        }
    }
}