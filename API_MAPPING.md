# FLOWGUARD — Screen-to-API & Persistence Mapping

This matrix connects every preserved frontend page (`src/pages/`) to `src/api/client.ts`, the Spring Boot REST Controller, Service layer, and primary PostgreSQL/H2 tables.

| # | Screen (`src/pages/`) | Frontend API Client (`src/api/client.ts`) | Backend Endpoint(s) | Controller & Service | Primary Database Tables / Infra |
|---|---|---|---|---|---|
| 1 | `LoginPage.tsx` | `authApi.login`, `authApi.register`, `authApi.demoConfig` | `POST /api/v1/auth/login`, `POST /api/v1/auth/register`, `GET /api/v1/auth/demo-config` | `AuthController` -> `AuthService` | `app_users`, `refresh_tokens`, `subscription_plans`, `audit_logs` |
| 2 | `OverviewPage.tsx` | `analyticsApi.overview`, `trafficApi.simulate` | `GET /api/v1/analytics/overview`, `POST /api/v1/traffic/simulate` | `AnalyticsController`, `TrafficController` -> `AnalyticsService`, `GatewayRequestProcessor` | `analytics_buckets`, `traffic_events`, `incidents`, `api_keys` |
| 3 | `ApiTrafficPage.tsx` | `trafficApi.logs`, `trafficApi.simulate` | `GET /api/v1/traffic/logs`, `POST /api/v1/traffic/simulate`, `/gateway/v1/*` | `TrafficController`, `GatewayDemoController` -> `GatewayRequestProcessor` | `traffic_events`, `rate_limit_policies`, Redis Lua / fallback |
| 4 | `RateLimitingPage.tsx` | `policiesApi.list`, `policiesApi.toggle`, `policiesApi.remove` | `GET /api/v1/policies`, `PATCH /api/v1/policies/{id}/toggle`, `DELETE /api/v1/policies/{id}` | `PolicyController` -> `PolicyService` | `rate_limit_policies`, `audit_logs` |
| 5 | `CreatePolicyPage.tsx` | `policiesApi.create`, `policiesApi.update` | `POST /api/v1/policies`, `PUT /api/v1/policies/{id}` | `PolicyController` -> `PolicyService` | `rate_limit_policies`, `audit_logs` |
| 6 | `MicroservicesPage.tsx` | `servicesApi.list`, `servicesApi.failures`, `systemApi.status` | `GET /api/v1/services`, `GET /api/v1/services/failures`, `GET /api/v1/system/status` | `ServiceHealthController` -> `MicroserviceHealthService` | `registered_services`, `traffic_events`, live Redis/DB/Kafka probes |
| 7 | `AiIntelligencePage.tsx` | `intelligenceApi.anomalies`, `riskConsumers`, `recommendations`, `approve`, `reject` | `GET /api/v1/intelligence/anomalies`, `/risk-consumers`, `/recommendations`, `POST .../approve`, `.../reject` | `IntelligenceController` -> `AnomalyDetectionService` | `anomaly_records`, `ai_recommendations`, `rate_limit_policies`, `audit_logs` |
| 8 | `GeminiAssistantPage.tsx` | `geminiApi.chat` | `POST /api/v1/gemini/chat` | `GeminiController` -> `GeminiAssistantService` | Telemetry from Analytics, Policy, Incident, Health, Anomaly services + Google Gemini API |
| 9 | `IncidentsPage.tsx` | `incidentsApi.list`, `incidentsApi.create`, `incidentsApi.updateStatus` | `GET /api/v1/incidents`, `POST /api/v1/incidents`, `PATCH /api/v1/incidents/{id}/status` | `IncidentController` -> `IncidentService` | `incidents`, `incident_timeline_entries`, `audit_logs` |
| 10 | `IncidentDetailsPage.tsx` | `incidentsApi.get`, `incidentsApi.updateStatus` | `GET /api/v1/incidents/{id}`, `PATCH /api/v1/incidents/{id}/status` | `IncidentController` -> `IncidentService` | `incidents`, `incident_timeline_entries`, `audit_logs` |
| 11 | `AnalyticsPage.tsx` | `analyticsApi.reports`, `analyticsApi.exportCsvUrl` | `GET /api/v1/analytics/reports`, `GET /api/v1/analytics/reports/export` | `AnalyticsController` -> `AnalyticsService` | `analytics_buckets`, `traffic_events` |
| 12 | `UsersPlansPage.tsx` | `usersApi.list`, `listPlans`, `create`, `updateStatus`, `updatePlan` | `GET /api/v1/plans`, `GET/POST /api/v1/users`, `PATCH /api/v1/users/{id}/status`, `/plan` | `UserController` -> `UserService` | `app_users`, `subscription_plans`, `audit_logs` |
| 13 | `ApiKeysPage.tsx` | `apiKeysApi.list`, `create`, `rotate`, `revoke` | `GET/POST /api/v1/api-keys`, `POST /api/v1/api-keys/{id}/rotate`, `.../revoke` | `ApiKeyController` -> `ApiKeyService` | `api_keys`, `app_users`, `audit_logs` |
| 14 | `AuditLogsPage.tsx` | `auditApi.list` | `GET /api/v1/audit-logs?category=&search=&page=&size=` | `AuditLogController` -> `AuditLogService` | `audit_logs` |
| 15 | `SettingsPage.tsx` | `settingsApi.get`, `settingsApi.update` | `GET /api/v1/settings`, `PUT /api/v1/settings` | `SettingsController` -> `SettingsService` | `workspace_settings`, `audit_logs` |

## Additional Gateway & Observability Endpoints

- `GET/POST /gateway/v1/payments`, `/gateway/v1/orders`, `/gateway/v1/auth/login`, `/gateway/v1/products`, `/gateway/v1/analytics`, `/gateway/v1/users`: Public demonstration gateway routes enforced by `GatewayRequestProcessor` (`GatewayDemoController`).
- `POST /api/v1/auth/refresh`, `POST /api/v1/auth/logout`, `GET /api/v1/auth/me`: Session token rotation, revocation, and current user summary.
- `GET /actuator/health`, `GET /actuator/prometheus`: Health checks and Micrometer Prometheus metrics exposition.
