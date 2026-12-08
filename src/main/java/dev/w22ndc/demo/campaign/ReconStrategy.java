package dev.w22ndc.demo.campaign;

import dev.w22ndc.demo.*;
import dev.w22ndc.demo.actions.ScoutActions;
import java.io.IOException;

public final class ReconStrategy implements MissionStrategy {
    static String locator(GameRoom room) throws IOException, InterruptedException {
        return room.availableUnits().stream().filter(u -> u.locator() && u.supports("GO")).findFirst()
            .orElseThrow(() -> new IOException("No reachable mobile locator")).id();
    }
    public void play(GameRoom room) throws IOException, InterruptedException {
        var scout = locator(room);
        new ScoutActions(room,scout).discover(c -> "PILE".equals(c.kind()),1);
        if (room.report(scout).stream().noneMatch(c -> "PILE".equals(c.kind()))) throw new IOException("Pile not in report");
    }
}
