package io.flowguard.domain.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "registered_services")
public class RegisteredService {

    public enum ServiceStatus {
        HEALTHY, DEGRADED, CRITICAL
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String slug;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(name = "base_url", nullable = false, length = 255)
    private String baseUrl;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private ServiceStatus status = ServiceStatus.HEALTHY;

    @Column(name = "cpu_percent", nullable = false)
    private Integer cpuPercent = 20;

    @Column(name = "memory_percent", nullable = false)
    private Integer memoryPercent = 40;

    @Column(nullable = false)
    private Integer rps = 0;

    @Column(name = "avg_latency_ms", nullable = false)
    private Double avgLatencyMs = 15.0;

    @Column(name = "error_rate_percent", nullable = false)
    private Double errorRatePercent = 0.0;

    @Column(nullable = false)
    private Integer pods = 2;

    @Column(nullable = false, length = 32)
    private String environment = "Production";

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public Long getId() { return id; }
    public String getSlug() { return slug; }
    public void setSlug(String slug) { this.slug = slug; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
    public ServiceStatus getStatus() { return status; }
    public void setStatus(ServiceStatus status) { this.status = status; }
    public Integer getCpuPercent() { return cpuPercent; }
    public void setCpuPercent(Integer cpuPercent) { this.cpuPercent = cpuPercent; }
    public Integer getMemoryPercent() { return memoryPercent; }
    public void setMemoryPercent(Integer memoryPercent) { this.memoryPercent = memoryPercent; }
    public Integer getRps() { return rps; }
    public void setRps(Integer rps) { this.rps = rps; }
    public Double getAvgLatencyMs() { return avgLatencyMs; }
    public void setAvgLatencyMs(Double avgLatencyMs) { this.avgLatencyMs = avgLatencyMs; }
    public Double getErrorRatePercent() { return errorRatePercent; }
    public void setErrorRatePercent(Double errorRatePercent) { this.errorRatePercent = errorRatePercent; }
    public Integer getPods() { return pods; }
    public void setPods(Integer pods) { this.pods = pods; }
    public String getEnvironment() { return environment; }
    public void setEnvironment(String environment) { this.environment = environment; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
