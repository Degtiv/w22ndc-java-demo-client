package dev.w22ndc.demo.campaign;

import dev.w22ndc.demo.GameRoom;
import dev.w22ndc.demo.actions.ScoutActions;
import java.io.IOException;

/** Finds the target. The companion JS client takes the photo and runs the video stream. */
public final class CameraStrategy implements MissionStrategy {
    @FunctionalInterface
    public interface Companion { void ready(GameRoom room) throws IOException, InterruptedException; }
    private final Companion companion;
    public CameraStrategy(Companion companion) { this.companion = companion; }

    public void play(GameRoom room) throws IOException, InterruptedException {
        var relay = ReconStrategy.locator(room);
        new ScoutActions(room,relay).discover(c -> "TARGET".equals(c.kind()),1);
        companion.ready(room);
        while ("RUNNING".equals(room.session().phase())) Thread.sleep(1000);
    }
}
