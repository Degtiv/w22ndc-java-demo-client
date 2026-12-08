package dev.w22ndc.demo.dto;

import java.util.List;
import java.util.UUID;

public record Session(UUID gameId, String mode, String phase, List<Objective> objectives) {
    public record Objective(String id, String phase) {}
    public String mission() {
        if (!"campaign".equals(mode) || objectives == null || objectives.isEmpty())
            throw new IllegalStateException("Room has no campaign objective");
        return objectives.getFirst().id();
    }
}
