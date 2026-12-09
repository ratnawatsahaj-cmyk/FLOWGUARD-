package io.flowguard.service;

import io.flowguard.domain.entity.AuditLog;
import io.flowguard.domain.entity.WorkspaceSetting;
import io.flowguard.dto.GeminiAuditSettingsDtos.WorkspaceSettingsDto;
import io.flowguard.repository.WorkspaceSettingRepository;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SettingsService {

    private final WorkspaceSettingRepository settingRepository;
    private final AuditLogService auditLogService;

    public SettingsService(WorkspaceSettingRepository settingRepository, AuditLogService auditLogService) {
        this.settingRepository = settingRepository;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public WorkspaceSettingsDto getSettings() {
        WorkspaceSetting s = settingRepository.findAll().stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("Workspace settings row missing"));
        return toDto(s);
    }

    @Transactional
    public WorkspaceSettingsDto updateSettings(WorkspaceSettingsDto dto, String actorEmail, String clientIp) {
        WorkspaceSetting s = settingRepository.findAll().stream().findFirst()
                .orElseGet(WorkspaceSetting::new);
        s.setPlatformName(dto.platformName());
        s.setTimezone(dto.timezone());
        s.setOrgSlug(dto.orgSlug());
        s.setEnforceHardwareMfa(dto.enforceHardwareMfa());
        s.setMaskSecrets(true);
        s.setPagerDutyWebhook(dto.pagerDutyWebhook());
        s.setSlackAlerts(dto.slackAlerts());
        s.setRedisSyncIntervalMs(Math.max(50, dto.redisSyncIntervalMs()));
        s.setRequireAdminApprovalForAi(true);
        s.setAnomalySensitivity(Math.min(100, Math.max(1, dto.anomalySensitivity())));
        s.setUpdatedAt(Instant.now());
        settingRepository.save(s);

        auditLogService.record(actorEmail, "settings.updated", AuditLog.AuditCategory.SETTINGS,
                s.getOrgSlug(), clientIp, AuditLog.AuditStatus.SUCCESS,
                "Anomaly sensitivity=" + s.getAnomalySensitivity() + "%");
        return toDto(s);
    }

    private WorkspaceSettingsDto toDto(WorkspaceSetting s) {
        return new WorkspaceSettingsDto(
                s.getPlatformName(),
                s.getTimezone(),
                s.getOrgSlug(),
                s.isEnforceHardwareMfa(),
                s.isMaskSecrets(),
                s.isPagerDutyWebhook(),
                s.isSlackAlerts(),
                s.getRedisSyncIntervalMs(),
                s.isRequireAdminApprovalForAi(),
                s.getAnomalySensitivity()
        );
    }
}
