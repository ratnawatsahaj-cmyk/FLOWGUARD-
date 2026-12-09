package io.flowguard.service;

import io.flowguard.domain.entity.AuditLog;
import io.flowguard.domain.entity.RateLimitPolicy;
import io.flowguard.dto.PolicyDtos.PolicyDto;
import io.flowguard.dto.PolicyDtos.SavePolicyRequest;
import io.flowguard.exception.BusinessValidationException;
import io.flowguard.exception.ResourceNotFoundException;
import io.flowguard.repository.RateLimitPolicyRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PolicyService {

    private final RateLimitPolicyRepository policyRepository;
    private final AuditLogService auditLogService;

    public PolicyService(RateLimitPolicyRepository policyRepository, AuditLogService auditLogService) {
        this.policyRepository = policyRepository;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public List<PolicyDto> listPolicies(String environment) {
        List<RateLimitPolicy> list = (environment == null || environment.isBlank())
                ? policyRepository.findAllByOrderByIdDesc()
                : policyRepository.findByEnvironmentOrderByIdAsc(environment);
        return list.stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public PolicyDto getPolicy(String policyCode) {
        return policyRepository.findByPolicyCode(policyCode)
                .map(this::toDto)
                .orElseThrow(() -> new ResourceNotFoundException("Policy not found: " + policyCode));
    }

    @Transactional
    public PolicyDto createPolicy(SavePolicyRequest req, String actorEmail, String clientIp) {
        RateLimitPolicy policy = new RateLimitPolicy();
        policy.setPolicyCode("pol-" + (policyRepository.count() + 1) + "-" + Long.toHexString(System.currentTimeMillis()).substring(6));
        applyFields(policy, req);
        policyRepository.save(policy);
        auditLogService.record(actorEmail, "policy.created", AuditLog.AuditCategory.POLICY,
                policy.getName(), clientIp, AuditLog.AuditStatus.SUCCESS,
                policy.getAlgorithm() + " " + policy.getMaxRequests() + "/" + policy.getTimeWindowLabel());
        return toDto(policy);
    }

    @Transactional
    public PolicyDto updatePolicy(String policyCode, SavePolicyRequest req, String actorEmail, String clientIp) {
        RateLimitPolicy policy = policyRepository.findByPolicyCode(policyCode)
                .orElseThrow(() -> new ResourceNotFoundException("Policy not found: " + policyCode));
        applyFields(policy, req);
        policyRepository.save(policy);
        auditLogService.record(actorEmail, "policy.updated", AuditLog.AuditCategory.POLICY,
                policy.getName(), clientIp, AuditLog.AuditStatus.SUCCESS,
                policy.getAlgorithm() + " " + policy.getMaxRequests() + "/" + policy.getTimeWindowLabel());
        return toDto(policy);
    }

    @Transactional
    public PolicyDto toggleStatus(String policyCode, String actorEmail, String clientIp) {
        RateLimitPolicy policy = policyRepository.findByPolicyCode(policyCode)
                .orElseThrow(() -> new ResourceNotFoundException("Policy not found: " + policyCode));
        RateLimitPolicy.PolicyStatus next = policy.getStatus() == RateLimitPolicy.PolicyStatus.ACTIVE
                ? RateLimitPolicy.PolicyStatus.PAUSED
                : RateLimitPolicy.PolicyStatus.ACTIVE;
        policy.setStatus(next);
        policyRepository.save(policy);

        String action = next == RateLimitPolicy.PolicyStatus.ACTIVE ? "policy.resumed" : "policy.paused";
        auditLogService.record(actorEmail, action, AuditLog.AuditCategory.POLICY,
                policy.getName(), clientIp, AuditLog.AuditStatus.SUCCESS, null);
        return toDto(policy);
    }

    @Transactional
    public void deletePolicy(String policyCode, String actorEmail, String clientIp) {
        RateLimitPolicy policy = policyRepository.findByPolicyCode(policyCode)
                .orElseThrow(() -> new ResourceNotFoundException("Policy not found: " + policyCode));
        String name = policy.getName();
        policyRepository.delete(policy);
        auditLogService.record(actorEmail, "policy.deleted", AuditLog.AuditCategory.POLICY,
                name, clientIp, AuditLog.AuditStatus.SUCCESS, null);
    }

    private void applyFields(RateLimitPolicy policy, SavePolicyRequest req) {
        policy.setName(req.name().trim());
        policy.setDescription(req.description() == null ? "" : req.description().trim());
        policy.setEndpointPattern(req.endpoint().trim());
        policy.setScopeType(parseScope(req.scopeType()));
        policy.setScopeLabel(req.scopeLabel() != null && !req.scopeLabel().isBlank()
                ? req.scopeLabel().trim()
                : defaultScopeLabel(policy.getScopeType()));
        policy.setUserOrKeyScope(req.userOrKeyScope().trim());
        policy.setIpCidr(req.ipCidr() == null || req.ipCidr().isBlank() ? "0.0.0.0/0 (All)" : req.ipCidr().trim());
        policy.setPlanScope(req.planScope() == null || req.planScope().isBlank() ? "All Plans" : req.planScope().trim());
        policy.setAlgorithm(parseAlgorithm(req.algorithm()));
        policy.setMaxRequests(req.maxRequests());
        policy.setTimeWindowLabel(req.timeWindow().trim());
        policy.setWindowSeconds(parseWindowSeconds(req.timeWindow()));
        policy.setBurstCapacity(req.burstCapacity());
        policy.setStatus(parseStatus(req.status()));
        if (req.environment() != null && !req.environment().isBlank()) {
            policy.setEnvironment(req.environment().trim());
        }
    }

    public PolicyDto toDto(RateLimitPolicy p) {
        return new PolicyDto(
                p.getPolicyCode(),
                p.getName(),
                p.getDescription(),
                p.getEndpointPattern(),
                p.getScopeType().name().toLowerCase(),
                p.getScopeLabel(),
                p.getUserOrKeyScope(),
                p.getIpCidr(),
                p.getPlanScope(),
                formatAlgorithm(p.getAlgorithm()),
                p.getMaxRequests(),
                p.getTimeWindowLabel(),
                p.getWindowSeconds(),
                p.getBurstCapacity(),
                p.getUtilizationPercent(),
                p.getBlocked24h(),
                formatStatus(p.getStatus()),
                p.getEnvironment()
        );
    }

    private RateLimitPolicy.ScopeType parseScope(String raw) {
        return switch (raw.trim().toLowerCase()) {
            case "ip" -> RateLimitPolicy.ScopeType.IP;
            case "user" -> RateLimitPolicy.ScopeType.USER;
            case "plan", "subscription" -> RateLimitPolicy.ScopeType.PLAN;
            default -> RateLimitPolicy.ScopeType.ENDPOINT;
        };
    }

    private String defaultScopeLabel(RateLimitPolicy.ScopeType type) {
        return switch (type) {
            case IP -> "IP";
            case USER -> "User";
            case PLAN -> "Subscription";
            case ENDPOINT -> "Endpoint";
        };
    }

    private RateLimitPolicy.Algorithm parseAlgorithm(String raw) {
        return switch (raw.trim().toLowerCase().replace("_", " ")) {
            case "token bucket" -> RateLimitPolicy.Algorithm.TOKEN_BUCKET;
            case "sliding window" -> RateLimitPolicy.Algorithm.SLIDING_WINDOW;
            case "fixed window" -> RateLimitPolicy.Algorithm.FIXED_WINDOW;
            case "leaky bucket" -> RateLimitPolicy.Algorithm.LEAKY_BUCKET;
            default -> throw new BusinessValidationException("Unsupported rate-limit algorithm: " + raw);
        };
    }

    private int parseWindowSeconds(String raw) {
        return switch (raw.trim().toLowerCase()) {
            case "1 second", "1s" -> 1;
            case "1 hour", "1h" -> 3600;
            default -> 60;
        };
    }

    private RateLimitPolicy.PolicyStatus parseStatus(String raw) {
        String normalized = raw.trim().toLowerCase();
        if (normalized.contains("paused")) return RateLimitPolicy.PolicyStatus.PAUSED;
        if (normalized.contains("shadow")) return RateLimitPolicy.PolicyStatus.SHADOW;
        return RateLimitPolicy.PolicyStatus.ACTIVE;
    }

    private String formatAlgorithm(RateLimitPolicy.Algorithm algo) {
        return switch (algo) {
            case TOKEN_BUCKET -> "Token Bucket";
            case SLIDING_WINDOW -> "Sliding Window";
            case FIXED_WINDOW -> "Fixed Window";
            case LEAKY_BUCKET -> "Leaky Bucket";
        };
    }

    private String formatStatus(RateLimitPolicy.PolicyStatus status) {
        return switch (status) {
            case ACTIVE -> "Active";
            case SHADOW -> "Shadow";
            case PAUSED -> "Paused";
        };
    }
}
