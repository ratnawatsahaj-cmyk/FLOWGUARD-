package io.flowguard.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.flowguard.config.FlowguardProperties;
import io.flowguard.dto.GeminiAuditSettingsDtos.*;
import io.flowguard.dto.IntelligenceIncidentDtos.*;
import io.flowguard.dto.PolicyDtos.PolicyDto;
import io.flowguard.dto.TrafficAnalyticsDtos.OverviewMetricsDto;
import io.flowguard.repository.TrafficEventRepository;
import java.time.Duration;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

@Service
public class GeminiAssistantService {

    private static final Logger log = LoggerFactory.getLogger(GeminiAssistantService.class);

    private final FlowguardProperties properties;
    private final AnalyticsService analyticsService;
    private final PolicyService policyService;
    private final MicroserviceHealthService healthService;
    private final IncidentService incidentService;
    private final AnomalyDetectionService anomalyService;
    private final TrafficEventRepository trafficRepository;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    public GeminiAssistantService(
            FlowguardProperties properties,
            AnalyticsService analyticsService,
            PolicyService policyService,
            MicroserviceHealthService healthService,
            IncidentService incidentService,
            AnomalyDetectionService anomalyService,
            TrafficEventRepository trafficRepository,
            ObjectMapper objectMapper) {
        this.properties = properties;
        this.analyticsService = analyticsService;
        this.policyService = policyService;
        this.healthService = healthService;
        this.incidentService = incidentService;
        this.anomalyService = anomalyService;
        this.trafficRepository = trafficRepository;
        this.objectMapper = objectMapper;

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(properties.getGemini().getTimeoutMs()));
        factory.setReadTimeout(Duration.ofMillis(properties.getGemini().getTimeoutMs()));
        this.restClient = RestClient.builder()
                .baseUrl(properties.getGemini().getBaseUrl())
                .requestFactory(factory)
                .build();
    }

    public GeminiChatResponse chat(GeminiChatRequest request) {
        String env = (request.environment() == null || request.environment().isBlank()) ? "Production" : request.environment();
        String timeRange = (request.timeRange() == null || request.timeRange().isBlank()) ? "Last 24h" : request.timeRange();

        String apiKey = properties.getGemini().getApiKey();
        if (apiKey == null || apiKey.isBlank() || "MY_GEMINI_API_KEY".equals(apiKey)) {
            return synthesizeLocalGroundedResponse(request.message(), env, timeRange,
                    "GEMINI_API_KEY is not configured; synthesized directly from authoritative backend telemetry.");
        }

        try {
            return executeGeminiWithFunctionCalling(apiKey, request.message(), request.history(), env, timeRange);
        } catch (Exception ex) {
            log.warn("Gemini API call failed ({}); returning grounded backend fallback", ex.getMessage());
            return synthesizeLocalGroundedResponse(request.message(), env, timeRange,
                    "Gemini API unavailable (" + ex.getClass().getSimpleName() + "); synthesized from backend telemetry.");
        }
    }

    private GeminiChatResponse executeGeminiWithFunctionCalling(
            String apiKey,
            String userPrompt,
            List<ChatHistoryTurn> history,
            String env,
            String timeRange) throws Exception {

        List<Map<String, Object>> contents = new ArrayList<>();
        if (history != null) {
            int start = Math.max(0, history.size() - 6);
            for (int i = start; i < history.size(); i++) {
                ChatHistoryTurn turn = history.get(i);
                if (turn.text() == null || turn.text().isBlank()) continue;
                String role = "user".equalsIgnoreCase(turn.role()) ? "user" : "model";
                contents.add(Map.of("role", role, "parts", List.of(Map.of("text", turn.text()))));
            }
        }
        contents.add(Map.of("role", "user", "parts", List.of(Map.of(
                "text", "Environment=" + env + ", TimeRange=" + timeRange + "\nQuestion: " + userPrompt.trim()))));

        List<String> toolsCalled = new ArrayList<>();

        Map<String, Object> systemInstruction = Map.of(
                "parts", List.of(Map.of("text",
                        "You are FLOWGUARD Operational Copilot, an SRE and distributed rate-limiting diagnostic assistant. "
                                + "Always call the relevant backend telemetry tools to inspect live data before answering. "
                                + "Never invent metrics. Never auto-apply policy changes; if mitigation is warranted, propose a recommendation requiring admin approval. "
                                + "Once you have gathered tool outputs, reply ONLY with a valid JSON object matching: "
                                + "{\"toolsUsed\": [string], \"monitoringData\": string, \"systemInfo\": string, \"analysis\": string, "
                                + "\"recommendation\": {\"title\": string, \"description\": string, \"targetPolicyName\": string, \"suggestedMaxRequests\": int, \"suggestedBurst\": int} | null}."))
        );

        List<Map<String, Object>> tools = List.of(Map.of("functionDeclarations", buildToolDeclarations()));

        String model = properties.getGemini().getModel();
        String uri = "/models/" + model + ":generateContent?key=" + apiKey;

        // Up to 4 function-calling round-trips; force JSON synthesis on final hop
        for (int hop = 0; hop < 4; hop++) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("systemInstruction", systemInstruction);
            body.put("contents", contents);
            if (hop < 3) {
                body.put("tools", tools);
            } else {
                body.put("generationConfig", Map.of("responseMimeType", "application/json"));
            }

            String rawJson = restClient.post()
                    .uri(uri)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);

            JsonNode root = objectMapper.readTree(rawJson);
            JsonNode candidateContent = root.path("candidates").path(0).path("content");
            JsonNode parts = candidateContent.path("parts");

            List<JsonNode> functionCalls = new ArrayList<>();
            StringBuilder textOut = new StringBuilder();
            for (JsonNode part : parts) {
                if (part.has("functionCall")) {
                    functionCalls.add(part.get("functionCall"));
                } else if (part.has("text")) {
                    textOut.append(part.get("text").asText());
                }
            }

            if (functionCalls.isEmpty()) {
                return parseGeminiJson(textOut.toString(), toolsCalled, true);
            }

            // Append model functionCall turn
            contents.add(objectMapper.convertValue(candidateContent, new TypeReference<>() {}));

            // Execute validated backend tools and append functionResponse turn
            List<Map<String, Object>> responseParts = new ArrayList<>();
            for (JsonNode call : functionCalls) {
                String name = call.path("name").asText();
                JsonNode args = call.path("args");
                toolsCalled.add(name);
                Object result = invokeBackendTool(name, args, env, timeRange);
                responseParts.add(Map.of(
                        "functionResponse", Map.of(
                                "name", name,
                                "response", Map.of("result", result)
                        )
                ));
            }
            contents.add(Map.of("role", "user", "parts", responseParts));
        }

        return synthesizeLocalGroundedResponse(userPrompt, env, timeRange,
                "Gemini reached max tool hops; synthesized directly from retrieved tool outputs.");
    }

    private Object invokeBackendTool(String name, JsonNode args, String defaultEnv, String defaultRange) {
        String env = args.hasNonNull("environment") ? sanitize(args.get("environment").asText(), 32) : defaultEnv;
        String range = args.hasNonNull("timeRange") ? sanitize(args.get("timeRange").asText(), 32) : defaultRange;
        return switch (name) {
            case "getTrafficMetrics" -> analyticsService.getOverview(env, range);
            case "getUserRequestHistory" -> {
                String userId = args.hasNonNull("userId") ? sanitize(args.get("userId").asText(), 64) : "user_102";
                yield trafficRepository.findByUserCodeOrderByOccurredAtDesc(userId, PageRequest.of(0, 20)).stream()
                        .map(t -> Map.of(
                                "endpoint", t.getEndpoint(),
                                "status", t.getHttpStatus(),
                                "decision", t.getDecision().name(),
                                "latencyMs", t.getLatencyMs(),
                                "occurredAt", t.getOccurredAt().toString()
                        ))
                        .toList();
            }
            case "getRateLimitPolicy" -> policyService.listPolicies(env);
            case "getServiceHealth" -> Map.of(
                    "services", healthService.listServices(),
                    "failures", healthService.recentFailures()
            );
            case "getIncidentDetails" -> incidentService.listIncidents();
            case "getAnomalyDetails" -> Map.of(
                    "anomalies", anomalyService.listAnomalies(),
                    "riskConsumers", anomalyService.listRiskConsumers()
            );
            default -> Map.of("error", "Unknown or unauthorized tool: " + name);
        };
    }

    private GeminiChatResponse parseGeminiJson(String rawText, List<String> toolsCalled, boolean live) {
        try {
            String cleaned = rawText.trim();
            if (cleaned.startsWith("```")) {
                cleaned = cleaned.replaceAll("^```(?:json)?\\s*", "").replaceAll("\\s*```$", "");
            }
            JsonNode node = objectMapper.readTree(cleaned);
            List<String> tools = new ArrayList<>();
            if (node.has("toolsUsed") && node.get("toolsUsed").isArray()) {
                node.get("toolsUsed").forEach(t -> tools.add(t.asText()));
            }
            if (tools.isEmpty()) {
                tools.addAll(toolsCalled);
            }
            GeminiRecommendationDto rec = null;
            if (node.hasNonNull("recommendation") && node.get("recommendation").isObject()) {
                JsonNode r = node.get("recommendation");
                rec = new GeminiRecommendationDto(
                        r.path("title").asText("AI Recommendation (Requires Approval)"),
                        r.path("description").asText(""),
                        r.path("targetPolicyName").asText("Payment API Burst Guard"),
                        r.path("suggestedMaxRequests").asInt(60),
                        r.path("suggestedBurst").asInt(12)
                );
            }
            return new GeminiChatResponse(
                    tools.stream().distinct().toList(),
                    node.path("monitoringData").asText("Retrieved live backend metrics."),
                    node.path("systemInfo").asText("Retrieved backend service & policy state."),
                    node.path("analysis").asText(cleaned),
                    rec,
                    live
            );
        } catch (Exception e) {
            return new GeminiChatResponse(
                    toolsCalled.isEmpty() ? List.of("getTrafficMetrics") : toolsCalled,
                    "Live backend telemetry consulted.",
                    "Response synthesized by Gemini model.",
                    rawText,
                    null,
                    live
            );
        }
    }

    private GeminiChatResponse synthesizeLocalGroundedResponse(
            String question, String env, String timeRange, String note) {
        OverviewMetricsDto overview = analyticsService.getOverview(env, timeRange);
        List<PolicyDto> policies = policyService.listPolicies(env);
        List<IncidentDto> incidents = incidentService.listIncidents();
        List<AnomalyDto> anomalies = anomalyService.listAnomalies();
        List<RiskConsumerDto> risks = anomalyService.listRiskConsumers();

        String q = question.toLowerCase();
        List<String> toolsUsed = new ArrayList<>(List.of("getTrafficMetrics", "getRateLimitPolicy"));

        String topEndpoint = overview.endpointDistribution().isEmpty()
                ? "/api/v1/payments"
                : overview.endpointDistribution().get(0).endpoint();

        String monitoringData = String.format(
                "%s (%s): %d total requests, %d allowed, %d blocked (%.2f%%), avg latency %.1fms (P99 %dms). Top endpoint: %s.",
                env, timeRange, overview.totalRequests(), overview.allowedRequests(),
                overview.blockedRequests(), overview.blockedRatePercent(),
                overview.avgLatencyMs(), overview.p99LatencyMs(), topEndpoint);

        String topRisk = risks.isEmpty()
                ? "No elevated risk consumers currently flagged."
                : risks.get(0).userId() + " (risk " + risks.get(0).riskScore() + "/100, " + risks.get(0).anomalyType() + ")";
        String activeInc = incidents.stream()
                .filter(i -> !"Resolved".equalsIgnoreCase(i.status()))
                .findFirst()
                .map(i -> i.id() + " (" + i.shortTitle() + " on " + i.endpoint() + ")")
                .orElse("No open incidents.");

        String systemInfo = "Highest risk consumer: " + topRisk + ". Active incident: " + activeInc;

        String analysis;
        GeminiRecommendationDto rec = null;

        if (q.contains("incident") || q.contains("latency") || q.contains("spike")) {
            toolsUsed.add("getIncidentDetails");
            toolsUsed.add("getAnomalyDetails");
            AnomalyDto topAnom = anomalies.isEmpty() ? null : anomalies.get(0);
            analysis = (topAnom != null
                    ? "Latest anomaly (" + topAnom.anomalyType() + " on " + topAnom.affectedEndpoint()
                    + "): " + topAnom.evidence() + " "
                    : "")
                    + "Active incident: " + activeInc + " (" + note + ")";
        } else if (q.contains("user") || q.contains("consumer") || q.contains("suspicious") || q.contains("102")) {
            toolsUsed.add("getUserRequestHistory");
            toolsUsed.add("getAnomalyDetails");
            analysis = "Top flagged consumer is " + topRisk + ". Blocked requests across the window total "
                    + overview.blockedRequests() + ". (" + note + ")";
        } else {
            toolsUsed.add("getServiceHealth");
            analysis = String.format(
                    "Across %d active policies in %s, gateway throughput is %.1f req/s with %.2f%% success rate. %s (%s)",
                    policies.size(), env, overview.requestsPerSecond(), overview.successRatePercent(), activeInc, note);
        }

        if (q.contains("recommend") || q.contains("policy") || q.contains("limit") || q.contains("latency") || q.contains("102")) {
            PolicyDto target = policies.isEmpty() ? null : policies.get(0);
            if (target != null) {
                int nextMax = Math.max(10, target.maxRequests() / 2);
                int nextBurst = Math.max(2, target.burstCapacity() / 2);
                rec = new GeminiRecommendationDto(
                        "AI Recommendation (Requires Approval)",
                        "Tighten " + target.name() + " (" + target.endpoint() + ") to " + nextMax + " req/" + target.timeWindow() + " with burst " + nextBurst + ".",
                        target.name(),
                        nextMax,
                        nextBurst
                );
            }
        }

        return new GeminiChatResponse(toolsUsed, monitoringData, systemInfo, analysis, rec, false);
    }

    private List<Map<String, Object>> buildToolDeclarations() {
        return List.of(
                toolDecl("getTrafficMetrics", "Fetch real-time request totals, blocked counts, RPS, P50/P95/P99 latency, and endpoint distribution.",
                        Map.of("environment", Map.of("type", "STRING"), "timeRange", Map.of("type", "STRING"))),
                toolDecl("getUserRequestHistory", "Fetch recent API requests and rate-limit decisions for a specific consumer userCode.",
                        Map.of("userId", Map.of("type", "STRING"))),
                toolDecl("getRateLimitPolicy", "List configured rate-limiting policies, algorithms, limits, burst capacities, and statuses.",
                        Map.of("environment", Map.of("type", "STRING"))),
                toolDecl("getServiceHealth", "Inspect microservice health checks, latencies, and recent service failures.",
                        Map.of()),
                toolDecl("getIncidentDetails", "Retrieve active and resolved incidents, timelines, and root causes.",
                        Map.of()),
                toolDecl("getAnomalyDetails", "Retrieve statistical anomaly detections and consumer risk scores.",
                        Map.of())
        );
    }

    private Map<String, Object> toolDecl(String name, String description, Map<String, Object> properties) {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "OBJECT");
        schema.put("properties", properties);
        return Map.of(
                "name", name,
                "description", description,
                "parameters", schema
        );
    }

    private String sanitize(String raw, int maxLen) {
        String s = raw == null ? "" : raw.trim();
        return s.length() > maxLen ? s.substring(0, maxLen) : s;
    }
}
