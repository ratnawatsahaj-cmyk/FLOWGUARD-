package io.flowguard.controller;

import io.flowguard.dto.GeminiAuditSettingsDtos.SystemStatusDto;
import io.flowguard.dto.IntelligenceIncidentDtos.MicroserviceDto;
import io.flowguard.dto.IntelligenceIncidentDtos.ServiceFailureDto;
import io.flowguard.service.MicroserviceHealthService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class ServiceHealthController {

    private final MicroserviceHealthService healthService;

    public ServiceHealthController(MicroserviceHealthService healthService) {
        this.healthService = healthService;
    }

    @GetMapping("/services")
    public List<MicroserviceDto> services() {
        return healthService.listServices();
    }

    @GetMapping("/services/failures")
    public List<ServiceFailureDto> failures() {
        return healthService.recentFailures();
    }

    @GetMapping("/system/status")
    public SystemStatusDto systemStatus() {
        return healthService.getSystemStatus();
    }
}
