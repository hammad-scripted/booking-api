package dev.hammad.booking.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.ZoneId;

@ConfigurationProperties(prefix = "app")
public record AppProperties(String timezone, Jwt jwt, Admin admin) {

    public record Jwt(String secret, long ttlMinutes) {}

    public record Admin(String email, String password) {}

    public ZoneId zone() {
        return ZoneId.of(timezone);
    }
}
