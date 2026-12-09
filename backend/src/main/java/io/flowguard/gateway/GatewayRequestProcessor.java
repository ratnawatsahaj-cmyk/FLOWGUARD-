package io.flowguard.gateway;

import io.flowguard.domain.entity.ApiKey;
import io.flowguard.domain.entity.AppUser;
import io.flowguard.dto.TrafficAnalyticsDtos.SimulateTrafficRequest;
import io.flowguard.dto.TrafficAnalyticsDtos.SimulateTrafficResponse;
import io.flowguard.events.TrafficEventMessage;
import io.flowguard.events.TrafficEventProducer;
import io.flowguard.ratelimit.DistributedRateLimiterService;
import io.flowguard.ratelimit.RateLimitDecision;
import io.flowguard.repository.AppUserRepository;
import io.flowguard.security.CorrelationIdFilter;
import io.flowguard.security.JwtService;
import io.flowguard.service.ApiKeyService;
import io.jsonwebtoken.Claims;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

/**
 * Implements the 10-step FLOWGUARD API Gateway request-processing lifecycle:
 * 1. Receive API request
 * 2. Validate JWT or X-API-Key
 * 3. Identify consumer user & subscription plan
 * 4. Evaluate distributed Redis rate limit
 * 5. Allow or reject (HTTP 429 + Retry-After + X-RateLimit-* headers)
 * 6. Forward allowed requests to upstream demo handler
 * 7. Measure latency
 * 8. Record outcome
 * 9. Publish TrafficEventMessage asynchronously (Kafka / fallback)
 * 10. Return HTTP response
 */
@Service
public class GatewayRequestProcessor {

    private static final Logger log = LoggerFactory.getLogger(GatewayRequestProcessor.class);

    private final ApiKeyService apiKeyService;
    private final JwtService jwtService;
    private final AppUserRepository userRepository;
    private final DistributedRateLimiterService rateLimiterService;
    private final TrafficEventProducer eventProducer;
    private final MeterRegistry meterRegistry;

    public GatewayRequestProcessor(
            ApiKeyService apiKeyService,
            JwtService jwtService,
            AppUserRepository userRepository,
            DistributedRateLimiterService rateLimiterService,
            TrafficEventProducer eventProducer,
            MeterRegistry meterRegistry) {
        this.apiKeyService = apiKeyService;
        this.jwtService = jwtService;
        this.userRepository = userRepository;
        this.rateLimiterService = rateLimiterService;
        this.eventProducer = eventProducer;
        this.meterRegistry = meterRegistry;
    }

