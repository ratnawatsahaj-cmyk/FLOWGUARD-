package io.flowguard.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import io.flowguard.config.FlowguardProperties;
import io.flowguard.dto.GeminiAuditSettingsDtos.GeminiChatRequest;
import io.flowguard.dto.GeminiAuditSettingsDtos.GeminiChatResponse;
import io.flowguard.dto.TrafficAnalyticsDtos.OverviewMetricsDto;
import io.flowguard.repository.TrafficEventRepository;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class GeminiAssistantServiceTest {

    @Test
    void executesMultiTurnGeminiFunctionCallingLoopAndParsesStructuredResponse() throws IOException {
        AtomicInteger hops = new AtomicInteger(0);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1beta/models/gemini-2.5-flash:generateContent", exchange -> {
            int hop = hops.incrementAndGet();
            String respJson;
            if (hop == 1) {
                respJson = """
                        {
                          "candidates": [{
                            "content": {
                              "role": "model",
                              "parts": [{
                                "functionCall": {
                                  "name": "getTrafficMetrics",
                                  "args": {"environment": "Production", "timeRange": "Last 24h"}
                                }
                              }]
                            }
                          }]
                        }
                        """;
            } else {
                respJson = """
                        {
                          "candidates": [{
                            "content": {
                              "role": "model",
                              "parts": [{
                                "text": "{\\"toolsUsed\\":[\\"getTrafficMetrics\\"],\\"monitoringData\\":\\"42 requests, 6 blocked\\",\\"systemInfo\\":\\"Redis healthy\\",\\"analysis\\":\\"Burst spike detected on /api/v1/payments.\\",\\"recommendation\\":{\\"title\\":\\"Tighten Burst Cap\\",\\"description\\":\\"Reduce burst from 30 to 12\\",\\"targetPolicyName\\":\\"Payment API Burst Guard\\",\\"suggestedMaxRequests\\":60,\\"suggestedBurst\\":12}}"
                              }]
                            }
                          }]
                        }
                        """;
            }
            byte[] bytes = respJson.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.start();

        try {
            FlowguardProperties props = new FlowguardProperties();
            props.getGemini().setApiKey("test-mock-key");
            props.getGemini().setModel("gemini-2.5-flash");
            props.getGemini().setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/v1beta");

            AnalyticsService analytics = mock(AnalyticsService.class);
            when(analytics.getOverview("Production", "Last 24h")).thenReturn(new OverviewMetricsDto(
                    "Production", "Last 24h", 42, 36, 6, 1.5, 22.0, 15, 45, 90,
                    85.7, 0.0, 14.3, 5, 2, 1, List.of(), List.of(), List.of(), 36, 6, 0
            ));
            PolicyService policyService = mock(PolicyService.class);
            MicroserviceHealthService healthService = mock(MicroserviceHealthService.class);
            IncidentService incidentService = mock(IncidentService.class);
            AnomalyDetectionService anomalyService = mock(AnomalyDetectionService.class);
            TrafficEventRepository trafficRepo = mock(TrafficEventRepository.class);

            GeminiAssistantService gemini = new GeminiAssistantService(
                    props, analytics, policyService, healthService, incidentService, anomalyService, trafficRepo, new ObjectMapper()
            );

            GeminiChatResponse result = gemini.chat(new GeminiChatRequest(
                    "Analyze traffic spike", List.of(), "Production", "Last 24h"
            ));

            assertTrue(result.geminiLive());
            assertEquals(2, hops.get());
            assertTrue(result.toolsUsed().contains("getTrafficMetrics"));
            assertNotNull(result.recommendation());
            assertEquals(12, result.recommendation().suggestedBurst());
        } finally {
            server.stop(0);
        }
    }
}
