package io.flowguard.domain.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "workspace_settings")
public class WorkspaceSetting {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "platform_name", nullable = false, length = 160)
    private String platformName;

    @Column(nullable = false, length = 80)
    private String timezone;

    @Column(name = "org_slug", nullable = false, length = 80)
    private String orgSlug;

    @Column(name = "enforce_hardware_mfa", nullable = false)
    private boolean enforceHardwareMfa = true;

    @Column(name = "mask_secrets", nullable = false)
    private boolean maskSecrets = true;

    @Column(name = "pager_duty_webhook", nullable = false)
    private boolean pagerDutyWebhook = true;

    @Column(name = "slack_alerts", nullable = false)
    private boolean slackAlerts = true;

    @Column(name = "redis_sync_interval_ms", nullable = false)
    private Integer redisSyncIntervalMs = 400;

    @Column(name = "require_admin_approval_for_ai", nullable = false)
    private boolean requireAdminApprovalForAi = true;

    @Column(name = "anomaly_sensitivity", nullable = false)
    private Integer anomalySensitivity = 85;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public Long getId() { return id; }
    public String getPlatformName() { return platformName; }
    public void setPlatformName(String platformName) { this.platformName = platformName; }
    public String getTimezone() { return timezone; }
    public void setTimezone(String timezone) { this.timezone = timezone; }
    public String getOrgSlug() { return orgSlug; }
    public void setOrgSlug(String orgSlug) { this.orgSlug = orgSlug; }
    public boolean isEnforceHardwareMfa() { return enforceHardwareMfa; }
    public void setEnforceHardwareMfa(boolean enforceHardwareMfa) { this.enforceHardwareMfa = enforceHardwareMfa; }
    public boolean isMaskSecrets() { return maskSecrets; }
    public void setMaskSecrets(boolean maskSecrets) { this.maskSecrets = maskSecrets; }
    public boolean isPagerDutyWebhook() { return pagerDutyWebhook; }
    public void setPagerDutyWebhook(boolean pagerDutyWebhook) { this.pagerDutyWebhook = pagerDutyWebhook; }
    public boolean isSlackAlerts() { return slackAlerts; }
    public void setSlackAlerts(boolean slackAlerts) { this.slackAlerts = slackAlerts; }
    public Integer getRedisSyncIntervalMs() { return redisSyncIntervalMs; }
    public void setRedisSyncIntervalMs(Integer redisSyncIntervalMs) { this.redisSyncIntervalMs = redisSyncIntervalMs; }
    public boolean isRequireAdminApprovalForAi() { return requireAdminApprovalForAi; }
    public void setRequireAdminApprovalForAi(boolean requireAdminApprovalForAi) { this.requireAdminApprovalForAi = requireAdminApprovalForAi; }
    public Integer getAnomalySensitivity() { return anomalySensitivity; }
    public void setAnomalySensitivity(Integer anomalySensitivity) { this.anomalySensitivity = anomalySensitivity; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
