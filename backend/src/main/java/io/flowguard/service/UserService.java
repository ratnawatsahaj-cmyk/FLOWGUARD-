package io.flowguard.service;

import io.flowguard.domain.entity.AppUser;
import io.flowguard.domain.entity.AuditLog;
import io.flowguard.domain.entity.Role;
import io.flowguard.domain.entity.SubscriptionPlan;
import io.flowguard.dto.UserPlanDtos.*;
import io.flowguard.exception.BusinessValidationException;
import io.flowguard.exception.ResourceNotFoundException;
import io.flowguard.repository.AppUserRepository;
import io.flowguard.repository.SubscriptionPlanRepository;
import io.flowguard.security.CryptoHashUtil;
import java.util.List;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private final AppUserRepository userRepository;
    private final SubscriptionPlanRepository planRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogService auditLogService;

    public UserService(
            AppUserRepository userRepository,
            SubscriptionPlanRepository planRepository,
            PasswordEncoder passwordEncoder,
            AuditLogService auditLogService) {
        this.userRepository = userRepository;
        this.planRepository = planRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public List<SubscriptionPlanDto> listPlans() {
        return planRepository.findAll().stream()
                .map(p -> new SubscriptionPlanDto(
                        p.getCode(),
                        p.getName(),
                        p.getMaxRequestsPerMinute(),
                        p.getBurstCapacity(),
                        p.getMonthlyQuota(),
                        p.getPriceMonthlyUsd(),
                        p.getDescription()
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ConsumerUserDto> listUsers() {
        return userRepository.findAll().stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional
    public ConsumerUserDto createUser(CreateUserRequest req, String actorEmail, String clientIp) {
        String email = req.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new BusinessValidationException("User already exists with email: " + email);
        }
        SubscriptionPlan plan = planRepository.findByCodeIgnoreCase(req.plan().trim())
                .orElseThrow(() -> new BusinessValidationException("Unknown plan: " + req.plan()));

        String rawPassword = (req.password() == null || req.password().isBlank())
                ? CryptoHashUtil.randomToken(16)
                : req.password();

        AppUser user = new AppUser();
        user.setUserCode("user_" + (413 + userRepository.count()));
        user.setEmail(email);
        user.setFullName((req.fullName() == null || req.fullName().isBlank()) ? email.split("@")[0] : req.fullName().trim());
        user.setPasswordHash(passwordEncoder.encode(rawPassword));
        user.setRole(Role.USER);
        user.setPlan(plan);
        user.setAccountStatus(AppUser.AccountStatus.ACTIVE);
        userRepository.save(user);

        auditLogService.record(actorEmail, "consumer.created", AuditLog.AuditCategory.USER,
                user.getUserCode() + " (" + plan.getName() + ")", clientIp, AuditLog.AuditStatus.SUCCESS, null);
        return toDto(user);
    }

    @Transactional
    public ConsumerUserDto updateStatus(String userCode, String statusStr, String actorEmail, String clientIp) {
        AppUser user = userRepository.findByUserCode(userCode)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userCode));
        AppUser.AccountStatus nextStatus;
        try {
            nextStatus = AppUser.AccountStatus.valueOf(statusStr.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BusinessValidationException("Invalid account status: " + statusStr);
        }
        user.setAccountStatus(nextStatus);
        userRepository.save(user);

        auditLogService.record(actorEmail, "consumer.status_updated", AuditLog.AuditCategory.USER,
                userCode + " -> " + nextStatus, clientIp, AuditLog.AuditStatus.SUCCESS, null);
        return toDto(user);
    }

    @Transactional
    public ConsumerUserDto updatePlan(String userCode, String planCode, String actorEmail, String clientIp) {
        AppUser user = userRepository.findByUserCode(userCode)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userCode));
        SubscriptionPlan plan = planRepository.findByCodeIgnoreCase(planCode.trim())
                .orElseThrow(() -> new BusinessValidationException("Unknown plan: " + planCode));
        user.setPlan(plan);
        userRepository.save(user);

        auditLogService.record(actorEmail, "consumer.plan_updated", AuditLog.AuditCategory.USER,
                userCode + " -> " + plan.getName(), clientIp, AuditLog.AuditStatus.SUCCESS, null);
        return toDto(user);
    }

    public ConsumerUserDto toDto(AppUser user) {
        String rateLimitLabel = String.format("%,d req/min", user.getPlan().getMaxRequestsPerMinute());
        String statusLabel = switch (user.getAccountStatus()) {
            case ACTIVE -> "Active";
            case THROTTLED -> "Throttled";
            case SUSPENDED -> "Suspended";
        };
        String roleLabel = user.getRole() == Role.ADMIN ? "Admin" : "Consumer";
        return new ConsumerUserDto(
                user.getUserCode(),
                user.getEmail(),
                user.getFullName(),
                user.getPlan().getName(),
                user.getUsage24h(),
                rateLimitLabel,
                roleLabel,
                statusLabel
        );
    }
}
