import React, { useState } from 'react';
import { useFlowguard } from '../context/FlowguardContext';

export function ApiKeysPage() {
  const { apiKeys, users, generateApiKey, regenerateApiKey, revokeApiKey, navigate, showToast } =
    useFlowguard();
  const [revealedSecret, setRevealedSecret] = useState<string | null>(null);
  const [createOpen, setCreateOpen] = useState(false);
  const [keyName, setKeyName] = useState('Production Gateway Key');
  const [selectedUser, setSelectedUser] = useState('user_204');
  const [expiresDays, setExpiresDays] = useState<number>(90);

  const handleGenerate = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      const token = await generateApiKey(keyName, selectedUser, 'read:orders, write:payments', expiresDays);
      setCreateOpen(false);
      setRevealedSecret(token);
    } catch (err) {
      showToast(err instanceof Error ? err.message : 'Failed to generate API key');
    }
  };

  const handleRotate = async (id: string) => {
    try {
      const token = await regenerateApiKey(id);
      setRevealedSecret(token);
    } catch (err) {
      showToast(err instanceof Error ? err.message : 'Failed to rotate API key');
    }
  };

  const handleCopy = () => {
    if (!revealedSecret) return;
    if (navigator.clipboard) {
      navigator.clipboard.writeText(revealedSecret).catch(() => {});
    }
    showToast('API key copied to clipboard');
  };

  return (
    <>
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-sp-md">
        <div>
          <h1 className="font-headline text-headline-lg text-on-surface">API Keys Management</h1>
          <p className="font-body text-body-sm text-on-surface-muted">
            API keys are hashed with SHA-256 at rest in PostgreSQL. Raw secrets are returned exactly once upon creation or rotation.
          </p>
        </div>
        <button
          type="button"
          onClick={() => setCreateOpen(true)}
          className="px-sp-md py-sp-xs rounded-sm bg-primary-action text-on-primary-action font-body text-label-lg hover:bg-primary whitespace-nowrap shrink-0"
        >
          + Generate API Key
        </button>
      </div>

      <section className="bg-surface-card border border-border rounded overflow-hidden">
        <div className="overflow-x-auto">
          <table className="w-full text-left border-collapse">
            <thead className="bg-surface-sidebar border-b border-border">
              <tr>
                <th className="px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase">Key Name &amp; Masked Prefix</th>
                <th className="px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase">Associated User</th>
                <th className="px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase">Created / Last Used</th>
                <th className="px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase">Permissions</th>
                <th className="px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase">Usage (24h)</th>
                <th className="px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase">Status</th>
                <th className="px-sp-lg py-sp-md font-body text-label-sm text-on-surface-muted uppercase text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-border font-mono text-mono-sm">
              {apiKeys.map((keyItem) => {
                const isActive = keyItem.status === 'Active';
                return (
                  <tr key={keyItem.id} className="hover:bg-surface-elevated">
                    <td className="px-sp-lg py-sp-md">
                      <span className="font-body text-label-lg text-on-surface block">{keyItem.name}</span>
                      <span className="text-on-surface-muted">{keyItem.maskedPrefix}</span>
                    </td>
                    <td className="px-sp-lg py-sp-md text-on-surface">
                      <button type="button" onClick={() => navigate('users-plans')} className="text-primary hover:underline">
                        {keyItem.associatedUser}
                      </button>
                    </td>
                    <td className="px-sp-lg py-sp-md text-on-surface-muted">
                      {keyItem.createdAt} · {keyItem.lastUsed}
                    </td>
                    <td className="px-sp-lg py-sp-md font-body text-body-sm text-on-surface">{keyItem.permissions}</td>
                    <td className="px-sp-lg py-sp-md text-on-surface tabular-nums">{keyItem.usage24h.toLocaleString()} req</td>
                    <td className="px-sp-lg py-sp-md">
                      <span
                        className={`px-sp-sm py-sp-xs rounded-xs font-body text-label-sm ${
                          isActive ? 'bg-success-container text-on-success-container' : 'bg-danger-container text-on-danger-container'
                        }`}
                      >
                        {keyItem.status}
                      </span>
                    </td>
                    <td className="px-sp-lg py-sp-md text-right space-x-sp-sm whitespace-nowrap">
                      <button
                        type="button"
                        onClick={() => void handleRotate(keyItem.id)}
                        className="font-body text-label-sm text-primary hover:underline"
                      >
                        Rotate
                      </button>
                      <button
                        type="button"
                        disabled={!isActive}
                        onClick={() => void revokeApiKey(keyItem.id)}
                        className={`font-body text-label-sm ${
                          isActive ? 'text-danger hover:underline' : 'text-on-surface-subtle cursor-not-allowed'
                        }`}
                      >
                        Revoke
                      </button>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      </section>

      {createOpen && (
        <div className="fixed inset-0 bg-surface/80 z-50 flex items-center justify-center p-sp-lg">
          <form onSubmit={handleGenerate} className="w-full max-w-md bg-surface-card border border-border-strong rounded-md p-sp-2xl flex flex-col gap-sp-md shadow-2xl">
            <h2 className="font-headline text-headline-md text-on-surface">Create API Key</h2>
            <label className="flex flex-col gap-sp-xs">
              <span className="font-body text-label-sm text-on-surface-muted">Key Name</span>
              <input
                type="text"
                required
                value={keyName}
                onChange={(e) => setKeyName(e.target.value)}
                className="px-sp-md py-sp-sm rounded-sm bg-surface-input border border-border text-on-surface"
              />
            </label>
            <label className="flex flex-col gap-sp-xs">
              <span className="font-body text-label-sm text-on-surface-muted">Owner Consumer</span>
              <select
                value={selectedUser}
                onChange={(e) => setSelectedUser(e.target.value)}
                className="px-sp-md py-sp-sm rounded-sm bg-surface-input border border-border text-on-surface font-mono text-mono-sm"
              >
                {users.map((u) => (
                  <option key={u.id} value={u.id}>
                    {u.id} ({u.email})
                  </option>
                ))}
              </select>
            </label>
            <label className="flex flex-col gap-sp-xs">
              <span className="font-body text-label-sm text-on-surface-muted">Expiration (days)</span>
              <input
                type="number"
                min={1}
                max={365}
                value={expiresDays}
                onChange={(e) => setExpiresDays(Number(e.target.value) || 90)}
                className="px-sp-md py-sp-sm rounded-sm bg-surface-input border border-border text-on-surface font-mono text-mono-sm"
              />
            </label>
            <div className="flex justify-end gap-sp-sm pt-sp-sm">
              <button type="button" onClick={() => setCreateOpen(false)} className="px-sp-md py-sp-sm rounded-sm bg-surface-elevated border border-border text-on-surface">
                Cancel
              </button>
              <button type="submit" className="px-sp-md py-sp-sm rounded-sm bg-primary-action text-on-primary-action hover:bg-primary">
                Generate Key
              </button>
            </div>
          </form>
        </div>
      )}

      {revealedSecret && (
        <div className="fixed inset-0 bg-surface/80 z-50 flex items-center justify-center p-sp-lg">
          <div className="w-full max-w-lg bg-surface-card border border-border-strong rounded-md p-sp-2xl flex flex-col gap-sp-lg shadow-2xl">
            <h2 className="font-headline text-headline-md text-on-surface">API Key Generated (Shown Once)</h2>
            <p className="font-body text-body-sm text-warning">
              Copy this secret now. FLOWGUARD stores only its SHA-256 hash and will not display it again.
            </p>
            <div className="flex items-center gap-sp-sm p-sp-md rounded-sm bg-surface-input border border-border">
              <code className="flex-1 font-mono text-mono-sm text-success break-all">{revealedSecret}</code>
              <button type="button" onClick={handleCopy} className="px-sp-md py-sp-xs rounded-sm bg-primary-action text-on-primary-action font-body text-label-sm shrink-0">
                Copy
              </button>
            </div>
            <div className="flex justify-end">
              <button type="button" onClick={() => setRevealedSecret(null)} className="px-sp-md py-sp-sm rounded-sm bg-surface-elevated border border-border text-on-surface font-body text-label-lg">
                Done
              </button>
            </div>
          </div>
        </div>
      )}
    </>
  );
}
