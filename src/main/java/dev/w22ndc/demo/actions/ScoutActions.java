package dev.w22ndc.demo.actions;

import dev.w22ndc.demo.GameRoom;
import dev.w22ndc.demo.dto.Observation;
import dev.w22ndc.demo.dto.Observation.Contact;
import dev.w22ndc.demo.dto.Point;
import java.io.IOException;
import java.util.*;
import java.util.function.Predicate;

/** Sweep the reachable area, retaining only contacts the chosen locator actually saw. */
public final class ScoutActions {
    private final GameRoom room;
    private final String locator;
    public ScoutActions(GameRoom room, String locator) { this.room = room; this.locator = locator; }

    public List<Contact> discover(Predicate<Contact> match, int count) throws IOException, InterruptedException {
        if (count < 1) throw new IllegalArgumentException("Expected at least one contact");
        var seen = new LinkedHashMap<String,Contact>();
        var first = room.observe(locator);
        remember(first, match, seen);
        if (seen.size() >= count) return List.copyOf(seen.values());
        var start = first.locator().position();
        var center = first.telemetry().center();
        var safeHeight = Math.min(first.telemetry().maxAltitudeMeters(), Math.max(first.locator().altitudeMeters(), 14));
        room.units().move(locator, start, safeHeight).require("ARRIVED");
        remember(room.observe(locator), match, seen);
        if (seen.size() >= count) return List.copyOf(seen.values());
        final double step = 16;
        int n = (int)Math.ceil(center.radioRadius()/step) + 1;
        // Visit the nearest unexplored horizontal strips on alternate sides of the starting latitude.
        Point previous = start;
        for (int lane = 0; lane <= 2*n; lane++) {
            int row = ((lane+1)/2) * (lane%2 == 0 ? 1 : -1);
            double y = start.y() + row*step;
            if (y <= 0) continue;
            var waypoints = new ArrayList<Point>();
            for (int i = -2*n; i <= 2*n; i++) {
                var point = new Point(start.x()+i*step,y);
                if (point.x()>0 && point.distance(center.position()) < center.radioRadius()-2) waypoints.add(point);
            }
            if (waypoints.isEmpty()) continue;
            if (lane==0) waypoints.sort(Comparator.comparingDouble(p -> p.x() >= start.x() ? p.x()-start.x() : 1_000+start.x()-p.x()));
            else if (previous.distance(waypoints.getLast()) < previous.distance(waypoints.getFirst())) Collections.reverse(waypoints);
            for (var point : waypoints) {
                if (point.distance(previous) < .1) continue;
                try {
                    var result = room.units().move(locator,point,null);
                    if (!"ARRIVED".equals(result.outcome())) continue;
                } catch (dev.w22ndc.demo.W22ndcClient.ApiError e) {
                    if (e.status()==400 && "INVALID_ORDER".equals(e.code())) continue;
                    throw e;
                }
                previous = point;
                remember(room.observe(locator),match,seen);
                if (seen.size() >= count) return List.copyOf(seen.values());
            }
        }
        throw new IOException("Search exhausted the reachable area; found " + seen.size() + " of " + count);
    }
    private static void remember(Observation view, Predicate<Contact> match, Map<String,Contact> seen) {
        for (var contact : view.objects()) if (match.test(contact)) seen.put(contact.id(), contact);
    }
}
