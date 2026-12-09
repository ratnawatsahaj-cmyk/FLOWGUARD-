import React, { useMemo, useState } from 'react';
import { useFlowguard } from '../context/FlowguardContext';

export function OverviewPage() {
  const {
    navigate,
    environment,
    timeRange,
    overview,
    services,
    incidents,
    trafficLogs,
    simulateTraffic,
    isDemoMode,
    showToast,
  } = useFlowguard();
  const [hoveredIdx, setHoveredIdx] = useState<number | null>(null);
  const [simulating, setSimulating] = useState(false);

  const metrics = useMemo(() => {
    if (!overview) {
      return {
        totalLabel: '0',
        rps: '0',
        blocked: '0',
        blockedRatio: '0.00%',
        successRate: '100.0%',
        latency: '0ms',
        p99: '0ms',
        activeUsers: '0',
      };
    }
    const total = overview.totalRequests;
    const totalLabel =
      total >= 1_000_000
        ? `${(total / 1_000_000).toFixed(1)}M`
        : total >= 1000
          ? `${(total / 1000).toFixed(1)}K`
          : String(total);
    return {
      totalLabel,
      rps: overview.requestsPerSecond.toLocaleString(),
      blocked: overview.blockedRequests.toLocaleString(),
      blockedRatio: `${overview.blockedRatePercent.toFixed(2)}% of total`,
      successRate: `${overview.successRatePercent.toFixed(2)}%`,
      latency: `${Math.round(overview.avgLatencyMs)}ms`,
      p99: `P99: ${overview.p99LatencyMs}ms`,
      activeUsers: overview.activeUsers.toLocaleString(),
    };
  }, [overview]);

  const chartPoints = useMemo(() => {
    const raw = overview?.series || [];
    if (raw.length === 0) {
      return [
        { time: 'Now', x: 40, allowedY: 165, blockedY: 170, allowedRps: 0, blockedRps: 0 },
      ];
    }
    const maxVal = Math.max(
      1,
      ...raw.map((p) => Math.max(p.allowedCount, p.blockedCount))
    );
    const stepX = raw.length > 1 ? 660 / (raw.length - 1) : 0;
    return raw.map((pt, idx) => {
      const x = Math.round(40 + idx * stepX);
      const allowedY = Math.round(170 - (pt.allowedCount / maxVal) * 140);
      const blockedY = Math.round(170 - (pt.blockedCount / maxVal) * 140);
      return {
        time: pt.time,
        x,
        allowedY,
        blockedY,
        allowedRps: pt.allowedRps,
        blockedRps: pt.blockedRps,
      };
    });
  }, [overview]);

  const allowedLine = chartPoints.map((p) => `${p.x},${p.allowedY}`).join(' ');
  const blockedLine = chartPoints.map((p) => `${p.x},${p.blockedY}`).join(' ');
  const areaPolygon =
    chartPoints.length > 0
      ? `40,170 ${allowedLine} ${chartPoints[chartPoints.length - 1].x},170`
      : '40,170 700,170';

  const overviewServices = services.slice(0, 6);
  const recentIncidents = incidents.filter((i) => i.status === 'Active').slice(0, 2);
  const displayIncidents = recentIncidents.length > 0 ? recentIncidents : incidents.slice(0, 2);

  const handleQuickBurst = async () => {
    setSimulating(true);
    try {
      await simulateTraffic({
        endpoint: '/api/v1/payments',
        count: 35,
        userId: 'user_102',
        burstSpike: true,
      });
    } catch (err) {
      showToast(err instanceof Error ? err.message : 'Traffic burst simulation failed');
    } finally {
      setSimulating(false);
    }
  };

  return (
    <>
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-sp-md">
        <div>
          <h1 className="font-headline text-headline-lg text-on-surface">Overview Dashboard</h1>
          <p className="font-body text-body-sm text-on-surface-muted">
            {isDemoMode
              ? 'Offline demo telemetry preview.'
              : `Real-time gateway throughput, Redis rate-limit enforcement, and PostgreSQL analytics (${environment} · ${timeRange}).`}
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-sp-sm shrink-0">
          <button
            type="button"
            disabled={simulating}
            onClick={() => void handleQuickBurst()}
            className="inline-flex items-center gap-sp-sm px-sp-md py-sp-sm rounded-sm bg-surface-card border border-border text-on-surface hover:bg-surface-elevated transition-colors whitespace-nowrap disabled:opacity-50"
          >
            <span className="material-symbols-outlined text-[18px] text-warning" aria-hidden="true">
              bolt
            </span>
            <span className="font-body text-label-lg">
              {simulating ? 'Sending Burst...' : 'Simulate Burst'}
            </span>
          </button>
          <button
            type="button"
            onClick={() => navigate('gemini-assistant')}
            className="inline-flex items-center gap-sp-sm px-sp-md py-sp-sm rounded-sm bg-secondary-container border border-secondary/40 text-on-secondary-container hover:bg-secondary/20 transition-colors whitespace-nowrap"
          >
            <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
              auto_awesome
            </span>
            <span className="font-body text-label-lg">Ask Gemini Copilot</span>
          </button>
          <button
            type="button"
            onClick={() => navigate('create-policy', { policyId: null })}
            className="inline-flex items-center gap-sp-sm px-sp-md py-sp-sm rounded-sm bg-primary-action text-on-primary-action hover:bg-primary transition-colors whitespace-nowrap"
          >
            <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
              add
            </span>
            <span className="font-body text-label-lg">Create Policy</span>
          </button>
        </div>
      </div>

      {/* 6 KPI Cards */}
      <section aria-label="Key Performance Indicators" className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-sp-lg">
        <article className="bg-surface-card border border-border rounded p-sp-lg flex flex-col gap-sp-sm">
          <div className="flex items-center justify-between">
            <span className="font-body text-label-sm text-on-surface-muted uppercase">Total API Requests</span>
            <span className="material-symbols-outlined text-[16px] text-primary" aria-hidden="true">http</span>
          </div>
          <span className="font-headline text-headline-lg text-on-surface tabular-nums">{metrics.totalLabel}</span>
          <span className="font-mono text-mono-sm text-success tabular-nums">
            {overview ? `${overview.allowedRequests.toLocaleString()} allowed` : 'Loading...'}
          </span>
        </article>

        <article className="bg-surface-card border border-border rounded p-sp-lg flex flex-col gap-sp-sm">
          <div className="flex items-center justify-between">
            <span className="font-body text-label-sm text-on-surface-muted uppercase">Requests / Sec</span>
            <span className="material-symbols-outlined text-[16px] text-primary" aria-hidden="true">speed</span>
          </div>
          <span className="font-headline text-headline-lg text-on-surface tabular-nums">{metrics.rps}</span>
          <span className="font-mono text-mono-sm text-on-surface-muted tabular-nums">
            Active Keys: {overview?.activeApiKeys ?? 0}
          </span>
        </article>

        <article className="bg-surface-card border border-border rounded p-sp-lg flex flex-col gap-sp-sm">
          <div className="flex items-center justify-between">
            <span className="font-body text-label-sm text-on-surface-muted uppercase">Blocked Requests (429)</span>
            <span className="material-symbols-outlined text-[16px] text-danger" aria-hidden="true">block</span>
          </div>
          <span className="font-headline text-headline-lg text-danger tabular-nums">{metrics.blocked}</span>
          <span className="font-mono text-mono-sm text-on-surface-muted tabular-nums">{metrics.blockedRatio}</span>
        </article>

        <article className="bg-surface-card border border-border rounded p-sp-lg flex flex-col gap-sp-sm">
          <div className="flex items-center justify-between">
            <span className="font-body text-label-sm text-on-surface-muted uppercase">Success Rate</span>
            <span className="material-symbols-outlined text-[16px] text-success" aria-hidden="true">check_circle</span>
          </div>
          <span className="font-headline text-headline-lg text-success tabular-nums">{metrics.successRate}</span>
          <span className="font-mono text-mono-sm text-success tabular-nums">
            Error rate: {overview ? `${overview.errorRatePercent.toFixed(2)}%` : '0.00%'}
          </span>
        </article>

        <article className="bg-surface-card border border-border rounded p-sp-lg flex flex-col gap-sp-sm">
          <div className="flex items-center justify-between">
            <span className="font-body text-label-sm text-on-surface-muted uppercase">Avg Latency</span>
            <span className="material-symbols-outlined text-[16px] text-warning" aria-hidden="true">timer</span>
          </div>
          <span className="font-headline text-headline-lg text-on-surface tabular-nums">{metrics.latency}</span>
          <span className="font-mono text-mono-sm text-warning tabular-nums">{metrics.p99}</span>
        </article>

        <article className="bg-surface-card border border-border rounded p-sp-lg flex flex-col gap-sp-sm">
          <div className="flex items-center justify-between">
            <span className="font-body text-label-sm text-on-surface-muted uppercase">Active Consumers</span>
            <span className="material-symbols-outlined text-[16px] text-on-secondary-container" aria-hidden="true">group</span>
          </div>
          <span className="font-headline text-headline-lg text-on-surface tabular-nums">{metrics.activeUsers}</span>
          <span className="font-mono text-mono-sm text-on-surface-muted tabular-nums">
            Open Incidents: {overview?.activeIncidents ?? 0}
          </span>
        </article>
      </section>

      {/* Primary Charts Row */}
      <section className="grid grid-cols-1 lg:grid-cols-12 gap-sp-lg">
        <article className="lg:col-span-8 bg-surface-card border border-border rounded p-sp-xl flex flex-col gap-sp-lg">
          <header className="flex flex-wrap items-center justify-between gap-sp-sm">
            <div>
              <h2 className="font-title text-title-sm text-on-surface">
                API Requests Over Time (Allowed vs Blocked)
              </h2>
              <p className="font-body text-body-sm text-on-surface-muted">
                {hoveredIdx !== null && chartPoints[hoveredIdx]
                  ? `${chartPoints[hoveredIdx].time} UTC · Allowed: ${chartPoints[hoveredIdx].allowedRps} RPS · Blocked: ${chartPoints[hoveredIdx].blockedRps} RPS`
                  : `Persisted gateway throughput buckets (${timeRange})`}
              </p>
            </div>
            <div className="flex items-center gap-sp-lg font-mono text-mono-sm">
              <span className="inline-flex items-center gap-sp-xs text-on-surface-muted">
                <span className="w-2.5 h-2.5 rounded-xs bg-primary" />
                Allowed
              </span>
              <span className="inline-flex items-center gap-sp-xs text-on-surface-muted">
                <span className="w-2.5 h-2.5 rounded-xs bg-danger" />
                Blocked (429)
              </span>
            </div>
          </header>
          <div className="w-full overflow-x-auto">
            <svg
              viewBox="0 0 720 200"
              className="w-full h-48"
              role="img"
              aria-label="API Requests Over Time Chart"
              onMouseLeave={() => setHoveredIdx(null)}
            >
              <line x1="40" y1="20" x2="700" y2="20" stroke="#243149" strokeDasharray="3 3" />
              <line x1="40" y1="70" x2="700" y2="70" stroke="#243149" strokeDasharray="3 3" />
              <line x1="40" y1="120" x2="700" y2="120" stroke="#243149" strokeDasharray="3 3" />
              <line x1="40" y1="170" x2="700" y2="170" stroke="#243149" />
              <polygon points={areaPolygon} fill="#3B82F6" fillOpacity="0.14" />
              <polyline points={allowedLine} fill="none" stroke="#3B82F6" strokeWidth="2.5" />
              <polyline points={blockedLine} fill="none" stroke="#EF4444" strokeWidth="2" />
              {hoveredIdx !== null && chartPoints[hoveredIdx] && (
                <>
                  <line x1={chartPoints[hoveredIdx].x} y1="20" x2={chartPoints[hoveredIdx].x} y2="170" stroke="#334155" strokeDasharray="2 2" />
                  <circle cx={chartPoints[hoveredIdx].x} cy={chartPoints[hoveredIdx].allowedY} r="4" fill="#3B82F6" />
                  <circle cx={chartPoints[hoveredIdx].x} cy={chartPoints[hoveredIdx].blockedY} r="4" fill="#EF4444" />
                </>
              )}
              {chartPoints.map((pt, idx) => (
                <g key={`${pt.time}-${idx}`}>
                  <rect
                    x={pt.x - 25}
                    y="15"
                    width="50"
                    height="160"
                    fill="transparent"
                    className="cursor-crosshair"
                    onMouseEnter={() => setHoveredIdx(idx)}
                  />
                  {(idx === 0 || idx === chartPoints.length - 1 || idx % 3 === 0) && (
                    <text x={pt.x} y="190" fill="#64748B" fontSize="10" fontFamily="Spline Sans Mono" textAnchor="middle">
                      {pt.time}
                    </text>
                  )}
                </g>
              ))}
            </svg>
          </div>
        </article>

        <article className="lg:col-span-4 bg-surface-card border border-border rounded p-sp-xl flex flex-col gap-sp-lg">
          <header>
            <h2 className="font-title text-title-sm text-on-surface">API Endpoint Distribution</h2>
            <p className="font-body text-body-sm text-on-surface-muted">
              Share of {metrics.totalLabel} requests
            </p>
          </header>
          <div className="flex flex-col gap-sp-md">
            {(overview?.endpointDistribution || []).length === 0 ? (
              <p className="font-body text-body-sm text-on-surface-muted">No endpoint traffic recorded in this window.</p>
            ) : (
              (overview?.endpointDistribution || []).map((ep, i) => {
                const colors = ['bg-primary', 'bg-secondary', 'bg-warning', 'bg-success', 'bg-on-surface-subtle'];
                return (
                  <div key={ep.endpoint} className="flex flex-col gap-sp-xs">
                    <div className="flex justify-between font-mono text-mono-sm">
                      <span className="text-on-surface truncate">{ep.endpoint}</span>
                      <span className="text-on-surface-muted tabular-nums">{ep.sharePercent}%</span>
                    </div>
                    <div className="h-2 bg-surface-input rounded-full overflow-hidden">
                      <div className={`h-full ${colors[i % colors.length]}`} style={{ width: `${Math.max(4, ep.sharePercent)}%` }} />
                    </div>
                  </div>
                );
              })
            )}
          </div>
        </article>
      </section>

      {/* Secondary Row */}
      <section className="grid grid-cols-1 md:grid-cols-3 gap-sp-lg">
        <article className="bg-surface-card border border-border rounded p-sp-xl flex flex-col gap-sp-md">
          <header className="flex items-center justify-between">
            <h2 className="font-title text-title-sm text-on-surface">HTTP Status Summary</h2>
            <span className="font-mono text-mono-sm text-success tabular-nums">
              {overview ? `${overview.errorRatePercent.toFixed(2)}% 5xx` : '0.00%'}
            </span>
          </header>
          <div className="flex flex-col gap-sp-sm font-mono text-mono-sm">
            <div className="flex justify-between">
              <span className="text-success">2xx Allowed</span>
              <span className="tabular-nums">{overview?.status2xxCount.toLocaleString() ?? 0}</span>
            </div>
            <div className="flex justify-between">
              <span className="text-warning">4xx / 429 Throttled</span>
              <span className="tabular-nums">{overview?.status4xxCount.toLocaleString() ?? 0}</span>
            </div>
            <div className="flex justify-between">
              <span className="text-danger">5xx Errors</span>
              <span className="tabular-nums">{overview?.status5xxCount.toLocaleString() ?? 0}</span>
            </div>
          </div>
        </article>

        <article className="bg-surface-card border border-border rounded p-sp-xl flex flex-col gap-sp-md">
          <header className="flex items-center justify-between">
            <h2 className="font-title text-title-sm text-on-surface">Latency Percentiles</h2>
            <span className="font-mono text-mono-sm text-primary tabular-nums">
              {overview ? `${overview.p50LatencyMs}ms / ${overview.p95LatencyMs}ms` : '0ms / 0ms'}
            </span>
          </header>
          <div className="flex flex-col gap-sp-sm font-mono text-mono-sm">
            <div className="flex justify-between">
              <span className="text-on-surface-muted">P50 Median</span>
              <span className="tabular-nums text-on-surface">{overview?.p50LatencyMs ?? 0} ms</span>
            </div>
            <div className="flex justify-between">
              <span className="text-on-surface-muted">P95 Tail</span>
              <span className="tabular-nums text-warning">{overview?.p95LatencyMs ?? 0} ms</span>
            </div>
            <div className="flex justify-between">
              <span className="text-on-surface-muted">P99 Tail</span>
              <span className="tabular-nums text-danger">{overview?.p99LatencyMs ?? 0} ms</span>
            </div>
          </div>
        </article>

        <article className="bg-surface-card border border-border rounded p-sp-xl flex flex-col gap-sp-md">
          <header className="flex items-center justify-between">
            <h2 className="font-title text-title-sm text-on-surface">Top API Consumers</h2>
            <button type="button" onClick={() => navigate('users-plans')} className="font-body text-label-sm text-primary hover:underline">
              View all
            </button>
          </header>
          <ul className="divide-y divide-border font-mono text-mono-sm">
            {(overview?.topConsumers || []).slice(0, 4).map((c) => (
              <li key={c.userId} className="py-sp-xs flex justify-between">
                <span className="text-on-surface">{c.userId} ({c.plan})</span>
                <span className={`tabular-nums ${c.blockedRequests > 0 ? 'text-danger' : 'text-on-surface-muted'}`}>
                  {c.totalRequests} req ({c.blockedRequests} 429)
                </span>
              </li>
            ))}
          </ul>
        </article>
      </section>

      {/* Microservices Health & Recent Incidents */}
      <section className="grid grid-cols-1 lg:grid-cols-12 gap-sp-lg">
        <article className="lg:col-span-7 bg-surface-card border border-border rounded p-sp-xl flex flex-col gap-sp-md">
          <header className="flex items-center justify-between">
            <h2 className="font-title text-title-sm text-on-surface">Microservice Health Overview</h2>
            <button type="button" onClick={() => navigate('microservices')} className="font-body text-label-sm text-primary hover:underline">
              Inspect Cluster
            </button>
          </header>
          <div className="grid grid-cols-1 sm:grid-cols-2 md:grid-cols-3 gap-sp-md">
            {overviewServices.map((svc) => (
              <button
                key={svc.id}
                type="button"
                onClick={() => navigate('microservices')}
                className="p-sp-md rounded-sm bg-surface-input border border-border hover:border-border-strong text-left flex flex-col gap-sp-xs transition-colors"
              >
                <div className="flex items-center justify-between">
                  <span className="font-mono text-mono-sm text-on-surface">{svc.slug}</span>
                  <span className={`w-2 h-2 rounded-full ${svc.status === 'Healthy' ? 'bg-success' : 'bg-warning'}`} />
                </div>
                <span className={`font-mono text-mono-sm tabular-nums ${svc.status === 'Degraded' ? 'text-warning' : 'text-on-surface-muted'}`}>
                  {svc.status} · {svc.latencyMs}ms
                </span>
              </button>
            ))}
          </div>
        </article>

        <article className="lg:col-span-5 bg-surface-card border border-border rounded p-sp-xl flex flex-col gap-sp-md">
          <header className="flex items-center justify-between">
            <h2 className="font-title text-title-sm text-on-surface">Recent Security Incidents</h2>
            <button type="button" onClick={() => navigate('incidents')} className="font-body text-label-sm text-primary hover:underline">
              All Incidents
            </button>
          </header>
          <div className="flex flex-col gap-sp-sm">
            {displayIncidents.map((inc) => {
              const isCrit = inc.severity === 'Critical';
              return (
                <button
                  key={inc.id}
                  type="button"
                  onClick={() => navigate('incident-details', { incidentId: inc.id })}
                  className={`p-sp-md rounded-sm bg-surface-input border border-border text-left transition-colors flex items-center justify-between gap-sp-sm ${
                    isCrit ? 'hover:border-danger' : 'hover:border-warning'
                  }`}
                >
                  <div className="min-w-0">
                    <span className="font-body text-label-lg text-on-surface block truncate">
                      {inc.id} · {inc.shortTitle}
                    </span>
                    <span className="font-mono text-mono-sm text-on-surface-muted">
                      {inc.service} · {inc.detectedTimeShort}
                    </span>
                  </div>
                  <span
                    className={`px-sp-sm py-sp-xs rounded-xs font-body text-label-sm shrink-0 ${
                      inc.status === 'Resolved'
                        ? 'bg-success-container text-on-success-container'
                        : isCrit
                          ? 'bg-danger-container text-on-danger-container'
                          : 'bg-warning-container text-on-warning-container'
                    }`}
                  >
                    {inc.status === 'Resolved' ? 'Resolved' : isCrit ? 'Critical' : 'Investigating'}
                  </span>
                </button>
              );
            })}
          </div>
        </article>
      </section>

      {/* Live Traffic Feed Table */}
      <section className="bg-surface-card border border-border rounded overflow-hidden">
        <header className="px-sp-xl py-sp-lg border-b border-border flex flex-wrap items-center justify-between gap-sp-md">
          <div className="flex items-center gap-sp-sm">
            <span className="w-2 h-2 rounded-full bg-success" aria-hidden="true" />
            <h2 className="font-title text-title-sm text-on-surface">Live Traffic Feed</h2>
          </div>
          <button type="button" onClick={() => navigate('api-traffic')} className="font-body text-label-lg text-primary hover:underline">
            Open Full Traffic Inspector
          </button>
        </header>
        <div className="overflow-x-auto">
          <table className="w-full text-left border-collapse">
            <thead className="bg-surface-sidebar border-b border-border">
              <tr>
                <th className="px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase">Timestamp</th>
                <th className="px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase">Endpoint</th>
                <th className="px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase">User ID</th>
                <th className="px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase">HTTP Status</th>
                <th className="px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase">Response Time</th>
                <th className="px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase text-right">Action</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-border">
              {trafficLogs.slice(0, 5).map((row) => (
                <tr key={row.id} className="hover:bg-surface-elevated">
                  <td className="px-sp-lg py-sp-md font-mono text-mono-sm text-on-surface-muted tabular-nums">
                    {row.timestamp}
                    <span className="ml-sp-xs px-1 rounded-xs bg-surface-elevated text-on-surface-muted text-[10px]">
                      {row.id.startsWith('seed-') ? 'SEED' : row.simulated ? 'SIM' : 'LIVE'}
                    </span>
                  </td>
                  <td className="px-sp-lg py-sp-md font-mono text-mono-md text-on-surface">{row.endpoint}</td>
                  <td className="px-sp-lg py-sp-md font-mono text-mono-md text-on-surface-muted">{row.userId}</td>
                  <td className="px-sp-lg py-sp-md">
                    <span
                      className={`px-sp-sm py-sp-xs rounded-xs font-mono text-mono-sm tabular-nums ${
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
                  <td className="px-sp-lg py-sp-md font-mono text-mono-md text-on-surface tabular-nums">{row.latencyMs}ms</td>
                  <td className="px-sp-lg py-sp-md text-right">
                    <button type="button" onClick={() => navigate('api-traffic')} className="font-body text-label-sm text-primary hover:underline">
                      Inspect
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </section>
    </>
  );
}
