package io.flowguard.domain.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "ai_recommendations")
public class AiRecommendation {

    public enum RecommendationStatus {
        PENDING_APPROVAL, APPROVED, REJECTED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "rec_code", nullable = false, unique = true, length = 32)
    private String recCode;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false)
    private Integer confidence;

    @Column(name = "expected_impact", nullable = false, length = 120)
    private String expectedImpact;

    @Column(nullable = false, length = 600)
    private String problem;

    @Column(name = "suggested_config", nullable = false, length = 600)
    private String suggestedConfig;

    @Column(name = "target_policy_code", nullable = false, length = 64)
    private String targetPolicyCode;

    @Column(name = "suggested_max_requests", nullable = false)
    private Integer suggestedMaxRequests;

    @Column(name = "suggested_burst", nullable = false)
    private Integer suggestedBurst;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private RecommendationStatus status = RecommendationStatus.PENDING_APPROVAL;

    @Column(name = "reviewed_by", length = 180)
    private String reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public String getRecCode() { return recCode; }
    public void setRecCode(String recCode) { this.recCode = recCode; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public Integer getConfidence() { return confidence; }
    public void setConfidence(Integer confidence) { this.confidence = confidence; }
    public String getExpectedImpact() { return expectedImpact; }
    public void setExpectedImpact(String expectedImpact) { this.expectedImpact = expectedImpact; }
    public String getProblem() { return problem; }
    public void setProblem(String problem) { this.problem = problem; }
    public String getSuggestedConfig() { return suggestedConfig; }
    public void setSuggestedConfig(String suggestedConfig) { this.suggestedConfig = suggestedConfig; }
    public String getTargetPolicyCode() { return targetPolicyCode; }
    public void setTargetPolicyCode(String targetPolicyCode) { this.targetPolicyCode = targetPolicyCode; }
    public Integer getSuggestedMaxRequests() { return suggestedMaxRequests; }
    public void setSuggestedMaxRequests(Integer suggestedMaxRequests) { this.suggestedMaxRequests = suggestedMaxRequests; }
    public Integer getSuggestedBurst() { return suggestedBurst; }
    public void setSuggestedBurst(Integer suggestedBurst) { this.suggestedBurst = suggestedBurst; }
    public RecommendationStatus getStatus() { return status; }
    public void setStatus(RecommendationStatus status) { this.status = status; }
    public String getReviewedBy() { return reviewedBy; }
    public void setReviewedBy(String reviewedBy) { this.reviewedBy = reviewedBy; }
    public Instant getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(Instant reviewedAt) { this.reviewedAt = reviewedAt; }
    public Instant getCreatedAt() { return createdAt; }
}
