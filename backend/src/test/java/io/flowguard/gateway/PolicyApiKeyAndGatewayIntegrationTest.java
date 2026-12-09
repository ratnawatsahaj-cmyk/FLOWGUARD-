package io.flowguard.gateway;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.flowguard.dto.PolicyDtos.SavePolicyRequest;
import java.util.Map;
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
class PolicyApiKeyAndGatewayIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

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
    void policyCrudValidationAndGateway429EnforcementWorkEndToEnd() throws Exception {
        String adminToken = loginAsAdmin();

        // Bean validation rejects invalid maxRequests=0
        mockMvc.perform(post("/api/v1/policies")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SavePolicyRequest(
                                "Invalid Policy",
                                "Should fail validation",
                                "/api/v1/orders",
                                "USER",
                                "User",
                                "Per User ID + API Key",
                                "0.0.0.0/0 (All)",
                                "All Plans",
                                "FIXED_WINDOW",
                                0,
                                "1 minute",
                                0,
                                "Active",
                                "Production"
                        ))))
                .andExpect(status().isBadRequest());

        // Create a strict gateway test policy on /api/v1/orders with maxRequests=3, FIXED_WINDOW
        MvcResult createdRes = mockMvc.perform(post("/api/v1/policies")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SavePolicyRequest(
                                "Orders Strict Test Policy",
                                "Integration test rate limiter",
                                "/api/v1/orders",
                                "USER",
                                "User",
                                "Per User ID + API Key",
                                "0.0.0.0/0 (All)",
                                "All Plans",
                                "Fixed Window",
                                3,
                                "1 minute",
                                0,
                                "Active",
                                "Production"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Orders Strict Test Policy"))
                .andReturn();

        String policyId = objectMapper.readTree(createdRes.getResponse().getContentAsString()).get("id").asText();

        // Issue an API key for testing
        MvcResult keyRes = mockMvc.perform(post("/api/v1/api-keys")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Integration Gateway Key",
                                "userId", "user_102",
                                "permissions", "read:orders, write:orders",
                                "expiresInDays", 30
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.rawSecret", startsWith("fg_live_")))
                .andReturn();

        JsonNode keyJson = objectMapper.readTree(keyRes.getResponse().getContentAsString());
        String keyId = keyJson.get("key").get("id").asText();
        String rawSecret = keyJson.get("rawSecret").asText();

        // Hit /gateway/v1/orders 3 times -> 200 OK with rate limit headers
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(get("/gateway/v1/orders")
                            .header("X-API-Key", rawSecret))
                    .andExpect(status().isOk())
                    .andExpect(header().exists("X-RateLimit-Limit"))
                    .andExpect(header().exists("X-RateLimit-Remaining"))
                    .andExpect(header().exists("X-Correlation-Id"))
                    .andExpect(jsonPath("$.decision").value("ALLOWED"));
        }

        // 4th request exceeds limit -> 429 Too Many Requests + Retry-After
        mockMvc.perform(get("/gateway/v1/orders")
                        .header("X-API-Key", rawSecret))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(header().string("X-Flowguard-Decision", "BLOCKED"))
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.error").value("Too Many Requests"));

        // Rotate and revoke key
        mockMvc.perform(post("/api/v1/api-keys/" + keyId + "/rotate")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rawSecret", not(rawSecret)));

        mockMvc.perform(post("/api/v1/api-keys/" + keyId + "/revoke")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("Revoked"));

        // Toggle and clean up created policy
        mockMvc.perform(patch("/api/v1/policies/" + policyId + "/toggle")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("Paused"));

        mockMvc.perform(delete("/api/v1/policies/" + policyId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());
    }

    @Test
    void trafficSimulateEndpointProcessesBurstAndReturnsSummary() throws Exception {
        String adminToken = loginAsAdmin();

        mockMvc.perform(post("/api/v1/traffic/simulate")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "endpoint", "/api/v1/payments",
                                "count", 8,
                                "userId", "user_102",
                                "burstSpike", false
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSent").value(8))
                .andExpect(jsonPath("$.allowedCount").isNumber())
                .andExpect(jsonPath("$.blockedCount").isNumber());
    }
}
