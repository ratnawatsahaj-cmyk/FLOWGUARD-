package io.flowguard.service;

import io.flowguard.domain.entity.ApiKey;
import io.flowguard.domain.entity.AppUser;
import io.flowguard.domain.entity.AuditLog;
import io.flowguard.domain.entity.Role;
import io.flowguard.dto.ApiKeyDtos.*;
import io.flowguard.exception.ResourceNotFoundException;
import io.flowguard.repository.ApiKeyRepository;
import io.flowguard.repository.AppUserRepository;
import io.flowguard.security.CryptoHashUtil;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ApiKeyService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneOffset.UTC);

    private final ApiKeyRepository apiKeyRepository;
    private final AppUserRepository userRepository;
    private final AuditLogService auditLogService;

    public ApiKeyService(
            ApiKeyRepository apiKeyRepository,
            AppUserRepository userRepository,
            AuditLogService auditLogService) {
        this.apiKeyRepository = apiKeyRepository;
        this.userRepository = userRepository;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public List<ApiKeyDto> listAll() {
        return apiKeyRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ApiKeyDto> listForActor(String actorEmail) {
        AppUser actor = userRepository.findByEmailIgnoreCase(actorEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Authenticated user not found: " + actorEmail));
        List<ApiKey> rows = actor.getRole() == Role.ADMIN
                ? apiKeyRepository.findAllByOrderByCreatedAtDesc()
                : apiKeyRepository.findByOwnerEmailIgnoreCaseOrderByCreatedAtDesc(actorEmail);
        return rows.stream().map(this::toDto).toList();
    }

    @Transactional
    public CreateApiKeyResponse createKey(CreateApiKeyRequest req, String actorEmail, String clientIp) {
        AppUser owner = resolveOwner(req.userId(), actorEmail);
        String rawSecret = generateRawKey();
        String keyPrefix = rawSecret.substring(0, 12);
        String masked = keyPrefix + "••••••••••••" + rawSecret.substring(rawSecret.length() - 4);

        ApiKey key = new ApiKey();
        key.setKeyCode("key-" + System.currentTimeMillis());
        key.setName(req.name().trim());
        key.setKeyPrefix(keyPrefix);
        key.setMaskedPrefix(masked);
        key.setKeyHash(CryptoHashUtil.sha256Hex(rawSecret));
        key.setOwner(owner);
        key.setPermissions((req.permissions() == null || req.permissions().isBlank())
                ? "read:orders, write:payments"
                : req.permissions().trim());
        key.setStatus(ApiKey.KeyStatus.ACTIVE);
        if (req.expiresInDays() != null && req.expiresInDays() > 0) {
            key.setExpiresAt(Instant.now().plus(req.expiresInDays(), ChronoUnit.DAYS));
        }
        apiKeyRepository.save(key);

        auditLogService.record(actorEmail, "apikey.created", AuditLog.AuditCategory.API_KEY,
                masked + " (" + owner.getUserCode() + ")", clientIp, AuditLog.AuditStatus.SUCCESS, null);

        return new CreateApiKeyResponse(toDto(key), rawSecret);
    }

    @Transactional
    public CreateApiKeyResponse rotateKey(String keyCode, String actorEmail, String clientIp) {
        ApiKey existing = apiKeyRepository.findByKeyCode(keyCode)
                .orElseThrow(() -> new ResourceNotFoundException("API key not found: " + keyCode));

        String rawSecret = generateRawKey();
        String keyPrefix = rawSecret.substring(0, 12);
        String masked = keyPrefix + "••••••••••••" + rawSecret.substring(rawSecret.length() - 4);

        existing.setKeyPrefix(keyPrefix);
        existing.setMaskedPrefix(masked);
        existing.setKeyHash(CryptoHashUtil.sha256Hex(rawSecret));
        existing.setStatus(ApiKey.KeyStatus.ACTIVE);
        existing.setLastUsedAt(Instant.now());
        apiKeyRepository.save(existing);

        auditLogService.record(actorEmail, "apikey.rotated", AuditLog.AuditCategory.API_KEY,
                existing.getName(), clientIp, AuditLog.AuditStatus.SUCCESS, null);

        return new CreateApiKeyResponse(toDto(existing), rawSecret);
    }

    @Transactional
    public ApiKeyDto revokeKey(String keyCode, String actorEmail, String clientIp) {
        ApiKey existing = apiKeyRepository.findByKeyCode(keyCode)
                .orElseThrow(() -> new ResourceNotFoundException("API key not found: " + keyCode));
        existing.setStatus(ApiKey.KeyStatus.REVOKED);
        apiKeyRepository.save(existing);

        auditLogService.record(actorEmail, "apikey.revoked", AuditLog.AuditCategory.API_KEY,
                existing.getMaskedPrefix(), clientIp, AuditLog.AuditStatus.SUCCESS, null);
        return toDto(existing);
    }

    @Transactional(readOnly = true)
    public Optional<ApiKey> authenticateRawKey(String rawSecret) {
        if (rawSecret == null || rawSecret.isBlank()) {
            return Optional.empty();
        }
        String hash = CryptoHashUtil.sha256Hex(rawSecret.trim());
        return apiKeyRepository.findByKeyHash(hash)
                .filter(k -> k.getStatus() == ApiKey.KeyStatus.ACTIVE)
                .filter(k -> k.getExpiresAt() == null || k.getExpiresAt().isAfter(Instant.now()));
    }

    private AppUser resolveOwner(String userCode, String actorEmail) {
        AppUser actor = userRepository.findByEmailIgnoreCase(actorEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Authenticated user not found: " + actorEmail));
        if (userCode != null && !userCode.isBlank()) {
            String trimmed = userCode.trim();
            if (actor.getRole() != Role.ADMIN && !trimmed.equals(actor.getUserCode())) {
                throw new AccessDeniedException("Only administrators can issue API keys for another user.");
            }
            return userRepository.findByUserCode(trimmed)
                    .orElseThrow(() -> new ResourceNotFoundException("Owner user not found: " + userCode));
        }
        return actor;
    }

    private String generateRawKey() {
        return "fg_live_" + CryptoHashUtil.randomToken(28);
    }

    public ApiKeyDto toDto(ApiKey k) {
        String lastUsedLabel = k.getLastUsedAt() == null ? "Never" : DATE_FMT.format(k.getLastUsedAt());
        String statusLabel = switch (k.getStatus()) {
            case ACTIVE -> "Active";
            case REVOKED -> "Revoked";
            case EXPIRED -> "Expired";
        };
        return new ApiKeyDto(
                k.getKeyCode(),
                k.getName(),
                k.getMaskedPrefix(),
                k.getOwner().getUserCode(),
                DATE_FMT.format(k.getCreatedAt()),
                lastUsedLabel,
                k.getPermissions(),
                k.getUsage24h(),
                statusLabel,
                k.getExpiresAt()
        );
    }
}
