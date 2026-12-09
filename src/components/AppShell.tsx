import React, { useEffect, useMemo, useRef, useState } from 'react';
import { useFlowguard } from '../context/FlowguardContext';
import { EnvironmentType, RouteId, TimeWindow } from '../types/flowguard';

interface NavItem {
  id: RouteId;
  label: string;
  icon: string;
  aiTone?: boolean;
  matchRoutes?: RouteId[];
}

const NAV_ITEMS: NavItem[] = [
  { id: 'overview', label: 'Overview', icon: 'dashboard' },
  { id: 'api-traffic', label: 'API Traffic', icon: 'monitoring' },
  { id: 'rate-limiting', label: 'Rate Limiting', icon: 'shield', matchRoutes: ['rate-limiting', 'create-policy'] },
  { id: 'microservices', label: 'Microservices', icon: 'hub' },
  { id: 'ai-intelligence', label: 'AI Intelligence', icon: 'psychology', aiTone: true },
  { id: 'gemini-assistant', label: 'Gemini Assistant', icon: 'auto_awesome', aiTone: true },
  { id: 'incidents', label: 'Incidents', icon: 'crisis_alert', matchRoutes: ['incidents', 'incident-details'] },
  { id: 'analytics', label: 'Analytics', icon: 'bar_chart' },
  { id: 'users-plans', label: 'Users & Plans', icon: 'group' },
  { id: 'api-keys', label: 'API Keys', icon: 'vpn_key' },
  { id: 'audit-logs', label: 'Audit Logs', icon: 'receipt_long' },
  { id: 'settings', label: 'Settings', icon: 'settings' },
];

export function FlowguardLogo({ size = 28 }: { size?: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 36 36" fill="none" aria-hidden="true" className="shrink-0">
      <path d="M18 3L5 8.5V17.5C5 25.4 10.55 32.65 18 34.5C25.45 32.65 31 25.4 31 17.5V8.5L18 3Z" fill="#13294B" stroke="#3B82F6" strokeWidth="1.75" />
      <path d="M10 19.5C13 19.5 14 13.5 18 13.5C22 13.5 23 22.5 26 22.5" stroke="#8B5CF6" strokeWidth="2" strokeLinecap="round" />
      <circle cx="18" cy="13.5" r="2.25" fill="#3B82F6" />
    </svg>
  );
}

