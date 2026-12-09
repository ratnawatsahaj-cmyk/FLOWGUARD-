import React, { useMemo, useState } from 'react';
import { useFlowguard } from '../context/FlowguardContext';
import { PolicyScope } from '../types/flowguard';

type ScopeTab = 'all' | PolicyScope;

export function RateLimitingPage() {
  const { policies, togglePolicyStatus, deletePolicy, navigate, authUser } = useFlowguard();
  const [activeScope, setActiveScope] = useState<ScopeTab>('all');
  const isAdmin = authUser?.role === 'ADMIN';

  const filteredPolicies = useMemo(() => {
    if (activeScope === 'all') return policies;
    return policies.filter((p) => p.scopeType === activeScope);
  }, [activeScope, policies]);

  const algoCounts = useMemo(() => {
    const countFor = (algo: string) =>
      policies.filter((p) => p.algorithm === algo && p.status === 'Active').length;
    return {
      token: countFor('Token Bucket'),
      sliding: countFor('Sliding Window'),
      leaky: countFor('Leaky Bucket'),
      fixed: countFor('Fixed Window'),
    };
  }, [policies]);

  const tabs: Array<{ id: ScopeTab; label: string }> = [
    { id: 'all', label: `All Policies (${policies.length})` },
    { id: 'endpoint', label: 'Endpoint-Based' },
    { id: 'user', label: 'User-Based' },
    { id: 'ip', label: 'IP-Based' },
    { id: 'plan', label: 'Subscription-Based' },
  ];

  return (
    <>
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-sp-md">
        <div>
          <h1 className="font-headline text-headline-lg text-on-surface">
            Distributed Rate Limiting
          </h1>
          <p className="font-body text-body-sm text-on-surface-muted">
            Manage Token Bucket, Leaky Bucket, Fixed Window, and Sliding Window policies persisted in PostgreSQL and enforced via Redis Lua scripts.
          </p>
        </div>
        <button
          type="button"
          onClick={() => navigate('create-policy', { policyId: null })}
          className="inline-flex items-center gap-sp-sm px-sp-lg py-sp-sm rounded-sm bg-primary-action text-on-primary-action hover:bg-primary whitespace-nowrap shrink-0"
        >
          <span className="material-symbols-outlined text-[18px]">add</span>
          <span className="font-body text-label-lg">Create Policy</span>
        </button>
      </div>

      {/* Algorithm Summary Cards */}
      <section className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-sp-lg">
        <article className="bg-surface-card border border-border rounded p-sp-lg flex flex-col gap-sp-xs">
          <span className="font-body text-label-sm text-primary uppercase">Token Bucket</span>
          <span className="font-headline text-headline-md text-on-surface tabular-nums">
            {algoCounts.token} Active
          </span>
          <span className="font-mono text-mono-sm text-on-surface-muted">
            Burst-tolerant · Redis Hash + Lua
          </span>
        </article>
        <article className="bg-surface-card border border-border rounded p-sp-lg flex flex-col gap-sp-xs">
          <span className="font-body text-label-sm text-on-secondary-container uppercase">Sliding Window</span>
          <span className="font-headline text-headline-md text-on-surface tabular-nums">
            {algoCounts.sliding} Active
          </span>
          <span className="font-mono text-mono-sm text-on-surface-muted">
            Precision anti-spike · Redis ZSET
          </span>
        </article>
        <article className="bg-surface-card border border-border rounded p-sp-lg flex flex-col gap-sp-xs">
          <span className="font-body text-label-sm text-warning uppercase">Leaky Bucket</span>
          <span className="font-headline text-headline-md text-on-surface tabular-nums">
            {algoCounts.leaky} Active
          </span>
          <span className="font-mono text-mono-sm text-on-surface-muted">
            Constant outflow smoothing
          </span>
        </article>
        <article className="bg-surface-card border border-border rounded p-sp-lg flex flex-col gap-sp-xs">
          <span className="font-body text-label-sm text-success uppercase">Fixed Window</span>
          <span className="font-headline text-headline-md text-on-surface tabular-nums">
            {algoCounts.fixed} Active
          </span>
          <span className="font-mono text-mono-sm text-on-surface-muted">
            Quota tiers · Atomic INCR
          </span>
        </article>
      </section>

      {/* Scope Filter Tabs */}
      <div className="flex flex-wrap items-center gap-sp-sm border-b border-border pb-sp-md">
        {tabs.map((tab) => (
          <button
            key={tab.id}
            type="button"
            onClick={() => setActiveScope(tab.id)}
            className={`px-sp-md py-sp-xs rounded-sm font-body text-label-lg whitespace-nowrap shrink-0 transition-colors ${
              activeScope === tab.id
                ? 'bg-primary-container text-on-primary-container border border-primary/30'
                : 'bg-surface-card border border-border text-on-surface-muted hover:text-on-surface'
            }`}
          >
            {tab.label}
          </button>
        ))}
      </div>

      {/* Policies Table */}
      <section className="bg-surface-card border border-border rounded overflow-hidden">
        <div className="overflow-x-auto">
          <table className="w-full text-left border-collapse">
            <thead className="bg-surface-sidebar border-b border-border">
              <tr>
                <th className="px-sp-md xl:px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase">Policy Name</th>
                <th className="px-sp-md xl:px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase">Algorithm</th>
                <th className="px-sp-md xl:px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase">Limit / Burst</th>
                <th className="px-sp-md xl:px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase">Utilization</th>
                <th className="px-sp-md xl:px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase">Blocked (24h)</th>
                <th className="px-sp-md xl:px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase">Status</th>
                <th className="px-sp-md xl:px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-border">
              {filteredPolicies.map((pol) => {
                const winShort =
                  pol.timeWindow === '1 minute' ? 'min' : pol.timeWindow === '1 second' ? 'sec' : 'hr';
                const barColor =
                  pol.utilization >= 90
                    ? 'bg-danger'
                    : pol.utilization >= 70
                      ? 'bg-warning'
                      : pol.utilization >= 40
                        ? 'bg-primary'
                        : 'bg-success';

                return (
                  <tr key={pol.id} className="hover:bg-surface-elevated">
                    <td className="px-sp-md xl:px-sp-lg py-sp-md">
                      <span className="font-body text-label-lg text-on-surface block">{pol.name}</span>
                      <span className="font-mono text-mono-sm text-on-surface-muted">
                        {pol.endpoint} · {pol.scopeLabel}
                      </span>
                    </td>
                    <td className="px-sp-md xl:px-sp-lg py-sp-md font-body text-body-sm text-on-surface">{pol.algorithm}</td>
                    <td className="px-sp-md xl:px-sp-lg py-sp-md font-mono text-mono-sm text-on-surface tabular-nums">
                      {pol.maxRequests} req/{winShort} · Burst {pol.burstCapacity}
                    </td>
                    <td className="px-sp-md xl:px-sp-lg py-sp-md">
                      <div className="flex items-center gap-sp-sm">
                        <div className="w-20 xl:w-24 h-2 bg-surface-input rounded-full overflow-hidden">
                          <div className={`h-full ${barColor}`} style={{ width: `${pol.utilization}%` }} />
                        </div>
                        <span className="font-mono text-mono-sm tabular-nums">{pol.utilization}%</span>
                      </div>
                    </td>
                    <td
                      className={`px-sp-md xl:px-sp-lg py-sp-md font-mono text-mono-sm tabular-nums ${
                        pol.blocked24h > 100 ? 'text-danger' : 'text-on-surface-muted'
                      }`}
                    >
                      {pol.blocked24h.toLocaleString()}
                    </td>
                    <td className="px-sp-md xl:px-sp-lg py-sp-md">
                      <button
                        type="button"
                        onClick={() => void togglePolicyStatus(pol.id)}
                        className={`px-sp-sm py-sp-xs rounded-xs font-body text-label-sm ${
                          pol.status === 'Active'
                            ? 'bg-success-container text-on-success-container'
                            : pol.status === 'Shadow'
                              ? 'bg-warning-container text-on-warning-container'
                              : 'bg-surface-elevated text-on-surface-muted'
                        }`}
                      >
                        {pol.status}
                      </button>
                    </td>
                    <td className="px-sp-md xl:px-sp-lg py-sp-md text-right space-x-sp-sm whitespace-nowrap">
                      <button
                        type="button"
                        onClick={() => navigate('create-policy', { policyId: pol.id })}
                        className="font-body text-label-sm text-primary hover:underline"
                      >
                        Edit
                      </button>
                      {isAdmin && (
                        <button
                          type="button"
                          onClick={() => void deletePolicy(pol.id)}
                          className="font-body text-label-sm text-danger hover:underline"
                        >
                          Delete
                        </button>
                      )}
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      </section>
    </>
  );
}
