package com.reservehub.booking.client;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "catalog-client")
public record CatalogClientProperties(
        String baseUrl,
        int connectTimeoutMs,
        int readTimeoutMs
) {
}
