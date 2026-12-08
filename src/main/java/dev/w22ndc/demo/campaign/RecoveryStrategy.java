package dev.w22ndc.demo.campaign;

import dev.w22ndc.demo.GameRoom;
import dev.w22ndc.demo.actions.ScoutActions;
import dev.w22ndc.demo.dto.Observation.Part;
import java.io.IOException;

public final class RecoveryStrategy implements MissionStrategy {
    public void play(GameRoom room) throws IOException, InterruptedException {
        String relay = ReconStrategy.locator(room);
        String collector = room.availableUnits().stream().filter(u -> u.supports("REPAIR")).findFirst().orElseThrow().id();
        var scout = new ScoutActions(room,relay);
        var target = scout.discover(c -> "unit:recovered".equals(c.id()),1).getFirst();
        room.report(relay);
        String recovered = target.id().substring("unit:".length());
        var detail = room.observe(relay).telemetry().recovery();
        if (!detail.spares().isEmpty()) {
            // Leave a clear return lane between the repaired chassis and the pad.
            var approach = target.position().offset(target.position().bearingTo(detail.pad())-Math.PI/4,detail.rangeMeters()*.82);
            room.units().navigate(collector,approach);
            var ready = room.observe(relay).telemetry().recovery();
            if (!ready.canRepair()) throw new IOException("Collector outside repair radius");
            room.units().repair(collector,recovered,ready.spares().stream().map(Part::id).toList()).require("REPAIRED");
        }
        room.units().navigate(recovered,detail.pad());
    }
}
