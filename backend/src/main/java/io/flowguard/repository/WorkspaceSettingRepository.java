package io.flowguard.repository;

import io.flowguard.domain.entity.WorkspaceSetting;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WorkspaceSettingRepository extends JpaRepository<WorkspaceSetting, Long> {
}
