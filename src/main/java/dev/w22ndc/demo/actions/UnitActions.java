package dev.w22ndc.demo.actions;

import dev.w22ndc.demo.api.*;
import dev.w22ndc.demo.dto.*;
import dev.w22ndc.demo.dto.Observation.Pile;
import java.io.IOException;
import java.time.Duration;
import java.util.List;

/** Synchronous actions return the server's final receipt, including rejected gameplay outcomes. */
public final class UnitActions {
    private final PlayerView room;
    private final OrderGateway orders;
    private final OrderTracker receipts;
    private final Navigation navigation;
    public UnitActions(PlayerView room, OrderGateway orders, OrderTracker receipts) {
        this.room = room;
        this.orders = orders;
        this.receipts = receipts;
        navigation = new Navigation(room, this);
    }
    private OrderResult execute(String id, Order action) throws IOException, InterruptedException {
        return receipts.await(orders.send(id,action), Duration.ofSeconds(90));
    }
    public OrderResult move(String id, Point target, Double altitude) throws IOException, InterruptedException {
        return receipts.await(orders.send(id,new Order.Move(new Order.Target(target.x(),target.y(),altitude))),Duration.ofSeconds(120));
    }
    public void navigate(String id, Point target) throws IOException, InterruptedException { navigation.go(id, target); }

    /** Stops at the near edge of a visible pile, leaving clearance for its physical body. */
    public void moveToPile(String unitId, long pileId) throws IOException, InterruptedException {
        Pile pile = room.visiblePiles().stream().filter(p -> p.id() == pileId).findFirst()
            .orElseThrow(() -> new IOException("Pile outside current telemetry: " + pileId));
        Point from = room.vehicle(unitId).position();
        double bearing = pile.position().bearingTo(from);
        double standOff = pile.radiusMeters() + 2.1;
        if (from.distance(pile.position()) <= standOff + 0.1) return;
        navigate(unitId, pile.position().offset(bearing, standOff));
    }
    public OrderResult facePile(String id, long pile) throws IOException, InterruptedException { return onPile(id, "FACE_PILE", pile); }
    public OrderResult take(String id, long pile) throws IOException, InterruptedException { return onPile(id, "TAKE", pile); }
    public OrderResult inspect(String id, long pile) throws IOException, InterruptedException { return onPile(id, "INSPECT", pile); }
    private OrderResult onPile(String id, String type, long pile) throws IOException, InterruptedException {
        return execute(id, new Order.PileAction(type,pile));
    }
    public OrderResult turn(String id, double angle) throws IOException, InterruptedException {
        return execute(id, new Order.Turn(angle));
    }
    public OrderResult fire(String id) throws IOException, InterruptedException { return simple(id, "FIRE"); }
    public OrderResult putOnGround(String id) throws IOException, InterruptedException { return simple(id, "PUT_GROUND"); }
    public OrderResult load(String id) throws IOException, InterruptedException { return simple(id, "PUT_CARGO"); }
    public OrderResult hitch(String id) throws IOException, InterruptedException { return simple(id, "HITCH"); }
    public OrderResult unload(String id) throws IOException, InterruptedException { return simple(id, "UNLOAD"); }
    private OrderResult simple(String id, String type) throws IOException, InterruptedException {
        return execute(id, new Order.Simple(type));
    }
    public OrderResult repair(String id, String otherId, List<String> spares) throws IOException, InterruptedException {
        return execute(id, new Order.Repair(otherId,spares));
    }
}
