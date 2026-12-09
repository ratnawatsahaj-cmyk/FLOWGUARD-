package io.flowguard.repository;

import io.flowguard.domain.entity.TrafficEventEntity;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TrafficEventRepository extends JpaRepository<TrafficEventEntity, Long> {

    boolean existsByRequestId(String requestId);

    List<TrafficEventEntity> findByEnvironmentAndOccurredAtAfterOrderByOccurredAtDesc(
            String environment, Instant since, Pageable pageable);

    List<TrafficEventEntity> findByEnvironmentOrderByOccurredAtDesc(String environment, Pageable pageable);

    List<TrafficEventEntity> findByUserCodeOrderByOccurredAtDesc(String userCode, Pageable pageable);

    long countByEnvironmentAndOccurredAtAfter(String environment, Instant since);

    long countByEnvironmentAndDecisionAndOccurredAtAfter(
            String environment, TrafficEventEntity.Decision decision, Instant since);

    @Query("SELECT AVG(t.latencyMs) FROM TrafficEventEntity t WHERE t.environment = :env AND t.occurredAt >= :since")
    Double findAvgLatency(@Param("env") String env, @Param("since") Instant since);

    @Query("SELECT COUNT(t) FROM TrafficEventEntity t WHERE t.environment = :env AND t.httpStatus >= 500 AND t.occurredAt >= :since")
    long countServerErrors(@Param("env") String env, @Param("since") Instant since);

    @Query("SELECT t.endpoint, COUNT(t), SUM(CASE WHEN t.decision = 'BLOCKED' THEN 1 ELSE 0 END), AVG(t.latencyMs) " +
           "FROM TrafficEventEntity t WHERE t.environment = :env AND t.occurredAt >= :since " +
           "GROUP BY t.endpoint ORDER BY COUNT(t) DESC")
    List<Object[]> summarizeByEndpoint(@Param("env") String env, @Param("since") Instant since);

    @Query("SELECT t.userCode, COUNT(t), SUM(CASE WHEN t.decision = 'BLOCKED' THEN 1 ELSE 0 END) " +
           "FROM TrafficEventEntity t WHERE t.environment = :env AND t.occurredAt >= :since " +
           "GROUP BY t.userCode ORDER BY COUNT(t) DESC")
    List<Object[]> summarizeByUser(@Param("env") String env, @Param("since") Instant since);

    @Query("SELECT t.httpStatus, COUNT(t) FROM TrafficEventEntity t WHERE t.environment = :env AND t.occurredAt >= :since GROUP BY t.httpStatus")
    List<Object[]> countByStatusCode(@Param("env") String env, @Param("since") Instant since);
}
