package io.flowguard.domain.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "incidents")
public class Incident {

    public enum IncidentSeverity {
        CRITICAL, HIGH, MEDIUM
    }

    public enum IncidentStatus {
        OPEN, INVESTIGATING, RESOLVED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "incident_code", nullable = false, unique = true, length = 32)
    private String incidentCode;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(name = "short_title", nullable = false, length = 140)
    private String shortTitle;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private IncidentSeverity severity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private IncidentStatus status = IncidentStatus.OPEN;

    @Column(name = "status_detail", nullable = false, length = 80)
    private String statusDetail;

    @Column(name = "service_slug", nullable = false, length = 64)
    private String serviceSlug;

    @Column(name = "affected_services", nullable = false, length = 200)
    private String affectedServices;

    @Column(nullable = false, length = 200)
    private String endpoint;

    @Column(nullable = false, length = 1000)
    private String description;

    @Column(name = "ai_summary", nullable = false, length = 600)
    private String aiSummary;

    @Column(name = "root_cause", nullable = false, length = 1000)
    private String rootCause;

    @Column(name = "remediation_steps", nullable = false, columnDefinition = "TEXT")
    private String remediationSteps;

    @Column(name = "target_policy_code", length = 64)
    private String targetPolicyCode;

    @Column(name = "anomaly_id")
    private Long anomalyId;

    @Column(nullable = false, length = 32)
    private String environment = "Production";

    @Column(name = "detected_at", nullable = false)
    private Instant detectedAt = Instant.now();

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @OneToMany(mappedBy = "incident", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @OrderBy("occurredAt ASC")
    private List<IncidentTimelineEntry> timeline = new ArrayList<>();

    public Long getId() { return id; }
    public String getIncidentCode() { return incidentCode; }
    public void setIncidentCode(String incidentCode) { this.incidentCode = incidentCode; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getShortTitle() { return shortTitle; }
    public void setShortTitle(String shortTitle) { this.shortTitle = shortTitle; }
    public IncidentSeverity getSeverity() { return severity; }
    public void setSeverity(IncidentSeverity severity) { this.severity = severity; }
    public IncidentStatus getStatus() { return status; }
    public void setStatus(IncidentStatus status) { this.status = status; }
    public String getStatusDetail() { return statusDetail; }
    public void setStatusDetail(String statusDetail) { this.statusDetail = statusDetail; }
    public String getServiceSlug() { return serviceSlug; }
    public void setServiceSlug(String serviceSlug) { this.serviceSlug = serviceSlug; }
    public String getAffectedServices() { return affectedServices; }
    public void setAffectedServices(String affectedServices) { this.affectedServices = affectedServices; }
    public String getEndpoint() { return endpoint; }
    public void setEndpoint(String endpoint) { this.endpoint = endpoint; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getAiSummary() { return aiSummary; }
    public void setAiSummary(String aiSummary) { this.aiSummary = aiSummary; }
    public String getRootCause() { return rootCause; }
    public void setRootCause(String rootCause) { this.rootCause = rootCause; }
    public String getRemediationSteps() { return remediationSteps; }
    public void setRemediationSteps(String remediationSteps) { this.remediationSteps = remediationSteps; }
    public String getTargetPolicyCode() { return targetPolicyCode; }
    public void setTargetPolicyCode(String targetPolicyCode) { this.targetPolicyCode = targetPolicyCode; }
    public Long getAnomalyId() { return anomalyId; }
    public void setAnomalyId(Long anomalyId) { this.anomalyId = anomalyId; }
    public String getEnvironment() { return environment; }
    public void setEnvironment(String environment) { this.environment = environment; }
    public Instant getDetectedAt() { return detectedAt; }
    public void setDetectedAt(Instant detectedAt) { this.detectedAt = detectedAt; }
    public Instant getResolvedAt() { return resolvedAt; }
    public void setResolvedAt(Instant resolvedAt) { this.resolvedAt = resolvedAt; }
    public List<IncidentTimelineEntry> getTimeline() { return timeline; }
}
