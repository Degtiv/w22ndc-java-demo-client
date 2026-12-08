package dev.w22ndc.demo.transport;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.concurrent.*;

abstract class SocketChannel implements WebSocket.Listener, AutoCloseable {
    static final ObjectMapper JSON = new ObjectMapper();
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    WebSocket socket;
    volatile IOException failure;
    volatile boolean closed;

    void connect(URI server, String path, String protocol) throws IOException, InterruptedException {
        var builder = HTTP.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(6));
        if (protocol != null) builder.subprotocols(protocol);
        var uri = URI.create(("https".equals(server.getScheme()) ? "wss://" : "ws://") + server.getRawAuthority() + path);
        var future = builder.buildAsync(uri, this);
        try { socket = future.get(); }
        catch (ExecutionException e) { throw new IOException("Opening " + path, e.getCause()); }
        catch (InterruptedException e) { future.cancel(true); throw e; }
    }
    void send(String text) throws IOException, InterruptedException {
        try { socket.sendText(text, true).get(5, TimeUnit.SECONDS); }
        catch (ExecutionException | TimeoutException e) { throw new IOException("WebSocket send failed", e); }
    }
    @Override public CompletionStage<?> onClose(WebSocket ws, int status, String reason) {
        if (status != 1000) failure = new IOException("WebSocket closed: " + status);
        closed = true;
        return null;
    }
    @Override public void onError(WebSocket ws, Throwable error) { failure = new IOException("WebSocket failed", error); closed = true; }
    @Override public void close() {
        if (socket != null && !socket.isOutputClosed()) {
            try { socket.sendClose(WebSocket.NORMAL_CLOSURE, "").get(2, TimeUnit.SECONDS); }
            catch (InterruptedException e) { socket.abort(); Thread.currentThread().interrupt(); }
            catch (ExecutionException | TimeoutException e) { socket.abort(); }
        }
    }
}
