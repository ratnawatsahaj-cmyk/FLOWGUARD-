package io.flowguard.repository;

import io.flowguard.domain.entity.RegisteredService;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RegisteredServiceRepository extends JpaRepository<RegisteredService, Long> {
    Optional<RegisteredService> findBySlug(String slug);
    List<RegisteredService> findAllByOrderByIdAsc();
}
