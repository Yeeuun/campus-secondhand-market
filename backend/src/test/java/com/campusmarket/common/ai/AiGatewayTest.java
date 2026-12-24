package com.campusmarket.common.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.*;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import static org.junit.jupiter.api.Assertions.*;
import static com.campusmarket.common.ai.AiException.Code.*;

class AiGatewayTest {
    private final ObjectMapper json = new ObjectMapper();
    private final AtomicReference<String> mode = new AtomicReference<>("ok");
    private final AtomicReference<JsonNode> received = new AtomicReference<>();
    private final AtomicReference<String> auth = new AtomicReference<>();
    private HttpServer server;
    private ExecutorService executor;
    private String endpoint;
    private static final String OK = "{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\"answer\"}}]}";

    @BeforeEach void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        executor = Executors.newCachedThreadPool();
        server.setExecutor(executor);
        server.createContext("/v1/chat/completions", exchange -> {
            try {
                received.set(json.readTree(exchange.getRequestBody()));
                auth.set(exchange.getRequestHeaders().getFirst("Authorization"));
                String current = mode.get();
                int status = current.equals("429") ? 429 : current.equals("500") ? 500 : 200;
                String body = switch (current) {
                    case "invalid" -> "{broken";
                    case "empty" -> "{}";
                    case "length" -> "{\"choices\":[{\"finish_reason\":\"length\",\"message\":{\"content\":\"partial\"}}]}";
                    case "refusal" -> "{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"refusal\":\"no\"}}]}";
                    case "large" -> "x".repeat(1_100_000);
                    default -> OK;
                };
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(status, bytes.length);
                if (current.equals("slow-body")) Thread.sleep(1000);
                exchange.getResponseBody().write(bytes);
            } catch (Exception ignored) {
                // A timed-out client may close the socket before the mock writes.
            } finally { exchange.close(); }
        });
        server.start();
        endpoint = "http://127.0.0.1:" + server.getAddress().getPort() + "/v1/chat/completions";
    }

    @AfterEach void stop() {
        if (server != null) server.stop(0);
        if (executor != null) executor.shutdownNow();
    }

    private AiProperties.Model model(int timeout, int rate, int threshold, long cooldown) {
        return new AiProperties.Model(endpoint, "test-model", "test-key", timeout, rate, threshold, cooldown, true, false);
    }
    private DefaultAiGateway gateway(AiProperties.Model a, AiProperties.Model b) {
        return new DefaultAiGateway(new AiProperties(Map.of("m14", "a", "m10", "b", "alias", "a"),
                Map.of("a", a, "b", b)), json);
    }
    private AiRequest request() {
        return new AiRequest(List.of(AiRequest.Message.text(AiRequest.Role.SYSTEM, "rules"),
                AiRequest.Message.text(AiRequest.Role.USER, "question")));
    }
    private void error(AiException.Code expected, org.junit.jupiter.api.function.Executable call) {
        assertEquals(expected, assertThrows(AiException.class, call).code());
    }

    @Test void textAndMultimodalWireFormat() {
        var gateway = gateway(model(3000, 60, 3, 1000), model(3000, 60, 3, 1000));
        var result = gateway.complete("m14", request());
        assertEquals("answer", result.text());
        assertEquals("a", result.modelId());
        assertEquals("Bearer test-key", auth.get());
        assertEquals("test-model", received.get().path("model").asText());
        assertEquals("question", received.get().path("messages").path(1).path("content").asText());
        assertFalse(received.get().path("stream").asBoolean());
        var multimodal = new AiRequest(List.of(new AiRequest.Message(AiRequest.Role.USER,
                List.of(new AiRequest.Text("describe"), new AiRequest.Image("data:image/png;base64,YWJj")))));
        gateway.complete("m14", multimodal);
        var parts = received.get().path("messages").path(0).path("content");
        assertEquals("text", parts.path(0).path("type").asText());
        assertEquals("image_url", parts.path(1).path("type").asText());
        assertEquals("data:image/png;base64,YWJj", parts.path(1).path("image_url").path("url").asText());
    }

    @Test void thinkingDisabledIsOptIn() {
        var normal = model(3000, 60, 3, 1000);
        var nonThinking = new AiProperties.Model(endpoint, "test-model", "test-key", 3000, 60, 3, 1000, true, true);
        var gateway = gateway(nonThinking, normal);
        gateway.complete("m14", request());
        assertEquals("disabled", received.get().path("thinking").path("type").asText());
        gateway.complete("m10", request());
        assertTrue(received.get().path("thinking").isMissingNode());
    }

    @Test void jsonOutputIsOptIn() {
        var gateway = gateway(model(3000, 60, 3, 1000), model(3000, 60, 3, 1000));
        gateway.complete("m10", new AiRequest(request().messages(), true));
        assertEquals("json_object", received.get().path("response_format").path("type").asText());
        gateway.complete("m14", request());
        assertTrue(received.get().path("response_format").isMissingNode());
    }

    @Test void unconfiguredAndInvalidInputsDoNotReachProvider() {
        var empty = new DefaultAiGateway(new AiProperties(null, null), json);
        assertEquals(AiGateway.Availability.UNCONFIGURED, empty.availability("m14"));
        error(UNCONFIGURED, () -> empty.complete("m14", request()));
        var bad = new AiProperties.Model(endpoint, "model", "", 8000, 60, 3, 1000, true, false);
        assertEquals(AiGateway.Availability.UNCONFIGURED, gateway(bad, bad).availability("m14"));
        var gateway = gateway(model(3000, 1, 1, 1000), model(3000, 1, 1, 1000));
        error(INVALID_REQUEST, () -> gateway.complete("m14", new AiRequest(List.of(
                new AiRequest.Message(AiRequest.Role.USER, List.of(new AiRequest.Image("file:///secret")))))));
        assertNull(received.get());
        assertEquals(AiGateway.Availability.AVAILABLE, gateway.availability("m14"));
        gateway.complete("m14", request());
    }

    @Test void providerFailuresAndMalformedResponses() {
        var gateway = gateway(model(3000, 60, 20, 1000), model(3000, 60, 20, 1000));
        for (var entry : Map.of("429", RATE_LIMITED, "500", PROVIDER_ERROR, "invalid", INVALID_RESPONSE,
                "empty", INVALID_RESPONSE, "length", MODEL_FINISH_ERROR, "refusal", MODEL_FINISH_ERROR,
                "large", INVALID_RESPONSE).entrySet()) {
            mode.set(entry.getKey());
            error(entry.getValue(), () -> gateway.complete("m14", request()));
        }
    }

    @Test void timeoutIncludesResponseBody() {
        mode.set("slow-body");
        var gateway = gateway(model(300, 60, 3, 1000), model(300, 60, 3, 1000));
        long start = System.nanoTime();
        error(TIMEOUT, () -> gateway.complete("m14", request()));
        assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start) < 2000);
    }

    @Test void networkFailureAndModelIsolation() throws Exception {
        int port;
        try (var socket = new ServerSocket(0)) { port = socket.getLocalPort(); }
        var offline = new AiProperties.Model("http://127.0.0.1:" + port + "/v1/chat/completions",
                "offline", "test-key", 1000, 60, 1, 10000, true, false);
        var gateway = gateway(offline, model(3000, 60, 1, 10000));
        error(NETWORK, () -> gateway.complete("m14", request()));
        assertEquals(AiGateway.Availability.CIRCUIT_OPEN, gateway.availability("alias"));
        error(CIRCUIT_OPEN, () -> gateway.complete("m14", request()));
        assertEquals("answer", gateway.complete("m10", request()).text());
    }

    @Test void localRateLimitAndProviderCircuit() {
        var gateway = gateway(model(3000, 1, 2, 10000), model(3000, 60, 1, 10000));
        gateway.complete("m14", request());
        assertEquals(AiGateway.Availability.RATE_LIMITED, gateway.availability("m14"));
        error(RATE_LIMITED, () -> gateway.complete("alias", request()));
        mode.set("429");
        error(RATE_LIMITED, () -> gateway.complete("m10", request()));
        assertEquals(AiGateway.Availability.CIRCUIT_OPEN, gateway.availability("m10"));
    }

    @Test void guardRecoversWithOneProbeAndExpiresRateWindow() {
        var time = new AtomicLong();
        var guard = new AiCallGuard(3, 2, 1000, time::get);
        guard.finish(guard.acquire(), false);
        guard.finish(guard.acquire(), false);
        assertEquals(AiGateway.Availability.CIRCUIT_OPEN, guard.availability());
        time.addAndGet(TimeUnit.SECONDS.toNanos(1));
        var probe = guard.acquire();
        assertEquals(AiGateway.Availability.PROBE_IN_PROGRESS, guard.availability());
        error(CIRCUIT_OPEN, guard::acquire);
        guard.finish(probe, true);
        assertEquals(AiGateway.Availability.RATE_LIMITED, guard.availability());
        time.addAndGet(TimeUnit.SECONDS.toNanos(60));
        assertEquals(AiGateway.Availability.AVAILABLE, guard.availability());
    }

    @Test void staleCompletionsCannotCloseOpenCircuit() {
        var time = new AtomicLong();
        var guard = new AiCallGuard(10, 1, 1000, time::get);
        var old = guard.acquire();
        guard.finish(guard.acquire(), false);
        guard.finish(old, true);
        assertEquals(AiGateway.Availability.CIRCUIT_OPEN, guard.availability());
        time.addAndGet(TimeUnit.SECONDS.toNanos(1));
        guard.finish(guard.acquire(), false);
        assertEquals(AiGateway.Availability.CIRCUIT_OPEN, guard.availability());
    }

    @Test void concurrentCallsRespectLimitAndSingleRecoveryProbe() throws Exception {
        var time = new AtomicLong();
        var guard = new AiCallGuard(3, 1, 1000, time::get);
        var workers = Executors.newFixedThreadPool(12);
        try {
            var start = new CountDownLatch(1);
            var calls = new java.util.ArrayList<Future<AiCallGuard.Ticket>>();
            for (int i = 0; i < 12; i++) calls.add(workers.submit(() -> {
                start.await();
                try { return guard.acquire(); } catch (AiException rejected) { return null; }
            }));
            start.countDown();
            var admitted = new java.util.ArrayList<AiCallGuard.Ticket>();
            for (var call : calls) {
                var ticket = call.get(3, TimeUnit.SECONDS);
                if (ticket != null) admitted.add(ticket);
            }
            assertEquals(3, admitted.size());
            guard.finish(admitted.get(0), false);
            time.addAndGet(TimeUnit.SECONDS.toNanos(60));
            var probes = new java.util.ArrayList<Future<Boolean>>();
            for (int i = 0; i < 12; i++) probes.add(workers.submit(() -> {
                try { return guard.acquire().probe(); } catch (AiException rejected) { return false; }
            }));
            int count = 0;
            for (var probe : probes) if (probe.get(3, TimeUnit.SECONDS)) count++;
            assertEquals(1, count);
        } finally { workers.shutdownNow(); }
    }

    @Test void springBindsConfigurationAndStartsWithoutKeys() {
        new ApplicationContextRunner().withBean(ObjectMapper.class, ObjectMapper::new)
                .withUserConfiguration(DefaultAiGateway.class).run(context -> {
                    assertNull(context.getStartupFailure());
                    assertEquals(AiGateway.Availability.UNCONFIGURED, context.getBean(AiGateway.class).availability("m14"));
                });
        new ApplicationContextRunner().withBean(ObjectMapper.class, ObjectMapper::new)
                .withUserConfiguration(DefaultAiGateway.class)
                .withPropertyValues("campus.ai.routes.m14=local", "campus.ai.models.local.endpoint=" + endpoint,
                        "campus.ai.models.local.model=test", "campus.ai.models.local.api-key=test-key",
                        "campus.ai.models.local.allow-loopback-http=true")
                .run(context -> {
                    assertNull(context.getStartupFailure());
                    assertEquals(AiGateway.Availability.AVAILABLE, context.getBean(AiGateway.class).availability("m14"));
                });
    }
}
