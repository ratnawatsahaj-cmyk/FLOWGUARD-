package io.flowguard.service;

import io.flowguard.config.FlowguardProperties;
import io.flowguard.domain.entity.AppUser;
import io.flowguard.domain.entity.AuditLog;
import io.flowguard.domain.entity.RefreshToken;
import io.flowguard.domain.entity.Role;
import io.flowguard.domain.entity.SubscriptionPlan;
import io.flowguard.dto.AuthDtos.*;
import io.flowguard.exception.BusinessValidationException;
import io.flowguard.exception.UnauthorizedException;
import io.flowguard.repository.AppUserRepository;
import io.flowguard.repository.RefreshTokenRepository;
import io.flowguard.repository.SubscriptionPlanRepository;
import io.flowguard.security.CryptoHashUtil;
import io.flowguard.security.JwtService;
import java.time.Instant;
import java.util.Map;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final AppUserRepository userRepository;
    private final SubscriptionPlanRepository planRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final FlowguardProperties properties;
    private final AuditLogService auditLogService;

    public AuthService(
            AppUserRepository userRepository,
            SubscriptionPlanRepository planRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            FlowguardProperties properties,
            AuditLogService auditLogService) {
        this.userRepository = userRepository;
        this.planRepository = planRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.properties = properties;
        this.auditLogService = auditLogService;
    }

    @Transactional
    public AuthResponse login(LoginRequest request, String clientIp) {
        AppUser user = userRepository.findByEmailIgnoreCase(request.email().trim())
                .orElseThrow(() -> {
                    auditLogService.record(request.email(), "auth.login.failed", AuditLog.AuditCategory.AUTH,
                            "control-plane", clientIp, AuditLog.AuditStatus.FAILED, "Unknown email");
                    return new UnauthorizedException("Invalid email or password.");
                });

        if (user.getAccountStatus() == AppUser.AccountStatus.SUSPENDED) {
            auditLogService.record(user.getEmail(), "auth.login.blocked", AuditLog.AuditCategory.AUTH,
                    user.getUserCode(), clientIp, AuditLog.AuditStatus.FAILED, "Account suspended");
            throw new UnauthorizedException("Account is suspended. Contact an administrator.");
        }

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            auditLogService.record(user.getEmail(), "auth.login.failed", AuditLog.AuditCategory.AUTH,
                    user.getUserCode(), clientIp, AuditLog.AuditStatus.FAILED, "Invalid credentials");
            throw new UnauthorizedException("Invalid email or password.");
        }

        AuthResponse response = issueTokens(user);
        auditLogService.record(user.getEmail(), "auth.login.success", AuditLog.AuditCategory.AUTH,
                user.getUserCode(), clientIp, AuditLog.AuditStatus.SUCCESS, "Role: " + user.getRole());
        return response;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request, String clientIp) {
        String email = request.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new BusinessValidationException("An account with this email already exists.");
        }

        String requestedPlan = (request.planCode() == null || request.planCode().isBlank())
                ? "FREE" : request.planCode().trim().toUpperCase();
        // Public self-registration cannot self-assign ENTERPRISE tier (ADMIN upgrade required)
        String planCode = "ENTERPRISE".equals(requestedPlan) ? "FREE" : requestedPlan;
        SubscriptionPlan plan = planRepository.findByCodeIgnoreCase(planCode)
                .orElseThrow(() -> new BusinessValidationException("Unknown subscription plan: " + planCode));

        AppUser user = new AppUser();
        user.setUserCode("user_" + (500 + userRepository.count()));
        user.setEmail(email);
        user.setFullName(request.fullName().trim());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole(Role.USER);
        user.setPlan(plan);
        user.setAccountStatus(AppUser.AccountStatus.ACTIVE);
        userRepository.save(user);

        auditLogService.record(email, "auth.register", AuditLog.AuditCategory.AUTH,
                user.getUserCode(), clientIp, AuditLog.AuditStatus.SUCCESS, "Plan: " + plan.getCode());
        return issueTokens(user);
    }

    @Transactional
    public AuthResponse refresh(RefreshRequest request) {
        String hash = CryptoHashUtil.sha256Hex(request.refreshToken());
        RefreshToken existing = refreshTokenRepository.findByTokenHash(hash)
                .orElseThrow(() -> new UnauthorizedException("Invalid refresh token."));

        if (existing.isRevoked() || existing.getExpiresAt().isBefore(Instant.now())) {
            throw new UnauthorizedException("Refresh token has expired or been revoked.");
        }

        existing.setRevoked(true);
        refreshTokenRepository.save(existing);

        return issueTokens(existing.getUser());
    }

    @Transactional
    public void logout(String email, String refreshToken, String clientIp) {
        if (refreshToken != null && !refreshToken.isBlank()) {
            refreshTokenRepository.findByTokenHash(CryptoHashUtil.sha256Hex(refreshToken))
                    .ifPresent(rt -> {
                        rt.setRevoked(true);
                        refreshTokenRepository.save(rt);
                    });
        }
        if (email != null) {
            userRepository.findByEmailIgnoreCase(email).ifPresent(refreshTokenRepository::revokeAllForUser);
            auditLogService.record(email, "auth.logout", AuditLog.AuditCategory.AUTH,
                    "session", clientIp, AuditLog.AuditStatus.SUCCESS, "Refresh tokens revoked");
        }
    }

    @Transactional(readOnly = true)
    public UserSummaryDto currentUser(String email) {
        AppUser user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new UnauthorizedException("User session not found."));
        return toSummary(user);
    }

    public Map<String, Object> demoConfig() {
        if (!properties.getDemo().isEnabled()) {
            return Map.of("demoEnabled", false);
        }
        return Map.of(
                "demoEnabled", true,
                "adminEmail", properties.getDemo().getAdminEmail(),
                "userEmail", properties.getDemo().getUserEmail()
        );
    }

    private AuthResponse issueTokens(AppUser user) {
        String accessToken = jwtService.generateAccessToken(user);
        String rawRefresh = "fgr_" + CryptoHashUtil.randomToken(48);

        RefreshToken rt = new RefreshToken();
        rt.setUser(user);
        rt.setTokenHash(CryptoHashUtil.sha256Hex(rawRefresh));
        rt.setExpiresAt(Instant.now().plusMillis(properties.getJwt().getRefreshTokenExpirationMs()));
        rt.setRevoked(false);
        refreshTokenRepository.save(rt);

        return new AuthResponse(
                accessToken,
                rawRefresh,
                jwtService.getAccessExpirationMs(),
                toSummary(user)
        );
    }

    public UserSummaryDto toSummary(AppUser user) {
        return new UserSummaryDto(
                user.getUserCode(),
                user.getEmail(),
                user.getFullName(),
                user.getRole().name(),
                user.getPlan().getName(),
                user.getAccountStatus().name()
        );
    }
}
