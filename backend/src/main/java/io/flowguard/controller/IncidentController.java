package io.flowguard.controller;

import io.flowguard.dto.IntelligenceIncidentDtos.*;
import io.flowguard.security.ClientIpResolver;
import io.flowguard.service.IncidentService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/incidents")
public class IncidentController {

    private final IncidentService incidentService;

    public IncidentController(IncidentService incidentService) {
        this.incidentService = incidentService;
    }

    @GetMapping
    public List<IncidentDto> list() {
        return incidentService.listIncidents();
    }

    @GetMapping("/{incidentCode}")
    public IncidentDto get(@PathVariable String incidentCode) {
        return incidentService.getIncident(incidentCode);
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<IncidentDto> create(
            @Valid @RequestBody CreateIncidentRequest request,
            Authentication auth,
            HttpServletRequest httpReq) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(incidentService.createIncident(request, auth.getName(), ClientIpResolver.resolve(httpReq)));
    }

    @PatchMapping("/{incidentCode}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public IncidentDto updateStatus(
            @PathVariable String incidentCode,
            @Valid @RequestBody UpdateIncidentStatusRequest request,
            Authentication auth,
            HttpServletRequest httpReq) {
        return incidentService.updateStatus(incidentCode, request, auth.getName(), ClientIpResolver.resolve(httpReq));
    }
}
