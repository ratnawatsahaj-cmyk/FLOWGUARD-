import React, { useState } from 'react';
import { useFlowguard } from '../context/FlowguardContext';

export function MicroservicesPage() {
  const { services, serviceFailures } = useFlowguard();
  const [selectedSlug, setSelectedSlug] = useState<string | null>(null);

  const healthyCount = services.filter((s) => s.status === 'Healthy').length;
  const degradedCount = services.length - healthyCount;

  return (
    <>
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-sp-md">
        <div>
          <h1 className="font-headline text-headline-lg text-on-surface">
            Microservices Observability
          </h1>
          <p className="font-body text-body-sm text-on-surface-muted">
            Service health checks, CPU/memory saturation, throughput, and dependency topology.
          </p>
        </div>
        <div className="flex items-center gap-sp-sm font-mono text-mono-sm shrink-0">
          <span className="px-sp-md py-sp-xs rounded-xs bg-success-container text-on-success-container">
            {healthyCount} Healthy
          </span>
          <span className="px-sp-md py-sp-xs rounded-xs bg-warning-container text-on-warning-container">
            {degradedCount} Degraded
          </span>
        </div>
      </div>

      {/* 8 Service Cards */}
      <section className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-sp-lg">
        {services.map((svc) => {
          const isDegraded = svc.status === 'Degraded';
          const isSelected = selectedSlug === svc.slug;
          return (
            <button
              key={svc.id}
              type="button"
              onClick={() => setSelectedSlug(isSelected ? null : svc.slug)}
              className={`bg-surface-card rounded p-sp-lg flex flex-col gap-sp-md text-left transition-colors ${
                isSelected
                  ? 'border border-primary ring-1 ring-primary'
                  : isDegraded
                    ? 'border border-warning/60 hover:border-warning'
                    : 'border border-border hover:border-border-strong'
              }`}
            >
              <div className="flex items-center justify-between w-full gap-sp-sm">
                <span className="font-title text-title-sm text-on-surface truncate">
                  {svc.name}
                </span>
                <span
                  className={`px-sp-xs py-0.5 rounded-xs font-label text-label-sm shrink-0 ${
                    isDegraded
                      ? 'bg-warning-container text-on-warning-container'
                      : 'bg-success-container text-on-success-container'
                  }`}
                >
                  {svc.status}
                </span>
              </div>
              <div className="grid grid-cols-2 gap-sp-sm font-mono text-mono-sm tabular-nums w-full">
                <div>
                  <span className="text-on-surface-muted block">CPU</span>
                  <span className={isDegraded ? 'text-warning' : 'text-on-surface'}>
                    {svc.cpu}%
                  </span>
                </div>
                <div>
                  <span className="text-on-surface-muted block">Memory</span>
                  <span className={isDegraded ? 'text-warning' : 'text-on-surface'}>
                    {svc.memory}%
                  </span>
                </div>
                <div>
                  <span className="text-on-surface-muted block">Throughput</span>
                  <span className="text-on-surface">{svc.rps.toLocaleString()} RPS</span>
                </div>
                <div>
                  <span className="text-on-surface-muted block">Resp / Err</span>
                  <span className={isDegraded ? 'text-warning' : 'text-on-surface'}>
                    {svc.latencyMs}ms / {svc.errorRate}
                  </span>
                </div>
              </div>
            </button>
          );
        })}
      </section>

      {/* Service Dependency Graph & Recent Failures */}
      <section className="grid grid-cols-1 lg:grid-cols-12 gap-sp-lg">
        <article className="lg:col-span-7 bg-surface-card border border-border rounded p-sp-xl flex flex-col gap-sp-md">
          <div className="flex items-center justify-between">
            <h2 className="font-title text-title-sm text-on-surface">
              Service Dependency Topology
            </h2>
            {selectedSlug && (
              <span className="font-mono text-mono-sm text-primary">
                Focused: {selectedSlug}
              </span>
            )}
          </div>
          <svg
            viewBox="0 0 640 200"
            className="w-full h-48"
            role="img"
            aria-label="Service Dependency Graph"
          >
            <line x1="120" y1="100" x2="270" y2="45" stroke="#3B82F6" strokeWidth="1.5" />
            <line x1="120" y1="100" x2="270" y2="100" stroke="#3B82F6" strokeWidth="1.5" />
            <line x1="120" y1="100" x2="270" y2="155" stroke="#F59E0B" strokeWidth="1.5" />
            <line x1="410" y1="100" x2="510" y2="60" stroke="#8B5CF6" strokeWidth="1.5" />
            <line x1="410" y1="100" x2="510" y2="140" stroke="#22C55E" strokeWidth="1.5" />
            <rect
              x="20"
              y="80"
              width="120"
              height="40"
              rx="6"
              fill="#13294B"
              stroke={selectedSlug === 'api-gateway' ? '#93C5FD' : '#3B82F6'}
              strokeWidth={selectedSlug === 'api-gateway' ? 2.5 : 1}
            />
            <text
              x="80"
              y="104"
              fill="#F1F5F9"
              fontSize="11"
              fontFamily="Spline Sans Mono"
              textAnchor="middle"
            >
              api-gateway
            </text>
            <rect
              x="270"
              y="25"
              width="140"
              height="40"
              rx="6"
              fill="#121B2D"
              stroke={selectedSlug === 'rate-limiter' ? '#93C5FD' : '#22C55E'}
              strokeWidth={selectedSlug === 'rate-limiter' ? 2.5 : 1}
            />
            <text
              x="340"
              y="49"
              fill="#F1F5F9"
              fontSize="11"
              fontFamily="Spline Sans Mono"
              textAnchor="middle"
            >
              rate-limiter
            </text>
            <rect
              x="270"
              y="80"
              width="140"
              height="40"
              rx="6"
              fill="#121B2D"
              stroke={selectedSlug === 'auth-service' ? '#93C5FD' : '#22C55E'}
              strokeWidth={selectedSlug === 'auth-service' ? 2.5 : 1}
            />
            <text
              x="340"
              y="104"
              fill="#F1F5F9"
              fontSize="11"
              fontFamily="Spline Sans Mono"
              textAnchor="middle"
            >
              auth-service
            </text>
            <rect
              x="270"
              y="135"
              width="140"
              height="40"
              rx="6"
              fill="#2E210A"
              stroke={selectedSlug === 'analytics-service' ? '#FCD34D' : '#F59E0B'}
              strokeWidth={selectedSlug === 'analytics-service' ? 2.5 : 1}
            />
            <text
              x="340"
              y="159"
              fill="#FCD34D"
              fontSize="11"
              fontFamily="Spline Sans Mono"
              textAnchor="middle"
            >
              analytics-svc
            </text>
            <rect
              x="510"
              y="40"
              width="115"
              height="40"
              rx="6"
              fill="#261B47"
              stroke={selectedSlug === 'ai-ml-service' ? '#C4B5FD' : '#8B5CF6'}
              strokeWidth={selectedSlug === 'ai-ml-service' ? 2.5 : 1}
            />
            <text
              x="567"
              y="64"
              fill="#C4B5FD"
              fontSize="11"
              fontFamily="Spline Sans Mono"
              textAnchor="middle"
            >
              ai-ml-svc
            </text>
            <rect
              x="510"
              y="120"
              width="115"
              height="40"
              rx="6"
              fill="#121B2D"
              stroke={selectedSlug === 'user-service' ? '#93C5FD' : '#22C55E'}
              strokeWidth={selectedSlug === 'user-service' ? 2.5 : 1}
            />
            <text
              x="567"
              y="144"
              fill="#F1F5F9"
              fontSize="11"
              fontFamily="Spline Sans Mono"
              textAnchor="middle"
            >
              user-service
            </text>
          </svg>
        </article>

        <article className="lg:col-span-5 bg-surface-card border border-border rounded p-sp-xl flex flex-col gap-sp-md">
          <h2 className="font-title text-title-sm text-on-surface">Recent Service Failures</h2>
          <div className="flex flex-col gap-sp-sm font-mono text-mono-sm">
            {serviceFailures.map((fail) => (
              <div
                key={fail.id}
                className="p-sp-md rounded-sm bg-surface-input border border-border flex justify-between gap-sp-md"
              >
                <div>
                  <span
                    className={`block ${
                      fail.severity === 'danger' ? 'text-danger' : 'text-warning'
                    }`}
                  >
                    {fail.service} · {fail.type}
                  </span>
                  <span className="text-on-surface-muted">{fail.detail}</span>
                </div>
                <span className="text-on-surface-muted shrink-0 tabular-nums">{fail.timeUtc}</span>
              </div>
            ))}
          </div>
        </article>
      </section>
    </>
  );
}
