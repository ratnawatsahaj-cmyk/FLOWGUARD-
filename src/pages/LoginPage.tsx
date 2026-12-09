import React, { useEffect, useState } from 'react';
import { authApi } from '../api/client';
import { FlowguardLogo } from '../components/AppShell';
import { useFlowguard } from '../context/FlowguardContext';

export function LoginPage() {
  const { login, register, enterOfflineDemoMode, showToast, toastMessage } = useFlowguard();
  const [mode, setMode] = useState<'login' | 'register'>('login');
  const [email, setEmail] = useState('');
  const [fullName, setFullName] = useState('');
  const [password, setPassword] = useState('');
  const [planCode, setPlanCode] = useState('FREE');
  const [showPassword, setShowPassword] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [demoInfo, setDemoInfo] = useState<{ demoEnabled: boolean; adminEmail?: string; userEmail?: string } | null>(null);

  useEffect(() => {
    authApi
      .demoConfig()
      .then((cfg) => {
        setDemoInfo(cfg);
        if (cfg.demoEnabled && cfg.adminEmail && !email) {
          setEmail(cfg.adminEmail);
        }
      })
      .catch(() => {
        setDemoInfo(null);
      });
  }, []);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg(null);
    setSubmitting(true);
    try {
      if (mode === 'login') {
        await login(email.trim(), password);
      } else {
        await register(email.trim(), fullName.trim(), password, planCode);
      }
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Authentication failed. Ensure the Spring Boot backend is running.';
      setErrorMsg(msg);
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="bg-surface text-on-surface font-body antialiased min-h-screen flex flex-col overflow-x-hidden">
      <div className="min-h-screen grid grid-cols-1 lg:grid-cols-12">
        {/* Left Security & Architecture Panel */}
        <aside className="hidden lg:flex lg:col-span-6 bg-surface-sidebar border-r border-border p-sp-3xl flex-col justify-between min-w-0">
          <div className="flex items-center gap-sp-md">
            <FlowguardLogo size={36} />
            <div>
              <span className="font-headline text-headline-md text-on-surface tracking-tight block">
                FLOWGUARD
              </span>
              <span className="font-body text-label-sm text-on-surface-muted block">
                Intelligent API Traffic Management
              </span>
            </div>
          </div>

          <div className="max-w-lg flex flex-col gap-sp-2xl">
            <div className="inline-flex items-center gap-sp-sm self-start px-sp-md py-sp-xs rounded-xs bg-primary-container border border-primary/30 text-on-primary-container">
              <span className="w-2 h-2 rounded-full bg-success" aria-hidden="true" />
              <span className="font-mono text-mono-sm">
                JWT + BCrypt · Redis Distributed Control Plane
              </span>
            </div>
            <h1 className="font-display text-display-lg text-on-surface text-balance">
              Distributed rate limiting and real-time API observability.
            </h1>
            <p className="font-body text-body-md text-on-surface-muted text-pretty">
              Enforce atomic Token Bucket, Sliding Window, Fixed Window, and Leaky Bucket policies
              backed by Redis Lua scripts, stream telemetry through Kafka, and investigate anomalies
              with Gemini operational intelligence.
            </p>

            <div className="grid grid-cols-3 gap-sp-md pt-sp-lg border-t border-border">
              <div className="bg-surface-card border border-border rounded p-sp-lg">
                <span className="font-mono text-mono-sm text-on-surface-muted block">Auth</span>
                <span className="font-headline text-headline-md text-success tabular-nums mt-sp-xs block">
                  JWT RBAC
                </span>
              </div>
              <div className="bg-surface-card border border-border rounded p-sp-lg">
                <span className="font-mono text-mono-sm text-on-surface-muted block">Engine</span>
                <span className="font-headline text-headline-md text-on-surface tabular-nums mt-sp-xs block">
                  Redis Lua
                </span>
              </div>
              <div className="bg-surface-card border border-border rounded p-sp-lg">
                <span className="font-mono text-mono-sm text-on-surface-muted block">Streaming</span>
                <span className="font-headline text-headline-md text-primary tabular-nums mt-sp-xs block">
                  Kafka
                </span>
              </div>
            </div>
          </div>

          <div className="flex items-center justify-between text-on-surface-muted border-t border-border pt-sp-lg">
            <span className="font-mono text-mono-sm">Spring Boot 3.4 · PostgreSQL · Redis</span>
            <span className="font-body text-label-sm">
              {demoInfo?.demoEnabled ? 'Dev Demo Seed Enabled' : 'Production Auth'}
            </span>
          </div>
        </aside>

        {/* Right Sign-In Panel */}
        <main className="lg:col-span-6 flex items-center justify-center p-sp-lg sm:p-sp-3xl bg-surface min-w-0">
          <div className="w-full max-w-md bg-surface-card border border-border rounded-md p-sp-2xl sm:p-sp-3xl flex flex-col gap-sp-xl min-w-0 shadow-xl">
            <div className="flex items-center justify-between lg:hidden pb-sp-lg border-b border-border">
              <div className="flex items-center gap-sp-sm">
                <FlowguardLogo size={28} />
                <span className="font-headline text-headline-md text-on-surface">FLOWGUARD</span>
              </div>
            </div>

            <div className="flex gap-sp-xs bg-surface-input p-sp-xs rounded-sm border border-border">
              <button
                type="button"
                onClick={() => {
                  setMode('login');
                  setErrorMsg(null);
                }}
                className={`flex-1 py-sp-xs rounded-xs font-body text-label-lg transition-colors ${
                  mode === 'login'
                    ? 'bg-primary-container text-on-primary-container'
                    : 'text-on-surface-muted hover:text-on-surface'
                }`}
              >
                Sign In
              </button>
              <button
                type="button"
                onClick={() => {
                  setMode('register');
                  setErrorMsg(null);
                }}
                className={`flex-1 py-sp-xs rounded-xs font-body text-label-lg transition-colors ${
                  mode === 'register'
                    ? 'bg-primary-container text-on-primary-container'
                    : 'text-on-surface-muted hover:text-on-surface'
                }`}
              >
                Register Account
              </button>
            </div>

            <header className="flex flex-col gap-sp-xs">
              <h2 className="font-headline text-headline-lg text-on-surface">
                {mode === 'login' ? 'Sign in to Control Plane' : 'Create Consumer Account'}
              </h2>
              <p className="font-body text-body-sm text-on-surface-muted">
                {mode === 'login'
                  ? 'Authenticate via Spring Security JWT & BCrypt verification.'
                  : 'Register a new API consumer account with Free or Pro tier quota.'}
              </p>
            </header>

            {errorMsg && (
              <div
                role="alert"
                className="p-sp-md rounded-sm bg-danger-container/50 border border-danger/50 text-on-danger-container font-body text-body-sm"
              >
                {errorMsg}
              </div>
            )}

            <form onSubmit={handleSubmit} className="flex flex-col gap-sp-lg">
              {mode === 'register' && (
                <label className="flex flex-col gap-sp-xs">
                  <span className="font-body text-label-lg text-on-surface">Full Name</span>
                  <input
                    type="text"
                    value={fullName}
                    onChange={(e) => setFullName(e.target.value)}
                    required
                    placeholder="Jordan Lee"
                    className="w-full px-sp-md py-sp-sm rounded-sm bg-surface-input border border-border text-on-surface font-body text-body-md focus:border-primary focus:outline-none"
                  />
                </label>
              )}

              <label className="flex flex-col gap-sp-xs">
                <span className="font-body text-label-lg text-on-surface">Work Email</span>
                <div className="relative flex items-center">
                  <span
                    aria-hidden="true"
                    className="material-symbols-outlined text-[18px] text-on-surface-muted absolute left-md pointer-events-none"
                  >
                    mail
                  </span>
                  <input
                    type="email"
                    value={email}
                    onChange={(e) => setEmail(e.target.value)}
                    required
                    autoComplete="email"
                    placeholder="alex.rivera@flowguard.io"
                    className="w-full pl-sp-3xl pr-sp-md py-sp-sm rounded-sm bg-surface-input border border-border text-on-surface placeholder-on-surface-subtle font-body text-body-md focus:border-primary focus:ring-1 focus:ring-primary focus:outline-none"
                  />
                </div>
              </label>

              <label className="flex flex-col gap-sp-xs">
                <div className="flex items-center justify-between">
                  <span className="font-body text-label-lg text-on-surface">Password</span>
                  {mode === 'login' && (
                    <button
                      type="button"
                      onClick={() => showToast('Contact your FLOWGUARD admin or configure env credentials')}
                      className="font-body text-label-sm text-primary hover:underline"
                    >
                      Password help?
                    </button>
                  )}
                </div>
                <div className="relative flex items-center">
                  <span
                    aria-hidden="true"
                    className="material-symbols-outlined text-[18px] text-on-surface-muted absolute left-md pointer-events-none"
                  >
                    lock
                  </span>
                  <input
                    type={showPassword ? 'text' : 'password'}
                    value={password}
                    onChange={(e) => setPassword(e.target.value)}
                    required
                    minLength={mode === 'register' ? 8 : 1}
                    autoComplete={mode === 'login' ? 'current-password' : 'new-password'}
                    placeholder={mode === 'register' ? 'Minimum 8 characters' : 'Enter password'}
                    className="w-full pl-sp-3xl pr-sp-3xl py-sp-sm rounded-sm bg-surface-input border border-border text-on-surface font-body text-body-md focus:border-primary focus:ring-1 focus:ring-primary focus:outline-none"
                  />
                  <button
                    type="button"
                    aria-label="Toggle password visibility"
                    onClick={() => setShowPassword((prev) => !prev)}
                    className="absolute right-md text-on-surface-muted hover:text-on-surface"
                  >
                    <span className="material-symbols-outlined text-[18px]">
                      {showPassword ? 'visibility_off' : 'visibility'}
                    </span>
                  </button>
                </div>
              </label>

              {mode === 'register' && (
                <label className="flex flex-col gap-sp-xs">
                  <span className="font-body text-label-lg text-on-surface">Subscription Tier</span>
                  <select
                    value={planCode}
                    onChange={(e) => setPlanCode(e.target.value)}
                    className="w-full px-sp-md py-sp-sm rounded-sm bg-surface-input border border-border text-on-surface font-body text-body-md"
                  >
                    <option value="FREE">Free (60 req/min)</option>
                    <option value="PRO">Pro (120 req/min)</option>
                  </select>
                </label>
              )}

              <button
                type="submit"
                disabled={submitting}
                className="w-full inline-flex items-center justify-center gap-sp-sm px-sp-lg py-sp-md rounded-sm bg-primary-action text-on-primary-action hover:bg-primary disabled:opacity-60 transition-colors"
              >
                <span className="font-body text-label-lg">
                  {submitting
                    ? 'Authenticating...'
                    : mode === 'login'
                      ? 'Sign In to FLOWGUARD'
                      : 'Create Account'}
                </span>
                <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
                  arrow_forward
                </span>
              </button>
            </form>

            {demoInfo?.demoEnabled && mode === 'login' && (
              <div className="p-sp-md rounded-sm bg-surface-input border border-border text-on-surface-muted font-mono text-mono-sm flex flex-col gap-sp-xs">
                <span className="text-on-surface">Development Demo Accounts Active</span>
                <span>Admin: {demoInfo.adminEmail}</span>
                <span>User: {demoInfo.userEmail}</span>
                <span className="text-on-surface-subtle">
                  Password configured via FLOWGUARD_DEMO_ADMIN_PASSWORD (default in README / .env.example)
                </span>
              </div>
            )}

            <button
              type="button"
              onClick={enterOfflineDemoMode}
              className="w-full inline-flex items-center justify-center gap-sp-sm px-sp-lg py-sp-sm rounded-sm bg-surface-elevated border border-border text-on-surface-muted hover:text-on-surface hover:bg-border transition-colors"
            >
              <span className="font-body text-label-sm">
                Preview Offline UI Demo Mode (without Backend)
              </span>
            </button>
          </div>
        </main>
      </div>

      {toastMessage && (
        <div className="fixed bottom-2xl right-2xl z-50 bg-surface-elevated border border-border-strong rounded px-sp-lg py-sp-md text-on-surface font-body text-body-sm shadow-lg">
          {toastMessage}
        </div>
      )}
    </div>
  );
}
