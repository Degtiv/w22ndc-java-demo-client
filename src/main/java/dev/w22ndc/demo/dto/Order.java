package dev.w22ndc.demo.dto;

import java.util.List;

/** Wire-independent intentions. Optional payload fields are omitted by the HTTP adapter. */
public sealed interface Order {
    String type();

    record Simple(String type) implements Order {}
    record Target(double x, double y, Double z) {}
    record Move(Target target) implements Order { public String type() { return "GO"; } }
    record PileAction(String type, long pileId) implements Order {}
    record Turn(double headingRadians) implements Order { public String type() { return "TURN"; } }
    record Repair(String targetUnitId, List<String> partIds) implements Order {
        public Repair { partIds = List.copyOf(partIds); }
        public String type() { return "REPAIR"; }
    }
    record Assemble(List<String> partIds) implements Order {
        public Assemble { partIds = List.copyOf(partIds); }
        public String type() { return "ASSEMBLE"; }
    }
}
