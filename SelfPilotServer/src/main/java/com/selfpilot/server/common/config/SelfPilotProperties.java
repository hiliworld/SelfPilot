package com.selfpilot.server.common.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "selfpilot")
public record SelfPilotProperties(Jwt jwt, Cors cors, Ai ai) {

    public record Jwt(String issuer, String secret, long expireHours) {
    }

    public record Cors(List<String> allowedOrigins) {
    }

    public record Ai(String apiUrl, String apiKey, String model, long timeoutSeconds, int maxAttempts) {
    }
}
