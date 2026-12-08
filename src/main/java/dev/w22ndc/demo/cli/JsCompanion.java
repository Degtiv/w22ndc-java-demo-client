package dev.w22ndc.demo.cli;

import dev.w22ndc.demo.GameRoom;
import java.io.IOException;
import java.nio.file.*;

/** Local JS client access, shared only for the camera objective and removed on exit. */
public final class JsCompanion implements AutoCloseable {
    private Path file;
    public void invite(GameRoom room) throws IOException {
        file = Files.createTempFile("w22ndc-js-player-", ".json");
        file.toFile().deleteOnExit();
        try (var out = Files.newOutputStream(file)) { room.writePlayerAccess(out,"camera-training"); }
        System.out.println("JS player access file: " + file);
        System.out.println("Open it in the JavaScript demo client, aim, take a photo and stream the target for 5 seconds.");
        System.out.println("Java will continue in this room once the server confirms the objective.");
    }
    public void close() throws IOException { if (file != null) Files.deleteIfExists(file); }
}
