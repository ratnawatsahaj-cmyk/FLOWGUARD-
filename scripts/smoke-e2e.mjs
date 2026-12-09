import { execFileSync, spawn } from 'node:child_process';
import assert from 'node:assert/strict';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '..');
const JAR = path.join(ROOT, 'backend', 'target', 'flowguard-backend-1.0.0.jar');
const BACKEND_URL = 'http://127.0.0.1:18080';
const FRONTEND_URL = 'http://127.0.0.1:15173';

async function waitForHealth(url, timeoutMs = 45000) {
  const start = Date.now();
  while (Date.now() - start < timeoutMs) {
    try {
      const res = await fetch(url);
      if (res.ok) return await res.json();
    } catch {
      // retry
    }
    await new Promise((r) => setTimeout(r, 800));
  }
  throw new Error(`Timed out waiting for ${url}`);
}

async function main() {
  const backendLogs = [];
  const backend = spawn('java', [
    '-jar',
    JAR,
    '--spring.profiles.active=local',
    '--server.port=18080',
    '--spring.datasource.url=jdbc:h2:mem:flowguard_smoke;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1',
  ], { cwd: path.join(ROOT, 'backend'), stdio: ['ignore', 'pipe', 'pipe'] });

  backend.stdout.on('data', (d) => backendLogs.push(d.toString()));
  backend.stderr.on('data', (d) => backendLogs.push(d.toString()));

  let vite = null;
  try {
    const health = await waitForHealth(`${BACKEND_URL}/actuator/health`, 60000);
    console.log('1. /actuator/health:', JSON.stringify(health));
    assert.equal(health.status, 'UP');

    const sysRes = await fetch(`${BACKEND_URL}/api/v1/system/status`);
    assert.equal(sysRes.status, 200);
    const sys = await sysRes.json();
    console.log('2. /api/v1/system/status:', JSON.stringify(sys));
    assert.equal(sys.databaseUp, true);

    const loginRes = await fetch(`${BACKEND_URL}/api/v1/auth/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ email: 'alex.rivera@flowguard.io', password: 'FlowguardAdmin!2026' }),
    });
    assert.equal(loginRes.status, 200);
    const auth = await loginRes.json();
    console.log('3. Login user:', auth.user.email, auth.user.role);
    const headers = {
      'Content-Type': 'application/json',
      Authorization: `Bearer ${auth.accessToken}`,
    };

    const polRes = await fetch(`${BACKEND_URL}/api/v1/policies`, {
      method: 'POST',
      headers,
      body: JSON.stringify({
        name: 'Smoke Test Fixed Window Policy',
        description: 'Live smoke test policy',
        endpoint: '/api/v1/orders',
        scopeType: 'USER',
        scopeLabel: 'User',
        userOrKeyScope: 'Per User ID + API Key',
        ipCidr: '0.0.0.0/0 (All)',
        planScope: 'All Plans',
        algorithm: 'Fixed Window',
        maxRequests: 4,
        timeWindow: '1 minute',
        burstCapacity: 0,
        status: 'Active',
        environment: 'Production',
      }),
    });
    assert.equal(polRes.status, 201);
    const createdPolicy = await polRes.json();
    console.log('4. Created policy:', createdPolicy.id, createdPolicy.name);

    const keyRes = await fetch(`${BACKEND_URL}/api/v1/api-keys`, {
      method: 'POST',
      headers,
      body: JSON.stringify({
        name: 'Smoke API Key',
        userId: 'user_102',
        permissions: 'read:orders, write:payments',
        expiresInDays: 7,
      }),
    });
    assert.equal(keyRes.status, 201);
    const keyData = await keyRes.json();
    assert.ok(keyData.rawSecret.startsWith('fg_live_'));
    console.log('5. Created API key:', keyData.key.maskedPrefix);

    let gwAllowed = 0;
    let gwBlocked = 0;
    for (let i = 0; i < 6; i++) {
      const gw = await fetch(`${BACKEND_URL}/gateway/v1/orders`, {
        headers: { 'X-API-Key': keyData.rawSecret },
      });
      if (gw.status === 200) gwAllowed++;
      else if (gw.status === 429) {
        gwBlocked++;
        assert.ok(gw.headers.get('Retry-After'));
        assert.equal(gw.headers.get('X-Flowguard-Decision'), 'BLOCKED');
      }
    }
    console.log(`6. Gateway /gateway/v1/orders -> allowed=${gwAllowed}, blocked=${gwBlocked}`);
    assert.equal(gwAllowed, 4);
    assert.equal(gwBlocked, 2);

    let authAllowed = 0;
    let authBlocked = 0;
    for (let i = 0; i < 25; i++) {
      const r = await fetch(`${BACKEND_URL}/gateway/v1/auth/login?userId=user_412`, { method: 'POST' });
      if (r.status === 200) authAllowed++;
      else if (r.status === 429) authBlocked++;
    }
    console.log(`7. Gateway /gateway/v1/auth/login (25 reqs) -> allowed=${authAllowed}, blocked=${authBlocked}`);
    assert.equal(authAllowed, 20);
    assert.equal(authBlocked, 5);

    const overviewRes = await fetch(`${BACKEND_URL}/api/v1/analytics/overview?environment=Production&timeRange=Last%2024h`, { headers });
    assert.equal(overviewRes.status, 200);
    const overview = await overviewRes.json();
    console.log('8. Analytics overview totalRequests:', overview.totalRequests, 'blockedRequests:', overview.blockedRequests);
    assert.ok(overview.totalRequests > 24);

    const geminiRes = await fetch(`${BACKEND_URL}/api/v1/gemini/chat`, {
      method: 'POST',
      headers,
      body: JSON.stringify({
        message: 'Summarize active incidents and top risk consumer.',
        history: [],
        environment: 'Production',
        timeRange: 'Last 24h',
      }),
    });
    assert.equal(geminiRes.status, 200);
    const gem = await geminiRes.json();
    console.log('9. Gemini response toolsUsed:', JSON.stringify(gem.toolsUsed));
    assert.ok(Array.isArray(gem.toolsUsed) && gem.toolsUsed.length > 0);

    const delRes = await fetch(`${BACKEND_URL}/api/v1/policies/${encodeURIComponent(createdPolicy.id)}`, {
      method: 'DELETE',
      headers,
    });
    assert.equal(delRes.status, 204);

    vite = spawn(process.platform === 'win32' ? 'cmd.exe' : 'npx',
      process.platform === 'win32'
        ? ['/c', 'npx', 'vite', '--host', '127.0.0.1', '--port', '15173', '--strictPort']
        : ['vite', '--host', '127.0.0.1', '--port', '15173', '--strictPort'],
      {
        cwd: ROOT,
        env: { ...process.env, VITE_API_PROXY_TARGET: BACKEND_URL },
        stdio: ['ignore', 'pipe', 'pipe'],
      }
    );

    const startHtml = Date.now();
    let htmlOk = false;
    while (Date.now() - startHtml < 20000) {
      try {
        const uiRes = await fetch(`${FRONTEND_URL}/`);
        if (uiRes.ok) {
          const html = await uiRes.text();
          assert.ok(html.includes('<div id="root">'));
          const proxyRes = await fetch(`${FRONTEND_URL}/api/v1/system/status`);
          assert.equal(proxyRes.status, 200);
          const proxyJson = await proxyRes.json();
          assert.equal(proxyJson.databaseUp, true);
          htmlOk = true;
          console.log('10. Vite UI + /api proxy verified cleanly:', proxyJson.activeProfile);
          break;
        }
      } catch {
        // retry
      }
      await new Promise((r) => setTimeout(r, 500));
    }
    assert.ok(htmlOk, 'Vite UI and proxy check failed');
    console.log('ALL E2E SMOKE CHECKS PASSED.');
  } catch (err) {
    console.error('Smoke test failed:', err);
    console.error('--- Backend tail logs ---\n' + backendLogs.join('').slice(-2500));
    process.exitCode = 1;
  } finally {
    if (vite && vite.pid) {
      if (process.platform === 'win32') {
        try { execFileSync('taskkill', ['/pid', String(vite.pid), '/f', '/t']); } catch {}
      } else {
        vite.kill('SIGTERM');
      }
    }
    if (backend && backend.pid) {
      if (process.platform === 'win32') {
        try { execFileSync('taskkill', ['/pid', String(backend.pid), '/f', '/t']); } catch {}
      } else {
        backend.kill('SIGTERM');
      }
    }
  }
}

main();
