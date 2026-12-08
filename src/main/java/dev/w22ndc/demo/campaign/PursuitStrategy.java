package dev.w22ndc.demo.campaign;

import dev.w22ndc.demo.GameRoom;
import dev.w22ndc.demo.transport.WaveChannel.Frame;
import java.io.IOException;
import java.time.Duration;

public final class PursuitStrategy implements MissionStrategy {
    public void play(GameRoom room) throws IOException, InterruptedException {
        try (var link = room.control(ReconStrategy.locator(room))) {
            Frame previous = null;
            long deadline = System.nanoTime()+Duration.ofSeconds(75).toNanos();
            while (System.nanoTime()<deadline) {
                Frame now = link.next(Duration.ofSeconds(4));
                if ("SUCCEEDED".equals(now.phase())) return;
                if ("FAILED".equals(now.phase())) throw new IOException("Pursuit failed");
                if (now.self() == null || now.target() == null) {
                    link.steer(0,0,0);
                } else {
                    double x = now.target().x()-now.self().x(), y = now.target().y()-now.self().y();
                    if (previous != null && previous.self()!=null && previous.target()!=null && now.tick()>previous.tick()) {
                        double rate = (double)now.tickHz()/(now.tick()-previous.tick());
                        double tx = (now.target().x()-previous.target().x())*rate;
                        double ty = (now.target().y()-previous.target().y())*rate;
                        double vx = (now.self().x()-previous.self().x())*rate;
                        double vy = (now.self().y()-previous.self().y())*rate;
                        // Relative velocity damps overshoot and lets the pursuer match the contact's speed.
                        x = 4*x + 3*(tx-vx) + .25*tx;
                        y = 4*y + 3*(ty-vy) + .25*ty;
                    }
                    double length = Math.max(28,Math.hypot(x,y));
                    link.steer(axis(100*x/length),axis(100*y/length),axis(55*(now.target().z()-now.self().z())));
                }
                previous = now;
            }
        } catch (IOException e) {
            if ("SUCCEEDED".equals(room.session().phase())) return;
            throw e;
        }
        throw new IOException("Pursuit timed out");
    }
    private static int axis(double value) { return (int)Math.round(Math.clamp(value,-100,100)); }
}
