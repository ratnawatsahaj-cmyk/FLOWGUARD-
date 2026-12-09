package io.flowguard.service;

import io.flowguard.domain.entity.AuditLog;
import io.flowguard.domain.entity.Incident;
import io.flowguard.domain.entity.IncidentTimelineEntry;
import io.flowguard.dto.IntelligenceIncidentDtos.*;
import io.flowguard.exception.BusinessValidationException;
import io.flowguard.exception.ResourceNotFoundException;
import io.flowguard.repository.IncidentRepository;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IncidentService {

    private static final DateTimeFormatter FULL_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss 'UTC'").withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter SHORT_FMT = DateTimeFormatter.ofPattern("HH:mm 'UTC'").withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter TIME_SEC_FMT = DateTimeFormatter.ofPattern("HH:mm:ss 'UTC'").withZone(ZoneOffset.UTC);

    private final IncidentRepository incidentRepository;
    private final AuditLogService auditLogService;

    public IncidentService(IncidentRepository incidentRepository, AuditLogService auditLogService) {
        this.incidentRepository = incidentRepository;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public List<IncidentDto> listIncidents() {
        return incidentRepository.findAllByOrderByDetectedAtDesc().stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public IncidentDto getIncident(String incidentCode) {
        return incidentRepository.findByIncidentCode(incidentCode)
                .map(this::toDto)
                .orElseThrow(() -> new ResourceNotFoundException("Incident not found: " + incidentCode));
    }

    @Transactional
    public IncidentDto createIncident(CreateIncidentRequest req, String actorEmail, String clientIp) {
        Incident.IncidentSeverity severity;
        try {
            severity = Incident.IncidentSeverity.valueOf(req.severity().trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BusinessValidationException("Invalid severity: " + req.severity());
        }

        Incident inc = new Incident();
        inc.setIncidentCode("INC-" + (4822 + incidentRepository.count()));
        inc.setTitle(req.title().trim());
        inc.setShortTitle(req.title().trim().length() > 60 ? req.title().trim().substring(0, 60) : req.title().trim());
        inc.setSeverity(severity);
        inc.setStatus(Incident.IncidentStatus.OPEN);
        inc.setStatusDetail("Active · Open");
        inc.setServiceSlug(req.service().trim());
        inc.setAffectedServices(req.service().trim());
        inc.setEndpoint(req.endpoint().trim());
        inc.setDescription(req.description().trim());
        inc.setAiSummary("Manual incident filed by " + actorEmail + ".");
        inc.setRootCause(req.rootCause() == null || req.rootCause().isBlank() ? "Under investigation." : req.rootCause().trim());
        inc.setRemediationSteps("1. Inspect traffic logs for " + req.endpoint().trim() + "||2. Adjust policy if abuse confirmed");
        inc.setTargetPolicyCode(req.targetPolicyId());

        IncidentTimelineEntry entry = new IncidentTimelineEntry();
        entry.setIncident(inc);
        entry.setTone(IncidentTimelineEntry.Tone.PRIMARY);
        entry.setMessage("Incident opened manually by " + actorEmail + ".");
        inc.getTimeline().add(entry);

        incidentRepository.save(inc);
        auditLogService.record(actorEmail, "incident.created", AuditLog.AuditCategory.INCIDENT,
                inc.getIncidentCode() + " (" + inc.getServiceSlug() + ")", clientIp, AuditLog.AuditStatus.SUCCESS, null);
        return toDto(inc);
    }

    @Transactional
    public IncidentDto updateStatus(
            String incidentCode, UpdateIncidentStatusRequest req, String actorEmail, String clientIp) {
        Incident inc = incidentRepository.findByIncidentCode(incidentCode)
                .orElseThrow(() -> new ResourceNotFoundException("Incident not found: " + incidentCode));

        Incident.IncidentStatus nextStatus;
        try {
            nextStatus = Incident.IncidentStatus.valueOf(req.status().trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BusinessValidationException("Invalid incident status: " + req.status());
        }

        inc.setStatus(nextStatus);
        if (nextStatus == Incident.IncidentStatus.RESOLVED) {
            inc.setStatusDetail("Resolved");
            inc.setResolvedAt(Instant.now());
        } else if (nextStatus == Incident.IncidentStatus.INVESTIGATING) {
            inc.setStatusDetail("Active · Investigating");
        } else {
            inc.setStatusDetail("Active · Open");
        }

        IncidentTimelineEntry entry = new IncidentTimelineEntry();
        entry.setIncident(inc);
        entry.setTone(nextStatus == Incident.IncidentStatus.RESOLVED
                ? IncidentTimelineEntry.Tone.SUCCESS
                : IncidentTimelineEntry.Tone.PRIMARY);
        String msg = (req.note() != null && !req.note().isBlank())
                ? req.note().trim()
                : "Incident status changed to " + nextStatus.name() + " by " + actorEmail + ".";
        entry.setMessage(msg);
        inc.getTimeline().add(entry);

        incidentRepository.save(inc);
        auditLogService.record(actorEmail,
                nextStatus == Incident.IncidentStatus.RESOLVED ? "incident.resolved" : "incident.updated",
                AuditLog.AuditCategory.INCIDENT,
                inc.getIncidentCode() + " (" + inc.getServiceSlug() + ")",
                clientIp, AuditLog.AuditStatus.SUCCESS, null);
        return toDto(inc);
    }

    public IncidentDto toDto(Incident inc) {
        String sevLabel = switch (inc.getSeverity()) {
            case CRITICAL -> "Critical";
            case HIGH -> "High";
            case MEDIUM -> "Medium";
        };
        String uiStatus = inc.getStatus() == Incident.IncidentStatus.RESOLVED ? "Resolved" : "Active";
        String shortTime = inc.getStatus() == Incident.IncidentStatus.RESOLVED && inc.getResolvedAt() != null
                ? "Resolved " + SHORT_FMT.format(inc.getResolvedAt())
                : SHORT_FMT.format(inc.getDetectedAt());

        List<String> steps = Arrays.stream(inc.getRemediationSteps().split("\\|\\|"))
                .filter(s -> !s.isBlank())
                .toList();

        List<IncidentTimelineDto> timeline = inc.getTimeline().stream()
                .map(t -> new IncidentTimelineDto(
                        TIME_SEC_FMT.format(t.getOccurredAt()),
                        t.getTone().name().toLowerCase(),
                        t.getMessage()
                ))
                .toList();

        return new IncidentDto(
                inc.getIncidentCode(),
                inc.getTitle(),
                inc.getShortTitle(),
                sevLabel,
                uiStatus,
                inc.getStatusDetail(),
                inc.getServiceSlug(),
                inc.getAffectedServices(),
                FULL_FMT.format(inc.getDetectedAt()),
                shortTime,
                inc.getEndpoint(),
                inc.getDescription(),
                inc.getAiSummary(),
                inc.getRootCause(),
                steps,
                inc.getTargetPolicyCode(),
                timeline
        );
    }
}
