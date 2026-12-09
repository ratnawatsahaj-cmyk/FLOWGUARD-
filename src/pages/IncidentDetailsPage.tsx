import React from 'react';
import { useFlowguard } from '../context/FlowguardContext';

export function IncidentDetailsPage() {
  const { incidents, selectedIncidentId, resolveIncident, navigate } = useFlowguard();
  const incident = incidents.find((i) => i.id === selectedIncidentId) || incidents[0];

  if (!incident) {
    return (
      <div className="bg-surface-card border border-border rounded p-sp-2xl text-center">
        <p className="font-body text-body-md text-on-surface-muted mb-sp-md">No incident selected.</p>
        <button
          type="button"
          onClick={() => navigate('incidents')}
          className="px-sp-md py-sp-xs rounded-sm bg-primary-action text-on-primary-action font-body text-label-lg"
        >
          Back to Incidents
        </button>
      </div>
    );
  }

  const isResolved = incident.status === 'Resolved';

  return (
    <>
      <div className="flex items-center justify-between border-b border-border pb-sp-md -mt-sp-sm">
        <button
          type="button"
          onClick={() => navigate('incidents')}
          className="inline-flex items-center gap-sp-sm text-on-surface-muted hover:text-on-surface font-body text-label-lg"
        >
          <span className="material-symbols-outlined text-[18px]">arrow_back</span>
          Back to Incidents
        </button>
        <button
          type="button"
          disabled={isResolved}
          onClick={() => void resolveIncident(incident.id)}
          className={`px-sp-md py-sp-xs rounded-sm bg-success-container border border-success/40 text-on-success-container font-body text-label-lg transition-colors ${
            isResolved ? 'opacity-60 cursor-not-allowed' : 'hover:bg-success hover:text-on-success'
          }`}
        >
          {isResolved ? 'Incident Resolved' : 'Resolve Incident'}
        </button>
      </div>

      <div className="bg-surface-card border border-border rounded p-sp-xl flex flex-col gap-sp-md">
        <div className="flex flex-wrap items-center justify-between gap-sp-md">
          <div className="flex items-center gap-sp-md">
            <span className="font-mono text-mono-md text-on-surface-muted">{incident.id}</span>
            <span
              className={`px-sp-sm py-sp-xs rounded-xs font-body text-label-sm ${
                incident.severity === 'Critical'
                  ? 'bg-danger-container text-on-danger-container'
                  : incident.severity === 'High'
                    ? 'bg-warning-container text-on-warning-container'
                    : 'bg-surface-elevated text-on-surface-muted'
              }`}
            >
              {incident.severity}
            </span>
            <span
              className={`px-sp-sm py-sp-xs rounded-xs font-body text-label-sm ${
                isResolved ? 'bg-success-container text-on-success-container' : 'bg-warning-container text-on-warning-container'
              }`}
            >
              {incident.statusDetail}
            </span>
          </div>
          <span className="font-mono text-mono-sm text-on-surface-muted">
            Detected: {incident.detectedAt} · Affected: {incident.affectedServices}
          </span>
        </div>
        <h1 className="font-headline text-headline-lg text-on-surface">{incident.title}</h1>
        <p className="font-body text-body-md text-on-surface-muted">{incident.description}</p>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-sp-lg">
        <section className="lg:col-span-7 bg-surface-card border border-border rounded p-sp-xl flex flex-col gap-sp-md">
          <h2 className="font-title text-title-sm text-on-surface">Event Timeline &amp; Investigation History</h2>
          <ol className="flex flex-col gap-sp-md border-l border-border pl-sp-lg font-body text-body-sm">
            {incident.timeline.map((evt, idx) => {
              const toneClass =
                evt.tone === 'danger'
                  ? 'text-danger'
                  : evt.tone === 'warning'
                    ? 'text-warning'
                    : evt.tone === 'success'
                      ? 'text-success'
                      : 'text-primary';
              return (
                <li key={`${evt.timeUtc}-${idx}`}>
                  <span className={`font-mono text-mono-sm block ${toneClass}`}>{evt.timeUtc}</span>
                  <span className="text-on-surface">{evt.message}</span>
                </li>
              );
            })}
          </ol>
        </section>

        <section className="lg:col-span-5 bg-surface-card border border-border rounded p-sp-xl flex flex-col gap-sp-md">
          <h2 className="font-title text-title-sm text-on-secondary-container">Root Cause &amp; Remediation</h2>
          <p className="font-body text-body-sm text-on-surface-muted">
            <strong className="text-on-surface">Root Cause:</strong> {incident.rootCause}
          </p>
          <div className="p-sp-md rounded-sm bg-surface-input border border-border font-mono text-mono-sm text-on-surface flex flex-col gap-sp-xs">
            <span>Recommended Remediation:</span>
            {incident.remediationSteps.map((step) => (
              <span key={step}>{step}</span>
            ))}
          </div>
          <button
            type="button"
            onClick={() => navigate('create-policy', { policyId: incident.targetPolicyId || 'pol-1' })}
            className="text-center px-sp-md py-sp-sm rounded-sm bg-primary-action text-on-primary-action font-body text-label-lg hover:bg-primary"
          >
            Apply Remediation in Policy Editor
          </button>
        </section>
      </div>
    </>
  );
}
