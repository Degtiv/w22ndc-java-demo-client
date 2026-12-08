package dev.w22ndc.demo.dto;

import java.util.List;
import java.util.Map;

/** One locator sample. Optional equipment and telemetry depend on radio contact and capabilities. */
public record Observation(long tick, Locator locator, List<Unit> units, List<Contact> objects,
                          Telemetry telemetry, Arena arena) {
    public record Unit(String id, boolean locator, List<String> orders) {
        public boolean supports(String action) { return orders != null && orders.contains(action); }
    }
    public record Locator(String id, Point position, double altitudeMeters, Camera camera) {}
    public record Camera(boolean targetInFrame, boolean photoCaptured, int videoTicks, int requiredVideoTicks) {}
    public record Contact(String id, String kind, Point position, double altitudeMeters,
                          double widthMeters, double depthMeters, double heightMeters, Double radiusMeters) {}
    public record Pile(long id, Point position, double radiusMeters, boolean canReach, boolean canInteract) {}
    public record Center(Point position, double radioRadius) {}
    public record Part(String id, String type, int condition, double areaM2, boolean towOnly, String hullClass,
                       double massKg) {}
    public record Wagon(Part part) {}
    public record Cargo(Part heldPart, double capacityM2, double areaM2, List<Part> parts, List<Wagon> wagons) {}
    public record Weapon(double rangeMeters, int rounds) {}
    public record Vehicle(String id, Point position, double altitudeMeters, Cargo cargo, Weapon weapon) {
        public Vehicle identified(String unitId) { return new Vehicle(unitId,position,altitudeMeters,cargo,weapon); }
    }
    public record Workshop(List<Part> stock, List<String> recipe, List<String> missing, int requiredPartCondition) {}
    public record Recovery(Point pad, double rangeMeters, boolean canRepair, List<Part> spares) {}
    public record Telemetry(Center center, double maxAltitudeMeters, String stage, Map<String, Vehicle> aircraft,
                            Map<String, Vehicle> ground, List<Pile> nearbyPiles, Workshop workshop, Recovery recovery) {}
    /** PvP transmits cargo as a list and advertises orders on each arena unit. */
    public record ArenaUnit(String id, Point position, double altitudeMeters, List<Part> cargo, List<String> orders) {
        public Vehicle vehicle() { return new Vehicle(id,position,altitudeMeters,null,null); }
    }
    public record Arena(List<ArenaUnit> units, List<Pile> piles) {}
}
