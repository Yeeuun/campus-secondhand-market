package com.campusmarket.common.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import static com.campusmarket.common.ai.AiException.Code.*;

/** OpenAI Chat Completions wire format. No redirects or application-level retries. */
final class OpenAiChatClient {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(OpenAiChatClient.class);
    private static final int MAX_RESPONSE_BYTES = 1_048_576;
    private final ObjectMapper json;
    private final HttpClient http;

    OpenAiChatClient(ObjectMapper json) {
        this.json = json;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8))
                .followRedirects(HttpClient.Redirect.NEVER).build();
    }

    AiResponse complete(String modelId, AiProperties.Model model, byte[] payload, long deadline) {
        long remaining = deadline - System.nanoTime();
        if (remaining <= 0) throw new AiException(TIMEOUT);
        HttpRequest outgoing;
        try {
            outgoing = HttpRequest.newBuilder(URI.create(model.endpoint()))
                    .timeout(Duration.ofNanos(remaining))
                    .header("Authorization", "Bearer " + model.apiKey())
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(payload)).build();
        } catch (IllegalArgumentException e) { throw new AiException(INVALID_REQUEST); }

        CompletableFuture<HttpResponse<byte[]>> pending = http.sendAsync(outgoing, info -> new LimitedBody());
        HttpResponse<byte[]> response;
        try {
            remaining = deadline - System.nanoTime();
            if (remaining <= 0) throw new TimeoutException();
            response = pending.get(remaining, TimeUnit.NANOSECONDS);
        } catch (TimeoutException e) {
            pending.cancel(true);
            throw new AiException(TIMEOUT);
        } catch (InterruptedException e) {
            pending.cancel(true);
            Thread.currentThread().interrupt();
            throw new AiException(NETWORK);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            while (cause != null) {
                if (cause instanceof HttpTimeoutException) throw new AiException(TIMEOUT);
                if (cause instanceof ResponseTooLarge) throw new AiException(INVALID_RESPONSE);
                cause = cause.getCause();
            }
            throw new AiException(NETWORK);
        }
        int status = response.statusCode();
        if (status == 429) throw new AiException(RATE_LIMITED);
        if (status < 200 || status >= 300) throw new AiException(PROVIDER_ERROR);
        String text = decode(response.body(), model.thinkingDisabled());
        if (System.nanoTime() - deadline >= 0) throw new AiException(TIMEOUT);
        return new AiResponse(modelId, text);
    }

    byte[] encode(AiProperties.Model model, AiRequest request) {
        if (request == null || request.messages().isEmpty() || request.messages().size() > 100)
            throw new AiException(INVALID_REQUEST);
        var messages = new ArrayList<Object>();
        int total = 0;
        for (var message : request.messages()) {
            if (message.role() == null || message.parts().isEmpty() || message.parts().size() > 32)
                throw new AiException(INVALID_REQUEST);
            var parts = new ArrayList<Object>();
            for (var part : message.parts()) {
                if (part instanceof AiRequest.Text text) {
                    if (text.value() == null || text.value().isBlank()) throw new AiException(INVALID_REQUEST);
                    total += text.value().length();
                    parts.add(Map.of("type", "text", "text", text.value()));
                } else if (part instanceof AiRequest.Image image) {
                    if (message.role() != AiRequest.Role.USER || !validImage(image.url()))
                        throw new AiException(INVALID_REQUEST);
                    total += image.url().length();
                    parts.add(Map.of("type", "image_url", "image_url", Map.of("url", image.url())));
                } else throw new AiException(INVALID_REQUEST);
                if (total > 12_000_000) throw new AiException(INVALID_REQUEST);
            }
            Object content = message.parts().size() == 1 && message.parts().get(0) instanceof AiRequest.Text text
                    ? text.value() : parts;
            messages.add(Map.of("role", message.role().name().toLowerCase(java.util.Locale.ROOT), "content", content));
        }
        var payload = new java.util.LinkedHashMap<String, Object>();
        payload.put("model", model.model());
        payload.put("messages", messages);
        payload.put("stream", false);
        if (request.jsonOutput()) payload.put("response_format", Map.of("type", "json_object"));
        if (model.thinkingDisabled()) payload.put("thinking", Map.of("type", "disabled"));
        try { return json.writeValueAsBytes(payload); }
        catch (IOException e) { throw new AiException(INVALID_REQUEST); }
    }

    private static boolean validImage(String value) {
        if (value == null || value.length() > 7_000_000) return false;
        if (value.startsWith("data:image/png;base64,") || value.startsWith("data:image/jpeg;base64,")) {
            try { return java.util.Base64.getDecoder().decode(value.substring(value.indexOf(',') + 1)).length > 0; }
            catch (IllegalArgumentException e) { return false; }
        }
        try {
            URI uri = URI.create(value);
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null
                    && uri.getUserInfo() == null && uri.getFragment() == null;
        } catch (IllegalArgumentException e) { return false; }
    }

    private String decode(byte[] body, boolean thinkingDisabled) {
        try {
            JsonNode root = json.readTree(body);
            if (root == null || root.hasNonNull("error")) throw new AiException(INVALID_RESPONSE);
            JsonNode choice = root.path("choices").path(0);
            if (!choice.isObject() || !choice.path("finish_reason").isTextual())
                throw new AiException(INVALID_RESPONSE);
            if (!"stop".equals(choice.path("finish_reason").asText()) || choice.path("message").hasNonNull("refusal"))
                throw new AiException(MODEL_FINISH_ERROR);
            if (thinkingDisabled) {
                boolean reasoning = !choice.path("message").path("reasoning_content").asText("").isBlank();
                String reported = root.path("model").asText("");
                String safeModel = reported.matches("(?i)deepseek[-a-z0-9._]{1,70}") ? reported : "unreported";
                LOG.info("AI providerModel={} reasoningPresent={}", safeModel, reasoning);
                if (reasoning) throw new AiException(MODEL_FINISH_ERROR);
            }
            JsonNode content = choice.path("message").path("content");
            if (!content.isTextual() || content.asText().isBlank()) throw new AiException(INVALID_RESPONSE);
            return content.asText();
        } catch (IOException e) { throw new AiException(INVALID_RESPONSE); }
    }

    private static final class ResponseTooLarge extends IOException {}
    private static final class LimitedBody implements HttpResponse.BodySubscriber<byte[]> {
        private final HttpResponse.BodySubscriber<byte[]> delegate = HttpResponse.BodySubscribers.ofByteArray();
        private Flow.Subscription subscription;
        private long size;
        private boolean failed;
        public java.util.concurrent.CompletionStage<byte[]> getBody() { return delegate.getBody(); }
        public void onSubscribe(Flow.Subscription subscription) {
            this.subscription = subscription;
            delegate.onSubscribe(subscription);
        }
        public void onNext(List<ByteBuffer> buffers) {
            if (failed) return;
            for (ByteBuffer buffer : buffers) size += buffer.remaining();
            if (size > MAX_RESPONSE_BYTES) {
                failed = true;
                subscription.cancel();
                delegate.onError(new ResponseTooLarge());
            } else delegate.onNext(buffers);
        }
        public void onError(Throwable error) { if (!failed) delegate.onError(error); }
        public void onComplete() { if (!failed) delegate.onComplete(); }
    }
}
