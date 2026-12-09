package io.flowguard.repository;

import io.flowguard.domain.entity.AnomalyRecord;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AnomalyRecordRepository extends JpaRepository<AnomalyRecord, Long> {
    List<AnomalyRecord> findTop50ByOrderByDetectedAtDesc();
    List<AnomalyRecord> findByEnvironmentOrderByDetectedAtDesc(String environment);
}
