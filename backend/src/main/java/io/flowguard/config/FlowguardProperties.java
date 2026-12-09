package io.flowguard.config;

import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "flowguard")
public class FlowguardProperties {

    private final Cors cors = new Cors();
    private final Jwt jwt = new Jwt();
    private final Demo demo = new Demo();
    private final RateLimit rateLimit = new RateLimit();
    private final Kafka kafka = new Kafka();
    private final Gemini gemini = new Gemini();
    private final Anomaly anomaly = new Anomaly();
    private final Observability observability = new Observability();

    public Cors getCors() { return cors; }
    public Jwt getJwt() { return jwt; }
    public Demo getDemo() { return demo; }
    public RateLimit getRateLimit() { return rateLimit; }
    public Kafka getKafka() { return kafka; }
    public Gemini getGemini() { return gemini; }
    public Anomaly getAnomaly() { return anomaly; }
    public Observability getObservability() { return observability; }

    public static class Cors {
        private List<String> allowedOrigins = new ArrayList<>(List.of("http://localhost:5173", "http://localhost:3000"));
        public List<String> getAllowedOrigins() { return allowedOrigins; }
        public void setAllowedOrigins(List<String> allowedOrigins) { this.allowedOrigins = allowedOrigins; }
    }

    public static class Jwt {
        private String secret;
        private long accessTokenExpirationMs = 900_000L;
        private long refreshTokenExpirationMs = 1_209_600_000L;
        public String getSecret() { return secret; }
        public void setSecret(String secret) { this.secret = secret; }
        public long getAccessTokenExpirationMs() { return accessTokenExpirationMs; }
        public void setAccessTokenExpirationMs(long accessTokenExpirationMs) { this.accessTokenExpirationMs = accessTokenExpirationMs; }
        public long getRefreshTokenExpirationMs() { return refreshTokenExpirationMs; }
        public void setRefreshTokenExpirationMs(long refreshTokenExpirationMs) { this.refreshTokenExpirationMs = refreshTokenExpirationMs; }
    }

    public static class Demo {
        private boolean enabled = true;
        private String adminEmail = "alex.rivera@flowguard.io";
        private String adminPassword = "FlowguardAdmin!2026";
        private String userEmail = "ops@fintech-alpha.io";
        private String userPassword = "FlowguardUser!2026";
        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public String getAdminEmail() { return adminEmail; }
        public void setAdminEmail(String adminEmail) { this.adminEmail = adminEmail; }
        public String getAdminPassword() { return adminPassword; }
        public void setAdminPassword(String adminPassword) { this.adminPassword = adminPassword; }
        public String getUserEmail() { return userEmail; }
        public void setUserEmail(String userEmail) { this.userEmail = userEmail; }
        public String getUserPassword() { return userPassword; }
        public void setUserPassword(String userPassword) { this.userPassword = userPassword; }
    }

    public enum RedisFailureMode {
        FAIL_OPEN,
        FAIL_CLOSED,
        DEGRADED_LOCAL
    }

    public static class RateLimit {
        private RedisFailureMode redisFailureMode = RedisFailureMode.DEGRADED_LOCAL;
        public RedisFailureMode getRedisFailureMode() { return redisFailureMode; }
        public void setRedisFailureMode(RedisFailureMode redisFailureMode) { this.redisFailureMode = redisFailureMode; }
    }

    public static class Kafka {
        private boolean enabled = true;
        private String topicTraffic = "flowguard.traffic.events";
        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public String getTopicTraffic() { return topicTraffic; }
        public void setTopicTraffic(String topicTraffic) { this.topicTraffic = topicTraffic; }
    }

    public static class Gemini {
        private String apiKey = "";
        private String model = "gemini-3.5-flash-lite";
        private String baseUrl = "https://generativelanguage.googleapis.com/v1beta";
        private int timeoutMs = 15000;
        public String getApiKey() { return apiKey; }
        public void setApiKey(String apiKey) { this.apiKey = apiKey; }
        public String getModel() { return model; }
        public void setModel(String model) { this.model = model; }
        public String getBaseUrl() { return baseUrl; }
        public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
        public int getTimeoutMs() { return timeoutMs; }
        public void setTimeoutMs(int timeoutMs) { this.timeoutMs = timeoutMs; }
    }

    public static class Anomaly {
        private int minSamples = 10;
        private double zScoreThreshold = 2.2;
        private double blockedRatioThreshold = 0.25;
        private double errorRatioThreshold = 0.15;
        private long latencyThresholdMs = 220;
        public int getMinSamples() { return minSamples; }
        public void setMinSamples(int minSamples) { this.minSamples = minSamples; }
        public double getZScoreThreshold() { return zScoreThreshold; }
        public void setZScoreThreshold(double zScoreThreshold) { this.zScoreThreshold = zScoreThreshold; }
        public double getBlockedRatioThreshold() { return blockedRatioThreshold; }
        public void setBlockedRatioThreshold(double blockedRatioThreshold) { this.blockedRatioThreshold = blockedRatioThreshold; }
        public double getErrorRatioThreshold() { return errorRatioThreshold; }
        public void setErrorRatioThreshold(double errorRatioThreshold) { this.errorRatioThreshold = errorRatioThreshold; }
        public long getLatencyThresholdMs() { return latencyThresholdMs; }
        public void setLatencyThresholdMs(long latencyThresholdMs) { this.latencyThresholdMs = latencyThresholdMs; }
    }

    public static class Observability {
        private boolean publicPrometheus = true;
        public boolean isPublicPrometheus() { return publicPrometheus; }
        public void setPublicPrometheus(boolean publicPrometheus) { this.publicPrometheus = publicPrometheus; }
    }
}
