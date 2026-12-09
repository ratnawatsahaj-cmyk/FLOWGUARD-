import React, { useState } from 'react';
import { useFlowguard } from '../context/FlowguardContext';
import { AiRecommendation } from '../types/flowguard';

export function AiIntelligencePage() {
  const { anomalies, recommendations, approveRecommendation, rejectRecommendation, riskConsumers } =
    useFlowguard();
  const [modalRec, setModalRec] = useState<AiRecommendation | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const handleConfirmApprove = async () => {
    if (!modalRec) return;
    setSubmitting(true);
    try {
      await approveRecommendation(modalRec.id);
      setModalRec(null);
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <>
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-sp-md">
        <div>
          <h1 className="font-headline text-headline-lg text-on-surface">AI Traffic Intelligence</h1>
          <p className="font-body text-body-sm text-on-surface-muted">
            Statistical anomaly detection (rolling mean, standard deviation, Z-score), consumer risk scoring, and admin-approved policy proposals.
          </p>
        </div>
        <div className="px-sp-md py-sp-xs rounded-xs bg-secondary-container border border-secondary/40 text-on-secondary-container font-body text-label-sm whitespace-nowrap shrink-0">
          Guardrail Active: AI never auto-modifies production policies
        </div>
      </div>

      {/* Detected Anomalies Overview */}
      <section className="bg-surface-card border border-border rounded p-sp-xl flex flex-col gap-sp-md">
        <header className="flex flex-wrap items-center justify-between gap-sp-md">
          <div>
            <h2 className="font-title text-title-sm text-on-surface">Statistical Anomaly Detections</h2>
            <p className="font-body text-body-sm text-on-surface-muted">
              Rolling mean/std-dev Z-score spikes, 429 burst ratios, and latency anomalies detected by the backend engine.
            </p>
          </div>
          <span className="font-mono text-mono-sm text-primary">
            {anomalies.length} recorded anomalies
          </span>
        </header>
        <div className="grid grid-cols-1 md:grid-cols-2 gap-sp-md">
          {anomalies.slice(0, 4).map((anom) => (
            <div key={anom.id} className="p-sp-md rounded-sm bg-surface-input border border-border flex flex-col gap-sp-xs">
              <div className="flex items-center justify-between gap-sp-sm">
                <span className="font-title text-title-sm text-on-surface">{anom.anomalyType}</span>
                <span
                  className={`px-sp-xs py-0.5 rounded-xs font-mono text-mono-sm ${
                    anom.severity === 'CRITICAL'
                      ? 'bg-danger-container text-on-danger-container'
                      : 'bg-warning-container text-on-warning-container'
                  }`}
                >
                  {anom.severity} · z={anom.zScore.toFixed(2)}
                </span>
              </div>
              <span className="font-mono text-mono-sm text-primary">
                {anom.affectedEndpoint} · {anom.affectedUser}
              </span>
              <p className="font-body text-body-sm text-on-surface-muted">{anom.evidence}</p>
            </div>
          ))}
        </div>
      </section>

      {/* Adaptive Rate-Limit Recommendations */}
      <section className="flex flex-col gap-sp-md">
        <h2 className="font-headline text-headline-md text-on-surface">Adaptive Rate-Limit Recommendations</h2>
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-sp-lg">
          {recommendations.map((rec) => {
            const isPending = rec.status === 'Pending Approval';
            const badgeClass =
              rec.status === 'Approved'
                ? 'bg-success-container text-on-success-container'
                : rec.status === 'Rejected'
                  ? 'bg-surface-elevated text-on-surface-muted'
                  : 'bg-secondary-container text-on-secondary-container';

            return (
              <article key={rec.id} className="bg-surface-card border border-border rounded p-sp-xl flex flex-col gap-sp-md">
                <header className="flex items-start justify-between gap-sp-md">
                  <div>
                    <h3 className="font-title text-title-sm text-on-surface">{rec.title}</h3>
                    <span className="font-mono text-mono-sm text-on-secondary-container">
                      Confidence: {rec.confidence}% · Expected impact: {rec.expectedImpact}
                    </span>
                  </div>
                  <span className={`shrink-0 whitespace-nowrap px-sp-sm py-sp-xs rounded-xs font-body text-label-sm ${badgeClass}`}>
                    {rec.status}
                  </span>
                </header>
                <div className="font-body text-body-sm text-on-surface-muted flex flex-col gap-sp-xs">
                  <p><strong className="text-on-surface">Detected Problem:</strong> {rec.problem}</p>
                  <p><strong className="text-on-surface">Suggested Config:</strong> {rec.suggestedConfig}</p>
                </div>
                <footer className="flex justify-end gap-sp-sm pt-sp-md border-t border-border mt-auto">
                  <button
                    type="button"
                    disabled={!isPending}
                    onClick={() => void rejectRecommendation(rec.id)}
                    className={`px-sp-md py-sp-xs rounded-sm bg-surface-elevated border border-border text-on-surface font-body text-label-lg ${
                      !isPending ? 'opacity-50 cursor-not-allowed' : 'hover:bg-border'
                    }`}
                  >
                    Reject
                  </button>
                  <button
                    type="button"
                    disabled={!isPending}
                    onClick={() => setModalRec(rec)}
                    className={`px-sp-md py-sp-xs rounded-sm bg-primary-action text-on-primary-action font-body text-label-lg ${
                      !isPending ? 'opacity-50 cursor-not-allowed' : 'hover:bg-primary'
                    }`}
                  >
                    Approve Recommendation
                  </button>
                </footer>
              </article>
            );
          })}
        </div>
      </section>

      {/* Risk Assessment Table */}
      <section className="bg-surface-card border border-border rounded overflow-hidden">
        <header className="px-sp-xl py-sp-lg border-b border-border">
          <h2 className="font-title text-title-sm text-on-surface">Consumer Risk Assessment</h2>
        </header>
        <div className="overflow-x-auto">
          <table className="w-full text-left border-collapse">
            <thead className="bg-surface-sidebar border-b border-border">
              <tr>
                <th className="px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase">User ID</th>
                <th className="px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase">Risk Score</th>
                <th className="px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase">Anomaly Type</th>
                <th className="px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase">Request Frequency</th>
                <th className="px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase">Recommended Action</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-border font-mono text-mono-sm">
              {riskConsumers.map((consumer) => {
                const badgeTone =
                  consumer.severity === 'danger'
                    ? 'bg-danger-container text-on-danger-container'
                    : consumer.severity === 'warning'
                      ? 'bg-warning-container text-on-warning-container'
                      : 'bg-success-container text-on-success-container';

                return (
                  <tr key={consumer.userId} className="hover:bg-surface-elevated">
                    <td className="px-sp-lg py-sp-md text-on-surface">{consumer.userId}</td>
                    <td className="px-sp-lg py-sp-md">
                      <span className={`px-sp-sm py-sp-xs rounded-xs tabular-nums ${badgeTone}`}>
                        {consumer.riskScore} / 100
                      </span>
                    </td>
                    <td className={`px-sp-lg py-sp-md font-body text-body-sm ${consumer.severity === 'success' ? 'text-on-surface-muted' : 'text-on-surface'}`}>
                      {consumer.anomalyType}
                    </td>
                    <td className="px-sp-lg py-sp-md text-on-surface-muted tabular-nums">{consumer.frequency}</td>
                    <td className={`px-sp-lg py-sp-md font-body text-body-sm ${consumer.severity === 'success' ? 'text-on-surface-muted' : 'text-primary'}`}>
                      {consumer.recommendedAction}
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      </section>

      {modalRec && (
        <div className="fixed inset-0 bg-surface/80 z-50 flex items-center justify-center p-sp-lg">
          <div className="w-full max-w-md bg-surface-card border border-border-strong rounded-md p-sp-2xl flex flex-col gap-sp-lg shadow-2xl">
            <h2 className="font-headline text-headline-md text-on-surface">Administrator Approval Required</h2>
            <p className="font-body text-body-sm text-on-surface-muted">
              Apply AI recommendation &ldquo;{modalRec.title}&rdquo;? This updates the PostgreSQL policy and records an audit event.
            </p>
            <div className="flex justify-end gap-sp-sm pt-sp-md border-t border-border">
              <button
                type="button"
                disabled={submitting}
                onClick={() => setModalRec(null)}
                className="px-sp-md py-sp-sm rounded-sm bg-surface-elevated border border-border text-on-surface font-body text-label-lg"
              >
                Cancel
              </button>
              <button
                type="button"
                disabled={submitting}
                onClick={() => void handleConfirmApprove()}
                className="px-sp-md py-sp-sm rounded-sm bg-primary-action text-on-primary-action font-body text-label-lg hover:bg-primary disabled:opacity-50"
              >
                {submitting ? 'Applying...' : 'Approve & Apply'}
              </button>
            </div>
          </div>
        </div>
      )}
    </>
  );
}
