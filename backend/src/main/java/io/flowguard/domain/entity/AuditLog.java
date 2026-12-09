package io.flowguard.domain.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "audit_logs")
public class AuditLog {

    public enum AuditCategory {
        POLICY, API_KEY, AI, INCIDENT, AUTH, USER, SETTINGS
    }

    public enum AuditStatus {
        SUCCESS, FAILED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "audit_code", nullable = false, unique = true, length = 64)
    private String auditCode;

    @Column(name = "actor_email", nullable = false, length = 180)
    private String actorEmail;

    @Column(nullable = false, length = 120)
    private String action;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private AuditCategory category;

    @Column(nullable = false, length = 255)
    private String resource;

    @Column(name = "ip_address", nullable = false, length = 64)
    private String ipAddress;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private AuditStatus status = AuditStatus.SUCCESS;

    @Column(name = "metadata_text", length = 1000)
    private String metadataText;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt = Instant.now();

    public Long getId() { return id; }
    public String getAuditCode() { return auditCode; }
    public void setAuditCode(String auditCode) { this.auditCode = auditCode; }
    public String getActorEmail() { return actorEmail; }
    public void setActorEmail(String actorEmail) { this.actorEmail = actorEmail; }
    public String getAction() { return action; }
    public void setAction(String action) { this.action = action; }
    public AuditCategory getCategory() { return category; }
    public void setCategory(AuditCategory category) { this.category = category; }
    public String getResource() { return resource; }
    public void setResource(String resource) { this.resource = resource; }
    public String getIpAddress() { return ipAddress; }
    public void setIpAddress(String ipAddress) { this.ipAddress = ipAddress; }
    public AuditStatus getStatus() { return status; }
    public void setStatus(AuditStatus status) { this.status = status; }
    public String getMetadataText() { return metadataText; }
    public void setMetadataText(String metadataText) { this.metadataText = metadataText; }
    public Instant getOccurredAt() { return occurredAt; }
    public void setOccurredAt(Instant occurredAt) { this.occurredAt = occurredAt; }
}
