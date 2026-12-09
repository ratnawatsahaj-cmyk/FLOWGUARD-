import React, { useState } from 'react';
import { analyticsApi, getStoredAuth } from '../api/client';
import { useFlowguard } from '../context/FlowguardContext';

type RangeKey = 'Daily' | 'Weekly' | 'Monthly';

export function AnalyticsPage() {
  const { analyticsReport, loadAnalyticsReport, environment, isDemoMode, showToast } = useFlowguard();
  const [range, setRange] = useState<RangeKey>('Daily');

  const handleSelectRange = async (key: RangeKey) => {
    setRange(key);
    try {
      await loadAnalyticsReport(key);
    } catch (err) {
      showToast(err instanceof Error ? err.message : 'Failed to load analytics report');
    }
  };

  const bars = analyticsReport?.bars || [];
  const maxBar = Math.max(1, ...bars.map((b) => b.totalRequests));

  const handleExport = async () => {
    try {
      let csv: string;
      if (!isDemoMode) {
        const stored = getStoredAuth();
        const res = await fetch(analyticsApi.exportCsvUrl(environment, range), {
          headers: stored?.accessToken ? { Authorization: `Bearer ${stored.accessToken}` } : {},
        });
        if (!res.ok) throw new Error(`Export failed (${res.status})`);
        csv = await res.text();
      } else {
        const vol = analyticsReport?.totalVolume ?? 0;
        const blk = analyticsReport?.blockedRatioPercent ?? 0;
        const lat = analyticsReport?.medianLatencyMs ?? 0;
        csv = `Period,TotalVolume,BlockedCount,BlockedRatioPercent,MedianLatencyMs\n${range},${vol},${analyticsReport?.blockedCount ?? 0},${blk},${lat}\n`;
      }
      const blob = new Blob([csv], { type: 'text/csv' });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `flowguard-analytics-${range.toLowerCase()}.csv`;
      a.click();
      URL.revokeObjectURL(url);
      showToast(`${range} analytics CSV exported`);
    } catch (err) {
      showToast(err instanceof Error ? err.message : 'Failed to export report');
    }
  };

  return (
    <>
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-sp-md">
        <div>
          <h1 className="font-headline text-headline-lg text-on-surface">API Usage &amp; Growth Analytics</h1>
          <p className="font-body text-body-sm text-on-surface-muted">
            Aggregated request buckets, subscription tier utilization, and latency distribution from backend analytics.
          </p>
        </div>
        <div className="flex items-center gap-sp-sm shrink-0">
          <div className="flex bg-surface-card border border-border rounded-sm p-sp-xs">
            {(['Daily', 'Weekly', 'Monthly'] as RangeKey[]).map((key) => (
              <button
                key={key}
                type="button"
                onClick={() => void handleSelectRange(key)}
                className={`px-sp-md py-sp-xs rounded-xs font-body text-label-sm transition-colors ${
                  range === key
                    ? 'bg-primary-container text-on-primary-container'
                    : 'text-on-surface-muted hover:text-on-surface'
                }`}
              >
                {key}
              </button>
            ))}
          </div>
          <button
            type="button"
            onClick={() => void handleExport()}
            className="px-sp-md py-sp-xs rounded-sm bg-primary-action text-on-primary-action font-body text-label-lg hover:bg-primary whitespace-nowrap"
          >
            Export Report
          </button>
        </div>
      </div>

      <section className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-sp-lg">
        <article className="bg-surface-card border border-border rounded p-sp-lg">
          <span className="font-body text-label-sm text-on-surface-muted uppercase block">{range} Volume</span>
          <span className="font-headline text-headline-lg text-on-surface tabular-nums mt-sp-xs block">
            {(analyticsReport?.totalVolume ?? 0).toLocaleString()} req
          </span>
          <span className="font-mono text-mono-sm text-success">Persisted buckets</span>
        </article>
        <article className="bg-surface-card border border-border rounded p-sp-lg">
          <span className="font-body text-label-sm text-on-surface-muted uppercase block">Traffic Growth</span>
          <span className="font-headline text-headline-lg text-primary tabular-nums mt-sp-xs block">
            +{analyticsReport?.growthPercent ?? 0}%
          </span>
          <span className="font-mono text-mono-sm text-on-surface-muted">Enterprise &amp; Pro tiers</span>
        </article>
        <article className="bg-surface-card border border-border rounded p-sp-lg">
          <span className="font-body text-label-sm text-on-surface-muted uppercase block">Blocked Ratio</span>
          <span className="font-headline text-headline-lg text-danger tabular-nums mt-sp-xs block">
            {analyticsReport?.blockedRatioPercent.toFixed(2) ?? '0.00'}%
          </span>
          <span className="font-mono text-mono-sm text-on-surface-muted">
            {(analyticsReport?.blockedCount ?? 0).toLocaleString()} blocked
          </span>
        </article>
        <article className="bg-surface-card border border-border rounded p-sp-lg">
          <span className="font-body text-label-sm text-on-surface-muted uppercase block">Average Latency</span>
          <span className="font-headline text-headline-lg text-on-surface tabular-nums mt-sp-xs block">
            {analyticsReport?.medianLatencyMs ?? 0}ms
          </span>
          <span className="font-mono text-mono-sm text-success">Within 50ms SLO</span>
        </article>
      </section>

      <section className="grid grid-cols-1 lg:grid-cols-12 gap-sp-lg">
        <article className="lg:col-span-7 bg-surface-card border border-border rounded p-sp-xl flex flex-col gap-sp-md">
          <h2 className="font-title text-title-sm text-on-surface">API Traffic Volume ({range} Buckets)</h2>
          <svg viewBox="0 0 600 180" className="w-full h-44" role="img" aria-label="Traffic Growth Bars">
            {bars.length === 0 ? (
              <text x="300" y="95" fill="#94A3B8" fontSize="12" textAnchor="middle">
                No analytics buckets in selected range yet.
              </text>
            ) : (
              bars.map((bar, idx) => {
                const height = Math.max(12, Math.round((bar.totalRequests / maxBar) * 140));
                const x = 30 + idx * 80;
                const y = 160 - height;
                const fill = bar.blockedRequests > 0 ? '#8B5CF6' : '#3B82F6';
                return (
                  <g key={`${bar.label}-${idx}`}>
                    <rect x={x} y={y} width="50" height={height} rx="4" fill={fill} />
                    <text x={x + 25} y="175" fill="#94A3B8" fontSize="10" fontFamily="Spline Sans Mono" textAnchor="middle">
                      {bar.label}
                    </text>
                  </g>
                );
              })
            )}
          </svg>
        </article>

        <article className="lg:col-span-5 bg-surface-card border border-border rounded p-sp-xl flex flex-col gap-sp-md">
          <h2 className="font-title text-title-sm text-on-surface">Subscription Plan Usage</h2>
          <div className="flex flex-col gap-sp-md">
            {(analyticsReport?.planUsage || []).map((pu, idx) => {
              const barColor = idx === 0 ? 'bg-secondary' : idx === 1 ? 'bg-primary' : 'bg-success';
              return (
                <div key={pu.plan}>
                  <div className="flex justify-between font-body text-body-sm mb-sp-xs">
                    <span>{pu.plan}</span>
                    <span className="font-mono text-mono-sm tabular-nums">
                      {pu.requests.toLocaleString()} ({pu.sharePercent}%)
                    </span>
                  </div>
                  <div className="h-2 bg-surface-input rounded-full">
                    <div className={`h-full ${barColor} rounded-full`} style={{ width: `${Math.max(4, pu.sharePercent)}%` }} />
                  </div>
                </div>
              );
            })}
          </div>
        </article>
      </section>
    </>
  );
}
