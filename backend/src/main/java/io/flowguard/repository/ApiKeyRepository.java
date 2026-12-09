package io.flowguard.repository;

import io.flowguard.domain.entity.ApiKey;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ApiKeyRepository extends JpaRepository<ApiKey, Long> {
    Optional<ApiKey> findByKeyHash(String keyHash);
    Optional<ApiKey> findByKeyCode(String keyCode);
    List<ApiKey> findAllByOrderByCreatedAtDesc();
    List<ApiKey> findByOwnerEmailIgnoreCaseOrderByCreatedAtDesc(String email);
    long countByStatus(ApiKey.KeyStatus status);
}