    public ResponseEntity<Map<String, Object>> process(
            String logicalEndpoint,
            HttpServletRequest request,
            String overrideUserCode,
            String overrideApiKey,
            boolean simulated,
            boolean simulateLatencySpike) {

        long startNs = System.nanoTime();
        String requestId = "req-" + UUID.randomUUID().toString().substring(0, 12);
        String correlationId = Optional.ofNullable(MDC.get(CorrelationIdFilter.MDC_KEY))
                .orElse("fg-" + UUID.randomUUID().toString().substring(0, 8));
        String clientIp = extractClientIp(request);
        String environment = Optional.ofNullable(request.getHeader("X-Flowguard-Env"))
                .filter(s -> !s.isBlank())
                .orElse("Production");

        // Step 2 & 3: Identify consumer via API key, JWT, or explicit demo identity
        IdentityContext identity = resolveIdentity(request, overrideUserCode, overrideApiKey);

        // Step 4: Evaluate distributed rate limit
        RateLimitDecision decision = rateLimiterService.checkRequest(
                environment,
                logicalEndpoint,
                identity.userCode(),
                identity.apiKeyPrefix(),
                clientIp,
                identity.planCode(),
                requestId
        );

        HttpHeaders headers = new HttpHeaders();
        headers.set("X-Correlation-Id", correlationId);
        headers.set("X-RateLimit-Limit", String.valueOf(decision.limit()));
        headers.set("X-RateLimit-Remaining", String.valueOf(decision.remaining()));
        headers.set("X-RateLimit-Reset", String.valueOf(decision.resetSeconds()));
        headers.set("X-Flowguard-Policy", decision.policyName());
        headers.set("X-Flowguard-Algorithm", decision.algorithm());
        headers.set("X-Flowguard-Limiter-Mode", decision.limiterMode());

        int httpStatus;
        String statusText;
        String eventDecision;
        Map<String, Object> body = new LinkedHashMap<>();

        if (!decision.allowed()) {
            // Step 5: Reject with HTTP 429 Too Many Requests
            httpStatus = HttpStatus.TOO_MANY_REQUESTS.value();
            statusText = "429 Rate Limited";
            eventDecision = "BLOCKED";
            headers.set("Retry-After", String.valueOf(Math.max(1, decision.retryAfterSeconds())));
            headers.set("X-Flowguard-Decision", "BLOCKED");

            body.put("status", 429);
            body.put("error", "Too Many Requests");
            body.put("message", "Rate limit exceeded for policy '" + decision.policyName() + "' (" + decision.algorithm() + ").");
            body.put("retryAfterSeconds", Math.max(1, decision.retryAfterSeconds()));
            body.put("policy", decision.policyName());
            body.put("correlationId", correlationId);
        } else {
            // Step 6: Forward allowed request to upstream handler
            headers.set("X-Flowguard-Decision", decision.shadowExceeded() ? "SHADOW_EXCEEDED" : "ALLOWED");
            eventDecision = decision.shadowExceeded() ? "SHADOW_EXCEEDED" : "ALLOWED";
            if (simulateLatencySpike) {
                try {
                    Thread.sleep(245);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
            }
            httpStatus = HttpStatus.OK.value();
            statusText = "200 OK";

            body.put("status", 200);
            body.put("service", mapServiceSlug(logicalEndpoint));
            body.put("endpoint", logicalEndpoint);
            body.put("userId", identity.userCode());
            body.put("plan", identity.planCode());
            body.put("decision", eventDecision);
            body.put("remaining", decision.remaining());
            body.put("limiterMode", decision.limiterMode());
            body.put("correlationId", correlationId);
        }

        // Step 7 & 8: Measure latency & record timer
        long latencyMs = Math.max(1L, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs));
        Timer.builder("flowguard.gateway.request.latency")
                .tag("endpoint", logicalEndpoint)
                .tag("decision", eventDecision)
                .register(meterRegistry)
                .record(latencyMs, TimeUnit.MILLISECONDS);

        log.info("Gateway request method={} endpoint={} user={} status={} decision={} latencyMs={} mode={}",
                request.getMethod(), logicalEndpoint, identity.userCode(), httpStatus, eventDecision, latencyMs, decision.limiterMode());

        // Step 9: Publish async traffic event (non-blocking for caller)
        TrafficEventMessage eventMsg = new TrafficEventMessage(
                requestId,
                correlationId,
                identity.userCode(),
                identity.apiKeyPrefix(),
                logicalEndpoint,
                Instant.now(),
                request.getMethod(),
                httpStatus,
                statusText,
                latencyMs,
                eventDecision,
                decision.algorithm(),
                decision.policyCode(),
                mapServiceSlug(logicalEndpoint),
                clientIp,
                "us-east-1",
                environment,
                identity.planCode(),
                simulated
        );
        eventProducer.publish(eventMsg);

        // Step 10: Return response
        return ResponseEntity.status(httpStatus).headers(headers).body(body);
    }

