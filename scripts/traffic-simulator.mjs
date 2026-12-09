#!/usr/bin/env node
/**
 * FLOWGUARD Reproducible Traffic & Rate-Limit Verification Script
 * Usage: node scripts/traffic-simulator.mjs [baseUrl] [endpoint] [count] [userId]
 */
const baseUrl = process.argv[2] || 'http://localhost:8080';
const endpoint = process.argv[3] || '/gateway/v1/payments';
const count = Number(process.argv[4] || 40);
const userId = process.argv[5] || 'user_102';

async function main() {
  let allowed = 0;
  let blocked = 0;
  let other = 0;

  console.log(`Sending ${count} requests to ${baseUrl}${endpoint}?userId=${userId}...`);
  for (let i = 1; i <= count; i++) {
    const res = await fetch(`${baseUrl}${endpoint}?userId=${encodeURIComponent(userId)}`, {
      method: endpoint.includes('payments') || endpoint.includes('auth') ? 'POST' : 'GET',
    });
    const mode = res.headers.get('X-Flowguard-Limiter-Mode') || 'unknown';
    const remaining = res.headers.get('X-RateLimit-Remaining') || '?';
    if (res.status === 200) {
      allowed++;
    } else if (res.status === 429) {
      blocked++;
      const retryAfter = res.headers.get('Retry-After') || '?';
      if (blocked <= 3) {
        console.log(`  [${i}] 429 Too Many Requests (Retry-After: ${retryAfter}s, Mode: ${mode})`);
      }
    } else {
      other++;
    }
    if (i === 1) {
      console.log(`  [1] Status ${res.status}, Remaining=${remaining}, LimiterMode=${mode}`);
    }
  }
  console.log(`Summary -> Allowed: ${allowed}, Blocked (429): ${blocked}, Other: ${other}`);
}

main().catch((err) => {
  console.error('Traffic simulator failed:', err.message);
  process.exit(1);
});
