package io.flowguard.repository;

import io.flowguard.domain.entity.RateLimitPolicy;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RateLimitPolicyRepository extends JpaRepository<RateLimitPolicy, Long> {
    Optional<RateLimitPolicy> findByPolicyCode(String policyCode);
    Optional<RateLimitPolicy> findByNameIgnoreCase(String name);
    List<RateLimitPolicy> findByEnvironmentOrderByIdAsc(String environment);
    List<RateLimitPolicy> findByEnvironmentAndStatus(String environment, RateLimitPolicy.PolicyStatus status);
    List<RateLimitPolicy> findAllByOrderByIdDesc();
}
