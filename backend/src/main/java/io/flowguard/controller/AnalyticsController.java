package io.flowguard.controller;

import io.flowguard.dto.TrafficAnalyticsDtos.*;
import io.flowguard.service.AnalyticsService;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/analytics")
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    public AnalyticsController(AnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    @GetMapping("/overview")
    public OverviewMetricsDto overview(
            @RequestParam(defaultValue = "Production") String environment,
            @RequestParam(defaultValue = "Last 24h") String timeRange) {
        return analyticsService.getOverview(environment, timeRange);
    }

    @GetMapping("/reports")
    public AnalyticsReportDto reports(
            @RequestParam(defaultValue = "Production") String environment,
            @RequestParam(defaultValue = "Daily") String range) {
        return analyticsService.getAnalyticsReport(environment, range);
    }

    @GetMapping("/reports/export")
    public ResponseEntity<byte[]> exportCsv(
            @RequestParam(defaultValue = "Production") String environment,
            @RequestParam(defaultValue = "Daily") String range) {
        AnalyticsReportDto report = analyticsService.getAnalyticsReport(environment, range);
        String csv = "Period,TotalVolume,BlockedCount,BlockedRatioPercent,MedianLatencyMs\n"
                + report.range() + "," + report.totalVolume() + "," + report.blockedCount()
                + "," + report.blockedRatioPercent() + "," + report.medianLatencyMs() + "\n";

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=flowguard-analytics-" + range.toLowerCase() + ".csv")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }
}
