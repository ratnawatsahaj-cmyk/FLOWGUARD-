package io.flowguard.domain.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "anomaly_records")
public class AnomalyRecord {

    public enum AnomalySeverity {
        CRITICAL, HIGH, MEDIUM, LOW
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "anomaly_code", nullable = false, unique = true, length = 64)
    private String anomalyCode;

    @Column(name = "anomaly_type", nullable = false, length = 80)
    private String anomalyType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private AnomalySeverity severity;

    @Column(name = "affected_endpoint", nullable = false, length = 200)
    private String affectedEndpoint;

    @Column(name = "affected_user_code", nullable = false, length = 64)
    private String affectedUserCode;

    @Column(name = "risk_score", nullable = false)
    private Integer riskScore;

    @Column(name = "observed_value", nullable = false)
    private Double observedValue;

    @Column(name = "baseline_mean", nullable = false)
    private Double baselineMean;

    @Column(name = "baseline_std_dev", nullable = false)
    private Double baselineStdDev;

    @Column(name = "z_score", nullable = false)
    private Double zScore;

    @Column(name = "frequency_label", nullable = false, length = 64)
    private String frequencyLabel;

    @Column(nullable = false, length = 600)
    private String evidence;

    @Column(name = "recommended_action", nullable = false, length = 255)
    private String recommendedAction;

    @Column(nullable = false, length = 32)
    private String environment = "Production";

    @Column(name = "detected_at", nullable = false)
    private Instant detectedAt = Instant.now();

    public Long getId() { return id; }
    public String getAnomalyCode() { return anomalyCode; }
    public void setAnomalyCode(String anomalyCode) { this.anomalyCode = anomalyCode; }
    public String getAnomalyType() { return anomalyType; }
    public void setAnomalyType(String anomalyType) { this.anomalyType = anomalyType; }
    public AnomalySeverity getSeverity() { return severity; }
    public void setSeverity(AnomalySeverity severity) { this.severity = severity; }
    public String getAffectedEndpoint() { return affectedEndpoint; }
    public void setAffectedEndpoint(String affectedEndpoint) { this.affectedEndpoint = affectedEndpoint; }
    public String getAffectedUserCode() { return affectedUserCode; }
    public void setAffectedUserCode(String affectedUserCode) { this.affectedUserCode = affectedUserCode; }
    public Integer getRiskScore() { return riskScore; }
    public void setRiskScore(Integer riskScore) { this.riskScore = riskScore; }
    public Double getObservedValue() { return observedValue; }
    public void setObservedValue(Double observedValue) { this.observedValue = observedValue; }
    public Double getBaselineMean() { return baselineMean; }
    public void setBaselineMean(Double baselineMean) { this.baselineMean = baselineMean; }
    public Double getBaselineStdDev() { return baselineStdDev; }
    public void setBaselineStdDev(Double baselineStdDev) { this.baselineStdDev = baselineStdDev; }
    public Double getZScore() { return zScore; }
    public void setZScore(Double zScore) { this.zScore = zScore; }
    public String getFrequencyLabel() { return frequencyLabel; }
    public void setFrequencyLabel(String frequencyLabel) { this.frequencyLabel = frequencyLabel; }
    public String getEvidence() { return evidence; }
    public void setEvidence(String evidence) { this.evidence = evidence; }
    public String getRecommendedAction() { return recommendedAction; }
    public void setRecommendedAction(String recommendedAction) { this.recommendedAction = recommendedAction; }
    public String getEnvironment() { return environment; }
    public void setEnvironment(String environment) { this.environment = environment; }
    public Instant getDetectedAt() { return detectedAt; }
    public void setDetectedAt(Instant detectedAt) { this.detectedAt = detectedAt; }
}
