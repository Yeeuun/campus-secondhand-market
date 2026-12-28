package com.campusmarket.common.ai;

import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Server-side configuration. Endpoints are full chat-completions URLs. */
@ConfigurationProperties("campus.ai")
public record AiProperties(Map<String, String> routes, Map<String, Model> models) {
    public AiProperties {
        routes = routes == null ? Map.of() : Map.copyOf(routes);
        models = models == null ? Map.of() : Map.copyOf(models);
    }

    public record Model(String endpoint, String model, String apiKey,
                        @DefaultValue("8000") int timeoutMs,
                        @DefaultValue("60") int requestsPerMinute,
                        @DefaultValue("3") int failureThreshold,
                        @DefaultValue("30000") long cooldownMs,
                        @DefaultValue("false") boolean allowLoopbackHttp,
                        @DefaultValue("false") boolean thinkingDisabled) {
        @org.springframework.boot.context.properties.bind.ConstructorBinding
        public Model {}
        public Model(String endpoint, String model, String apiKey, int timeoutMs, int requestsPerMinute,
                     int failureThreshold, long cooldownMs, boolean allowLoopbackHttp) {
            this(endpoint, model, apiKey, timeoutMs, requestsPerMinute, failureThreshold, cooldownMs, allowLoopbackHttp, false);
        }
        @Override public String toString() { return "AiModelConfiguration[redacted]"; }
    }
}
