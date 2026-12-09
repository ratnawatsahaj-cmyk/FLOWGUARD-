package io.flowguard.domain.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "analytics_buckets")
public class AnalyticsBucket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "bucket_start", nullable = false)
    private Instant bucketStart;

    @Column(nullable = false, length = 16)
    private String granularity = "MINUTE";

    @Column(nullable = false, length = 32)
    private String environment = "Production";

    @Column(nullable = false, length = 200)
    private String endpoint;

    @Column(name = "plan_code", nullable = false, length = 32)
    private String planCode = "PRO";

    @Column(name = "total_requests", nullable = false)
    private Long totalRequests = 0L;

    @Column(name = "allowed_requests", nullable = false)
    private Long allowedRequests = 0L;

    @Column(name = "blocked_requests", nullable = false)
    private Long blockedRequests = 0L;

    @Column(name = "error_requests", nullable = false)
    private Long errorRequests = 0L;

    @Column(name = "total_latency_ms", nullable = false)
    private Long totalLatencyMs = 0L;

    @Column(name = "max_latency_ms", nullable = false)
    private Long maxLatencyMs = 0L;

    public Long getId() { return id; }
    public Instant getBucketStart() { return bucketStart; }
    public void setBucketStart(Instant bucketStart) { this.bucketStart = bucketStart; }
    public String getGranularity() { return granularity; }
    public void setGranularity(String granularity) { this.granularity = granularity; }
    public String getEnvironment() { return environment; }
    public void setEnvironment(String environment) { this.environment = environment; }
    public String getEndpoint() { return endpoint; }
    public void setEndpoint(String endpoint) { this.endpoint = endpoint; }
    public String getPlanCode() { return planCode; }
    public void setPlanCode(String planCode) { this.planCode = planCode; }
    public Long getTotalRequests() { return totalRequests; }
    public void setTotalRequests(Long totalRequests) { this.totalRequests = totalRequests; }
    public Long getAllowedRequests() { return allowedRequests; }
    public void setAllowedRequests(Long allowedRequests) { this.allowedRequests = allowedRequests; }
    public Long getBlockedRequests() { return blockedRequests; }
    public void setBlockedRequests(Long blockedRequests) { this.blockedRequests = blockedRequests; }
    public Long getErrorRequests() { return errorRequests; }
    public void setErrorRequests(Long errorRequests) { this.errorRequests = errorRequests; }
    public Long getTotalLatencyMs() { return totalLatencyMs; }
    public void setTotalLatencyMs(Long totalLatencyMs) { this.totalLatencyMs = totalLatencyMs; }
    public Long getMaxLatencyMs() { return maxLatencyMs; }
    public void setMaxLatencyMs(Long maxLatencyMs) { this.maxLatencyMs = maxLatencyMs; }
}
