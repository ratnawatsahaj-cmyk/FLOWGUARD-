import React, { useEffect, useState } from 'react';
import { useFlowguard } from '../context/FlowguardContext';
import { PolicyAlgorithm, PolicyScope } from '../types/flowguard';

export function CreatePolicyPage() {
  const { policies, editingPolicyId, savePolicy, navigate, isDemoMode, showToast } = useFlowguard();
  const existing = policies.find((p) => p.id === editingPolicyId) || policies[0];
  const isEditing = Boolean(editingPolicyId);

  const [name, setName] = useState(isEditing && existing ? existing.name : 'New Rate Limit Policy');
  const [algorithm, setAlgorithm] = useState<PolicyAlgorithm>(isEditing && existing ? existing.algorithm : 'Token Bucket');
  const [description, setDescription] = useState(
    isEditing && existing ? existing.description : 'Enforces distributed request rate limits across gateway instances.'
  );
  const [maxRequests, setMaxRequests] = useState<number>(isEditing && existing ? existing.maxRequests : 100);
  const [timeWindow, setTimeWindow] = useState<'1 minute' | '1 second' | '1 hour'>(
    isEditing && existing ? existing.timeWindow : '1 minute'
  );
  const [burstCapacity, setBurstCapacity] = useState<number>(isEditing && existing ? existing.burstCapacity : 20);
  const [endpoint, setEndpoint] = useState(isEditing && existing ? existing.endpoint : '/api/v1/payments');
  const [userOrKeyScope, setUserOrKeyScope] = useState(
    isEditing && existing ? existing.userOrKeyScope : 'Per User ID + API Key'
  );
  const [ipCidr, setIpCidr] = useState(isEditing && existing ? existing.ipCidr : '');
  const [planScope, setPlanScope] = useState(isEditing && existing ? existing.planScope : 'All Plans');
  const [statusOption, setStatusOption] = useState<'Active (Enforcing)' | 'Shadow (Log Only)' | 'Paused'>(
    isEditing && existing?.status === 'Paused' ? 'Paused' : 'Active (Enforcing)'
  );
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (editingPolicyId) {
      const p = policies.find((item) => item.id === editingPolicyId);
      if (p) {
        setName(p.name);
        setAlgorithm(p.algorithm);
        setDescription(p.description);
        setMaxRequests(p.maxRequests);
        setTimeWindow(p.timeWindow);
        setBurstCapacity(p.burstCapacity);
        setEndpoint(p.endpoint);
        setUserOrKeyScope(p.userOrKeyScope);
        setIpCidr(p.ipCidr);
        setPlanScope(p.planScope);
        setStatusOption(
          p.status === 'Paused'
            ? 'Paused'
            : p.status === 'Shadow'
              ? 'Shadow (Log Only)'
              : 'Active (Enforcing)'
        );
      }
    }
  }, [editingPolicyId, policies]);

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    setConfirmOpen(true);
  };

  const confirmSave = async () => {
    setSaving(true);
    try {
      const scopeType: PolicyScope = userOrKeyScope.includes('IP')
        ? 'ip'
        : userOrKeyScope.includes('User')
          ? 'endpoint'
          : 'plan';
      const scopeLabel =
        scopeType === 'ip' ? 'IP' : scopeType === 'plan' ? 'Subscription' : 'Endpoint';
      const status =
        statusOption === 'Paused'
          ? 'Paused'
          : statusOption === 'Shadow (Log Only)'
            ? 'Shadow'
            : 'Active';

      await savePolicy({
        id: editingPolicyId || undefined,
        name: name.trim() || 'Untitled Policy',
        description,
        endpoint,
        scopeType,
        scopeLabel,
        userOrKeyScope,
        ipCidr: ipCidr.trim() || '0.0.0.0/0 (All)',
        planScope,
        algorithm,
        maxRequests: Number(maxRequests) || 60,
        timeWindow,
        burstCapacity: Number(burstCapacity) || 0,
        status,
      });
      setConfirmOpen(false);
    } catch (err) {
      showToast(err instanceof Error ? err.message : 'Failed to save policy');
    } finally {
      setSaving(false);
    }
  };

  return (
    <>
      <div className="flex items-center justify-between border-b border-border pb-sp-md -mt-sp-sm">
        <button
          type="button"
          onClick={() => navigate('rate-limiting')}
          className="inline-flex items-center gap-sp-sm text-on-surface-muted hover:text-on-surface font-body text-label-lg"
        >
          <span className="material-symbols-outlined text-[18px]">arrow_back</span>
          Back to Rate Limiting
        </button>
        <span className="px-sp-sm py-sp-xs rounded-xs bg-primary-container text-on-primary-container font-mono text-mono-sm">
          {isDemoMode ? 'Offline Demo Config' : 'PostgreSQL + Redis Live'}
        </span>
      </div>

      <div>
        <h1 className="font-headline text-headline-lg text-on-surface">
          {isEditing ? 'Edit Rate-Limit Policy' : 'Create Rate-Limit Policy'}
        </h1>
        <p className="font-body text-body-sm text-on-surface-muted">
          Configure distributed enforcement thresholds, burst capacity, and target scope.
        </p>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-sp-2xl items-start">
        <form onSubmit={handleSubmit} className="lg:col-span-8 bg-surface-card border border-border rounded p-sp-2xl flex flex-col gap-sp-xl">
          <div className="grid grid-cols-1 md:grid-cols-2 gap-sp-lg">
            <label className="flex flex-col gap-sp-xs">
              <span className="font-body text-label-lg text-on-surface">Policy Name *</span>
              <input
                type="text"
                value={name}
                onChange={(e) => setName(e.target.value)}
                required
                className="px-sp-md py-sp-sm rounded-sm bg-surface-input border border-border text-on-surface font-body text-body-md focus:border-primary focus:outline-none"
              />
            </label>
            <label className="flex flex-col gap-sp-xs">
              <span className="font-body text-label-lg text-on-surface">Rate-Limiting Algorithm</span>
              <select
                value={algorithm}
                onChange={(e) => setAlgorithm(e.target.value as PolicyAlgorithm)}
                className="px-sp-md py-sp-sm rounded-sm bg-surface-input border border-border text-on-surface font-body text-body-md focus:border-primary focus:outline-none"
              >
                <option value="Token Bucket">Token Bucket</option>
                <option value="Sliding Window">Sliding Window</option>
                <option value="Leaky Bucket">Leaky Bucket</option>
                <option value="Fixed Window">Fixed Window</option>
              </select>
            </label>
          </div>

          <label className="flex flex-col gap-sp-xs">
            <span className="font-body text-label-lg text-on-surface">Description</span>
            <textarea
              rows={2}
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              className="px-sp-md py-sp-sm rounded-sm bg-surface-input border border-border text-on-surface font-body text-body-md focus:border-primary focus:outline-none"
            />
          </label>

          <div className="grid grid-cols-1 sm:grid-cols-3 gap-sp-lg">
            <label className="flex flex-col gap-sp-xs">
              <span className="font-body text-label-lg text-on-surface">Max Requests</span>
              <input
                type="number"
                min={1}
                value={maxRequests}
                onChange={(e) => setMaxRequests(Number(e.target.value))}
                className="px-sp-md py-sp-sm rounded-sm bg-surface-input border border-border text-on-surface font-mono text-mono-md tabular-nums focus:border-primary focus:outline-none"
              />
            </label>
            <label className="flex flex-col gap-sp-xs">
              <span className="font-body text-label-lg text-on-surface">Time Window</span>
              <select
                value={timeWindow}
                onChange={(e) => setTimeWindow(e.target.value as '1 minute' | '1 second' | '1 hour')}
                className="px-sp-md py-sp-sm rounded-sm bg-surface-input border border-border text-on-surface font-body text-body-md focus:border-primary focus:outline-none"
              >
                <option value="1 minute">1 minute</option>
                <option value="1 second">1 second</option>
                <option value="1 hour">1 hour</option>
              </select>
            </label>
            <label className="flex flex-col gap-sp-xs">
              <span className="font-body text-label-lg text-on-surface">Burst Capacity</span>
              <input
                type="number"
                min={0}
                value={burstCapacity}
                onChange={(e) => setBurstCapacity(Number(e.target.value))}
                className="px-sp-md py-sp-sm rounded-sm bg-surface-input border border-border text-on-surface font-mono text-mono-md tabular-nums focus:border-primary focus:outline-none"
              />
            </label>
          </div>

          <div className="grid grid-cols-1 md:grid-cols-2 gap-sp-lg">
            <label className="flex flex-col gap-sp-xs">
              <span className="font-body text-label-lg text-on-surface">Target Endpoint</span>
              <select
                value={endpoint}
                onChange={(e) => setEndpoint(e.target.value)}
                className="px-sp-md py-sp-sm rounded-sm bg-surface-input border border-border text-on-surface font-mono text-mono-md focus:border-primary focus:outline-none"
              >
                <option value="/api/v1/payments">/api/v1/payments</option>
                <option value="/api/v1/auth/login">/api/v1/auth/login</option>
                <option value="/api/v1/orders">/api/v1/orders</option>
                <option value="/api/v1/products">/api/v1/products</option>
                <option value="/api/v1/analytics">/api/v1/analytics</option>
                <option value="All Endpoints">All Endpoints</option>
              </select>
            </label>
            <label className="flex flex-col gap-sp-xs">
              <span className="font-body text-label-lg text-on-surface">User or API Key Scope</span>
              <select
                value={userOrKeyScope}
                onChange={(e) => setUserOrKeyScope(e.target.value)}
                className="px-sp-md py-sp-sm rounded-sm bg-surface-input border border-border text-on-surface font-body text-body-md focus:border-primary focus:outline-none"
              >
                <option value="Per User ID + API Key">Per User ID + API Key</option>
                <option value="Per IP Address (CIDR)">Per IP Address (CIDR)</option>
                <option value="Global Endpoint">Global Endpoint</option>
              </select>
            </label>
          </div>

          <div className="grid grid-cols-1 md:grid-cols-3 gap-sp-lg">
            <label className="flex flex-col gap-sp-xs">
              <span className="font-body text-label-lg text-on-surface">IP Restrictions (CIDR)</span>
              <input
                type="text"
                value={ipCidr}
                onChange={(e) => setIpCidr(e.target.value)}
                placeholder="0.0.0.0/0 (All)"
                className="px-sp-md py-sp-sm rounded-sm bg-surface-input border border-border text-on-surface font-mono text-mono-sm focus:border-primary focus:outline-none"
              />
            </label>
            <label className="flex flex-col gap-sp-xs">
              <span className="font-body text-label-lg text-on-surface">Subscription Plan</span>
              <select
                value={planScope}
                onChange={(e) => setPlanScope(e.target.value)}
                className="px-sp-md py-sp-sm rounded-sm bg-surface-input border border-border text-on-surface font-body text-body-md focus:border-primary focus:outline-none"
              >
                <option value="Pro & Free">Pro &amp; Free</option>
                <option value="Free Only">Free Only</option>
                <option value="Enterprise">Enterprise</option>
                <option value="All Plans">All Plans</option>
              </select>
            </label>
            <label className="flex flex-col gap-sp-xs">
              <span className="font-body text-label-lg text-on-surface">Policy Status</span>
              <select
                value={statusOption}
                onChange={(e) =>
                  setStatusOption(e.target.value as 'Active (Enforcing)' | 'Shadow (Log Only)' | 'Paused')
                }
                className="px-sp-md py-sp-sm rounded-sm bg-surface-input border border-border text-on-surface font-body text-body-md focus:border-primary focus:outline-none"
              >
                <option value="Active (Enforcing)">Active (Enforcing)</option>
                <option value="Shadow (Log Only)">Shadow (Log Only)</option>
                <option value="Paused">Paused</option>
              </select>
            </label>
          </div>

          <div className="flex items-center justify-end gap-sp-md pt-sp-lg border-t border-border">
            <button
              type="button"
              onClick={() => navigate('rate-limiting')}
              className="px-sp-lg py-sp-sm rounded-sm bg-surface-elevated border border-border text-on-surface font-body text-label-lg hover:bg-border"
            >
              Cancel
            </button>
            <button
              type="submit"
              className="px-sp-lg py-sp-sm rounded-sm bg-primary-action text-on-primary-action font-body text-label-lg hover:bg-primary"
            >
              Save Policy
            </button>
          </div>
        </form>

        <aside className="lg:col-span-4 bg-surface-card border border-border rounded p-sp-xl flex flex-col gap-sp-lg">
          <h2 className="font-title text-title-sm text-on-surface border-b border-border pb-sp-md">
            Configuration Summary
          </h2>
          <dl className="flex flex-col gap-sp-md font-body text-body-sm">
            <div className="flex justify-between gap-sp-md">
              <dt className="text-on-surface-muted">Policy</dt>
              <dd className="text-on-surface font-medium text-right">{name || 'Untitled'}</dd>
            </div>
            <div className="flex justify-between gap-sp-md">
              <dt className="text-on-surface-muted">Algorithm</dt>
              <dd className="text-primary font-mono text-mono-sm">{algorithm}</dd>
            </div>
            <div className="flex justify-between gap-sp-md">
              <dt className="text-on-surface-muted">Threshold</dt>
              <dd className="text-on-surface font-mono text-mono-sm tabular-nums">
                {maxRequests} req / {timeWindow}
              </dd>
            </div>
            <div className="flex justify-between gap-sp-md">
              <dt className="text-on-surface-muted">Burst</dt>
              <dd className="text-on-surface font-mono text-mono-sm tabular-nums">{burstCapacity} tokens</dd>
            </div>
            <div className="flex justify-between gap-sp-md">
              <dt className="text-on-surface-muted">Target</dt>
              <dd className="text-on-surface font-mono text-mono-sm">{endpoint}</dd>
            </div>
            <div className="flex justify-between gap-sp-md">
              <dt className="text-on-surface-muted">Status</dt>
              <dd
                className={`font-mono text-mono-sm ${
                  statusOption === 'Paused'
                    ? 'text-on-surface-muted'
                    : statusOption === 'Shadow (Log Only)'
                      ? 'text-warning'
                      : 'text-success'
                }`}
              >
                {statusOption}
              </dd>
            </div>
          </dl>
          <div className="p-sp-md rounded-sm bg-primary-container border border-primary/30 text-on-primary-container font-body text-body-sm">
            Policy changes persist to PostgreSQL and take effect immediately on subsequent gateway evaluations.
          </div>
        </aside>
      </div>

      {confirmOpen && (
        <div className="fixed inset-0 bg-surface/80 z-50 flex items-center justify-center p-sp-lg">
          <div className="w-full max-w-md bg-surface-card border border-border-strong rounded-md p-sp-2xl flex flex-col gap-sp-lg shadow-2xl">
            <h2 className="font-headline text-headline-md text-on-surface">Confirm Policy Deployment</h2>
            <p className="font-body text-body-sm text-on-surface-muted">
              Persist and activate this rate-limiting policy? Requests exceeding the configured threshold will receive HTTP 429.
            </p>
            <div className="flex justify-end gap-sp-sm pt-sp-md border-t border-border">
              <button
                type="button"
                disabled={saving}
                onClick={() => setConfirmOpen(false)}
                className="px-sp-md py-sp-sm rounded-sm bg-surface-elevated border border-border text-on-surface font-body text-label-lg"
              >
                Cancel
              </button>
              <button
                type="button"
                disabled={saving}
                onClick={() => void confirmSave()}
                className="px-sp-md py-sp-sm rounded-sm bg-primary-action text-on-primary-action font-body text-label-lg hover:bg-primary disabled:opacity-50"
              >
                {saving ? 'Deploying...' : 'Confirm & Deploy'}
              </button>
            </div>
          </div>
        </div>
      )}
    </>
  );
}
