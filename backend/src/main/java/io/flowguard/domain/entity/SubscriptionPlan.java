package io.flowguard.domain.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "subscription_plans")
public class SubscriptionPlan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 32)
    private String code;

    @Column(nullable = false, length = 64)
    private String name;

    @Column(name = "max_requests_per_minute", nullable = false)
    private Integer maxRequestsPerMinute;

    @Column(name = "burst_capacity", nullable = false)
    private Integer burstCapacity;

    @Column(name = "monthly_quota", nullable = false)
    private Long monthlyQuota;

    @Column(name = "price_monthly_usd", nullable = false)
    private Integer priceMonthlyUsd;

    @Column(nullable = false, length = 500)
    private String description;

    public Long getId() { return id; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Integer getMaxRequestsPerMinute() { return maxRequestsPerMinute; }
    public void setMaxRequestsPerMinute(Integer maxRequestsPerMinute) { this.maxRequestsPerMinute = maxRequestsPerMinute; }
    public Integer getBurstCapacity() { return burstCapacity; }
    public void setBurstCapacity(Integer burstCapacity) { this.burstCapacity = burstCapacity; }
    public Long getMonthlyQuota() { return monthlyQuota; }
    public void setMonthlyQuota(Long monthlyQuota) { this.monthlyQuota = monthlyQuota; }
    public Integer getPriceMonthlyUsd() { return priceMonthlyUsd; }
    public void setPriceMonthlyUsd(Integer priceMonthlyUsd) { this.priceMonthlyUsd = priceMonthlyUsd; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
}
