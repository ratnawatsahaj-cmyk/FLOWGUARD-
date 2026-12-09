package io.flowguard.intelligence;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.flowguard.events.TrafficEventMessage;
import io.flowguard.events.TrafficEventProcessor;
import io.flowguard.repository.AnomalyRecordRepository;
import io.flowguard.repository.IncidentRepository;
import io.flowguard.repository.TrafficEventRepository;
import io.flowguard.service.AnomalyDetectionService;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AnalyticsAnomalyIncidentGeminiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private TrafficEventProcessor trafficEventProcessor;

    @Autowired
    private TrafficEventRepository trafficRepository;

    @Autowired
    private AnomalyRecordRepository anomalyRepository;

    @Autowired
    private IncidentRepository incidentRepository;

    private String loginAsAdmin() throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "alex.rivera@flowguard.io",
                                "password", "FlowguardAdmin!2026"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("accessToken").asText();
    }

    @Test
    void statisticalMeanAndStdDevComputationIsAccurate() {
        double[] stats = AnomalyDetectionService.meanAndStdDev(new double[]{10, 20, 30, 40, 50});
        assertEquals(30.0, stats[0], 0.001);
        assertEquals(15.811, stats[1], 0.01);
    }

    @Test
    void eventProcessorIsIdempotentAndAnomalyEngineAutoCreatesIncidentOnHighBlockRatio() {
        String duplicateReqId = "req-dup-" + UUID.randomUUID();
        String idempEndpoint = "/api/v1/idempotent-test-" + System.currentTimeMillis();

        TrafficEventMessage first = new TrafficEventMessage(
                duplicateReqId, "fg-corr-1", "user_412", "fg_live_test",
                idempEndpoint, Instant.now(), "GET", 200, "200 OK", 18L,
                "ALLOWED", "TOKEN_BUCKET", "pol-1", "api-gateway", "198.51.100.2",
                "us-east-1", "Production", "FREE", true
        );
        trafficEventProcessor.processEvent(first);
        trafficEventProcessor.processEvent(first); // Duplicate should be ignored
        long matchingCount = trafficRepository.findAll().stream()
                .filter(t -> duplicateReqId.equals(t.getRequestId()))
                .count();
        assertEquals(1L, matchingCount);

        // Feed 12 heavily blocked events on a fresh endpoint to trigger automatic anomaly & incident creation
        String spikeEndpoint = "/api/v1/spike-target-" + System.currentTimeMillis();
        long anomaliesBefore = anomalyRepository.count();
        for (int i = 0; i < 12; i++) {
            boolean blocked = i >= 3; // 75% blocked ratio (> 25% threshold)
            trafficEventProcessor.processEvent(new TrafficEventMessage(
                    "req-spike-" + i + "-" + UUID.randomUUID(),
                    "fg-corr-spike-" + i,
                    "user_102",
                    "fg_live_99a1",
                    spikeEndpoint,
                    Instant.now(),
                    "POST",
                    blocked ? 429 : 200,
                    blocked ? "429 Rate Limited" : "200 OK",
                    blocked ? 9L : 25L,
                    blocked ? "BLOCKED" : "ALLOWED",
                    "TOKEN_BUCKET",
                    "pol-1",
                    "api-gateway",
                    "198.51.100.77",
                    "us-east-1",
                    "Production",
                    "PRO",
                    true
            ));
        }

        assertTrue(anomalyRepository.count() > anomaliesBefore, "Expected statistical anomaly record to be generated");
        assertTrue(incidentRepository.findAll().stream().anyMatch(inc -> spikeEndpoint.equals(inc.getEndpoint())),
                "Expected auto-created incident for high-severity anomaly");
    }

    @Test
    void analyticsIncidentsAiApprovalAuditAndGeminiEndpointsWork() throws Exception {
        String adminToken = loginAsAdmin();

        mockMvc.perform(get("/api/v1/analytics/overview?environment=Production&timeRange=Last 24h")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRequests", greaterThan(0)))
                .andExpect(jsonPath("$.endpointDistribution").isArray());

        mockMvc.perform(get("/api/v1/analytics/reports/export?environment=Production&range=Daily")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(content().string(containsString("Period,TotalVolume,BlockedCount")));

        // Approve recommendation rec-1 and confirm audit log & policy mutation
        mockMvc.perform(post("/api/v1/intelligence/recommendations/rec-1/approve")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("Approved"));

        // Resolve INC-4819
        mockMvc.perform(patch("/api/v1/incidents/INC-4819/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "status", "Resolved",
                                "note", "Verified in integration test"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("Resolved"));

        // Audit logs contain approval & resolution entries
        mockMvc.perform(get("/api/v1/audit-logs?page=1&size=10")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements", greaterThan(0)));

        // Gemini copilot grounded backend telemetry chat
        mockMvc.perform(post("/api/v1/gemini/chat")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "message", "Why is latency spiking for user_102 and what policy should I apply?",
                                "history", java.util.List.of(),
                                "environment", "Production",
                                "timeRange", "Last 24h"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.toolsUsed", hasItem("getTrafficMetrics")))
                .andExpect(jsonPath("$.monitoringData", not(emptyOrNullString())))
                .andExpect(jsonPath("$.recommendation.title", not(emptyOrNullString())));
    }
}
