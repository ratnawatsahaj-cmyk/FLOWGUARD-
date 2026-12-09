package io.flowguard.service;

import io.flowguard.domain.entity.AuditLog;
import io.flowguard.dto.GeminiAuditSettingsDtos.AuditLogDto;
import io.flowguard.dto.GeminiAuditSettingsDtos.AuditPageDto;
import io.flowguard.repository.AuditLogRepository;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditLogService {

    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneOffset.UTC);

    private final AuditLogRepository auditLogRepository;

    public AuditLogService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional
    public void record(
            String actorEmail,
            String action,
            AuditLog.AuditCategory category,
            String resource,
            String ipAddress,
            AuditLog.AuditStatus status,
            String metadata) {
        AuditLog entry = new AuditLog();
        entry.setAuditCode("aud-" + UUID.randomUUID().toString().substring(0, 8));
        entry.setActorEmail(actorEmail == null || actorEmail.isBlank() ? "system@flowguard.io" : actorEmail);
        entry.setAction(action);
        entry.setCategory(category);
        entry.setResource(resource);
        entry.setIpAddress(ipAddress == null || ipAddress.isBlank() ? "127.0.0.1" : ipAddress);
        entry.setStatus(status);
        entry.setMetadataText(metadata);
        auditLogRepository.save(entry);
    }

    @Transactional(readOnly = true)
    public AuditPageDto list(String categoryStr, String search, int page, int size) {
        AuditLog.AuditCategory category = parseCategory(categoryStr);
        String q = (search == null || search.isBlank()) ? null : search.trim();
        int safePage = Math.max(0, page);
        int safeSize = Math.min(50, Math.max(1, size));

        Page<AuditLog> result = auditLogRepository.searchAuditLogs(category, q, PageRequest.of(safePage, safeSize));
        List<AuditLogDto> items = result.getContent().stream().map(this::toDto).toList();
        return new AuditPageDto(items, result.getTotalElements(), safePage + 1, Math.max(1, result.getTotalPages()));
    }

    public AuditLogDto toDto(AuditLog log) {
        String categoryLabel = switch (log.getCategory()) {
            case POLICY -> "Policy";
            case API_KEY -> "API Key";
            case AI -> "AI";
            case INCIDENT -> "Incident";
            case AUTH -> "Auth";
            case USER -> "User";
            case SETTINGS -> "Settings";
        };
        return new AuditLogDto(
                log.getAuditCode(),
                TS_FMT.format(log.getOccurredAt()),
                log.getActorEmail(),
                log.getAction(),
                categoryLabel,
                log.getResource(),
                log.getIpAddress(),
                log.getStatus() == AuditLog.AuditStatus.SUCCESS ? "Success" : "Failed"
        );
    }

    private AuditLog.AuditCategory parseCategory(String raw) {
        if (raw == null || raw.isBlank()) return null;
        return switch (raw.trim().toLowerCase()) {
            case "policy" -> AuditLog.AuditCategory.POLICY;
            case "api key", "api_key", "apikey" -> AuditLog.AuditCategory.API_KEY;
            case "ai" -> AuditLog.AuditCategory.AI;
            case "incident" -> AuditLog.AuditCategory.INCIDENT;
            case "auth" -> AuditLog.AuditCategory.AUTH;
            case "user" -> AuditLog.AuditCategory.USER;
            case "settings" -> AuditLog.AuditCategory.SETTINGS;
            default -> null;
        };
    }
}
