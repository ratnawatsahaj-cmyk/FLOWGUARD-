package io.flowguard.domain.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "rate_limit_policies")
public class RateLimitPolicy {

    public enum ScopeType {
        ENDPOINT, USER, IP, PLAN
    }

    public enum Algorithm {
        TOKEN_BUCKET, SLIDING_WINDOW, FIXED_WINDOW, LEAKY_BUCKET
    }

    public enum PolicyStatus {
        ACTIVE, SHADOW, PAUSED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "policy_code", nullable = false, unique = true, length = 64)
    private String policyCode;

    @Column(nullable = false, length = 160)
    private String name;

    @Column(nullable = false, length = 600)
    private String description;

    @Column(name = "endpoint_pattern", nullable = false, length = 200)
    private String endpointPattern;

    @Enumerated(EnumType.STRING)
    @Column(name = "scope_type", nullable = false, length = 32)
    private ScopeType scopeType;

    @Column(name = "scope_label", nullable = false, length = 40)
    private String scopeLabel;

    @Column(name = "user_or_key_scope", nullable = false, length = 120)
    private String userOrKeyScope;

    @Column(name = "ip_cidr", nullable = false, length = 64)
    private String ipCidr = "0.0.0.0/0 (All)";

    @Column(name = "plan_scope", nullable = false, length = 64)
    private String planScope = "All Plans";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private Algorithm algorithm;

    @Column(name = "max_requests", nullable = false)
    private Integer maxRequests;

    @Column(name = "window_seconds", nullable = false)
    private Integer windowSeconds;

    @Column(name = "time_window_label", nullable = false, length = 32)
    private String timeWindowLabel;

    @Column(name = "burst_capacity", nullable = false)
    private Integer burstCapacity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private PolicyStatus status = PolicyStatus.ACTIVE;

    @Column(nullable = false, length = 32)
    private String environment = "Production";

    @Column(name = "utilization_percent", nullable = false)
    private Integer utilizationPercent = 0;

    @Column(name = "blocked_24h", nullable = false)
    private Long blocked24h = 0L;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @PreUpdate
    void touch() {
        this.updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getPolicyCode() { return policyCode; }
    public void setPolicyCode(String policyCode) { this.policyCode = policyCode; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getEndpointPattern() { return endpointPattern; }
    public void setEndpointPattern(String endpointPattern) { this.endpointPattern = endpointPattern; }
    public ScopeType getScopeType() { return scopeType; }
    public void setScopeType(ScopeType scopeType) { this.scopeType = scopeType; }
    public String getScopeLabel() { return scopeLabel; }
    public void setScopeLabel(String scopeLabel) { this.scopeLabel = scopeLabel; }
    public String getUserOrKeyScope() { return userOrKeyScope; }
    public void setUserOrKeyScope(String userOrKeyScope) { this.userOrKeyScope = userOrKeyScope; }
    public String getIpCidr() { return ipCidr; }
    public void setIpCidr(String ipCidr) { this.ipCidr = ipCidr; }
    public String getPlanScope() { return planScope; }
    public void setPlanScope(String planScope) { this.planScope = planScope; }
    public Algorithm getAlgorithm() { return algorithm; }
    public void setAlgorithm(Algorithm algorithm) { this.algorithm = algorithm; }
    public Integer getMaxRequests() { return maxRequests; }
    public void setMaxRequests(Integer maxRequests) { this.maxRequests = maxRequests; }
    public Integer getWindowSeconds() { return windowSeconds; }
    public void setWindowSeconds(Integer windowSeconds) { this.windowSeconds = windowSeconds; }
    public String getTimeWindowLabel() { return timeWindowLabel; }
    public void setTimeWindowLabel(String timeWindowLabel) { this.timeWindowLabel = timeWindowLabel; }
    public Integer getBurstCapacity() { return burstCapacity; }
    public void setBurstCapacity(Integer burstCapacity) { this.burstCapacity = burstCapacity; }
    public PolicyStatus getStatus() { return status; }
    public void setStatus(PolicyStatus status) { this.status = status; }
    public String getEnvironment() { return environment; }
    public void setEnvironment(String environment) { this.environment = environment; }
    public Integer getUtilizationPercent() { return utilizationPercent; }
    public void setUtilizationPercent(Integer utilizationPercent) { this.utilizationPercent = utilizationPercent; }
    public Long getBlocked24h() { return blocked24h; }
    public void setBlocked24h(Long blocked24h) { this.blocked24h = blocked24h; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
