package io.flowguard.repository;

import io.flowguard.domain.entity.AppUser;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppUserRepository extends JpaRepository<AppUser, Long> {
    Optional<AppUser> findByEmailIgnoreCase(String email);
    Optional<AppUser> findByUserCode(String userCode);
    boolean existsByEmailIgnoreCase(String email);
    long countByAccountStatus(AppUser.AccountStatus status);
}
