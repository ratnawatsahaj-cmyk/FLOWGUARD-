import React, { useEffect, useState } from 'react';
import { useFlowguard } from '../context/FlowguardContext';

type SettingsTabId = 'general' | 'org' | 'security' | 'notif' | 'api' | 'ai' | 'env' | 'team';

const TABS: Array<{ id: SettingsTabId; label: string }> = [
  { id: 'general', label: 'General Settings' },
  { id: 'org', label: 'Organization' },
  { id: 'security', label: 'Security' },
  { id: 'notif', label: 'Notifications' },
  { id: 'api', label: 'API Configuration' },
  { id: 'ai', label: 'AI Configuration' },
  { id: 'env', label: 'Environment Management' },
  { id: 'team', label: 'Team & Permissions' },
];

export function SettingsPage() {
  const { settings, updateSettings, systemStatus, authUser } = useFlowguard();
  const [activeTab, setActiveTab] = useState<SettingsTabId>('general');
  const [draft, setDraft] = useState(settings);
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    setDraft(settings);
  }, [settings]);

  const handleSave = async () => {
    setSaving(true);
    try {
      await updateSettings(draft);
    } finally {
      setSaving(false);
    }
  };

  return (
    <>
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-sp-md">
        <div>
          <h1 className="font-headline text-headline-lg text-on-surface">Workspace Settings</h1>
          <p className="font-body text-body-sm text-on-surface-muted">
            Configure organization, security policies, AI guardrails, environments, and team permissions.
          </p>
        </div>
        <button
          type="button"
          disabled={saving || authUser?.role !== 'ADMIN'}
          onClick={() => void handleSave()}
          className="px-sp-md py-sp-xs rounded-sm bg-primary-action text-on-primary-action font-body text-label-lg hover:bg-primary disabled:opacity-50 whitespace-nowrap shrink-0"
        >
          {saving ? 'Saving...' : 'Save Changes'}
        </button>
      </div>

      <div className="flex flex-wrap gap-sp-xs border-b border-border pb-sp-md">
        {TABS.map((tab) => (
          <button
            key={tab.id}
            type="button"
            onClick={() => setActiveTab(tab.id)}
            className={`px-sp-md py-sp-xs rounded-sm font-body text-label-lg whitespace-nowrap shrink-0 transition-colors ${
              activeTab === tab.id
                ? 'bg-primary-container text-on-primary-container border border-primary/30'
                : 'bg-surface-card border border-border text-on-surface-muted hover:text-on-surface'
            }`}
          >
            {tab.label}
          </button>
        ))}
      </div>

      {activeTab === 'general' && (
        <section className="bg-surface-card border border-border rounded p-sp-2xl flex flex-col gap-sp-lg max-w-3xl">
          <h2 className="font-title text-title-sm text-on-surface">General Platform Settings</h2>
          <label className="flex flex-col gap-sp-xs">
            <span className="font-body text-label-lg">Platform Name</span>
            <input
              type="text"
              value={draft.platformName}
              onChange={(e) => setDraft({ ...draft, platformName: e.target.value })}
              className="px-sp-md py-sp-sm rounded-sm bg-surface-input border border-border text-on-surface font-body text-body-md"
            />
          </label>
          <label className="flex flex-col gap-sp-xs">
            <span className="font-body text-label-lg">Default Telemetry Timezone</span>
            <select
              value={draft.timezone}
              onChange={(e) => setDraft({ ...draft, timezone: e.target.value })}
              className="px-sp-md py-sp-sm rounded-sm bg-surface-input border border-border text-on-surface font-body text-body-md"
            >
              <option>UTC (Coordinated Universal Time)</option>
              <option>America/Los_Angeles</option>
            </select>
          </label>
        </section>
      )}

      {activeTab === 'org' && (
        <section className="bg-surface-card border border-border rounded p-sp-2xl flex flex-col gap-sp-lg max-w-3xl">
          <h2 className="font-title text-title-sm text-on-surface">Organization Profile</h2>
          <label className="flex flex-col gap-sp-xs">
            <span className="font-body text-label-lg">Organization Slug</span>
            <input
              type="text"
              value={draft.orgSlug}
              onChange={(e) => setDraft({ ...draft, orgSlug: e.target.value })}
              className="px-sp-md py-sp-sm rounded-sm bg-surface-input border border-border text-on-surface font-mono text-mono-md"
            />
          </label>
        </section>
      )}

      {activeTab === 'security' && (
        <section className="bg-surface-card border border-border rounded p-sp-2xl flex flex-col gap-sp-lg max-w-3xl">
          <h2 className="font-title text-title-sm text-on-surface">Security &amp; Authentication</h2>
          <label className="flex items-center justify-between p-sp-md rounded-sm bg-surface-input border border-border cursor-pointer">
            <span>Enforce Hardware MFA for Administrators</span>
            <input
              type="checkbox"
              checked={draft.enforceHardwareMfa}
              onChange={(e) => setDraft({ ...draft, enforceHardwareMfa: e.target.checked })}
              className="rounded-xs text-primary bg-surface-card border-border"
            />
          </label>
          <label className="flex items-center justify-between p-sp-md rounded-sm bg-surface-input border border-border">
            <span>Mask API Secrets After Creation (SHA-256 At Rest)</span>
            <input
              type="checkbox"
              checked={draft.maskSecrets}
              disabled
              className="rounded-xs text-primary bg-surface-card border-border opacity-70"
            />
          </label>
        </section>
      )}

      {activeTab === 'notif' && (
        <section className="bg-surface-card border border-border rounded p-sp-2xl flex flex-col gap-sp-lg max-w-3xl">
          <h2 className="font-title text-title-sm text-on-surface">Incident &amp; Anomaly Notifications</h2>
          <label className="flex items-center justify-between p-sp-md rounded-sm bg-surface-input border border-border cursor-pointer">
            <span>PagerDuty Critical Incident Webhook</span>
            <input
              type="checkbox"
              checked={draft.pagerDutyWebhook}
              onChange={(e) => setDraft({ ...draft, pagerDutyWebhook: e.target.checked })}
              className="rounded-xs text-primary bg-surface-card border-border"
            />
          </label>
          <label className="flex items-center justify-between p-sp-md rounded-sm bg-surface-input border border-border cursor-pointer">
            <span>Slack #sre-alerts Channel</span>
            <input
              type="checkbox"
              checked={draft.slackAlerts}
              onChange={(e) => setDraft({ ...draft, slackAlerts: e.target.checked })}
              className="rounded-xs text-primary bg-surface-card border-border"
            />
          </label>
        </section>
      )}

      {activeTab === 'api' && (
        <section className="bg-surface-card border border-border rounded p-sp-2xl flex flex-col gap-sp-lg max-w-3xl">
          <h2 className="font-title text-title-sm text-on-surface">Gateway &amp; Rate-Limit Infrastructure</h2>
          <label className="flex flex-col gap-sp-xs">
            <span className="font-body text-label-lg">Default Redis Sync Interval (ms)</span>
            <input
              type="number"
              value={draft.redisSyncIntervalMs}
              onChange={(e) => setDraft({ ...draft, redisSyncIntervalMs: Number(e.target.value) || 400 })}
              className="px-sp-md py-sp-sm rounded-sm bg-surface-input border border-border text-on-surface font-mono text-mono-md tabular-nums"
            />
          </label>
          {systemStatus && (
            <div className="p-sp-md rounded-sm bg-surface-input border border-border font-mono text-mono-sm flex flex-col gap-sp-xs">
              <span>Database: {systemStatus.databaseUp ? 'UP' : 'DOWN'}</span>
              <span>Redis Distributed Limiter: {systemStatus.redisUp ? 'UP' : systemStatus.limiterMode}</span>
              <span>Kafka Event Pipeline: {systemStatus.eventPipelineMode}</span>
            </div>
          )}
        </section>
      )}

      {activeTab === 'ai' && (
        <section className="bg-surface-card border border-border rounded p-sp-2xl flex flex-col gap-sp-lg max-w-3xl">
          <h2 className="font-title text-title-sm text-on-secondary-container">Gemini &amp; AI Guardrails</h2>
          <label className="flex items-center justify-between p-sp-md rounded-sm bg-surface-input border border-border">
            <span>Require Explicit Admin Approval for AI Policy Proposals</span>
            <input
              type="checkbox"
              checked={draft.requireAdminApprovalForAi}
              disabled
              className="rounded-xs text-on-secondary-container bg-surface-card border-border opacity-70"
            />
          </label>
          <label className="flex flex-col gap-sp-xs">
            <div className="flex justify-between">
              <span className="font-body text-label-lg">Anomaly Sensitivity Threshold</span>
              <span className="font-mono text-mono-sm text-on-secondary-container tabular-nums">
                {draft.anomalySensitivity}%
              </span>
            </div>
            <input
              type="range"
              min={1}
              max={100}
              value={draft.anomalySensitivity}
              onChange={(e) => setDraft({ ...draft, anomalySensitivity: Number(e.target.value) })}
              className="accent-secondary"
            />
          </label>
        </section>
      )}

      {activeTab === 'env' && (
        <section className="bg-surface-card border border-border rounded p-sp-2xl flex flex-col gap-sp-lg max-w-3xl">
          <h2 className="font-title text-title-sm text-on-surface">Environment Management</h2>
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-sp-md font-mono text-mono-sm">
            <div className="p-sp-md rounded-sm bg-surface-input border border-border">
              <span className="text-success block">Production</span>
              <span className="text-on-surface-muted">Active Control Plane</span>
            </div>
            <div className="p-sp-md rounded-sm bg-surface-input border border-border">
              <span className="text-warning block">Staging</span>
              <span className="text-on-surface-muted">Pre-release Validation</span>
            </div>
            <div className="p-sp-md rounded-sm bg-surface-input border border-border">
              <span className="text-primary block">Development</span>
              <span className="text-on-surface-muted">Local Sandbox</span>
            </div>
          </div>
        </section>
      )}

      {activeTab === 'team' && (
        <section className="bg-surface-card border border-border rounded p-sp-2xl flex flex-col gap-sp-lg max-w-3xl">
          <h2 className="font-title text-title-sm text-on-surface">Team &amp; RBAC Permissions</h2>
          <div className="flex justify-between items-center p-sp-md rounded-sm bg-surface-input border border-border">
            <span>{authUser?.fullName || 'Current User'} ({authUser?.email})</span>
            <span className="font-mono text-mono-sm text-primary">{authUser?.role || 'USER'}</span>
          </div>
        </section>
      )}
    </>
  );
}
