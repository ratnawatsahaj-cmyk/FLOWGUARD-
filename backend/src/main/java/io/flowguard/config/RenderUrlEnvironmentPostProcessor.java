package io.flowguard.config;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

/**
 * Translates cloud PaaS connection URIs (e.g. Render DATABASE_URL postgres://user:pass@host/db
 * and REDIS_URL / KEYVALUE_URL redis[s]://...) into Spring Boot datasource/redis properties
 * when explicit DB_URL / REDIS_HOST overrides are not already set.
 */
public class RenderUrlEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment env, SpringApplication application) {
        Map<String, Object> overrides = new LinkedHashMap<>();

        String explicitDbUrl = env.getProperty("DB_URL");
        String renderDbUrl = env.getProperty("DATABASE_URL");
        if ((explicitDbUrl == null || explicitDbUrl.isBlank())
                && renderDbUrl != null
                && (renderDbUrl.startsWith("postgres://") || renderDbUrl.startsWith("postgresql://"))) {
            try {
                URI uri = URI.create(renderDbUrl);
                String host = uri.getHost();
                int port = uri.getPort() > 0 ? uri.getPort() : 5432;
                String path = uri.getPath();
                String query = uri.getRawQuery();
                String jdbcUrl = "jdbc:postgresql://" + host + ":" + port + path
                        + (query != null && !query.isBlank() ? "?" + query : "");
                overrides.put("spring.datasource.url", jdbcUrl);

                if (uri.getRawUserInfo() != null && !uri.getRawUserInfo().isBlank()) {
                    String[] parts = uri.getRawUserInfo().split(":", 2);
                    overrides.put("spring.datasource.username",
                            URLDecoder.decode(parts[0], StandardCharsets.UTF_8));
                    if (parts.length > 1) {
                        overrides.put("spring.datasource.password",
                                URLDecoder.decode(parts[1], StandardCharsets.UTF_8));
                    }
                }
            } catch (IllegalArgumentException ignored) {
                // Fall back to standard spring.datasource.* configuration
            }
        }

        String explicitRedisHost = env.getProperty("REDIS_HOST");
        String renderRedisUrl = firstNonBlank(env.getProperty("REDIS_URL"), env.getProperty("KEYVALUE_URL"));
        if ((explicitRedisHost == null || explicitRedisHost.isBlank())
                && renderRedisUrl != null
                && (renderRedisUrl.startsWith("redis://") || renderRedisUrl.startsWith("rediss://"))) {
            overrides.put("spring.data.redis.url", renderRedisUrl);
        }

        if (!overrides.isEmpty()) {
            env.getPropertySources().addFirst(new MapPropertySource("renderCloudUrls", overrides));
        }
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) return a;
        if (b != null && !b.isBlank()) return b;
        return null;
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}