    public SimulateTrafficResponse simulateBurst(SimulateTrafficRequest req, HttpServletRequest servletRequest) {
        String endpoint = (req.endpoint() == null || req.endpoint().isBlank()) ? "/api/v1/payments" : req.endpoint().trim();
        int count = Math.min(250, Math.max(1, req.count()));
        String userCode = (req.userId() == null || req.userId().isBlank()) ? "user_102" : req.userId().trim();

        int allowed = 0;
        int blocked = 0;
        int errors = 0;
        long totalLatency = 0;
        String limiterMode = "unknown";

        for (int i = 0; i < count; i++) {
            long t0 = System.nanoTime();
            boolean spike = req.burstSpike() && i >= count - 12;
            ResponseEntity<Map<String, Object>> res = process(
                    endpoint, servletRequest, userCode, req.apiKey(), true, spike);
            totalLatency += Math.max(1L, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - t0));
            if (res.getHeaders().containsKey("X-Flowguard-Limiter-Mode")) {
                limiterMode = res.getHeaders().getFirst("X-Flowguard-Limiter-Mode");
            }
            int code = res.getStatusCode().value();
            if (code == 429) blocked++;
            else if (code >= 500) errors++;
            else allowed++;
        }

        return new SimulateTrafficResponse(
                count,
                allowed,
                blocked,
                errors,
                Math.round((totalLatency / (double) count) * 10.0) / 10.0,
                endpoint,
                limiterMode,
                true
        );
    }

    private IdentityContext resolveIdentity(HttpServletRequest request, String overrideUserCode, String overrideApiKey) {
        if (overrideApiKey != null && !overrideApiKey.isBlank()) {
            Optional<ApiKey> found = apiKeyService.authenticateRawKey(overrideApiKey);
            if (found.isPresent()) {
                AppUser owner = found.get().getOwner();
                return new IdentityContext(owner.getUserCode(), found.get().getKeyPrefix(), owner.getPlan().getCode());
            }
        }

        if (overrideUserCode != null && !overrideUserCode.isBlank()) {
            return userRepository.findByUserCode(overrideUserCode.trim())
                    .map(u -> new IdentityContext(u.getUserCode(), "sim_key", u.getPlan().getCode()))
                    .orElse(new IdentityContext(overrideUserCode.trim(), "sim_key", "FREE"));
        }

        String rawApiKey = request.getHeader("X-API-Key");
        if (rawApiKey != null && !rawApiKey.isBlank()) {
            Optional<ApiKey> found = apiKeyService.authenticateRawKey(rawApiKey);
            if (found.isPresent()) {
                AppUser owner = found.get().getOwner();
                return new IdentityContext(owner.getUserCode(), found.get().getKeyPrefix(), owner.getPlan().getCode());
            }
        }

        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            String token = authHeader.substring(7).trim();
            if (token.startsWith("fg_live_")) {
                Optional<ApiKey> found = apiKeyService.authenticateRawKey(token);
                if (found.isPresent()) {
                    AppUser owner = found.get().getOwner();
                    return new IdentityContext(owner.getUserCode(), found.get().getKeyPrefix(), owner.getPlan().getCode());
                }
            } else {
                try {
                    Claims claims = jwtService.parseAndValidate(token);
                    String uid = claims.get("uid", String.class);
                    String plan = claims.get("plan", String.class);
                    if (uid != null) {
                        return new IdentityContext(uid, "jwt_session", plan != null ? plan : "ENTERPRISE");
                    }
                } catch (Exception ignored) {
                    // Fall through to anonymous identity
                }
            }
        }

        return new IdentityContext("anonymous", "none", "FREE");
    }

    private String extractClientIp(HttpServletRequest request) {
        String fwd = request.getHeader("X-Forwarded-For");
        if (fwd != null && !fwd.isBlank()) {
            return fwd.split(",")[0].trim();
        }
        return request.getRemoteAddr() != null ? request.getRemoteAddr() : "127.0.0.1";
    }

    private String mapServiceSlug(String endpoint) {
        if (endpoint.contains("auth")) return "auth-service";
        if (endpoint.contains("analytics")) return "analytics-service";
        if (endpoint.contains("user")) return "user-service";
        return "api-gateway";
    }

    private record IdentityContext(String userCode, String apiKeyPrefix, String planCode) {}
}
