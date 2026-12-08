package dev.w22ndc.demo.actions;

import dev.w22ndc.demo.api.OrderGateway;
import dev.w22ndc.demo.dto.OrderResult;
import java.io.IOException;
import java.time.Duration;

public final class OrderTracker {
    private final OrderGateway gateway;
    public OrderTracker(OrderGateway gateway) { this.gateway = gateway; }
    public OrderResult await(long orderId, Duration timeout) throws IOException, InterruptedException {
        long start = System.nanoTime();
        do {
            var result = gateway.result(orderId);
            if (result.isPresent()) return result.get();
            Thread.sleep(100);
        } while (System.nanoTime() - start < timeout.toNanos());
        throw new IOException("Timed out waiting for order " + orderId);
    }
}
