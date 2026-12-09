package io.flowguard.service;

import io.flowguard.config.FlowguardProperties;
import io.flowguard.domain.entity.RegisteredService;
import io.flowguard.dto.GeminiAuditSettingsDtos.SystemStatusDto;
import io.flowguard.dto.IntelligenceIncidentDtos.MicroserviceDto;
import io.flowguard.dto.IntelligenceIncidentDtos.ServiceFailureDto;
import io.flowguard.events.TrafficEventProducer;
import io.flowguard.ratelimit.DistributedRateLimiterService;
import io.flowguard.repository.RegisteredServiceRepository;
import io.flowguard.repository.TrafficEventRepository;
import java.sql.Connection;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import javax.sql.DataSource;
import org.springframework.core.env.Environment;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MicroserviceHealthService {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm 'UTC'").withZone(ZoneOffset.UTC);

    private final RegisteredServiceRepository serviceRepository;
    private final TrafficEventRepository trafficRepository;
    private final DataSource dataSource;
    private final StringRedisTemplate redisTemplate;
    private final DistributedRateLimiterService rateLimiterService;
    private final TrafficEventProducer eventProducer;
    private final FlowguardProperties properties;
    private final Environment springEnv;

    public MicroserviceHealthService(
            RegisteredServiceRepository serviceRepository,
            TrafficEventRepository trafficRepository,
            DataSource dataSource,
            StringRedisTemplate redisTemplate,
            DistributedRateLimiterService rateLimiterService,
            TrafficEventProducer eventProducer,
            FlowguardProperties properties,
            Environment springEnv) {
        this.serviceRepository = serviceRepository;
        this.trafficRepository = trafficRepository;
        this.dataSource = dataSource;
        this.redisTemplate = redisTemplate;
        this.rateLimiterService = rateLimiterService;
        this.eventProducer = eventProducer;
        this.properties = properties;
        this.springEnv = springEnv;
    }

    @Transactional(readOnly = true)
    public List<MicroserviceDto> listServices() {
        boolean dbUp = checkDatabase();
        boolean redisUp = checkRedis();
        boolean kafkaEnabled = properties.getKafka().isEnabled();
        boolean geminiConfigured = properties.getGemini().getApiKey() != null
                && !properties.getGemini().getApiKey().isBlank()
                && !"MY_GEMINI_API_KEY".equals(properties.getGemini().getApiKey());

        return serviceRepository.findAllByOrderByIdAsc().stream()
                .map(s -> {
                    String effectiveStatus = switch (s.getSlug()) {
                        case "rate-limiter" -> redisUp ? "Healthy" : "Degraded";
                        case "analytics-service" -> kafkaEnabled && eventProducer.isKafkaHealthy() ? "Healthy"
                                : (!kafkaEnabled ? "Degraded" : formatStatus(s.getStatus()));
                        case "gemini-assistant" -> geminiConfigured ? "Healthy" : "Degraded";
                        default -> dbUp ? formatStatus(s.getStatus()) : "Critical";
                    };
                    return new MicroserviceDto(
                            "svc-" + s.getId(),
                            s.getName(),
                            s.getSlug(),
                            effectiveStatus,
                            s.getCpuPercent(),
                            s.getMemoryPercent(),
                            s.getRps(),
                            (int) Math.round(s.getAvgLatencyMs()),
                            String.format("%.2f%%", s.getErrorRatePercent()),
                            s.getPods()
                    );
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ServiceFailureDto> recentFailures() {
        Instant since = Instant.now().minus(24, ChronoUnit.HOURS);
        return trafficRepository.findByEnvironmentAndOccurredAtAfterOrderByOccurredAtDesc(
                        "Production", since, PageRequest.of(0, 100))
                .stream()
                .filter(e -> e.getHttpStatus() >= 500 || e.getHttpStatus() == 429)
                .limit(6)
                .map(e -> new ServiceFailureDto(
                        "fail-" + e.getId(),
                        e.getServiceSlug(),
                        e.getHttpStatus() == 429 ? "429 Throttled" : "HTTP " + e.getHttpStatus(),
                        e.getHttpMethod() + " " + e.getEndpoint() + " (" + e.getUserCode() + ")",
                        TIME_FMT.format(e.getOccurredAt()),
                        e.getHttpStatus() >= 500 ? "danger" : "warning"
                ))
                .toList();
    }

    public SystemStatusDto getSystemStatus() {
        boolean dbUp = checkDatabase();
        boolean redisUp = checkRedis();
        boolean kafkaEnabled = properties.getKafka().isEnabled();
        boolean kafkaUp = eventProducer.isKafkaHealthy();
        boolean geminiConfigured = properties.getGemini().getApiKey() != null
                && !properties.getGemini().getApiKey().isBlank()
                && !"MY_GEMINI_API_KEY".equals(properties.getGemini().getApiKey());

        String limiterMode = redisUp
                ? "redis-distributed"
                : properties.getRateLimit().getRedisFailureMode().name().toLowerCase();
        String eventMode = kafkaEnabled
                ? (kafkaUp ? "kafka-streaming" : "kafka-configured-async-fallback")
                : "async-local-fallback";
        String profile = springEnv.getActiveProfiles().length > 0
                ? String.join(",", springEnv.getActiveProfiles())
                : "default";

        return new SystemStatusDto(
                dbUp ? "UP" : "DEGRADED",
                profile,
                dbUp,
                redisUp,
                kafkaEnabled,
                kafkaUp,
                geminiConfigured,
                limiterMode,
                eventMode,
                properties.getDemo().isEnabled()
        );
    }

    public boolean checkDatabase() {
        try (Connection conn = dataSource.getConnection()) {
            return conn.isValid(1);
        } catch (Exception e) {
            return false;
        }
    }

    public boolean checkRedis() {
        try {
            String pong = redisTemplate.execute((RedisConnection conn) -> conn.ping());
            return "PONG".equalsIgnoreCase(pong) || rateLimiterService.isRedisHealthy();
        } catch (Exception e) {
            return false;
        }
    }

    private String formatStatus(RegisteredService.ServiceStatus status) {
        return switch (status) {
            case HEALTHY -> "Healthy";
            case DEGRADED -> "Degraded";
            case CRITICAL -> "Critical";
        };
    }
}
