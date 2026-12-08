package dev.w22ndc.demo;

import java.io.IOException;

/** Original entry point kept for callers of the first Java demo. */
public final class ScoutExample {
    private ScoutExample() {}
    public static void main(String[] args) throws IOException, InterruptedException {
        dev.w22ndc.demo.cli.Main.main(args);
    }
}
