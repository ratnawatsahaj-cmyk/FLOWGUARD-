import React, { useMemo, useState } from 'react';
import { useFlowguard } from '../context/FlowguardContext';

export function IncidentsPage() {
  const { incidents, navigate, createIncident, authUser, showToast } = useFlowguard();
  const [sevFilter, setSevFilter] = useState('');
  const [statFilter, setStatFilter] = useState('');
  const [svcFilter, setSvcFilter] = useState('');

  const [createOpen, setCreateOpen] = useState(false);
  const [title, setTitle] = useState('');
  const [severity, setSeverity] = useState('High');
  const [service, setService] = useState('api-gateway');
  const [endpoint, setEndpoint] = useState('/api/v1/payments');
  const [description, setDescription] = useState('');

  const isAdmin = authUser?.role === 'ADMIN';

  const filtered = useMemo(() => {
    return incidents.filter((inc) => {
      if (sevFilter && inc.severity !== sevFilter) return false;
      if (statFilter && inc.status !== statFilter) return false;
      if (svcFilter && inc.service !== svcFilter) return false;
      return true;
    });
  }, [incidents, sevFilter, statFilter, svcFilter]);

  const handleCreate = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      await createIncident({ title, severity, service, endpoint, description });
      setTitle('');
      setDescription('');
      setCreateOpen(false);
    } catch (err) {
      showToast(err instanceof Error ? err.message : 'Failed to create incident');
    }
  };

  return (
    <>
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-sp-md">
        <div>
          <h1 className="font-headline text-headline-lg text-on-surface">Incident Management</h1>
          <p className="font-body text-body-sm text-on-surface-muted">
            Auto-detected anomaly incidents and manual SRE investigations with timelines.
          </p>
        </div>
        <div className="flex flex-wrap gap-sp-sm">
          <select
            value={sevFilter}
            onChange={(e) => setSevFilter(e.target.value)}
            aria-label="Filter by Severity"
            className="px-sp-md py-sp-xs rounded-sm bg-surface-card border border-border text-on-surface font-body text-body-sm"
          >
            <option value="">All Severities</option>
            <option value="Critical">Critical</option>
            <option value="High">High</option>
            <option value="Medium">Medium</option>
          </select>
          <select
            value={statFilter}
            onChange={(e) => setStatFilter(e.target.value)}
            aria-label="Filter by Status"
            className="px-sp-md py-sp-xs rounded-sm bg-surface-card border border-border text-on-surface font-body text-body-sm"
          >
            <option value="">All Statuses</option>
            <option value="Active">Active</option>
            <option value="Resolved">Resolved</option>
          </select>
          <select
            value={svcFilter}
            onChange={(e) => setSvcFilter(e.target.value)}
            aria-label="Filter by Service"
            className="px-sp-md py-sp-xs rounded-sm bg-surface-card border border-border text-on-surface font-mono text-mono-sm"
          >
            <option value="">All Services</option>
            <option value="api-gateway">api-gateway</option>
            <option value="auth-service">auth-service</option>
            <option value="analytics-service">analytics-service</option>
          </select>
          {isAdmin && (
            <button
              type="button"
              onClick={() => setCreateOpen(true)}
              className="px-sp-md py-sp-xs rounded-sm bg-primary-action text-on-primary-action font-body text-label-lg hover:bg-primary whitespace-nowrap"
            >
              + New Incident
            </button>
          )}
        </div>
      </div>

      <section className="flex flex-col gap-sp-md">
        {filtered.length === 0 ? (
          <div className="bg-surface-card border border-border rounded p-sp-2xl text-center">
            <p className="font-body text-body-sm text-on-surface-muted mb-sp-sm">
              No incidents match the selected severity, status, or service filters.
            </p>
            <button
              type="button"
              onClick={() => {
                setSevFilter('');
                setStatFilter('');
                setSvcFilter('');
              }}
              className="px-sp-md py-sp-xs rounded-sm bg-surface-elevated border border-border text-on-surface font-body text-label-sm hover:bg-border"
            >
              Reset Filters
            </button>
          </div>
        ) : (
          filtered.map((inc) => {
            const borderTone =
              inc.status === 'Resolved'
                ? 'border-border'
                : inc.severity === 'Critical'
                  ? 'border-danger/50'
                  : 'border-warning/50';
            const badgeTone =
              inc.status === 'Resolved'
                ? 'bg-success-container text-on-success-container'
                : inc.severity === 'Critical'
                  ? 'bg-danger-container text-on-danger-container'
                  : 'bg-warning-container text-on-warning-container';

            return (
              <article key={inc.id} className={`bg-surface-card border ${borderTone} rounded p-sp-xl flex flex-col gap-sp-md`}>
                <div className="flex flex-wrap items-center justify-between gap-sp-md">
                  <div className="flex items-center gap-sp-md">
                    <span className={`px-sp-sm py-sp-xs rounded-xs font-body text-label-sm ${badgeTone}`}>
                      {inc.severity} · {inc.status}
                    </span>
                    <h2 className="font-title text-title-sm text-on-surface">
                      {inc.id} · {inc.shortTitle}
                    </h2>
                  </div>
                  <span className="font-mono text-mono-sm text-on-surface-muted">
                    {inc.service} · {inc.status === 'Resolved' ? inc.detectedTimeShort : `Detected ${inc.detectedTimeShort}`}
                  </span>
                </div>
                <p className="font-body text-body-sm text-on-surface-muted">
                  <strong className="text-on-surface">{inc.status === 'Resolved' ? 'Resolution:' : 'Summary:'}</strong>{' '}
                  {inc.aiSummary}
                </p>
                <div className="flex justify-end">
                  <button
                    type="button"
                    onClick={() => navigate('incident-details', { incidentId: inc.id })}
                    className={`px-sp-md py-sp-xs rounded-sm font-body text-label-lg ${
                      inc.severity === 'Critical' && inc.status === 'Active'
                        ? 'bg-primary-action text-on-primary-action hover:bg-primary'
                        : 'bg-surface-elevated border border-border text-on-surface hover:bg-border'
                    }`}
                  >
                    Inspect Details
                  </button>
                </div>
              </article>
            );
          })
        )}
      </section>

      {createOpen && (
        <div className="fixed inset-0 bg-surface/80 z-50 flex items-center justify-center p-sp-lg">
          <form onSubmit={handleCreate} className="w-full max-w-md bg-surface-card border border-border-strong rounded-md p-sp-2xl flex flex-col gap-sp-md shadow-2xl">
            <h2 className="font-headline text-headline-md text-on-surface">Create Manual Incident</h2>
            <input
              type="text"
              required
              value={title}
              onChange={(e) => setTitle(e.target.value)}
              placeholder="Incident title"
              className="px-sp-md py-sp-sm rounded-sm bg-surface-input border border-border text-on-surface font-body text-body-md"
            />
            <div className="grid grid-cols-2 gap-sp-sm">
              <select value={severity} onChange={(e) => setSeverity(e.target.value)} className="px-sp-md py-sp-sm rounded-sm bg-surface-input border border-border text-on-surface">
                <option value="Critical">Critical</option>
                <option value="High">High</option>
                <option value="Medium">Medium</option>
              </select>
              <select value={service} onChange={(e) => setService(e.target.value)} className="px-sp-md py-sp-sm rounded-sm bg-surface-input border border-border text-on-surface font-mono text-mono-sm">
                <option value="api-gateway">api-gateway</option>
                <option value="auth-service">auth-service</option>
                <option value="analytics-service">analytics-service</option>
              </select>
            </div>
            <input
              type="text"
              required
              value={endpoint}
              onChange={(e) => setEndpoint(e.target.value)}
              placeholder="/api/v1/payments"
              className="px-sp-md py-sp-sm rounded-sm bg-surface-input border border-border text-on-surface font-mono text-mono-sm"
            />
            <textarea
              rows={3}
              required
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              placeholder="Describe observed impact and evidence..."
              className="px-sp-md py-sp-sm rounded-sm bg-surface-input border border-border text-on-surface font-body text-body-sm"
            />
            <div className="flex justify-end gap-sp-sm pt-sp-sm">
              <button type="button" onClick={() => setCreateOpen(false)} className="px-sp-md py-sp-sm rounded-sm bg-surface-elevated border border-border text-on-surface">
                Cancel
              </button>
              <button type="submit" className="px-sp-md py-sp-sm rounded-sm bg-primary-action text-on-primary-action hover:bg-primary">
                Create Incident
              </button>
            </div>
          </form>
        </div>
      )}
    </>
  );
}
