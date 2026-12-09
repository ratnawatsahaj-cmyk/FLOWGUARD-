-- FLOWGUARD Development & Demonstration Seed Data
-- Note: Demo credentials are provisioned/updated via DemoDataInitializer using BCrypt and configurable env vars.

INSERT INTO subscription_plans (code, name, max_requests_per_minute, burst_capacity, monthly_quota, price_monthly_usd, description) VALUES
('FREE', 'Free', 60, 10, 100000, 0, 'Baseline rate-limited tier for evaluation and sandbox integrations.'),
('PRO', 'Pro', 120, 30, 5000000, 99, 'Production API tier with burst tolerance and priority routing.'),
('ENTERPRISE', 'Enterprise', 2500, 250, 100000000, 799, 'High-throughput dedicated tier with custom SLOs and distributed edge enforcement.');

INSERT INTO rate_limit_policies (
    policy_code, name, description, endpoint_pattern, scope_type, scope_label,
    user_or_key_scope, ip_cidr, plan_scope, algorithm, max_requests, window_seconds,
    time_window_label, burst_capacity, status, environment, utilization_percent, blocked_24h
) VALUES
('pol-1', 'Payment API Burst Guard', 'Protects payment intent creation against credential stuffing and automated card testing bursts.', '/api/v1/payments', 'ENDPOINT', 'Endpoint', 'Per User ID + API Key', '0.0.0.0/0 (All)', 'Pro & Free', 'TOKEN_BUCKET', 120, 60, '1 minute', 30, 'ACTIVE', 'Production', 68, 12),
('pol-2', 'Auth Brute-Force Shield', 'Mitigates distributed credential stuffing attempts on authentication endpoints.', '/api/v1/auth/login', 'IP', 'IP', 'Per IP Address (CIDR)', '0.0.0.0/0 (All)', 'All Plans', 'SLIDING_WINDOW', 20, 60, '1 minute', 5, 'ACTIVE', 'Production', 45, 8),
('pol-3', 'Free Tier Global Quota', 'Enforces baseline minute-level quota across all public endpoints for Free tier consumers.', 'All Endpoints', 'PLAN', 'Subscription', 'Per User ID + API Key', '0.0.0.0/0 (All)', 'Free Only', 'FIXED_WINDOW', 60, 60, '1 minute', 10, 'ACTIVE', 'Production', 32, 4),
('pol-4', 'Analytics Export Smoothing', 'Smooths heavy analytical export queries into worker queues.', '/api/v1/analytics', 'USER', 'User', 'Per User ID + API Key', '10.24.0.0/16', 'All Plans', 'LEAKY_BUCKET', 30, 60, '1 minute', 5, 'PAUSED', 'Production', 15, 0);

INSERT INTO registered_services (slug, name, base_url, status, cpu_percent, memory_percent, rps, avg_latency_ms, error_rate_percent, pods, environment) VALUES
('api-gateway', 'API Gateway', 'http://localhost:8080/gateway', 'HEALTHY', 24, 48, 42, 14.0, 0.2, 3, 'Production'),
('auth-service', 'Authentication Service', 'http://localhost:8080/api/v1/auth', 'HEALTHY', 18, 41, 12, 19.0, 0.1, 2, 'Production'),
('rate-limiter', 'Rate Limiter Engine', 'redis://localhost:6379', 'HEALTHY', 16, 39, 42, 1.8, 0.0, 3, 'Production'),
('user-service', 'User & Policy Service', 'http://localhost:8080/api/v1/users', 'HEALTHY', 15, 36, 9, 21.0, 0.0, 2, 'Production'),
('analytics-service', 'Analytics Consumer', 'kafka://localhost:9092', 'HEALTHY', 29, 54, 18, 34.0, 0.1, 2, 'Production'),
('ai-ml-service', 'Anomaly Detection Engine', 'http://localhost:8080/api/v1/intelligence', 'HEALTHY', 21, 45, 4, 28.0, 0.0, 2, 'Production'),
('gemini-assistant', 'Gemini Operational Copilot', 'https://generativelanguage.googleapis.com', 'HEALTHY', 12, 32, 2, 210.0, 0.0, 1, 'Production'),
('notification-service', 'Incident & Audit Service', 'http://localhost:8080/api/v1/incidents', 'HEALTHY', 11, 28, 5, 16.0, 0.0, 1, 'Production');

