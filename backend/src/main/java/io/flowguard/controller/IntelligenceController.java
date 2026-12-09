package io.flowguard.controller;

import io.flowguard.dto.IntelligenceIncidentDtos.*;
import io.flowguard.security.ClientIpResolver;
import io.flowguard.service.AnomalyDetectionService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/intelligence")
public class IntelligenceController {

    private final AnomalyDetectionService anomalyService;

    public IntelligenceController(AnomalyDetectionService anomalyService) {
        this.anomalyService = anomalyService;
    }

    @GetMapping("/anomalies")
    public List<AnomalyDto> anomalies() {
        return anomalyService.listAnomalies();
    }

    @GetMapping("/risk-consumers")
    public List<RiskConsumerDto> riskConsumers() {
        return anomalyService.listRiskConsumers();
    }

    @GetMapping("/recommendations")
    public List<AiRecommendationDto> recommendations() {
        return anomalyService.listRecommendations();
    }

    @PostMapping("/recommendations/{recCode}/approve")
    @PreAuthorize("hasRole('ADMIN')")
    public AiRecommendationDto approve(
            @PathVariable String recCode,
            Authentication auth,
            HttpServletRequest httpReq) {
        return anomalyService.approveRecommendation(recCode, auth.getName(), ClientIpResolver.resolve(httpReq));
    }

    @PostMapping("/recommendations/{recCode}/reject")
    @PreAuthorize("hasRole('ADMIN')")
    public AiRecommendationDto reject(
            @PathVariable String recCode,
            Authentication auth,
            HttpServletRequest httpReq) {
        return anomalyService.rejectRecommendation(recCode, auth.getName(), ClientIpResolver.resolve(httpReq));
    }
}
