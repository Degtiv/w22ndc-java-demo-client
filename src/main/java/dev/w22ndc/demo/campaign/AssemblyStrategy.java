package dev.w22ndc.demo.campaign;

import dev.w22ndc.demo.GameRoom;
import dev.w22ndc.demo.actions.ScoutActions;
import dev.w22ndc.demo.dto.*;
import dev.w22ndc.demo.dto.Observation.*;
import java.io.IOException;
import java.util.*;

/** One logistics strategy, driven by the current recipe, cargo, observed pile contents and quality threshold. */
public final class AssemblyStrategy implements MissionStrategy {
    private final int pileCount;
    public AssemblyStrategy(int pileCount) { this.pileCount = pileCount; }

    public void play(GameRoom room) throws IOException, InterruptedException {
        String scout = ReconStrategy.locator(room);
        var first = room.observe(scout).telemetry();
        if (first.aircraft().values().stream().anyMatch(v -> v.weapon()!=null)) return;
        String collector = room.availableUnits().stream().filter(u -> u.supports("TAKE")).findFirst()
            .orElseThrow(() -> new IOException("No collector in contact")).id();
        var existing = room.vehicle(collector).cargo();
        if (!existing.parts().isEmpty() || !existing.wagons().isEmpty()) {
            deliver(room,collector,first.center().position());
            first = room.observe(scout).telemetry();
        }
        var search = new ScoutActions(room,scout);
        var sources = missing(first.workshop(),null).isEmpty() ? List.<Contact>of() :
            search.discover(c -> "PILE".equals(c.kind()),pileCount);
        if (!sources.isEmpty()) room.report(scout);
        for (var contact : sources) {
            var current = room.observe(scout).telemetry();
            if (missing(current.workshop(),null).isEmpty()) break;
            long pile = Long.parseLong(contact.id().substring("pile:".length()));
            // The scout can remember a pile after it has left the current field of view.
            if (room.visiblePiles().stream().noneMatch(p -> p.id()==pile))
                room.units().move(scout,contact.position(),null).require("ARRIVED");
            room.units().moveToPile(collector,pile);
            collect(room,scout,collector,pile,contact.position());
            var cargo = room.vehicle(collector).cargo();
            if (!cargo.parts().isEmpty() || !cargo.wagons().isEmpty()) {
                deliver(room,collector,current.center().position());
            }
        }
        var shop = room.observe(scout).telemetry().workshop();
        var chosen = new ArrayList<String>();
        for (var type : shop.recipe()) {
            var part = shop.stock().stream().filter(p -> fits(p,type,shop.requiredPartCondition()) && !chosen.contains(p.id()))
                .min(Comparator.comparingDouble(Part::massKg)).orElseThrow(() -> new IOException("Missing usable " + type));
            chosen.add(part.id());
        }
        var result = room.workshop().assemble(chosen);
        if ("PAD_BLOCKED".equals(result.outcome())) {
            // Unloading can park the collector on the workshop's spawn pad.
            var center = room.observe(scout).telemetry().center().position();
            var current = room.vehicle(collector).position();
            room.units().navigate(collector,center.offset(center.bearingTo(current)+Math.PI/2,11));
            result = room.workshop().assemble(chosen);
        }
        result.require("ASSEMBLED");
    }
    private static void deliver(GameRoom room, String collector, Point base) throws IOException, InterruptedException {
        // A radial approach can fold the trailer against the workshop. Line up parallel to its south edge.
        var lane = new Point(base.x()+14,base.y()+6.6);
        room.units().navigate(collector,lane);
        room.units().navigate(collector,new Point(base.x()+1, lane.y()));
        room.units().unload(collector).require("DONE");
    }
    private static boolean fits(Part part,String type,int threshold) {
        // A flight recipe needs a hull the collected flight engine can lift.
        return type.equals(part.type()) && part.condition() >= threshold && (!"HULL".equals(type) ||
            "XS".equals(part.hullClass()) || "S".equals(part.hullClass()) || part.hullClass()==null && part.massKg()<=30);
    }
    private static List<String> missing(Workshop shop, Cargo cargo) {
        var parts = new ArrayList<>(shop.stock());
        if (cargo != null) {
            parts.addAll(cargo.parts());
            cargo.wagons().forEach(w -> parts.add(w.part()));
        }
        var result = new ArrayList<String>();
        for (var type : shop.recipe()) {
            var fit = parts.stream().filter(p -> fits(p,type,shop.requiredPartCondition())).findFirst();
            if (fit.isEmpty()) result.add(type);
            else parts.remove(fit.get());
        }
        return result;
    }
    private void collect(GameRoom room,String scout,String unit,long pile,Point source) throws IOException, InterruptedException {
        var actions = room.units();
        for (int i=0; i<100; i++) {
            var view = room.observe(scout).telemetry();
            var cargo = room.vehicle(unit).cargo();
            var needed = missing(view.workshop(),cargo);
            if (needed.isEmpty()) return;
            if (room.visiblePiles().stream().noneMatch(p -> p.id()==pile)) return;
            var part = cargo.heldPart();
            if (part == null) {
                actions.facePile(unit,pile).require("DONE");
                var receipt = actions.take(unit,pile);
                if ("PILE_EMPTY".equals(receipt.outcome())) return;
                receipt.require("DONE");
                part = room.vehicle(unit).cargo().heldPart();
                if (part == null) throw new IOException("TAKE completed without cargo telemetry");
            }
            if (needed.contains(part.type()) && fits(part,part.type(),view.workshop().requiredPartCondition())) {
                if (part.towOnly() || cargo.areaM2()+part.areaM2()>cargo.capacityM2()) actions.hitch(unit).require("DONE");
                else actions.load(unit).require("DONE");
            } else {
                double towards = room.vehicle(unit).position().bearingTo(source);
                boolean placed = false;
                for (double offset : new double[]{-Math.PI/2, Math.PI/2, Math.PI}) {
                    actions.turn(unit,towards+offset).require("DONE");
                    var result = actions.putOnGround(unit);
                    if ("PLACEMENT_BLOCKED".equals(result.outcome())) continue;
                    result.require("DONE");
                    if (Objects.equals(result.pileId(),pile)) continue;
                    placed = true;
                    break;
                }
                if (!placed) throw new IOException("No free ground beside pile " + pile);
            }
        }
        throw new IOException("No progress sorting pile " + pile);
    }
}
