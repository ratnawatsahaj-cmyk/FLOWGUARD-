package io.flowguard.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public final class UserPlanDtos {
    private UserPlanDtos() {}

    public record SubscriptionPlanDto(
            String code,
            String name,
            int maxRequestsPerMinute,
            int burstCapacity,
            long monthlyQuota,
            int priceMonthlyUsd,
            String description
    ) {}

    public record ConsumerUserDto(
            String id,
            String email,
            String fullName,
            String plan,
            long usage24h,
            String rateLimit,
            String role,
            String accountStatus
    ) {}

    public record CreateUserRequest(
            @NotBlank @Email String email,
            String fullName,
            @NotBlank String plan,
            String password
    ) {}

    public record UpdateUserStatusRequest(@NotBlank String accountStatus) {}

    public record UpdateUserPlanRequest(@NotBlank String plan) {}
}
