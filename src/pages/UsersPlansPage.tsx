import React, { useMemo, useState } from 'react';
import { useFlowguard } from '../context/FlowguardContext';

export function UsersPlansPage() {
  const { users, plans, addUser, updateUserStatus, updateUserPlan, authUser, showToast } = useFlowguard();
  const [searchQuery, setSearchQuery] = useState('');
  const [planFilter, setPlanFilter] = useState('');
  const [modalOpen, setModalOpen] = useState(false);
  const [newEmail, setNewEmail] = useState('');
  const [newPlan, setNewPlan] = useState<'Free' | 'Pro' | 'Enterprise'>('Free');

  const isAdmin = authUser?.role === 'ADMIN';

  const filteredUsers = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    return users.filter((u) => {
      if (planFilter && u.plan !== planFilter) return false;
      if (q && !`${u.id} ${u.email} ${u.plan} ${u.role}`.toLowerCase().includes(q)) return false;
      return true;
    });
  }, [planFilter, searchQuery, users]);

  const handleCreateUser = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!newEmail.trim()) return;
    try {
      await addUser(newEmail, newPlan);
      setNewEmail('');
      setNewPlan('Free');
      setModalOpen(false);
    } catch (err) {
      showToast(err instanceof Error ? err.message : 'Failed to create consumer user');
    }
  };

  return (
    <>
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-sp-md">
        <div>
          <h1 className="font-headline text-headline-lg text-on-surface">Users &amp; Subscription Plans</h1>
          <p className="font-body text-body-sm text-on-surface-muted">
            Manage Free, Pro, and Enterprise API consumers, per-user rate limits, activation/suspension, and plan quotas.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-sp-sm">
          <input
            type="search"
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            placeholder="Search user ID or email..."
            className="px-sp-md py-sp-xs rounded-sm bg-surface-input border border-border text-on-surface font-body text-body-sm focus:border-primary focus:outline-none"
          />
          <select
            value={planFilter}
            onChange={(e) => setPlanFilter(e.target.value)}
            aria-label="Filter by Plan"
            className="px-sp-md py-sp-xs rounded-sm bg-surface-card border border-border text-on-surface font-body text-body-sm"
          >
            <option value="">All Plans</option>
            <option value="Free">Free</option>
            <option value="Pro">Pro</option>
            <option value="Enterprise">Enterprise</option>
          </select>
          {isAdmin && (
            <button
              type="button"
              onClick={() => setModalOpen(true)}
              className="px-sp-md py-sp-xs rounded-sm bg-primary-action text-on-primary-action font-body text-label-lg hover:bg-primary whitespace-nowrap"
            >
              + Add User
            </button>
          )}
        </div>
      </div>

      {plans.length > 0 && (
        <section className="grid grid-cols-1 md:grid-cols-3 gap-sp-lg">
          {plans.map((p) => (
            <article key={p.code} className="bg-surface-card border border-border rounded p-sp-lg flex flex-col gap-sp-xs">
              <div className="flex items-center justify-between">
                <span className="font-title text-title-sm text-on-surface">{p.name} Plan</span>
                <span className="font-mono text-mono-sm text-primary">${p.priceMonthlyUsd}/mo</span>
              </div>
              <span className="font-mono text-mono-sm text-success">
                {p.maxRequestsPerMinute.toLocaleString()} req/min · Burst {p.burstCapacity}
              </span>
              <span className="font-body text-body-sm text-on-surface-muted">{p.description}</span>
            </article>
          ))}
        </section>
      )}

      <section className="bg-surface-card border border-border rounded overflow-hidden">
        <div className="overflow-x-auto">
          <table className="w-full text-left border-collapse">
            <thead className="bg-surface-sidebar border-b border-border">
              <tr>
                <th className="px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase">User ID</th>
                <th className="px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase">Email</th>
                <th className="px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase">Plan</th>
                <th className="px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase">API Usage (24h)</th>
                <th className="px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase">Rate Limit</th>
                <th className="px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase">Role / Status</th>
                {isAdmin && (
                  <th className="px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase text-right">Actions</th>
                )}
              </tr>
            </thead>
            <tbody className="divide-y divide-border font-mono text-mono-sm">
              {filteredUsers.map((usr) => {
                const planBadge =
                  usr.plan === 'Enterprise'
                    ? 'bg-secondary-container text-on-secondary-container'
                    : usr.plan === 'Pro'
                      ? 'bg-primary-container text-on-primary-container'
                      : 'bg-surface-elevated text-on-surface-muted';

                return (
                  <tr key={usr.id} className="hover:bg-surface-elevated">
                    <td className="px-sp-lg py-sp-md text-on-surface">{usr.id}</td>
                    <td className="px-sp-lg py-sp-md font-body text-body-sm text-on-surface-muted">{usr.email}</td>
                    <td className="px-sp-lg py-sp-md">
                      {isAdmin ? (
                        <select
                          value={usr.plan}
                          onChange={(e) => void updateUserPlan(usr.id, e.target.value)}
                          className={`px-sp-sm py-sp-xs rounded-xs font-body text-label-sm border border-border ${planBadge}`}
                        >
                          <option value="Free">Free</option>
                          <option value="Pro">Pro</option>
                          <option value="Enterprise">Enterprise</option>
                        </select>
                      ) : (
                        <span className={`px-sp-sm py-sp-xs rounded-xs font-body text-label-sm ${planBadge}`}>{usr.plan}</span>
                      )}
                    </td>
                    <td className={`px-sp-lg py-sp-md tabular-nums ${usr.accountStatus === 'Throttled' ? 'text-danger' : 'text-on-surface'}`}>
                      {usr.usage24h.toLocaleString()} req
                    </td>
                    <td className="px-sp-lg py-sp-md text-on-surface tabular-nums">{usr.rateLimit}</td>
                    <td className="px-sp-lg py-sp-md">
                      <span
                        className={`px-sp-sm py-sp-xs rounded-xs font-body text-label-sm ${
                          usr.accountStatus === 'Suspended'
                            ? 'bg-danger-container text-on-danger-container'
                            : usr.accountStatus === 'Throttled'
                              ? 'bg-warning-container text-on-warning-container'
                              : 'bg-success-container text-on-success-container'
                        }`}
                      >
                        {usr.role} · {usr.accountStatus}
                      </span>
                    </td>
                    {isAdmin && (
                      <td className="px-sp-lg py-sp-md text-right">
                        <button
                          type="button"
                          onClick={() =>
                            void updateUserStatus(usr.id, usr.accountStatus === 'Suspended' ? 'ACTIVE' : 'SUSPENDED')
                          }
                          className={`font-body text-label-sm hover:underline ${
                            usr.accountStatus === 'Suspended' ? 'text-success' : 'text-danger'
                          }`}
                        >
                          {usr.accountStatus === 'Suspended' ? 'Activate' : 'Suspend'}
                        </button>
                      </td>
                    )}
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      </section>

      {modalOpen && (
        <div className="fixed inset-0 bg-surface/80 z-50 flex items-center justify-center p-sp-lg">
          <form
            onSubmit={handleCreateUser}
            className="w-full max-w-md bg-surface-card border border-border-strong rounded-md p-sp-2xl flex flex-col gap-sp-lg shadow-2xl"
          >
            <h2 className="font-headline text-headline-md text-on-surface">Add API Consumer</h2>
            <input
              type="email"
              required
              value={newEmail}
              onChange={(e) => setNewEmail(e.target.value)}
              placeholder="developer@company.io"
              className="px-sp-md py-sp-sm rounded-sm bg-surface-input border border-border text-on-surface font-body text-body-md focus:border-primary focus:outline-none"
            />
            <select
              value={newPlan}
              onChange={(e) => setNewPlan(e.target.value as 'Free' | 'Pro' | 'Enterprise')}
              className="px-sp-md py-sp-sm rounded-sm bg-surface-input border border-border text-on-surface font-body text-body-md"
            >
              <option value="Free">Free</option>
              <option value="Pro">Pro</option>
              <option value="Enterprise">Enterprise</option>
            </select>
            <div className="flex justify-end gap-sp-sm">
              <button type="button" onClick={() => setModalOpen(false)} className="px-sp-md py-sp-sm rounded-sm bg-surface-elevated border border-border text-on-surface font-body text-label-lg">
                Cancel
              </button>
              <button type="submit" className="px-sp-md py-sp-sm rounded-sm bg-primary-action text-on-primary-action font-body text-label-lg hover:bg-primary">
                Create User
              </button>
            </div>
          </form>
        </div>
      )}
    </>
  );
}
