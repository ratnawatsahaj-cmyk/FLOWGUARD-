package io.flowguard.security;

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
class AuthAndSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void unauthenticatedProtectedEndpointReturns401WithStructuredError() throws Exception {
        mockMvc.perform(get("/api/v1/policies"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.correlationId", not(emptyOrNullString())));
    }

    @Test
    void loginRefreshRotationAndLogoutRevocationFlowWorksEndToEnd() throws Exception {
        // 1. Wrong password rejected with 401
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "alex.rivera@flowguard.io",
                                "password", "WrongPassword123!"
                        ))))
                .andExpect(status().isUnauthorized());

        // 2. Demo Admin login succeeds with JWT access + refresh tokens
        MvcResult loginRes = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "alex.rivera@flowguard.io",
                                "password", "FlowguardAdmin!2026"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken", not(emptyOrNullString())))
                .andExpect(jsonPath("$.refreshToken", not(emptyOrNullString())))
                .andExpect(jsonPath("$.user.role").value("ADMIN"))
                .andReturn();

        JsonNode loginJson = objectMapper.readTree(loginRes.getResponse().getContentAsString());
        String accessToken = loginJson.get("accessToken").asText();
        String refreshToken1 = loginJson.get("refreshToken").asText();

        // 3. /me returns current authenticated principal
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("alex.rivera@flowguard.io"));

        // 4. Refresh rotates token
        MvcResult refreshRes = mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", refreshToken1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.refreshToken", not(refreshToken1)))
                .andReturn();

        String refreshToken2 = objectMapper.readTree(refreshRes.getResponse().getContentAsString())
                .get("refreshToken").asText();

        // 5. Reusing rotated refresh token1 fails with 401
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", refreshToken1))))
                .andExpect(status().isUnauthorized());

        // 6. Logout revokes refreshToken2
        mockMvc.perform(post("/api/v1/auth/logout")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", refreshToken2))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("logged_out"));

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", refreshToken2))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void registerCreatesStandardUserWithRbacRestrictionsAndValidation() throws Exception {
        String email = "new.engineer." + System.currentTimeMillis() + "@flowguard.io";

        MvcResult regRes = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "fullName", "Jordan Engineer",
                                "password", "StrongPass!2026",
                                "planCode", "FREE"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.role").value("USER"))
                .andExpect(jsonPath("$.user.plan").value("Free"))
                .andReturn();

        String userToken = objectMapper.readTree(regRes.getResponse().getContentAsString())
                .get("accessToken").asText();

        // USER can read policies
        mockMvc.perform(get("/api/v1/policies")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk());

        // USER is forbidden (403) from creating policies or users
        mockMvc.perform(post("/api/v1/policies")
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SavePolicyRequest(
                                "Unauthorized Policy",
                                "Should fail",
                                "/api/v1/orders",
                                "USER",
                                "User",
                                "Per User ID + API Key",
                                "0.0.0.0/0 (All)",
                                "All Plans",
                                "TOKEN_BUCKET",
                                50,
                                "1 minute",
                                5,
                                "Active",
                                "Production"
                        ))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        // Security regression: self-registration cannot escalate to ENTERPRISE
        String escalEmail = "escalate." + System.currentTimeMillis() + "@flowguard.io";
        MvcResult escalRes = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", escalEmail,
                                "fullName", "Tier Escalator",
                                "password", "StrongPass!2026",
                                "planCode", "ENTERPRISE"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.plan").value("Free"))
                .andReturn();
        String lowToken = objectMapper.readTree(escalRes.getResponse().getContentAsString()).get("accessToken").asText();

        // Security regression: USER cannot mint an API key owned by another user (IDOR -> 403)
        mockMvc.perform(post("/api/v1/api-keys")
                        .header("Authorization", "Bearer " + lowToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Hijacked Admin Key",
                                "userId", "user_admin"
                        ))))
                .andExpect(status().isForbidden());

        // Security regression: USER cannot execute /api/v1/traffic/simulate (ADMIN only -> 403)
        mockMvc.perform(post("/api/v1/traffic/simulate")
                        .header("Authorization", "Bearer " + lowToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "endpoint", "/api/v1/orders",
                                "count", 2,
                                "userId", "user_admin",
                                "burstSpike", false
                        ))))
                .andExpect(status().isForbidden());
    }
}
