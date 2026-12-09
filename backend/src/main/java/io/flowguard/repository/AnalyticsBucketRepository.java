package io.flowguard.repository;

import io.flowguard.domain.entity.AnalyticsBucket;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AnalyticsBucketRepository extends JpaRepository<AnalyticsBucket, Long> {
    Optional<AnalyticsBucket> findByBucketStartAndGranularityAndEnvironmentAndEndpointAndPlanCode(
            Instant bucketStart, String granularity, String environment, String endpoint, String planCode);

    List<AnalyticsBucket> findByEnvironmentAndGranularityAndBucketStartAfterOrderByBucketStartAsc(
            String environment, String granularity, Instant since);
}
