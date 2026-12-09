import React, { useEffect, useState } from 'react';
import { useFlowguard } from '../context/FlowguardContext';

export function AuditLogsPage() {
  const { auditLogs, auditTotal, loadAuditLogs, showToast, authUser } = useFlowguard();
  const [searchQuery, setSearchQuery] = useState('');
  const [catFilter, setCatFilter] = useState('');
  const [page, setPage] = useState(1);

  const pageSize = 8;
  const totalPages = Math.max(1, Math.ceil(auditTotal / pageSize));
  const isAdmin = authUser?.role === 'ADMIN';

  useEffect(() => {
    void loadAuditLogs(catFilter, searchQuery, page);
  }, [catFilter, loadAuditLogs, page, searchQuery]);

  return (
    <>
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-sp-md">
        <div>
          <h1 className="font-headline text-headline-lg text-on-surface">Audit Logs</h1>
          <p className="font-body text-body-sm text-on-surface-muted">
            Immutable administrator audit trail for logins, policies, API keys, AI approvals, incidents, and settings.
          </p>
        </div>
        <div className="flex flex-wrap gap-sp-sm">
          <input
            type="search"
            value={searchQuery}
            onChange={(e) => {
              setSearchQuery(e.target.value);
              setPage(1);
            }}
            placeholder="Search actor or resource..."
            className="px-sp-md py-sp-xs rounded-sm bg-surface-input border border-border text-on-surface font-body text-body-sm w-full sm:w-56 focus:border-primary focus:outline-none"
          />
          <select
            value={catFilter}
            onChange={(e) => {
              setCatFilter(e.target.value);
              setPage(1);
            }}
            aria-label="Filter by Action Category"
            className="px-sp-md py-sp-xs rounded-sm bg-surface-card border border-border text-on-surface font-body text-body-sm whitespace-nowrap shrink-0"
          >
            <option value="">All Actions</option>
            <option value="Policy">Policy Change</option>
            <option value="API Key">API Key</option>
            <option value="AI">AI Approval</option>
            <option value="Incident">Incident</option>
            <option value="Auth">Auth</option>
            <option value="User">User</option>
            <option value="Settings">Settings</option>
          </select>
        </div>
      </div>

      {!isAdmin ? (
        <div className="bg-surface-card border border-border rounded p-sp-2xl text-center font-body text-body-sm text-on-surface-muted">
          Audit logs require `ADMIN` role privileges.
        </div>
      ) : (
        <section className="bg-surface-card border border-border rounded overflow-hidden">
          <div className="overflow-x-auto">
            <table className="w-full text-left border-collapse">
              <thead className="bg-surface-sidebar border-b border-border">
                <tr>
                  <th className="px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase">Timestamp</th>
                  <th className="px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase">Actor</th>
                  <th className="px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase">Action</th>
                  <th className="px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase">Resource</th>
                  <th className="px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase">IP Address</th>
                  <th className="px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase">Status</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-border font-mono text-mono-sm">
                {auditLogs.length === 0 ? (
                  <tr>
                    <td colSpan={6} className="px-sp-lg py-sp-2xl text-center font-body text-body-sm text-on-surface-muted">
                      No matching audit events found.
                    </td>
                  </tr>
                ) : (
                  auditLogs.map((evt) => {
                    const actionColor =
                      evt.category === 'AI'
                        ? 'text-on-secondary-container'
                        : evt.category === 'API Key'
                          ? 'text-warning'
                          : evt.category === 'Incident'
                            ? 'text-success'
                            : 'text-primary';

                    return (
                      <tr key={evt.id} className="hover:bg-surface-elevated">
                        <td className="px-sp-lg py-sp-md text-on-surface-muted tabular-nums">{evt.timestamp}</td>
                        <td className="px-sp-lg py-sp-md font-body text-body-sm text-on-surface">{evt.actor}</td>
                        <td className={`px-sp-lg py-sp-md ${actionColor}`}>{evt.action}</td>
                        <td className="px-sp-lg py-sp-md text-on-surface">{evt.resource}</td>
                        <td className="px-sp-lg py-sp-md text-on-surface-muted tabular-nums">{evt.ipAddress}</td>
                        <td className="px-sp-lg py-sp-md">
                          <span
                            className={`px-sp-sm py-sp-xs rounded-xs font-body text-label-sm ${
                              evt.status === 'Failed'
                                ? 'bg-danger-container text-on-danger-container'
                                : 'bg-success-container text-on-success-container'
                            }`}
                          >
                            {evt.status}
                          </span>
                        </td>
                      </tr>
                    );
                  })
                )}
              </tbody>
            </table>
          </div>
          <div className="px-sp-lg py-sp-md bg-surface-sidebar border-t border-border flex items-center justify-between text-on-surface-muted font-body text-body-sm">
            <span>
              Page {page} of {totalPages} · {auditTotal.toLocaleString()} total audit events
            </span>
            <div className="flex gap-sp-sm">
              <button
                type="button"
                onClick={() => {
                  if (page > 1) setPage((p) => p - 1);
                  else showToast('Already on first page');
                }}
                className="px-sp-md py-sp-xs rounded-sm border border-border bg-surface-card text-on-surface hover:bg-surface-elevated"
              >
                Previous
              </button>
              <button
                type="button"
                onClick={() => {
                  if (page < totalPages) setPage((p) => p + 1);
                  else showToast('Loaded latest audit page');
                }}
                className="px-sp-md py-sp-xs rounded-sm border border-border bg-surface-card text-on-surface hover:bg-surface-elevated"
              >
                Next
              </button>
            </div>
          </div>
        </section>
      )}
    </>
  );
}