INSERT INTO workspace_settings (
    platform_name, timezone, org_slug, enforce_hardware_mfa, mask_secrets,
    pager_duty_webhook, slack_alerts, redis_sync_interval_ms,
    require_admin_approval_for_ai, anomaly_sensitivity
) VALUES (
    'FLOWGUARD Production Control Plane',
    'UTC (Coordinated Universal Time)',
    'flowguard-enterprise',
    TRUE,
    TRUE,
    TRUE,
    TRUE,
    400,
    TRUE,
    85
);

INSERT INTO anomaly_records (
    anomaly_code, anomaly_type, severity, affected_endpoint, affected_user_code,
    risk_score, observed_value, baseline_mean, baseline_std_dev, z_score,
    frequency_label, evidence, recommended_action, environment
) VALUES
('anom-1', 'Payment Burst Scraping', 'CRITICAL', '/api/v1/payments', 'user_102', 92, 412.0, 88.0, 34.0, 9.53, '412 req/min', 'Observed 412 req/min vs rolling mean 88 req/min (z=9.53) across rotating burst requests.', 'Tighten Burst Cap (Pending)', 'Production'),
('anom-2', 'Credential Stuffing Spike', 'HIGH', '/api/v1/auth/login', 'user_412', 78, 148.0, 22.0, 14.0, 9.00, '148 req/min', '401 response ratio elevated above baseline on /api/v1/auth/login.', 'Enforce IP Sliding Window', 'Production');

INSERT INTO incidents (
    incident_code, title, short_title, severity, status, status_detail,
    service_slug, affected_services, endpoint, description, ai_summary,
    root_cause, remediation_steps, target_policy_code, environment
) VALUES
('INC-4821', 'Payment API P99 Latency Spike & Burst Saturation', 'Payment API P99 Latency Spike', 'CRITICAL', 'INVESTIGATING', 'Active · Investigating', 'api-gateway', 'api-gateway, rate-limiter', '/api/v1/payments', 'P99 response time on /api/v1/payments exceeded 220ms threshold following an unthrottled burst from user_102.', 'Unthrottled burst from user_102 saturated payment worker pool. Tightening burst cap to 12 tokens recommended.', 'Token Bucket burst capacity (30 tokens) allowed concurrent retries from user_102 before 429 throttling engaged.', '1. Reduce burst_capacity: 30 -> 12||2. Switch or enforce 60 req/min ceiling', 'pol-1', 'Production'),
('INC-4819', 'Credential Stuffing Burst on /auth/login', 'Credential Stuffing Burst on /auth/login', 'HIGH', 'OPEN', 'Active · Open', 'auth-service', 'auth-service, api-gateway', '/api/v1/auth/login', 'Elevated 401 failure rate detected on /api/v1/auth/login.', 'Automated login burst detected. Sliding Window IP rule tightening recommended.', 'Low-rate distributed retries staying near per-IP threshold.', '1. Tighten /api/v1/auth/login Sliding Window: 20 -> 10 req/min||2. Review IP CIDR blocks', 'pol-2', 'Production');

INSERT INTO incident_timeline_entries (incident_id, tone, message) VALUES
(1, 'DANGER', 'Statistical anomaly detector flagged /api/v1/payments latency & burst z-score > 2.2.'),
(1, 'WARNING', 'Consumer user_102 risk score elevated to 92/100.'),
(2, 'WARNING', '401 failure spike detected on auth-service (/api/v1/auth/login).');

INSERT INTO ai_recommendations (
    rec_code, title, confidence, expected_impact, problem, suggested_config,
    target_policy_code, suggested_max_requests, suggested_burst, status
) VALUES
('rec-1', 'Tighten Burst Cap on /api/v1/payments', 94, '-62% abuse traffic', 'user_102 triggered high-concurrency bursts on /api/v1/payments.', 'Reduce Burst Capacity from 30 -> 12 tokens; Max Requests 60 req/min.', 'pol-1', 60, 12, 'PENDING_APPROVAL'),
('rec-2', 'Tighten IP Shield on /api/v1/auth/login', 89, '-78% 401 failures', 'Elevated failed login attempts targeting /api/v1/auth/login.', 'Sliding Window 10 req/min with burst 2.', 'pol-2', 10, 2, 'PENDING_APPROVAL');
