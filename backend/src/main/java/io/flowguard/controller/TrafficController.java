package io.flowguard.controller;

import io.flowguard.dto.TrafficAnalyticsDtos.*;
import io.flowguard.gateway.GatewayRequestProcessor;
import io.flowguard.service.AnalyticsService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/traffic")
public class TrafficController {

    private final AnalyticsService analyticsService;
    private final GatewayRequestProcessor gatewayProcessor;

    public TrafficController(AnalyticsService analyticsService, GatewayRequestProcessor gatewayProcessor) {
        this.analyticsService = analyticsService;
        this.gatewayProcessor = gatewayProcessor;
    }

    @GetMapping("/logs")
    public List<TrafficLogDto> logs(
            @RequestParam(defaultValue = "Production") String environment,
            @RequestParam(required = false) String endpoint,
            @RequestParam(required = false) String userId,
            @RequestParam(required = false) String keyPrefix,
            @RequestParam(defaultValue = "50") int limit) {
        return analyticsService.recentLogs(environment, endpoint, userId, keyPrefix, limit);
    }

    @PostMapping("/simulate")
    @PreAuthorize("hasRole('ADMIN')")
    public SimulateTrafficResponse simulate(
            @Valid @RequestBody SimulateTrafficRequest request,
            HttpServletRequest httpReq) {
        return gatewayProcessor.simulateBurst(request, httpReq);
    }
}
