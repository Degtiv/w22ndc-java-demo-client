package dev.w22ndc.demo.campaign;

import dev.w22ndc.demo.GameRoom;
import dev.w22ndc.demo.actions.ScoutActions;
import java.io.IOException;

public final class RangeStrategy implements MissionStrategy {
    public void play(GameRoom room) throws IOException, InterruptedException {
        new AssemblyStrategy(1).play(room);
        String fighter = room.availableUnits().stream().filter(u -> u.supports("FIRE")).findFirst()
            .orElseThrow(() -> new IOException("No linked unit with a weapon")).id();
        String scout = ReconStrategy.locator(room);
        new ScoutActions(room,scout).discover(c -> "TARGET".equals(c.kind()),1);
        var target = room.report(scout).stream().filter(c -> "TARGET".equals(c.kind())).findFirst().orElseThrow();
        var unit = room.vehicle(fighter);
        var aim = target.position();
        var weapon = unit.weapon();
        for (int turn : new int[]{0,1,-1,2,-2,3,-3,4}) {
            var waypoint = aim.offset(aim.bearingTo(unit.position())+turn*Math.PI/4, weapon.rangeMeters()*.7);
            boolean insideWall = room.observe(scout).objects().stream().filter(c -> "WALL".equals(c.kind()))
                .anyMatch(c -> Math.abs(waypoint.x()-c.position().x()) < c.widthMeters()/2+2 &&
                    Math.abs(waypoint.y()-c.position().y()) < c.depthMeters()/2+2 &&
                    unit.altitudeMeters() <= c.heightMeters()+1);
            if (insideWall) continue;
            room.units().navigate(fighter,waypoint);
            for (int shot=0; shot<weapon.rounds(); shot++) {
                var result = room.units().fire(fighter);
                if ("TARGET_DESTROYED".equals(result.outcome())) return;
                if ("SHOT_BLOCKED".equals(result.outcome()) || "OUT_OF_RANGE".equals(result.outcome())) break;
                result.require("HIT");
            }
        }
        throw new IOException("No firing position with a clear line of sight");
    }
}
