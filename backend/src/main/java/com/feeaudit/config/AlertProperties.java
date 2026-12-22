package com.feeaudit.config;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Duration;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Alert delivery settings. The webhook URL embeds a secret token, so it is validated here
 * (no SSRF to arbitrary hosts) and the value is never echoed in error messages or logs.
 */
@ConfigurationProperties(prefix = "alert")
public record AlertProperties(String webhookUrl, @DefaultValue("5s") Duration timeout) {

    private static final Set<String> ALLOWED_HOSTS = Set.of("discord.com", "discordapp.com", "hooks.slack.com");
    private static final Set<String> LOCAL_HOSTS = Set.of("localhost", "127.0.0.1");

    public AlertProperties {
        if (webhookUrl != null && webhookUrl.isBlank()) {
            webhookUrl = null;
        }
        if (webhookUrl != null) {
            validate(webhookUrl);
        }
        if (timeout.isNegative() || timeout.isZero()) {
            throw new IllegalArgumentException("alert.timeout must be positive");
        }
    }

    /** The webhook endpoint, or empty when alerting is not configured. */
    public Optional<URI> webhook() {
        return Optional.ofNullable(webhookUrl).map(URI::create);
    }

    private static void validate(String value) {
        URI uri;
        try {
            uri = new URI(value);
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("alert.webhook-url is not a valid URI");
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);

        boolean trustedHttps = scheme.equals("https") && ALLOWED_HOSTS.contains(host);
        boolean localHttp = scheme.equals("http") && LOCAL_HOSTS.contains(host);
        if (!trustedHttps && !localHttp) {
            throw new IllegalArgumentException(
                    "alert.webhook-url must be an https Discord/Slack webhook, or http://127.0.0.1 for local testing");
        }
    }
}