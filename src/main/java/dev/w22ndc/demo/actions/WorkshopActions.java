package dev.w22ndc.demo.actions;

import dev.w22ndc.demo.api.OrderGateway;
import dev.w22ndc.demo.dto.Order;
import dev.w22ndc.demo.dto.OrderResult;
import java.io.IOException;
import java.time.Duration;
import java.util.List;

/** Base workshop actions use their own endpoint and share the public order receipt mechanism. */
public final class WorkshopActions {
    private final OrderGateway orders;
    private final OrderTracker receipts;
    public WorkshopActions(OrderGateway orders, OrderTracker receipts) {
        this.orders = orders;
        this.receipts = receipts;
    }
    public OrderResult assemble(List<String> partIds) throws IOException, InterruptedException {
        return receipts.await(orders.workshop(new Order.Assemble(partIds)),Duration.ofSeconds(90));
    }
}
