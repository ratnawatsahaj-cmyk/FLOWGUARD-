package io.flowguard.repository;

import io.flowguard.domain.entity.AiRecommendation;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AiRecommendationRepository extends JpaRepository<AiRecommendation, Long> {
    Optional<AiRecommendation> findByRecCode(String recCode);
    List<AiRecommendation> findAllByOrderByCreatedAtDesc();
}
