package io.flowguard.config;

import io.flowguard.domain.entity.*;
import io.flowguard.repository.*;
import io.flowguard.security.CryptoHashUtil;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class DemoDataInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataInitializer.class);

    private final AppUserRepository userRepository;
    private final SubscriptionPlanRepository planRepository;
    private final ApiKeyRepository apiKeyRepository;
    private final TrafficEventRepository trafficRepository;
    private final AnalyticsBucketRepository bucketRepository;
    private final AuditLogRepository auditLogRepository;
    private final PasswordEncoder passwordEncoder;
    private final FlowguardProperties properties;

    public DemoDataInitializer(
            AppUserRepository userRepository,
            SubscriptionPlanRepository planRepository,
            ApiKeyRepository apiKeyRepository,
            TrafficEventRepository trafficRepository,
            AnalyticsBucketRepository bucketRepository,
            AuditLogRepository auditLogRepository,
            PasswordEncoder passwordEncoder,
            FlowguardProperties properties) {
        this.userRepository = userRepository;
        this.planRepository = planRepository;
        this.apiKeyRepository = apiKeyRepository;
        this.trafficRepository = trafficRepository;
        this.bucketRepository = bucketRepository;
        this.auditLogRepository = auditLogRepository;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (!properties.getDemo().isEnabled()) {
            return;
        }

        SubscriptionPlan free = planRepository.findByCodeIgnoreCase("FREE").orElseThrow();
        SubscriptionPlan pro = planRepository.findByCodeIgnoreCase("PRO").orElseThrow();
        SubscriptionPlan enterprise = planRepository.findByCodeIgnoreCase("ENTERPRISE").orElseThrow();

        AppUser admin = ensureUser(
                "user_admin",
                properties.getDemo().getAdminEmail(),
                "Alex Rivera",
                properties.getDemo().getAdminPassword(),
                Role.ADMIN,
                enterprise,
                AppUser.AccountStatus.ACTIVE,
                4200L
        );

        AppUser user102 = ensureUser(
                "user_102",
                properties.getDemo().getUserEmail(),
                "FinTech Alpha Ops",
                properties.getDemo().getUserPassword(),
                Role.USER,
                pro,
                AppUser.AccountStatus.THROTTLED,
                1420L
        );

        AppUser user204 = ensureUser(
                "user_204",
                "platform@acme-cloud.com",
                "Acme Cloud Platform",
                properties.getDemo().getUserPassword(),
                Role.ADMIN,
                enterprise,
                AppUser.AccountStatus.ACTIVE,
                980L
        );

        ensureUser(
                "user_305",
                "sre@nexus-commerce.dev",
                "Nexus Commerce SRE",
                properties.getDemo().getUserPassword(),
                Role.USER,
                enterprise,
                AppUser.AccountStatus.ACTIVE,
                640L
        );

        ensureUser(
                "user_412",
                "dev.trial@sandbox.org",
                "Sandbox Trial Dev",
                properties.getDemo().getUserPassword(),
                Role.USER,
                free,
                AppUser.AccountStatus.ACTIVE,
                310L
        );

        if (apiKeyRepository.count() == 0) {
            seedApiKey("key-1", "Payments Prod Key", "fg_live_99a1", "fg_live_99a1••••••••••••7f2c",
                    "fg_live_demo_payments_99a17f2c", user102, "read:orders, write:payments", 1420L);
            seedApiKey("key-2", "Enterprise Gateway Key", "fg_live_44b2", "fg_live_44b2••••••••••••91e0",
                    "fg_live_demo_gateway_44b291e0", user204, "admin:all", 980L);
        }

        if (trafficRepository.count() == 0) {
            seedInitialTraffic();
        }

        if (auditLogRepository.count() == 0) {
            AuditLog a1 = new AuditLog();
            a1.setAuditCode("aud-seed-1");
            a1.setActorEmail(admin.getEmail());
            a1.setAction("policy.initialized");
            a1.setCategory(AuditLog.AuditCategory.POLICY);
            a1.setResource("Payment API Burst Guard");
            a1.setIpAddress("10.24.18.92");
            a1.setStatus(AuditLog.AuditStatus.SUCCESS);
            auditLogRepository.save(a1);
        }

        log.info("FLOWGUARD demo seed verified (admin={})", admin.getEmail());
    }

    private AppUser ensureUser(
            String userCode,
            String email,
            String fullName,
            String rawPassword,
            Role role,
            SubscriptionPlan plan,
            AppUser.AccountStatus status,
            long usage24h) {
        return userRepository.findByEmailIgnoreCase(email).orElseGet(() -> {
            AppUser u = new AppUser();
            u.setUserCode(userCode);
            u.setEmail(email);
            u.setFullName(fullName);
            u.setPasswordHash(passwordEncoder.encode(rawPassword));
            u.setRole(role);
            u.setPlan(plan);
            u.setAccountStatus(status);
            u.setUsage24h(usage24h);
            return userRepository.save(u);
        });
    }

    private void seedApiKey(
            String keyCode, String name, String prefix, String masked, String devRawSecret,
            AppUser owner, String permissions, long usage) {
        ApiKey key = new ApiKey();
        key.setKeyCode(keyCode);
        key.setName(name);
        key.setKeyPrefix(prefix);
        key.setMaskedPrefix(masked);
        key.setKeyHash(CryptoHashUtil.sha256Hex(devRawSecret));
        key.setOwner(owner);
        key.setPermissions(permissions);
        key.setUsage24h(usage);
        key.setStatus(ApiKey.KeyStatus.ACTIVE);
        key.setLastUsedAt(Instant.now().minus(3, ChronoUnit.MINUTES));
        apiKeyRepository.save(key);
    }

    private void seedInitialTraffic() {
        String[] endpoints = {"/api/v1/products", "/api/v1/orders", "/api/v1/payments", "/api/v1/auth/login", "/api/v1/users"};
        String[] users = {"user_204", "user_305", "user_102", "user_412", "user_204"};
        String[] plans = {"ENTERPRISE", "ENTERPRISE", "PRO", "FREE", "ENTERPRISE"};

        Instant now = Instant.now();
        for (int i = 0; i < 24; i++) {
            int idx = i % endpoints.length;
            Instant ts = now.minus(24 - i, ChronoUnit.MINUTES);
            boolean blocked = (i % 6 == 2);
            int status = blocked ? 429 : (i == 17 ? 502 : 200);
            long latency = blocked ? 8L : (i == 17 ? 284L : 18L + (i % 5) * 7L);

            TrafficEventEntity evt = new TrafficEventEntity();
            evt.setRequestId("seed-req-" + i);
            evt.setCorrelationId("fg-seed-" + i);
            evt.setUserCode(users[idx]);
            evt.setApiKeyPrefix(idx == 2 ? "fg_live_99a1" : "fg_live_44b2");
            evt.setHttpMethod(idx == 2 || idx == 3 ? "POST" : "GET");
            evt.setEndpoint(endpoints[idx]);
            evt.setHttpStatus(status);
            evt.setStatusText(blocked ? "429 Rate Limited" : (status == 502 ? "502 Bad Gateway" : "200 OK"));
            evt.setLatencyMs(latency);
            evt.setDecision(blocked ? TrafficEventEntity.Decision.BLOCKED : TrafficEventEntity.Decision.ALLOWED);
            evt.setAlgorithm("TOKEN_BUCKET");
            evt.setPolicyCode("pol-1");
            evt.setServiceSlug(idx == 3 ? "auth-service" : "api-gateway");
            evt.setClientIp("198.51.100." + (10 + i));
            evt.setRegion(i % 2 == 0 ? "us-east-1" : "eu-central-1");
            evt.setEnvironment("Production");
            evt.setSimulated(true);
            evt.setOccurredAt(ts);
            trafficRepository.save(evt);

            Instant minute = ts.truncatedTo(ChronoUnit.MINUTES);
            AnalyticsBucket bucket = bucketRepository
                    .findByBucketStartAndGranularityAndEnvironmentAndEndpointAndPlanCode(
                            minute, "MINUTE", "Production", endpoints[idx], plans[idx])
                    .orElseGet(() -> {
                        AnalyticsBucket b = new AnalyticsBucket();
                        b.setBucketStart(minute);
                        b.setGranularity("MINUTE");
                        b.setEnvironment("Production");
                        b.setEndpoint(endpoints[idx]);
                        b.setPlanCode(plans[idx]);
                        return b;
                    });
            bucket.setTotalRequests(bucket.getTotalRequests() + 1);
            if (blocked) bucket.setBlockedRequests(bucket.getBlockedRequests() + 1);
            else bucket.setAllowedRequests(bucket.getAllowedRequests() + 1);
            if (status >= 500) bucket.setErrorRequests(bucket.getErrorRequests() + 1);
            bucket.setTotalLatencyMs(bucket.getTotalLatencyMs() + latency);
            bucket.setMaxLatencyMs(Math.max(bucket.getMaxLatencyMs(), latency));
            bucketRepository.save(bucket);
        }
    }
}
