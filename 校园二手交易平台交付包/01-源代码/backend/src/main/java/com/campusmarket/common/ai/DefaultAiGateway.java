package com.campusmarket.common.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;
import static com.campusmarket.common.ai.AiException.Code.*;

@Service
@EnableConfigurationProperties(AiProperties.class)
public class DefaultAiGateway implements AiGateway {
    private static final Logger LOG = LoggerFactory.getLogger(DefaultAiGateway.class);
    private final AiProperties properties;
    private final OpenAiChatClient client;
    private final ConcurrentHashMap<String, AiCallGuard> guards = new ConcurrentHashMap<>();

    public DefaultAiGateway(AiProperties properties, ObjectMapper json) {
        this.properties = properties;
        this.client = new OpenAiChatClient(json);
    }

    private String modelId(String capability) {
        return capability == null ? null : properties.routes().get(capability);
    }

    private boolean configured(AiProperties.Model model) {
        if (model == null || model.model() == null || model.model().isBlank()
                || model.apiKey() == null || model.apiKey().isBlank() || model.apiKey().contains("\n")
                || model.apiKey().contains("\r") || model.endpoint() == null
                || model.timeoutMs() < 1 || model.timeoutMs() > 8000
                || model.requestsPerMinute() < 1 || model.failureThreshold() < 1 || model.cooldownMs() < 1)
            return false;
        try {
            URI uri = URI.create(model.endpoint());
            String host = uri.getHost();
            boolean loopback = "127.0.0.1".equals(host) || "localhost".equalsIgnoreCase(host) || "[::1]".equals(host);
            return host != null && uri.getUserInfo() == null && uri.getQuery() == null && uri.getFragment() == null
                    && ("https".equalsIgnoreCase(uri.getScheme())
                    || (model.allowLoopbackHttp() && loopback && "http".equalsIgnoreCase(uri.getScheme())));
        } catch (IllegalArgumentException e) { return false; }
    }

    private AiCallGuard guard(String id, AiProperties.Model model) {
        return guards.computeIfAbsent(id, ignored -> new AiCallGuard(model.requestsPerMinute(),
                model.failureThreshold(), model.cooldownMs(), System::nanoTime));
    }

    @Override public Availability availability(String capability) {
        String id = modelId(capability);
        var model = id == null ? null : properties.models().get(id);
        return configured(model) ? guard(id, model).availability() : Availability.UNCONFIGURED;
    }

    @Override public AiResponse complete(String capability, AiRequest request) {
        String id = modelId(capability);
        var model = id == null ? null : properties.models().get(id);
        if (!configured(model)) throw new AiException(UNCONFIGURED);
        long start = System.nanoTime();
        byte[] payload = client.encode(model, request);
        var guard = guard(id, model);
        var ticket = guard.acquire();
        boolean success = false;
        boolean countFailure = true;
        String outcome = "INTERNAL_ERROR";
        try {
            AiResponse result = client.complete(id, model, payload,
                    start + TimeUnit.MILLISECONDS.toNanos(model.timeoutMs()));
            success = true;
            outcome = "SUCCESS";
            return result;
        } catch (AiException e) {
            outcome = e.code().name();
            countFailure = e.code() != INVALID_REQUEST;
            throw e;
        } catch (RuntimeException e) {
            throw new AiException(NETWORK);
        } finally {
            // Invalid input must neither open the circuit nor close a pending probe as healthy.
            if (!countFailure && ticket.probe()) guard.finish(ticket, false);
            else if (success || countFailure) guard.finish(ticket, success);
            String safeId = id.replaceAll("[^a-zA-Z0-9._-]", "_");
            LOG.info("AI model={} outcome={} elapsedMs={}", safeId, outcome,
                    TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start));
        }
    }
}
