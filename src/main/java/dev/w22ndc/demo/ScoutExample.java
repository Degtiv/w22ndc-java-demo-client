package dev.w22ndc.demo;

import java.io.IOException;
import java.time.Duration;

public final class ScoutExample {
    private ScoutExample() {}

    public static void main(String[] args) throws IOException, InterruptedException {
        if (args.length == 1 && "--version".equals(args[0])) {
            System.out.println(W22ndcClient.VERSION);
            return;
        }
        if (args.length < 1 || args.length > 2 || !java.util.List.of("version", "rooms", "recon").contains(args[0])) {
            System.out.println("java -jar w22ndc-java-demo-client.jar <version|rooms|recon> [server]");
            return;
        }
        var client = args.length == 2 ? new W22ndcClient(args[1]) : new W22ndcClient();
        switch (args[0]) {
            case "version" -> System.out.println(client.version().toPrettyString());
            case "rooms" -> System.out.println(client.publicRooms().toPrettyString());
            case "recon" -> recon(client);
        }
    }

    private static void recon(W22ndcClient client) throws IOException, InterruptedException {
        var room = client.createCampaign("recon");
        System.out.println("Код наблюдателя для JavaScript-клиента: " + room.observationCode());
        String locator = client.locators(room).path("locators").path(0).asText();
        if (locator.isEmpty()) throw new IOException("Локатор недоступен.");
        var position = client.observe(room, locator).path("locator").path("position");
        if (!position.path("x").isNumber() || !position.path("y").isNumber()) {
            throw new IOException("Координаты локатора недоступны.");
        }
        long id = client.move(room, locator, position.path("x").asDouble() + 2, position.path("y").asDouble(), null);
        System.out.println("Приказ принят: " + id);
        long deadline = System.nanoTime() + Duration.ofSeconds(15).toNanos();
        while (System.nanoTime() < deadline) {
            try {
                System.out.println(client.orderResult(room, id).toPrettyString());
                return;
            } catch (W22ndcClient.ApiError ex) {
                if (ex.status() != 404) throw ex;
            }
            Thread.sleep(250);
        }
        System.out.println("Результат приказа пока недоступен.");
    }
}