export function AppShell({ children }: { children: React.ReactNode }) {
  const {
    route,
    navigate,
    authUser,
    userEmail,
    isDemoMode,
    systemStatus,
    refreshData,
    loadingData,
    logout,
    environment,
    setEnvironment,
    timeRange,
    setTimeRange,
    sidebarCollapsed,
    toggleSidebarCollapsed,
    mobileSidebarOpen,
    setMobileSidebarOpen,
    searchModalOpen,
    setSearchModalOpen,
    toastMessage,
    showToast,
    incidents,
    policies,
    users,
    overview,
  } = useFlowguard();

  const [notifOpen, setNotifOpen] = useState(false);
  const [profileOpen, setProfileOpen] = useState(false);
  const [unreadAlerts, setUnreadAlerts] = useState(true);
  const [searchQuery, setSearchQuery] = useState('');
  const searchInputRef = useRef<HTMLInputElement | null>(null);
  const notifRef = useRef<HTMLDivElement | null>(null);
  const profileRef = useRef<HTMLDivElement | null>(null);

  const activeIncidents = useMemo(
    () => incidents.filter((i) => i.status === 'Active'),
    [incidents]
  );

  useEffect(() => {
    if (searchModalOpen) {
      setSearchQuery('');
      window.setTimeout(() => searchInputRef.current?.focus(), 40);
    }
  }, [searchModalOpen]);

  useEffect(() => {
    const handleClickOutside = (e: MouseEvent) => {
      if (notifRef.current && !notifRef.current.contains(e.target as Node)) {
        setNotifOpen(false);
      }
      if (profileRef.current && !profileRef.current.contains(e.target as Node)) {
        setProfileOpen(false);
      }
    };
    document.addEventListener('mousedown', handleClickOutside);
    return () => document.removeEventListener('mousedown', handleClickOutside);
  }, []);

  const searchResults = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    const items: Array<{ label: string; category: string; tone?: string; action: () => void }> = [
      ...policies.map((p) => ({
        label: `${p.name} (${p.endpoint})`,
        category: 'Rate Limiting',
        action: () => navigate('create-policy', { policyId: p.id }),
      })),
      ...incidents.map((i) => ({
        label: `${i.id} · ${i.shortTitle}`,
        category: 'Incident Details',
        tone: i.severity === 'Critical' ? 'text-danger' : undefined,
        action: () => navigate('incident-details', { incidentId: i.id }),
      })),
      ...users.map((u) => ({
        label: `${u.id} · ${u.email}`,
        category: 'Users & Plans',
        action: () => navigate('users-plans'),
      })),
      ...NAV_ITEMS.map((n) => ({
        label: `Go to ${n.label}`,
        category: 'Navigation',
        action: () => navigate(n.id),
      })),
    ];

    if (!q) return items.slice(0, 6);
    return items.filter(
      (item) =>
        item.label.toLowerCase().includes(q) ||
        item.category.toLowerCase().includes(q)
    );
  }, [incidents, navigate, policies, searchQuery, users]);

  const displayName = authUser?.fullName || 'Alex Rivera';
  const userInitials = useMemo(() => {
    const parts = displayName.trim().split(/\s+/);
    if (parts.length >= 2) return (parts[0][0] + parts[1][0]).toUpperCase();
    return userEmail.slice(0, 2).toUpperCase();
  }, [displayName, userEmail]);

  const modeBadge = useMemo(() => {
    if (isDemoMode) {
      return { text: 'Offline Demo Mode', cls: 'bg-warning-container text-on-warning-container' };
    }
    if (!systemStatus) {
      return { text: 'Live Control Plane', cls: 'bg-primary-container text-on-primary-container' };
    }
    if (systemStatus.redisUp && systemStatus.kafkaUp) {
      return { text: 'Redis + Kafka Live', cls: 'bg-success-container text-on-success-container' };
    }
    return {
      text: `Backend Live · ${systemStatus.limiterMode}`,
      cls: 'bg-warning-container text-on-warning-container',
    };
  }, [isDemoMode, systemStatus]);

  return (
    <div className="bg-surface text-on-surface font-body antialiased min-h-screen flex overflow-x-hidden">
      {mobileSidebarOpen && (
        <div
          onClick={() => setMobileSidebarOpen(false)}
          className="fixed inset-0 bg-surface/80 z-40 lg:hidden"
          aria-hidden="true"
        />
      )}

      <aside
        className={`fixed lg:sticky top-0 left-0 z-50 h-screen bg-surface-sidebar border-r border-border flex flex-col justify-between transition-all duration-surface-enter shrink-0 ${
          sidebarCollapsed ? 'lg:w-[68px]' : 'w-[240px]'
        } ${
          mobileSidebarOpen
            ? 'translate-x-0 pointer-events-auto'
            : '-translate-x-full pointer-events-none lg:pointer-events-auto lg:translate-x-0'
        }`}
      >
        <div className="flex flex-col min-h-0 flex-1 overflow-y-auto">
          <div className="h-[56px] px-sp-lg border-b border-border flex items-center justify-between shrink-0">
            <button
              type="button"
              onClick={() => navigate('overview')}
              className="flex items-center gap-sp-sm text-left focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary rounded-xs"
            >
              <FlowguardLogo size={28} />
              {!sidebarCollapsed && (
                <span className="font-headline text-headline-md text-on-surface tracking-tight whitespace-nowrap">
                  FLOWGUARD
                </span>
              )}
            </button>
            <button
              type="button"
              onClick={() => setMobileSidebarOpen(false)}
              aria-label="Close navigation"
              className="lg:hidden text-on-surface-muted hover:text-on-surface"
            >
              <span className="material-symbols-outlined text-[20px]">close</span>
            </button>
          </div>

          <nav aria-label="Primary Navigation" className="p-sp-md flex flex-col gap-sp-xs">
            {NAV_ITEMS.map((item) => {
              const isActive = item.matchRoutes
                ? item.matchRoutes.includes(route)
                : route === item.id;

              let activeClass =
                'text-on-surface-muted hover:bg-surface-elevated hover:text-on-surface';
              if (isActive && item.aiTone) {
                activeClass =
                  'bg-secondary-container text-on-secondary-container border border-secondary/40';
              } else if (isActive) {
                activeClass =
                  'bg-primary-container text-on-primary-container border border-primary/30';
              }

              return (
                <button
                  key={item.id}
                  type="button"
                  title={sidebarCollapsed ? item.label : undefined}
                  onClick={() => navigate(item.id)}
                  className={`w-full flex items-center justify-between px-sp-md py-sp-sm rounded-sm transition-colors duration-state-change text-left whitespace-nowrap shrink-0 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary ${activeClass}`}
                >
                  <span className="flex items-center gap-sp-md min-w-0">
                    <span
                      className={`material-symbols-outlined text-[18px] shrink-0 ${
                        item.aiTone && !isActive ? 'text-on-secondary-container' : ''
                      }`}
                      aria-hidden="true"
                    >
                      {item.icon}
                    </span>
                    {!sidebarCollapsed && (
                      <span className="font-body text-label-lg truncate">{item.label}</span>
                    )}
                  </span>
                  {item.id === 'incidents' && !sidebarCollapsed && activeIncidents.length > 0 && (
                    <span className="px-sp-xs py-0.5 rounded-xs bg-danger-container text-on-danger-container font-mono text-mono-sm tabular-nums shrink-0">
                      {activeIncidents.length}
                    </span>
                  )}
                </button>
              );
            })}
          </nav>
        </div>

        {!sidebarCollapsed && (
          <div className="p-sp-md border-t border-border shrink-0">
            <div className="bg-surface-card border border-border rounded p-sp-md flex flex-col gap-sp-xs">
              <span className="font-body text-label-sm text-on-surface-muted">Gateway Cluster</span>
              <div className="flex items-center justify-between">
                <span className="font-mono text-mono-sm text-on-surface">
                  {systemStatus?.activeProfile || 'local'}
                </span>
                <span className="inline-flex items-center gap-sp-xs font-mono text-mono-sm text-success tabular-nums">
                  <span className="w-1.5 h-1.5 rounded-full bg-success" aria-hidden="true" />
                  {overview ? `${overview.successRatePercent.toFixed(1)}%` : 'UP'}
                </span>
              </div>
            </div>
          </div>
        )}
      </aside>

      <div className="flex-1 flex flex-col min-w-0">
        <header className="h-[56px] bg-surface-sidebar border-b border-border px-sp-md lg:px-sp-2xl flex items-center justify-between gap-sp-sm sm:gap-sp-md sticky top-0 z-30">
          <div className="flex items-center gap-sp-sm sm:gap-sp-md flex-1 min-w-0">
            <button
              type="button"
              onClick={() => setMobileSidebarOpen(true)}
              aria-label="Open menu"
              className="lg:hidden p-sp-xs rounded-sm text-on-surface-muted hover:text-on-surface hover:bg-surface-elevated shrink-0"
            >
              <span className="material-symbols-outlined text-[20px]">menu</span>
            </button>
            <button
              type="button"
              onClick={toggleSidebarCollapsed}
              aria-label="Collapse sidebar"
              className="hidden lg:inline-flex p-sp-xs rounded-sm text-on-surface-muted hover:text-on-surface hover:bg-surface-elevated transition-colors shrink-0"
            >
              <span className="material-symbols-outlined text-[20px]">dock_to_right</span>
            </button>
            <button
              type="button"
              onClick={() => setSearchModalOpen(true)}
              aria-label="Search endpoints, users, incidents"
              className="flex items-center gap-sp-sm px-sp-sm sm:px-sp-md py-sp-xs rounded-sm bg-surface-input border border-border text-on-surface-muted hover:border-border-strong w-auto sm:w-full sm:max-w-[280px] min-w-0 text-left transition-colors"
            >
              <span className="material-symbols-outlined text-[16px] shrink-0" aria-hidden="true">
                search
              </span>
              <span className="hidden sm:inline font-body text-body-sm flex-1 truncate">
                Search endpoints, users, incidents...
              </span>
              <span className="hidden md:inline font-mono text-mono-sm px-sp-xs rounded-xs bg-surface-card border border-border shrink-0">
                ⌘K
              </span>
            </button>
          </div>

          <div className="flex items-center gap-sp-xs sm:gap-sp-sm md:gap-sp-md shrink-0">
            <span className={`hidden xl:inline-flex items-center gap-sp-xs px-sp-sm py-sp-xs rounded-xs font-mono text-mono-sm whitespace-nowrap ${modeBadge.cls}`}>
              {modeBadge.text}
            </span>

            <select
              value={environment}
              onChange={(e) => setEnvironment(e.target.value as EnvironmentType)}
              aria-label="Environment"
              className="px-sp-sm py-sp-xs rounded-sm bg-surface-card border border-border text-on-surface font-body text-label-lg whitespace-nowrap shrink-0 focus:border-primary focus:outline-none"
            >
              <option value="Production">Production</option>
              <option value="Staging">Staging</option>
              <option value="Development">Development</option>
            </select>

            <select
              value={timeRange}
              onChange={(e) => setTimeRange(e.target.value as TimeWindow)}
              aria-label="Date range"
              className="hidden sm:block px-sp-sm py-sp-xs rounded-sm bg-surface-card border border-border text-on-surface font-body text-label-lg whitespace-nowrap shrink-0 min-w-[128px] w-auto focus:border-primary focus:outline-none"
            >
              <option value="Last 24h">Last 24h</option>
              <option value="Last 1h">Last 1h</option>
              <option value="Last 15m">Last 15m</option>
              <option value="Last 7d">Last 7d</option>
            </select>

            {!isDemoMode && (
              <button
                type="button"
                onClick={() => void refreshData()}
                title="Refresh live backend data"
                className="p-sp-xs rounded-sm bg-surface-card border border-border text-on-surface-muted hover:text-on-surface"
              >
                <span className={`material-symbols-outlined text-[18px] ${loadingData ? 'animate-spin' : ''}`}>
                  refresh
                </span>
              </button>
            )}

            <div className="relative" ref={notifRef}>
              <button
                type="button"
                onClick={() => {
                  setNotifOpen((p) => !p);
                  setProfileOpen(false);
                }}
                aria-label="Notifications"
                className="relative p-sp-xs rounded-sm bg-surface-card border border-border text-on-surface-muted hover:text-on-surface"
              >
                <span className="material-symbols-outlined text-[18px]">notifications</span>
                {unreadAlerts && activeIncidents.length > 0 && (
                  <span className="absolute -top-1 -right-1 w-2 h-2 rounded-full bg-danger" />
                )}
              </button>
              {notifOpen && (
                <div className="absolute right-0 mt-sp-sm w-80 bg-surface-card border border-border-strong rounded shadow-xl p-sp-md z-50">
                  <div className="flex items-center justify-between pb-sp-sm border-b border-border mb-sp-sm">
                    <span className="font-title text-title-sm text-on-surface">Active Alerts</span>
                    <button
                      type="button"
                      onClick={() => {
                        setUnreadAlerts(false);
                        showToast('All alerts marked read');
                      }}
                      className="font-body text-label-sm text-primary hover:underline"
                    >
                      Mark read
                    </button>
                  </div>
                  <div className="flex flex-col gap-sp-sm">
                    {activeIncidents.length === 0 ? (
                      <span className="font-body text-body-sm text-on-surface-muted">No active incidents.</span>
                    ) : (
                      activeIncidents.slice(0, 3).map((inc) => (
                        <button
                          key={inc.id}
                          type="button"
                          onClick={() => {
                            setNotifOpen(false);
                            navigate('incident-details', { incidentId: inc.id });
                          }}
                          className="p-sp-sm rounded-sm bg-surface-elevated hover:bg-border/40 text-left"
                        >
                          <span className="font-body text-label-lg text-danger block truncate">
                            {inc.id} · {inc.shortTitle}
                          </span>
                          <span className="font-mono text-mono-sm text-on-surface-muted">
                            {inc.detectedTimeShort} · {inc.service}
                          </span>
                        </button>
                      ))
                    )}
                  </div>
                </div>
              )}
            </div>

            <div className="relative" ref={profileRef}>
              <button
                type="button"
                onClick={() => {
                  setProfileOpen((p) => !p);
                  setNotifOpen(false);
                }}
                className="flex items-center gap-sp-sm pl-sp-xs pr-sp-sm py-sp-xs rounded-sm bg-surface-card border border-border hover:bg-surface-elevated whitespace-nowrap"
              >
                <span className="w-6 h-6 rounded-xs bg-primary-container text-on-primary-container font-mono text-mono-sm flex items-center justify-center">
                  {userInitials}
                </span>
                <span className="hidden md:inline font-body text-label-lg text-on-surface">
                  {displayName}
                </span>
                <span className="material-symbols-outlined text-[16px] text-on-surface-muted">
                  expand_more
                </span>
              </button>
              {profileOpen && (
                <div className="absolute right-0 mt-sp-sm w-60 bg-surface-card border border-border-strong rounded shadow-xl py-sp-xs z-50">
                  <div className="px-sp-md py-sp-sm border-b border-border">
                    <span className="font-body text-label-lg text-on-surface block">
                      {displayName}
                    </span>
                    <span className="font-mono text-mono-sm text-on-surface-muted block truncate">
                      {userEmail} · {authUser?.role || 'USER'}
                    </span>
                  </div>
                  <button
                    type="button"
                    onClick={() => {
                      setProfileOpen(false);
                      navigate('settings');
                    }}
                    className="w-full text-left block px-sp-md py-sp-sm font-body text-body-sm text-on-surface hover:bg-surface-elevated"
                  >
                    Workspace Settings
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      setProfileOpen(false);
                      void logout();
                    }}
                    className="w-full text-left block px-sp-md py-sp-sm font-body text-body-sm text-danger hover:bg-surface-elevated"
                  >
                    Sign Out
                  </button>
                </div>
              )}
            </div>
          </div>
        </header>

        <main className="flex-1 p-sp-lg lg:p-sp-2xl max-w-[1440px] w-full mx-auto flex flex-col gap-sp-2xl">
          {children}
        </main>
      </div>

      {searchModalOpen && (
        <div
          onClick={() => setSearchModalOpen(false)}
          className="fixed inset-0 bg-surface/80 z-50 flex items-start justify-center pt-sp-3xl px-sp-lg"
        >
          <div
            onClick={(e) => e.stopPropagation()}
            className="w-full max-w-xl bg-surface-card border border-border-strong rounded-md shadow-2xl overflow-hidden"
          >
            <div className="p-sp-md border-b border-border flex items-center gap-sp-sm">
              <span className="material-symbols-outlined text-[20px] text-on-surface-muted">
                search
              </span>
              <input
                ref={searchInputRef}
                type="text"
                value={searchQuery}
                onChange={(e) => setSearchQuery(e.target.value)}
                placeholder="Jump to endpoint, user, incident, or screen..."
                className="flex-1 bg-transparent border-none text-on-surface font-body text-body-md focus:ring-0 focus:outline-none"
              />
              <button
                type="button"
                onClick={() => setSearchModalOpen(false)}
                className="px-sp-sm py-sp-xs rounded-xs bg-surface-elevated text-on-surface-muted font-mono text-mono-sm hover:text-on-surface"
              >
                ESC
              </button>
            </div>
            <div className="p-sp-md flex flex-col gap-sp-xs max-h-72 overflow-y-auto">
              {searchResults.length === 0 ? (
                <div className="px-sp-md py-sp-lg text-center font-body text-body-sm text-on-surface-muted">
                  No matching endpoints, users, policies, or screens.
                </div>
              ) : (
                searchResults.map((res, idx) => (
                  <button
                    key={`${res.label}-${idx}`}
                    type="button"
                    onClick={res.action}
                    className="w-full px-sp-md py-sp-sm rounded-sm hover:bg-surface-elevated flex justify-between items-center text-left"
                  >
                    <span className={`font-mono text-mono-md ${res.tone || 'text-on-surface'}`}>
                      {res.label}
                    </span>
                    <span className="font-body text-label-sm text-on-surface-muted shrink-0 ml-sp-md">
                      {res.category}
                    </span>
                  </button>
                ))
              )}
            </div>
          </div>
        </div>
      )}

      {toastMessage && (
        <div
          role="status"
          className="fixed bottom-2xl right-2xl z-50 bg-surface-elevated border border-border-strong rounded px-sp-lg py-sp-md text-on-surface font-body text-body-sm shadow-xl"
        >
          {toastMessage}
        </div>
      )}
    </div>
  );
}
