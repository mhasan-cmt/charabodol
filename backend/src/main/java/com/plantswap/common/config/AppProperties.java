package com.plantswap.common.config;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(
        String name,
        String nameBn,
        String frontendUrl,
        List<String> corsOrigins,
        Jwt jwt,
        boolean cookieSecure,
        String mailFrom,
        boolean mailAsync,
        Storage storage,
        RateLimit rateLimit) {

    public record Jwt(String secret, Duration accessTtl, Duration refreshTtl) {}

    /**
     * {@code presignEndpoint}: the S3 host browsers reach, used to sign private URLs (chat images). It
     * differs from {@code endpoint} when the API talks to storage over an internal network (prod).
     */
    public record Storage(String endpoint, String accessKey, String secretKey, String bucket, String publicUrl,
            String presignEndpoint) {}

    public record RateLimit(int authPerMinute, int otpPer15Minutes, int signupsPerDay) {}
}
