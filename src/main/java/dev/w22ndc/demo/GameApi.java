package dev.w22ndc.demo;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class GameApi {
    static final String DEFAULT_SERVER = "https://w22ndc.sknt.ru";
    static final ObjectMapper JSON = new ObjectMapper();
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    private final URI origin;

    record Access(String id, String token, String roomCode, String observationCode, String team, boolean observer) {
        static Access parse(JsonNode value) throws IOException {
            try {
                var id = UUID.fromString(value.path("gameId").asText()).toString();
                var token = value.path("token").asText();
                if (!token.matches("[A-Za-z0-9._~+/=-]{1,512}")) throw new IllegalArgumentException();
                return new Access(id, token, value.path("roomCode").asText(""), value.path("observationCode").asText(""),
                    value.path("team").asText(""), "OBSERVER".equals(value.path("role").asText()));
            } catch (IllegalArgumentException ex) {
                throw new IOException("Сервер не вернул данные для подключения.");
            }
        }
    }

    record View(JsonNode session, JsonNode lobby, List<String> locators, List<String> liveLocators, List<JsonNode> scans,
                Map<Long, String> outcomes) {}

    static final class ApiError extends IOException {
        final int status;
        ApiError(int status, String code) {
            super("HTTP " + status + (code.matches("[A-Z_]{1,80}") ? " · " + code : ""));
            this.status = status;
        }
    }

    GameApi(String address) {
        var uri = URI.create(address.strip());
        if (!List.of("http", "https").contains(uri.getScheme() == null ? "" : uri.getScheme())
                || uri.getHost() == null || uri.getUserInfo() != null || uri.getFragment() != null || uri.getQuery() != null
                || uri.getPort() == 0 || uri.getPort() > 65535
                || !List.of("", "/").contains(uri.getPath())) {
            throw new IllegalArgumentException("Укажите адрес сервера, например " + DEFAULT_SERVER);
        }
        origin = URI.create(uri.getScheme() + "://" + uri.getRawAuthority());
    }

    static String segment(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    JsonNode call(String method, String path, Access access, JsonNode payload) throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(origin.resolve("/api/v2/" + path))
            .timeout(Duration.ofSeconds(5)).header("Accept", "application/json")
            .header("User-Agent", "W22NDC-Java/" + DemoClient.VERSION);
        if (access != null) {
            request.header("X-Game-Id", access.id()).header("Authorization", "Bearer " + access.token());
        }
        var body = HttpRequest.BodyPublishers.noBody();
        if (payload != null) {
            request.header("Content-Type", "application/json");
            body = HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(payload));
        }
        var response = HTTP.send(request.method(method, body).build(), HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() >= 200 && response.statusCode() < 300) {
            return response.body().isBlank() ? JSON.createObjectNode() : JSON.readTree(response.body());
        }
        String code = "";
        try {
            var detail = JSON.readTree(response.body());
            if (detail != null) code = detail.path("error").asText("");
        } catch (IOException ignored) { }
        throw new ApiError(response.statusCode(), code);
    }

    Access join(String code, UUID requestId) throws IOException, InterruptedException {
        return Access.parse(call("POST", "rooms/join", null, object().put("roomCode", code).put("requestId", requestId.toString())));
    }

    View sample(Access access, List<String> remembered, List<Long> pending) throws IOException, InterruptedException {
        var session = call("GET", "session", access, null);
        String phase = session.path("phase").asText();
        var lobby = "WAITING".equals(phase) ? call("GET", "rooms/slots", access, null) : object();
        var locators = new ArrayList<String>();
        var liveLocators = new ArrayList<String>();
        var scans = new ArrayList<JsonNode>();
        if ("RUNNING".equals(phase)) {
            call("GET", "locators", access, null).path("locators").forEach(id -> locators.add(id.asText()));
            var known = new java.util.LinkedHashSet<>(locators);
            known.addAll(remembered);
            for (String id : known.stream().limit(8).toList()) {
                try {
                    scans.add(call("GET", "locators/" + segment(id), access, null));
                    liveLocators.add(id);
                    for (var unit : scans.getLast().path("units")) {
                        if (unit.path("locator").asBoolean()) locators.add(unit.path("id").asText());
                    }
                } catch (ApiError ex) {
                    if (ex.status != 404 && ex.status != 409) throw ex;
                }
            }
        }
        var outcomes = new LinkedHashMap<Long, String>();
        for (long id : pending) {
            try {
                var result = call("GET", "orders/" + id, access, null);
                outcomes.put(id, result.path("outcome").asText());
            } catch (ApiError ex) {
                if (ex.status != 404) throw ex;
            }
        }
        return new View(session, lobby, List.copyOf(locators), List.copyOf(liveLocators), List.copyOf(scans), outcomes);
    }

    static ObjectNode object() { return JSON.createObjectNode(); }
}
