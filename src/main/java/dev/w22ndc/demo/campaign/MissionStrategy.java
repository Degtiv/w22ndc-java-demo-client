package dev.w22ndc.demo.campaign;

import dev.w22ndc.demo.GameRoom;
import java.io.IOException;

@FunctionalInterface
public interface MissionStrategy {
    void play(GameRoom room) throws IOException, InterruptedException;
}
