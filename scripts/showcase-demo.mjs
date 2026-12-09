#!/usr/bin/env node
/**
 * FLOWGUARD 11-Step Showcase Demonstration Script
 * Usage: node scripts/showcase-demo.mjs [baseUrl]
 */
const baseUrl = process.argv[2] || 'http://localhost:8080';
const adminEmail = process.env.FLOWGUARD_DEMO_ADMIN_EMAIL || 'alex.rivera@flowguard.io';
const adminPassword = process.env.FLOWGUARD_DEMO_ADMIN_PASSWORD || 'FlowguardAdmin!2026';

async function reqJson(url, options = {}) {
  const res = await fetch(url, options);
  const text = await res.text();
  const data = text ? JSON.parse(text) : null;
  return { res, data };
}

async function main() {
  console.log(`\n=== FLOWGUARD Live Showcase Demo (${baseUrl}) ===\n`);

  // 0. Health check
  const { res: hRes, data: health } = await reqJson(`${baseUrl}/actuator/health`);
  if (!hRes.ok) {
    throw new Error(`Backend not healthy at ${baseUrl}/actuator/health (status ${hRes.status}). Start START_FLOWGUARD.bat first.`);
  }
  const { data: sysStatus } = await reqJson(`${baseUrl}/api/v1/system/status`);
  console.log(`[0] System UP | Profile=${sysStatus.activeProfile} | LimiterMode=${sysStatus.limiterMode} | Events=${sysStatus.eventPipelineMode}`);

  // 1. Admin login
  const { res: lRes, data: auth } = await reqJson(`${baseUrl}/api/v1/auth/login`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ email: adminEmail, password: adminPassword }),
  });
  if (!lRes.ok) throw new Error(`Admin login failed (${lRes.status})`);
  const authHeaders = {
    'Content-Type': 'application/json',
    Authorization: `Bearer ${auth.accessToken}`,
  };
  console.log(`[1] Admin Login OK -> ${auth.user.fullName} (${auth.user.role})`);

  // 2. Create Showcase Rate-Limit Policy
  const { res: pRes, data: policy } = await reqJson(`${baseUrl}/api/v1/policies`, {
    method: 'POST',
    headers: authHeaders,
    body: JSON.stringify({
      name: `Showcase Orders Guard ${new Date().toISOString().slice(11, 19)}`,
      description: 'Live demonstration Fixed Window policy (max 5 req/min)',
      endpoint: '/api/v1/orders',
      scopeType: 'USER',
      scopeLabel: 'User',
      userOrKeyScope: 'Per User ID + API Key',
      ipCidr: '0.0.0.0/0 (All)',
      planScope: 'All Plans',
      algorithm: 'Fixed Window',
      maxRequests: 5,
      timeWindow: '1 minute',
      burstCapacity: 0,
      status: 'Active',
      environment: 'Production',
    }),
  });
  if (!pRes.ok) throw new Error(`Policy creation failed (${pRes.status})`);
  console.log(`[2] Created Policy -> ${policy.id}: "${policy.name}" (${policy.algorithm}, ${policy.maxRequests} req/${policy.timeWindow})`);

  // 3. Generate API Key
  const { res: kRes, data: keyRes } = await reqJson(`${baseUrl}/api/v1/api-keys`, {
    method: 'POST',
    headers: authHeaders,
    body: JSON.stringify({
      name: `Showcase Consumer Key ${new Date().toISOString().slice(11, 19)}`,
      userId: 'user_102',
      permissions: 'read:orders, write:payments',
      expiresInDays: 30,
    }),
  });
  if (!kRes.ok) throw new Error(`API key creation failed (${kRes.status})`);
  console.log(`[3] Generated API Key -> ${keyRes.key.maskedPrefix} (SHA-256 stored; raw secret displayed once)`);

  // 4. Send Normal API Requests (within limit: 3 of 5)
  let normalOk = 0;
  for (let i = 1; i <= 3; i++) {
    const r = await fetch(`${baseUrl}/gateway/v1/orders`, { headers: { 'X-API-Key': keyRes.rawSecret } });
    if (r.status === 200) normalOk++;
    if (i === 1) {
      console.log(`[4] Normal Request #1 -> HTTP ${r.status} | Remaining=${r.headers.get('X-RateLimit-Remaining')} | Mode=${r.headers.get('X-Flowguard-Limiter-Mode')}`);
    }
  }
  console.log(`[4] Normal Traffic Summary -> ${normalOk}/3 allowed (HTTP 200)`);

  // 5 & 6. Send Excessive Requests -> Observe HTTP 429 + Retry-After
  let burstOk = 0;
  let burstBlocked = 0;
  for (let i = 1; i <= 7; i++) {
    const r = await fetch(`${baseUrl}/gateway/v1/orders`, { headers: { 'X-API-Key': keyRes.rawSecret } });
    if (r.status === 200) burstOk++;
    else if (r.status === 429) {
      burstBlocked++;
      if (burstBlocked === 1) {
        console.log(`[5-6] Blocked Request -> HTTP 429 Too Many Requests | Retry-After=${r.headers.get('Retry-After')}s | Decision=${r.headers.get('X-Flowguard-Decision')}`);
      }
    }
  }
  console.log(`[5-6] Burst Summary -> Allowed=${burstOk}, Blocked(429)=${burstBlocked}`);

  // 7. Suspicious Traffic Simulation (drives anomaly/incident detection)
  const { data: simRes } = await reqJson(`${baseUrl}/api/v1/traffic/simulate`, {
    method: 'POST',
    headers: authHeaders,
    body: JSON.stringify({
      endpoint: '/api/v1/auth/login',
      count: 26,
      userId: 'user_412',
      burstSpike: true,
    }),
  });
  console.log(`[7] Suspicious Auth Burst Simulated -> Sent=${simRes.totalSent}, Allowed=${simRes.allowedCount}, Blocked(429)=${simRes.blockedCount}`);

  // Wait briefly for @Async analytics & anomaly evaluation
  await new Promise((r) => setTimeout(r, 1200));

  // 8. Updated Analytics Overview
  const { data: overview } = await reqJson(`${baseUrl}/api/v1/analytics/overview?environment=Production&timeRange=Last%2024h`, {
    headers: authHeaders,
  });
  console.log(`[8] Analytics Updated -> Total=${overview.totalRequests}, Allowed=${overview.allowedRequests}, Blocked=${overview.blockedRequests} (${overview.blockedRatePercent}%), AvgLat=${overview.avgLatencyMs}ms`);

  // 9. Anomalies & Incidents
  const { data: anomalies } = await reqJson(`${baseUrl}/api/v1/intelligence/anomalies`, { headers: authHeaders });
  const { data: incidents } = await reqJson(`${baseUrl}/api/v1/incidents`, { headers: authHeaders });
  console.log(`[9] Intelligence & Alerts -> ${anomalies.length} anomalies recorded | ${incidents.length} incidents (${incidents.filter((i) => i.status === 'Active').length} active)`);

  // 10. Gemini Operational Copilot
  const { data: gemini } = await reqJson(`${baseUrl}/api/v1/gemini/chat`, {
    method: 'POST',
    headers: authHeaders,
    body: JSON.stringify({
      message: 'Analyze recent 429 blocks, active incidents, and recommend a safe rate-limit update.',
      history: [],
      environment: 'Production',
      timeRange: 'Last 24h',
    }),
  });
  console.log(`[10] Gemini Copilot (${gemini.geminiLive ? 'LIVE GEMINI' : 'BACKEND-GROUNDED FALLBACK'}) -> Tools=${JSON.stringify(gemini.toolsUsed)}`);
  if (gemini.recommendation) {
    console.log(`     Recommendation: ${gemini.recommendation.title} -> ${gemini.recommendation.description}`);
  }

  // 11. System Health & Service Nodes
  const { data: services } = await reqJson(`${baseUrl}/api/v1/services`, { headers: authHeaders });
  console.log(`[11] Service Health -> ${services.map((s) => `${s.slug}:${s.status}`).join(', ')}`);

  // Clean up temporary demo policy so repeated runs stay consistent
  await fetch(`${baseUrl}/api/v1/policies/${encodeURIComponent(policy.id)}`, {
    method: 'DELETE',
    headers: authHeaders,
  });

  console.log('\n=== Showcase Demo Completed Successfully. Open http://localhost:5173 to inspect live charts & logs! ===\n');
}

main().catch((err) => {
  console.error('\n[ERROR]', err.message);
  process.exit(1);
});
