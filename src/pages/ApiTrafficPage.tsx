import React, { useMemo, useState } from 'react';
import { useFlowguard } from '../context/FlowguardContext';
import { SimulateTrafficResponse } from '../types/flowguard';

export function ApiTrafficPage() {
  const { trafficLogs, overview, liveStreamPaused, toggleLiveStream, simulateTraffic, showToast } = useFlowguard();
  const [searchQuery, setSearchQuery] = useState('');
  const [epFilter, setEpFilter] = useState('');
  const [userFilter, setUserFilter] = useState('');
  const [keyFilter, setKeyFilter] = useState('');

  const [simEndpoint, setSimEndpoint] = useState('/api/v1/payments');
  const [simUser, setSimUser] = useState('user_102');
  const [simCount, setSimCount] = useState(25);
  const [simBurstSpike, setSimBurstSpike] = useState(true);
  const [simRunning, setSimRunning] = useState(false);
  const [simResult, setSimResult] = useState<SimulateTrafficResponse | null>(null);

  const filteredLogs = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    return trafficLogs.filter((r) => {
      if (epFilter && r.endpoint !== epFilter) return false;
      if (userFilter && r.userId !== userFilter) return false;
      if (keyFilter && !r.apiKeyPrefix.startsWith(keyFilter)) return false;
      if (
        q &&
        !`${r.timestamp} ${r.method} ${r.endpoint} ${r.userId} ${r.apiKeyPrefix} ${r.statusText}`
          .toLowerCase()
          .includes(q)
      ) {
        return false;
      }
      return true;
    });
  }, [epFilter, keyFilter, searchQuery, trafficLogs, userFilter]);

  const resetFilters = () => {
    setSearchQuery('');
    setEpFilter('');
    setUserFilter('');
    setKeyFilter('');
  };

  const runSimulation = async (endpoint: string, userId: string, count: number, burstSpike: boolean) => {
    setSimRunning(true);
    try {
      const res = await simulateTraffic({ endpoint, count, userId, burstSpike });
      setSimResult(res);
    } catch (err) {
      showToast(err instanceof Error ? err.message : 'Traffic simulation failed');
    } finally {
      setSimRunning(false);
    }
  };

  const handleSimulate = async (e: React.FormEvent) => {
    e.preventDefault();
    await runSimulation(simEndpoint, simUser, simCount, simBurstSpike);
  };

  const totalStatus = Math.max(1, (overview?.status2xxCount || 0) + (overview?.status4xxCount || 0) + (overview?.status5xxCount || 0));
  const pct2xx = overview ? ((overview.status2xxCount * 100) / totalStatus).toFixed(1) : '100.0';
  const pct4xx = overview ? ((overview.status4xxCount * 100) / totalStatus).toFixed(1) : '0.0';
  const pct5xx = overview ? ((overview.status5xxCount * 100) / totalStatus).toFixed(1) : '0.0';

  return (
    <>
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-sp-md">
        <div>
          <h1 className="font-headline text-headline-lg text-on-surface">API Traffic Observability</h1>
          <p className="font-body text-body-sm text-on-surface-muted">
            Real-time gateway throughput, P50/P95/P99 latency percentiles, traffic burst simulator, and request logs.
          </p>
        </div>
        <button
          type="button"
          onClick={toggleLiveStream}
          className="inline-flex items-center gap-sp-sm px-sp-md py-sp-sm rounded-sm bg-surface-card border border-border text-on-surface hover:bg-surface-elevated whitespace-nowrap shrink-0"
        >
          <span className={`w-2 h-2 rounded-full ${liveStreamPaused ? 'bg-warning' : 'bg-success'}`} />
          <span className="font-body text-label-lg">
            {liveStreamPaused
              ? 'Stream Paused'
              : `Live Stream: ${overview ? overview.requestsPerSecond : 0} RPS`}
          </span>
        </button>
      </div>

      {/* Latency & Status KPIs */}
      <section className="grid grid-cols-2 lg:grid-cols-5 gap-sp-lg">
        <article className="bg-surface-card border border-border rounded p-sp-lg">
          <span className="font-body text-label-sm text-on-surface-muted uppercase block">P50 Latency</span>
          <span className="font-headline text-headline-lg text-on-surface tabular-nums mt-sp-xs block">
            {overview?.p50LatencyMs ?? 0}ms
          </span>
        </article>
        <article className="bg-surface-card border border-border rounded p-sp-lg">
          <span className="font-body text-label-sm text-on-surface-muted uppercase block">P95 Latency</span>
          <span className="font-headline text-headline-lg text-warning tabular-nums mt-sp-xs block">
            {overview?.p95LatencyMs ?? 0}ms
          </span>
        </article>
        <article className="bg-surface-card border border-border rounded p-sp-lg">
          <span className="font-body text-label-sm text-on-surface-muted uppercase block">P99 Latency</span>
          <span className="font-headline text-headline-lg text-danger tabular-nums mt-sp-xs block">
            {overview?.p99LatencyMs ?? 0}ms
          </span>
        </article>
        <article className="bg-surface-card border border-border rounded p-sp-lg">
          <span className="font-body text-label-sm text-on-surface-muted uppercase block">2xx Success</span>
          <span className="font-headline text-headline-lg text-success tabular-nums mt-sp-xs block">
            {overview ? `${overview.successRatePercent.toFixed(1)}%` : '100%'}
          </span>
        </article>
        <article className="bg-surface-card border border-border rounded p-sp-lg">
          <span className="font-body text-label-sm text-on-surface-muted uppercase block">429 Rate Limited</span>
          <span className="font-headline text-headline-lg text-danger tabular-nums mt-sp-xs block">
            {overview ? `${overview.blockedRatePercent.toFixed(2)}%` : '0.00%'}
          </span>
        </article>
      </section>

      {/* Interactive Gateway Traffic Simulator + Status Distribution */}
      <section className="grid grid-cols-1 lg:grid-cols-12 gap-sp-lg">
        <form
          onSubmit={handleSimulate}
          className="lg:col-span-8 bg-surface-card border border-border rounded p-sp-xl flex flex-col gap-sp-md"
        >
          <header className="flex flex-wrap items-center justify-between gap-sp-md">
            <div>
              <h2 className="font-title text-title-sm text-on-surface">
                Gateway Rate-Limit Stress Simulator
              </h2>
              <p className="font-body text-body-sm text-on-surface-muted">
                Dispatches real requests through `/gateway/v1/*` to verify Redis/fallback enforcement, HTTP 429 blocks, and Kafka analytics.
              </p>
            </div>
            <span className="px-sp-sm py-sp-xs rounded-xs bg-warning-container text-on-warning-container font-mono text-mono-sm">
              Tagged as Simulated
            </span>
          </header>

          <div className="flex flex-wrap gap-sp-xs">
            <button
              type="button"
              disabled={simRunning}
              onClick={() => {
                setSimEndpoint('/api/v1/products');
                setSimUser('user_204');
                setSimCount(8);
                setSimBurstSpike(false);
                void runSimulation('/api/v1/products', 'user_204', 8, false);
              }}
              className="px-sp-sm py-sp-xs rounded-xs bg-success-container text-on-success-container font-body text-label-sm hover:opacity-90 disabled:opacity-50"
            >
              Preset: Normal Traffic (8 req)
            </button>
            <button
              type="button"
              disabled={simRunning}
              onClick={() => {
                setSimEndpoint('/api/v1/auth/login');
                setSimUser('user_412');
                setSimCount(26);
                setSimBurstSpike(true);
                void runSimulation('/api/v1/auth/login', 'user_412', 26, true);
              }}
              className="px-sp-sm py-sp-xs rounded-xs bg-danger-container text-on-danger-container font-body text-label-sm hover:opacity-90 disabled:opacity-50"
            >
              Preset: Suspicious Auth Spike (429 Trigger)
            </button>
            <button
              type="button"
              disabled={simRunning}
              onClick={() => {
                setSimEndpoint('/api/v1/payments');
                setSimUser('user_102');
                setSimCount(45);
                setSimBurstSpike(true);
                void runSimulation('/api/v1/payments', 'user_102', 45, true);
              }}
              className="px-sp-sm py-sp-xs rounded-xs bg-warning-container text-on-warning-container font-body text-label-sm hover:opacity-90 disabled:opacity-50"
            >
              Preset: Payment Burst (Latency + Rate Limit)
            </button>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-4 gap-sp-md">
            <select
              value={simEndpoint}
              onChange={(e) => setSimEndpoint(e.target.value)}
              className="px-sp-md py-sp-xs rounded-sm bg-surface-input border border-border text-on-surface font-mono text-mono-sm"
            >
              <option value="/api/v1/payments">/api/v1/payments</option>
              <option value="/api/v1/auth/login">/api/v1/auth/login</option>
              <option value="/api/v1/orders">/api/v1/orders</option>
              <option value="/api/v1/products">/api/v1/products</option>
              <option value="/api/v1/analytics">/api/v1/analytics</option>
            </select>
            <select
              value={simUser}
              onChange={(e) => setSimUser(e.target.value)}
              className="px-sp-md py-sp-xs rounded-sm bg-surface-input border border-border text-on-surface font-mono text-mono-sm"
            >
              <option value="user_102">user_102 (Pro)</option>
              <option value="user_412">user_412 (Free)</option>
              <option value="user_204">user_204 (Enterprise)</option>
            </select>
            <input
              type="number"
              min={1}
              max={250}
              value={simCount}
              onChange={(e) => setSimCount(Number(e.target.value) || 10)}
              className="px-sp-md py-sp-xs rounded-sm bg-surface-input border border-border text-on-surface font-mono text-mono-sm tabular-nums"
            />
            <button
              type="submit"
              disabled={simRunning}
              className="px-sp-md py-sp-xs rounded-sm bg-primary-action text-on-primary-action font-body text-label-lg hover:bg-primary disabled:opacity-50"
            >
              {simRunning ? 'Running...' : 'Send Traffic Burst'}
            </button>
          </div>

          {simResult && (
            <div className="p-sp-md rounded-sm bg-surface-input border border-border font-mono text-mono-sm flex flex-wrap gap-sp-lg">
              <span className="text-on-surface">Sent: {simResult.totalSent}</span>
              <span className="text-success">200 Allowed: {simResult.allowedCount}</span>
              <span className="text-danger">429 Blocked: {simResult.blockedCount}</span>
              <span className="text-on-surface-muted">Avg Latency: {simResult.avgLatencyMs}ms</span>
              <span className="text-primary">Mode: {simResult.limiterMode}</span>
            </div>
          )}
        </form>

        <article className="lg:col-span-4 bg-surface-card border border-border rounded p-sp-xl flex flex-col gap-sp-md">
          <h2 className="font-title text-title-sm text-on-surface">HTTP Status Distribution</h2>
          <div className="flex flex-col gap-sp-md">
            <div className="flex items-center justify-between">
              <span className="font-mono text-mono-sm text-success">2xx OK</span>
              <span className="font-mono text-mono-sm text-on-surface tabular-nums">
                {overview?.status2xxCount.toLocaleString() ?? 0} ({pct2xx}%)
              </span>
            </div>
            <div className="h-2 bg-surface-input rounded-full overflow-hidden">
              <div className="h-full bg-success" style={{ width: `${pct2xx}%` }} />
            </div>
            <div className="flex items-center justify-between">
              <span className="font-mono text-mono-sm text-warning">4xx / 429 Rate Limited</span>
              <span className="font-mono text-mono-sm text-on-surface tabular-nums">
                {overview?.status4xxCount.toLocaleString() ?? 0} ({pct4xx}%)
              </span>
            </div>
            <div className="h-2 bg-surface-input rounded-full overflow-hidden">
              <div className="h-full bg-warning" style={{ width: `${pct4xx}%` }} />
            </div>
            <div className="flex items-center justify-between">
              <span className="font-mono text-mono-sm text-danger">5xx Server Error</span>
              <span className="font-mono text-mono-sm text-on-surface tabular-nums">
                {overview?.status5xxCount.toLocaleString() ?? 0} ({pct5xx}%)
              </span>
            </div>
            <div className="h-2 bg-surface-input rounded-full overflow-hidden">
              <div className="h-full bg-danger" style={{ width: `${pct5xx}%` }} />
            </div>
          </div>
        </article>
      </section>

      {/* Filter Bar & Searchable Request Logs */}
      <section className="bg-surface-card border border-border rounded overflow-hidden">
        <div className="p-sp-lg border-b border-border flex flex-wrap items-center gap-sp-md">
          <div className="relative flex items-center w-full sm:w-64">
            <span className="material-symbols-outlined text-[16px] text-on-surface-muted absolute left-md pointer-events-none">search</span>
            <input
              type="search"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              placeholder="Search request logs..."
              className="w-full pl-sp-3xl pr-sp-md py-sp-xs rounded-sm bg-surface-input border border-border text-on-surface font-body text-body-sm focus:border-primary focus:outline-none"
            />
          </div>
          <select
            value={epFilter}
            onChange={(e) => setEpFilter(e.target.value)}
            aria-label="Filter by Endpoint"
            className="px-sp-md py-sp-xs rounded-sm bg-surface-input border border-border text-on-surface font-mono text-mono-sm"
          >
            <option value="">All Endpoints</option>
            <option value="/api/v1/payments">/api/v1/payments</option>
            <option value="/api/v1/auth/login">/api/v1/auth/login</option>
            <option value="/api/v1/orders">/api/v1/orders</option>
            <option value="/api/v1/products">/api/v1/products</option>
            <option value="/api/v1/analytics">/api/v1/analytics</option>
          </select>
          <select
            value={userFilter}
            onChange={(e) => setUserFilter(e.target.value)}
            aria-label="Filter by User"
            className="px-sp-md py-sp-xs rounded-sm bg-surface-input border border-border text-on-surface font-mono text-mono-sm"
          >
            <option value="">All Users</option>
            <option value="user_102">user_102</option>
            <option value="user_204">user_204</option>
            <option value="user_305">user_305</option>
            <option value="user_412">user_412</option>
          </select>
          <select
            value={keyFilter}
            onChange={(e) => setKeyFilter(e.target.value)}
            aria-label="Filter by API Key"
            className="px-sp-md py-sp-xs rounded-sm bg-surface-input border border-border text-on-surface font-mono text-mono-sm"
          >
            <option value="">All API Keys</option>
            <option value="fg_live_99a1">fg_live_99a1...</option>
            <option value="fg_live_44b2">fg_live_44b2...</option>
            <option value="sim_key">sim_key (Simulator)</option>
            <option value="jwt_session">jwt_session</option>
          </select>
        </div>

        <div className="overflow-x-auto">
          <table className="w-full text-left border-collapse">
            <thead className="bg-surface-sidebar border-b border-border">
              <tr>
                <th className="px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase">Timestamp</th>
                <th className="px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase">Method &amp; Endpoint</th>
                <th className="px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase">User / Key</th>
                <th className="px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase">Status</th>
                <th className="px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase text-right">Latency</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-border">
              {filteredLogs.length === 0 ? (
                <tr>
                  <td colSpan={5} className="px-sp-lg py-sp-2xl text-center">
                    <p className="font-body text-body-sm text-on-surface-muted mb-sp-sm">
                      No request logs match your current filters.
                    </p>
                    <button
                      type="button"
                      onClick={resetFilters}
                      className="px-sp-md py-sp-xs rounded-sm bg-surface-elevated border border-border text-on-surface font-body text-label-sm hover:bg-border"
                    >
                      Reset Filters
                    </button>
                  </td>
                </tr>
              ) : (
                filteredLogs.map((row) => (
                  <tr key={row.id} className="hover:bg-surface-elevated">
                    <td className="px-sp-lg py-sp-md font-mono text-mono-sm text-on-surface-muted tabular-nums">
                      {row.timestamp}
                      {row.id.startsWith('seed-') ? (
                        <span className="ml-sp-xs px-1 rounded-xs bg-surface-elevated text-on-surface-muted text-[10px]">
                          SEED
                        </span>
                      ) : row.simulated ? (
                        <span className="ml-sp-xs px-1 rounded-xs bg-warning-container text-on-warning-container text-[10px]">
                          SIM
                        </span>
                      ) : (
                        <span className="ml-sp-xs px-1 rounded-xs bg-primary-container text-on-primary-container text-[10px]">
                          LIVE
                        </span>
                      )}
                    </td>
                    <td className="px-sp-lg py-sp-md font-mono text-mono-md text-on-surface">
                      {row.method} {row.endpoint}
                    </td>
                    <td className="px-sp-lg py-sp-md font-mono text-mono-sm text-on-surface-muted">
                      {row.userId} · {row.apiKeyPrefix}
                    </td>
                    <td className="px-sp-lg py-sp-md">
                      <span
                        className={`px-sp-sm py-sp-xs rounded-xs font-mono text-mono-sm ${
                          row.statusCode >= 500 || row.statusCode === 429
                            ? 'bg-danger-container text-on-danger-container'
                            : row.statusCode >= 400
                              ? 'bg-warning-container text-on-warning-container'
                              : 'bg-success-container text-on-success-container'
                        }`}
                      >
                        {row.statusText}
                      </span>
                    </td>
                    <td className="px-sp-lg py-sp-md font-mono text-mono-md text-on-surface text-right tabular-nums">
                      {row.latencyMs}ms
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </section>
    </>
  );
}
