import React, { createContext, useCallback, useContext, useEffect, useState } from 'react';
import {
  analyticsApi,
  apiKeysApi,
  auditApi,
  authApi,
  geminiApi,
  getStoredAuth,
  incidentsApi,
  intelligenceApi,
  policiesApi,
  servicesApi,
  setStoredAuth,
  settingsApi,
  systemApi,
  trafficApi,
  usersApi,
} from '../api/client';
import {
  INITIAL_API_KEYS,
  INITIAL_AUDIT_LOGS,
  INITIAL_CHAT_MESSAGES,
  INITIAL_INCIDENTS,
  INITIAL_POLICIES,
  INITIAL_RECOMMENDATIONS,
  INITIAL_RISK_CONSUMERS,
  INITIAL_SERVICE_FAILURES,
  INITIAL_SERVICES,
  INITIAL_SETTINGS,
  INITIAL_TRAFFIC_LOGS,
  INITIAL_USERS,
} from '../data/initialData';
import {
  AiRecommendation,
  AnalyticsReport,
  AnomalyItem,
  ApiKeyItem,
  AuditLogEvent,
  AuthUser,
  ChatMessage,
  ConsumerUser,
  EnvironmentType,
  IncidentItem,
  MicroserviceNode,
  OverviewMetrics,
  RateLimitPolicy,
  RiskConsumer,
  RouteId,
  ServiceFailure,
  SimulateTrafficResponse,
  SubscriptionPlan,
  SystemStatus,
  TimeWindow,
  TrafficLog,
  WorkspaceSettings,
} from '../types/flowguard';

interface FlowguardContextValue {
  route: RouteId;
  navigate: (to: RouteId, opts?: { incidentId?: string; policyId?: string | null }) => void;
  isAuthenticated: boolean;
  isDemoMode: boolean;
  authUser: AuthUser | null;
  userEmail: string;
  login: (email: string, password: string) => Promise<void>;
  register: (email: string, fullName: string, password: string, planCode?: string) => Promise<void>;
  enterOfflineDemoMode: () => void;
  logout: () => Promise<void>;

  loadingData: boolean;
  refreshData: () => Promise<void>;
  systemStatus: SystemStatus | null;

  environment: EnvironmentType;
  setEnvironment: (env: EnvironmentType) => void;
  timeRange: TimeWindow;
  setTimeRange: (range: TimeWindow) => void;

  sidebarCollapsed: boolean;
  toggleSidebarCollapsed: () => void;
  mobileSidebarOpen: boolean;
  setMobileSidebarOpen: (open: boolean) => void;

  searchModalOpen: boolean;
  setSearchModalOpen: (open: boolean) => void;

  toastMessage: string | null;
  showToast: (msg: string) => void;

  overview: OverviewMetrics | null;
  analyticsReport: AnalyticsReport | null;
  loadAnalyticsReport: (range: 'Daily' | 'Weekly' | 'Monthly') => Promise<void>;

  policies: RateLimitPolicy[];
  editingPolicyId: string | null;
  savePolicy: (policy: Omit<RateLimitPolicy, 'id' | 'utilization' | 'blocked24h'> & { id?: string }) => Promise<void>;
  togglePolicyStatus: (id: string) => Promise<void>;
  deletePolicy: (id: string) => Promise<void>;

  trafficLogs: TrafficLog[];
  liveStreamPaused: boolean;
  toggleLiveStream: () => void;
  simulateTraffic: (payload: {
    endpoint: string;
    count: number;
    userId: string;
    apiKey?: string;
    burstSpike: boolean;
  }) => Promise<SimulateTrafficResponse>;

  services: MicroserviceNode[];
  serviceFailures: ServiceFailure[];

  anomalies: AnomalyItem[];
  recommendations: AiRecommendation[];
  approveRecommendation: (id: string) => Promise<void>;
  rejectRecommendation: (id: string) => Promise<void>;
  riskConsumers: RiskConsumer[];

  incidents: IncidentItem[];
  selectedIncidentId: string;
  setSelectedIncidentId: (id: string) => void;
  createIncident: (payload: {
    title: string;
    severity: string;
    service: string;
    endpoint: string;
    description: string;
    rootCause?: string;
  }) => Promise<void>;
  resolveIncident: (id: string) => Promise<void>;

  plans: SubscriptionPlan[];
  users: ConsumerUser[];
  addUser: (email: string, plan: 'Free' | 'Pro' | 'Enterprise') => Promise<void>;
  updateUserStatus: (userId: string, accountStatus: string) => Promise<void>;
  updateUserPlan: (userId: string, plan: string) => Promise<void>;

  apiKeys: ApiKeyItem[];
  generateApiKey: (name?: string, userId?: string, permissions?: string, expiresInDays?: number) => Promise<string>;
  regenerateApiKey: (id: string) => Promise<string>;
  revokeApiKey: (id: string) => Promise<void>;

  auditLogs: AuditLogEvent[];
  auditTotal: number;
  loadAuditLogs: (category?: string, search?: string, page?: number) => Promise<void>;
  addAuditEvent: (category: AuditLogEvent['category'], action: string, resource: string) => void;

  settings: WorkspaceSettings;
  updateSettings: (next: WorkspaceSettings) => Promise<void>;

  chatMessages: ChatMessage[];
  setChatMessages: React.Dispatch<React.SetStateAction<ChatMessage[]>>;
  sendGeminiMessage: (prompt: string) => Promise<void>;
  applyChatRecommendation: (msgId: string, targetPolicyName: string, maxReq: number, burst: number) => Promise<void>;
}

const FlowguardContext = createContext<FlowguardContextValue | null>(null);

const VALID_ROUTES: RouteId[] = [
  'login',
  'overview',
  'api-traffic',
  'rate-limiting',
  'create-policy',
  'microservices',
  'ai-intelligence',
  'gemini-assistant',
  'incidents',
  'incident-details',
  'analytics',
  'users-plans',
  'api-keys',
  'audit-logs',
  'settings',
];

function getInitialRoute(): RouteId {
  if (typeof window === 'undefined') return 'login';
  const hash = window.location.hash.replace(/^#\/?/, '') as RouteId;
  if (VALID_ROUTES.includes(hash)) return hash;
  return 'login';
}

export function FlowguardProvider({ children }: { children: React.ReactNode }) {
  const initialAuth = getStoredAuth();
  const [isAuthenticated, setIsAuthenticated] = useState<boolean>(Boolean(initialAuth?.accessToken));
  const [isDemoMode, setIsDemoMode] = useState<boolean>(false);
  const [authUser, setAuthUser] = useState<AuthUser | null>(initialAuth?.user ?? null);

  const [route, setRoute] = useState<RouteId>(() => {
    const r = getInitialRoute();
    if (r !== 'login' && !initialAuth?.accessToken) {
      return 'login';
    }
    if (r === 'login' && initialAuth?.accessToken) {
      return 'overview';
    }
    return r;
  });

  const [environment, setEnvironmentState] = useState<EnvironmentType>('Production');
  const [timeRange, setTimeRangeState] = useState<TimeWindow>('Last 24h');
  const [loadingData, setLoadingData] = useState<boolean>(false);
  const [systemStatus, setSystemStatus] = useState<SystemStatus | null>(null);

  const [sidebarCollapsed, setSidebarCollapsed] = useState(false);
  const [mobileSidebarOpen, setMobileSidebarOpen] = useState(false);
  const [searchModalOpen, setSearchModalOpen] = useState(false);
  const [toastMessage, setToastMessage] = useState<string | null>(null);

  const [overview, setOverview] = useState<OverviewMetrics | null>(null);
  const [analyticsReport, setAnalyticsReport] = useState<AnalyticsReport | null>(null);
  const [policies, setPolicies] = useState<RateLimitPolicy[]>([]);
  const [editingPolicyId, setEditingPolicyId] = useState<string | null>(null);
  const [trafficLogs, setTrafficLogs] = useState<TrafficLog[]>([]);
  const [liveStreamPaused, setLiveStreamPaused] = useState(false);
  const [services, setServices] = useState<MicroserviceNode[]>([]);
  const [serviceFailures, setServiceFailures] = useState<ServiceFailure[]>([]);
  const [anomalies, setAnomalies] = useState<AnomalyItem[]>([]);
  const [recommendations, setRecommendations] = useState<AiRecommendation[]>([]);
  const [riskConsumers, setRiskConsumers] = useState<RiskConsumer[]>([]);
  const [incidents, setIncidents] = useState<IncidentItem[]>([]);
  const [selectedIncidentId, setSelectedIncidentId] = useState<string>('INC-4821');
  const [plans, setPlans] = useState<SubscriptionPlan[]>([]);
  const [users, setUsers] = useState<ConsumerUser[]>([]);
  const [apiKeys, setApiKeys] = useState<ApiKeyItem[]>([]);
  const [auditLogs, setAuditLogs] = useState<AuditLogEvent[]>([]);
  const [auditTotal, setAuditTotal] = useState<number>(0);
  const [settings, setSettings] = useState<WorkspaceSettings>(INITIAL_SETTINGS);
  const [chatMessages, setChatMessages] = useState<ChatMessage[]>(INITIAL_CHAT_MESSAGES);

  const showToast = useCallback((msg: string) => {
    setToastMessage(msg);
  }, []);

  useEffect(() => {
    if (!toastMessage) return;
    const t = window.setTimeout(() => setToastMessage(null), 3200);
    return () => window.clearTimeout(t);
  }, [toastMessage]);

  const navigate = useCallback(
    (to: RouteId, opts?: { incidentId?: string; policyId?: string | null }) => {
      if (to !== 'login' && !isAuthenticated && !isDemoMode) {
        setRoute('login');
        window.location.hash = '/login';
        return;
      }
      if (opts?.incidentId) setSelectedIncidentId(opts.incidentId);
      if (opts && 'policyId' in opts) setEditingPolicyId(opts.policyId ?? null);
      setRoute(to);
      setMobileSidebarOpen(false);
      setSearchModalOpen(false);
      window.location.hash = `/${to}`;
      window.scrollTo({ top: 0, behavior: 'instant' as ScrollBehavior });
    },
    [isAuthenticated, isDemoMode]
  );

  useEffect(() => {
    const onHashChange = () => {
      const next = getInitialRoute();
      if (next !== 'login' && !isAuthenticated && !isDemoMode) {
        setRoute('login');
        window.location.hash = '/login';
        return;
      }
      setRoute(next);
    };
    window.addEventListener('hashchange', onHashChange);
    return () => window.removeEventListener('hashchange', onHashChange);
  }, [isAuthenticated, isDemoMode]);

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === 'k') {
        e.preventDefault();
        if (route !== 'login') setSearchModalOpen((prev) => !prev);
      } else if (e.key === 'Escape') {
        setSearchModalOpen(false);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [route]);

  const refreshData = useCallback(async () => {
    if (isDemoMode || !isAuthenticated) return;
    setLoadingData(true);
    try {
      const [
        sys,
        ov,
        rep,
        pols,
        logs,
        svcs,
        fails,
        anoms,
        recs,
        risks,
        incs,
        planList,
        usrList,
        keyList,
        cfg,
      ] = await Promise.all([
        systemApi.status().catch(() => null),
        analyticsApi.overview(environment, timeRange),
        analyticsApi.reports(environment, 'Daily'),
        policiesApi.list(),
        trafficApi.logs(environment, 80),
        servicesApi.list(),
        servicesApi.failures(),
        intelligenceApi.anomalies(),
        intelligenceApi.recommendations(),
        intelligenceApi.riskConsumers(),
        incidentsApi.list(),
        usersApi.listPlans(),
        usersApi.list(),
        apiKeysApi.list(),
        settingsApi.get(),
      ]);

      if (sys) setSystemStatus(sys);
      setOverview(ov);
      setAnalyticsReport(rep);
      setPolicies(pols);
      setTrafficLogs(logs);
      setServices(svcs);
      setServiceFailures(fails);
      setAnomalies(anoms);
      setRecommendations(recs);
      setRiskConsumers(risks);
      setIncidents(incs);
      if (incs.length > 0 && !incs.some((i) => i.id === selectedIncidentId)) {
        setSelectedIncidentId(incs[0].id);
      }
      setPlans(planList);
      setUsers(usrList);
      setApiKeys(keyList);
      setSettings(cfg);

      try {
        const auditRes = await auditApi.list('', '', 1, 8);
        setAuditLogs(auditRes.items);
        setAuditTotal(auditRes.totalElements);
      } catch {
        // Non-admin users do not have access to /api/v1/audit-logs
        setAuditLogs([]);
        setAuditTotal(0);
      }
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Failed to load backend telemetry';
      showToast(msg);
      if ((err as { status?: number })?.status === 401) {
        setStoredAuth(null);
        setIsAuthenticated(false);
        setAuthUser(null);
        setRoute('login');
        window.location.hash = '/login';
      }
    } finally {
      setLoadingData(false);
    }
  }, [environment, isAuthenticated, isDemoMode, selectedIncidentId, showToast, timeRange]);

  useEffect(() => {
    if (isAuthenticated && !isDemoMode) {
      void refreshData();
    }
  }, [isAuthenticated, isDemoMode, refreshData]);

  // Periodic background refresh when live stream is active
  useEffect(() => {
    if (!isAuthenticated || isDemoMode || liveStreamPaused) return;
    const id = window.setInterval(() => {
      void trafficApi.logs(environment, 80).then(setTrafficLogs).catch(() => {});
      void analyticsApi.overview(environment, timeRange).then(setOverview).catch(() => {});
    }, 8000);
    return () => window.clearInterval(id);
  }, [environment, isAuthenticated, isDemoMode, liveStreamPaused, timeRange]);

  const login = useCallback(async (email: string, password: string) => {
    const res = await authApi.login(email, password);
    setStoredAuth({
      accessToken: res.accessToken,
      refreshToken: res.refreshToken,
      user: res.user,
    });
    setIsDemoMode(false);
    setAuthUser(res.user);
    setIsAuthenticated(true);
    setRoute('overview');
    window.location.hash = '/overview';
    showToast(`Signed in as ${res.user.fullName} (${res.user.role})`);
  }, [showToast]);

  const register = useCallback(
    async (email: string, fullName: string, password: string, planCode = 'FREE') => {
      const res = await authApi.register(email, fullName, password, planCode);
      setStoredAuth({
        accessToken: res.accessToken,
        refreshToken: res.refreshToken,
        user: res.user,
      });
      setIsDemoMode(false);
      setAuthUser(res.user);
      setIsAuthenticated(true);
      setRoute('overview');
      window.location.hash = '/overview';
      showToast(`Account created for ${res.user.email}`);
    },
    [showToast]
  );

  const enterOfflineDemoMode = useCallback(() => {
    setIsDemoMode(true);
    setIsAuthenticated(true);
    setAuthUser({
      userCode: 'demo_admin',
      email: 'alex.rivera@flowguard.io',
      fullName: 'Alex Rivera (Offline Demo)',
      role: 'ADMIN',
      plan: 'Enterprise',
      accountStatus: 'ACTIVE',
    });
    setPolicies(INITIAL_POLICIES);
    setTrafficLogs(INITIAL_TRAFFIC_LOGS);
    setServices(INITIAL_SERVICES);
    setServiceFailures(INITIAL_SERVICE_FAILURES);
    setRecommendations(INITIAL_RECOMMENDATIONS);
    setRiskConsumers(INITIAL_RISK_CONSUMERS);
    setIncidents(INITIAL_INCIDENTS);
    setUsers(INITIAL_USERS);
    setApiKeys(INITIAL_API_KEYS);
    setAuditLogs(INITIAL_AUDIT_LOGS);
    setAuditTotal(INITIAL_AUDIT_LOGS.length);
    setSettings(INITIAL_SETTINGS);
    setRoute('overview');
    window.location.hash = '/overview';
    showToast('Entered Offline Demo Mode (static sample dataset)');
  }, [showToast]);

  const logout = useCallback(async () => {
    const stored = getStoredAuth();
    if (!isDemoMode && stored?.accessToken) {
      await authApi.logout(stored.refreshToken).catch(() => {});
    }
    setStoredAuth(null);
    setIsDemoMode(false);
    setIsAuthenticated(false);
    setAuthUser(null);
    setRoute('login');
    window.location.hash = '/login';
  }, [isDemoMode]);

  const setEnvironment = useCallback(
    (env: EnvironmentType) => {
      setEnvironmentState(env);
      showToast(`Environment switched to ${env}`);
    },
    [showToast]
  );

  const setTimeRange = useCallback(
    (range: TimeWindow) => {
      setTimeRangeState(range);
      showToast(`Time window updated to ${range}`);
    },
    [showToast]
  );

  const toggleSidebarCollapsed = useCallback(() => {
    setSidebarCollapsed((prev) => !prev);
  }, []);

  const addAuditEvent = useCallback(
    (category: AuditLogEvent['category'], action: string, resource: string) => {
      if (!isDemoMode) return;
      const evt: AuditLogEvent = {
        id: `aud-${Date.now()}`,
        timestamp: new Date().toISOString().replace('T', ' ').slice(0, 19),
        actor: authUser?.email || 'demo@flowguard.io',
        action,
        category,
        resource,
        ipAddress: '127.0.0.1',
        status: 'Success',
      };
      setAuditLogs((prev) => [evt, ...prev]);
    },
    [authUser?.email, isDemoMode]
  );

  const loadAnalyticsReport = useCallback(
    async (range: 'Daily' | 'Weekly' | 'Monthly') => {
      if (isDemoMode) return;
      const rep = await analyticsApi.reports(environment, range);
      setAnalyticsReport(rep);
    },
    [environment, isDemoMode]
  );

  const savePolicy = useCallback(
    async (input: Omit<RateLimitPolicy, 'id' | 'utilization' | 'blocked24h'> & { id?: string }) => {
      if (isDemoMode) {
        if (input.id) {
          setPolicies((prev) => prev.map((p) => (p.id === input.id ? { ...p, ...input } : p)));
        } else {
          setPolicies((prev) => [{ ...input, id: `pol-${Date.now()}`, utilization: 20, blocked24h: 0 }, ...prev]);
        }
        setEditingPolicyId(null);
        navigate('rate-limiting');
        showToast(`Policy "${input.name}" saved (Demo Mode)`);
        return;
      }

      const payload = {
        name: input.name,
        description: input.description,
        endpoint: input.endpoint,
        scopeType: input.scopeType,
        scopeLabel: input.scopeLabel,
        userOrKeyScope: input.userOrKeyScope,
        ipCidr: input.ipCidr,
        planScope: input.planScope,
        algorithm: input.algorithm,
        maxRequests: input.maxRequests,
        timeWindow: input.timeWindow,
        burstCapacity: input.burstCapacity,
        status: input.status,
        environment,
      };
      if (input.id) {
        await policiesApi.update(input.id, payload);
        showToast(`Policy "${input.name}" updated in PostgreSQL & active for Redis`);
      } else {
        await policiesApi.create(payload);
        showToast(`Policy "${input.name}" created & active in distributed gateway`);
      }
      setEditingPolicyId(null);
      await refreshData();
      navigate('rate-limiting');
    },
    [environment, isDemoMode, navigate, refreshData, showToast]
  );

  const togglePolicyStatus = useCallback(
    async (id: string) => {
      if (isDemoMode) {
        setPolicies((prev) =>
          prev.map((p) => (p.id === id ? { ...p, status: p.status === 'Active' ? 'Paused' : 'Active' } : p))
        );
        return;
      }
      const updated = await policiesApi.toggle(id);
      setPolicies((prev) => prev.map((p) => (p.id === id ? updated : p)));
      showToast(`Policy ${updated.status === 'Active' ? 'activated' : 'paused'}`);
      void refreshData();
    },
    [isDemoMode, refreshData, showToast]
  );

  const deletePolicy = useCallback(
    async (id: string) => {
      if (isDemoMode) {
        setPolicies((prev) => prev.filter((p) => p.id !== id));
        return;
      }
      await policiesApi.remove(id);
      showToast('Policy deleted');
      await refreshData();
    },
    [isDemoMode, refreshData, showToast]
  );

  const toggleLiveStream = useCallback(() => {
    setLiveStreamPaused((prev) => {
      const next = !prev;
      showToast(next ? 'Live stream paused' : 'Live stream resumed');
      return next;
    });
  }, [showToast]);

  const simulateTraffic = useCallback(
    async (payload: { endpoint: string; count: number; userId: string; apiKey?: string; burstSpike: boolean }) => {
      if (isDemoMode) {
        return {
          totalSent: payload.count,
          allowedCount: Math.floor(payload.count * 0.7),
          blockedCount: Math.ceil(payload.count * 0.3),
          errorCount: 0,
          avgLatencyMs: 12,
          endpoint: payload.endpoint,
          limiterMode: 'offline-demo',
          anomaliesEvaluated: false,
        };
      }
      const res = await trafficApi.simulate(payload);
      showToast(
        `Sent ${res.totalSent} requests to ${res.endpoint}: ${res.allowedCount} allowed, ${res.blockedCount} blocked (429)`
      );
      await refreshData();
      return res;
    },
    [isDemoMode, refreshData, showToast]
  );

  const approveRecommendation = useCallback(
    async (id: string) => {
      if (isDemoMode) {
        setRecommendations((prev) => prev.map((r) => (r.id === id ? { ...r, status: 'Approved' } : r)));
        return;
      }
      await intelligenceApi.approve(id);
      showToast('AI recommendation approved and applied to rate-limit policy');
      await refreshData();
    },
    [isDemoMode, refreshData, showToast]
  );

  const rejectRecommendation = useCallback(
    async (id: string) => {
      if (isDemoMode) {
        setRecommendations((prev) => prev.map((r) => (r.id === id ? { ...r, status: 'Rejected' } : r)));
        return;
      }
      await intelligenceApi.reject(id);
      showToast('AI recommendation rejected');
      await refreshData();
    },
    [isDemoMode, refreshData, showToast]
  );

  const createIncident = useCallback(
    async (payload: {
      title: string;
      severity: string;
      service: string;
      endpoint: string;
      description: string;
      rootCause?: string;
    }) => {
      if (isDemoMode) return;
      const created = await incidentsApi.create(payload);
      showToast(`Incident ${created.id} created`);
      await refreshData();
    },
    [isDemoMode, refreshData, showToast]
  );

  const resolveIncident = useCallback(
    async (id: string) => {
      if (isDemoMode) {
        setIncidents((prev) =>
          prev.map((inc) => (inc.id === id ? { ...inc, status: 'Resolved', statusDetail: 'Resolved' } : inc))
        );
        return;
      }
      await incidentsApi.updateStatus(id, 'RESOLVED', `Resolved by ${authUser?.email || 'admin'}`);
      showToast(`Incident ${id} resolved`);
      await refreshData();
    },
    [authUser?.email, isDemoMode, refreshData, showToast]
  );

  const addUser = useCallback(
    async (email: string, plan: 'Free' | 'Pro' | 'Enterprise') => {
      if (isDemoMode) {
        setUsers((prev) => [
          {
            id: `user_${413 + prev.length}`,
            email,
            plan,
            usage24h: 0,
            rateLimit: plan === 'Enterprise' ? '2,500 req/min' : plan === 'Pro' ? '120 req/min' : '60 req/min',
            role: 'Consumer',
            accountStatus: 'Active',
          },
          ...prev,
        ]);
        return;
      }
      const created = await usersApi.create(email, plan.toUpperCase());
      showToast(`Consumer ${created.id} added to ${created.plan} plan`);
      await refreshData();
    },
    [isDemoMode, refreshData, showToast]
  );

  const updateUserStatus = useCallback(
    async (userId: string, accountStatus: string) => {
      if (isDemoMode) return;
      await usersApi.updateStatus(userId, accountStatus);
      showToast(`Updated ${userId} status to ${accountStatus}`);
      await refreshData();
    },
    [isDemoMode, refreshData, showToast]
  );

  const updateUserPlan = useCallback(
    async (userId: string, plan: string) => {
      if (isDemoMode) return;
      await usersApi.updatePlan(userId, plan.toUpperCase());
      showToast(`Updated ${userId} plan to ${plan}`);
      await refreshData();
    },
    [isDemoMode, refreshData, showToast]
  );

  const generateApiKey = useCallback(
    async (name = 'Production Gateway Key', userId = 'user_204', permissions = 'read:orders, write:payments', expiresInDays?: number) => {
      if (isDemoMode) {
        const token = `fg_live_demo_${Math.random().toString(36).slice(2, 12)}`;
        return token;
      }
      const res = await apiKeysApi.create(name, userId, permissions, expiresInDays);
      await refreshData();
      return res.rawSecret;
    },
    [isDemoMode, refreshData]
  );

  const regenerateApiKey = useCallback(
    async (id: string) => {
      if (isDemoMode) return `fg_live_demo_rotated_${Math.random().toString(36).slice(2, 10)}`;
      const res = await apiKeysApi.rotate(id);
      showToast('API key rotated and previous secret invalidated');
      await refreshData();
      return res.rawSecret;
    },
    [isDemoMode, refreshData, showToast]
  );

  const revokeApiKey = useCallback(
    async (id: string) => {
      if (isDemoMode) {
        setApiKeys((prev) => prev.map((k) => (k.id === id ? { ...k, status: 'Revoked' } : k)));
        return;
      }
      await apiKeysApi.revoke(id);
      showToast('API key revoked');
      await refreshData();
    },
    [isDemoMode, refreshData, showToast]
  );

  const loadAuditLogs = useCallback(
    async (category = '', search = '', page = 1) => {
      if (isDemoMode) return;
      try {
        const res = await auditApi.list(category, search, page, 8);
        setAuditLogs(res.items);
        setAuditTotal(res.totalElements);
      } catch {
        setAuditLogs([]);
        setAuditTotal(0);
      }
    },
    [isDemoMode]
  );

  const updateSettings = useCallback(
    async (next: WorkspaceSettings) => {
      if (isDemoMode) {
        setSettings(next);
        showToast('Workspace settings saved (Demo Mode)');
        return;
      }
      const saved = await settingsApi.update(next);
      setSettings(saved);
      showToast('Workspace settings persisted to PostgreSQL');
      await refreshData();
    },
    [isDemoMode, refreshData, showToast]
  );

  const sendGeminiMessage = useCallback(
    async (promptText: string) => {
      const trimmed = promptText.trim();
      if (!trimmed) return;
      const userMsg: ChatMessage = {
        id: `msg-${Date.now()}`,
        role: 'user',
        text: trimmed,
        timestamp: new Date().toISOString().slice(11, 16) + ' UTC',
      };
      const nextHistory = chatMessages
        .filter((m) => m.role === 'user' || m.role === 'assistant')
        .map((m) => ({
          role: m.role === 'user' ? 'user' : 'model',
          text: m.role === 'user' ? m.text || '' : m.structured?.analysis || m.text || '',
        }));
      setChatMessages((prev) => [...prev, userMsg]);

      try {
        const structured = await geminiApi.chat({
          message: trimmed,
          history: nextHistory,
          environment,
          timeRange,
        });
        setChatMessages((prev) => [
          ...prev,
          {
            id: `msg-${Date.now()}-ai`,
            role: 'assistant',
            structured,
            timestamp: new Date().toISOString().slice(11, 16) + ' UTC',
          },
        ]);
      } catch (err) {
        const msg = err instanceof Error ? err.message : 'Unable to reach Gemini Operational Copilot.';
        setChatMessages((prev) => [
          ...prev,
          {
            id: `msg-${Date.now()}-err`,
            role: 'error',
            text: msg,
            timestamp: new Date().toISOString().slice(11, 16) + ' UTC',
          },
        ]);
      }
    },
    [chatMessages, environment, timeRange]
  );

  const applyChatRecommendation = useCallback(
    async (msgId: string, targetPolicyName: string, maxReq: number, burst: number) => {
      const target = policies.find(
        (p) =>
          p.name.toLowerCase().includes(targetPolicyName.toLowerCase()) ||
          targetPolicyName.toLowerCase().includes(p.name.toLowerCase())
      );
      if (target && !isDemoMode) {
        await policiesApi.update(target.id, {
          name: target.name,
          description: target.description,
          endpoint: target.endpoint,
          scopeType: target.scopeType,
          scopeLabel: target.scopeLabel,
          userOrKeyScope: target.userOrKeyScope,
          ipCidr: target.ipCidr,
          planScope: target.planScope,
          algorithm: target.algorithm,
          maxRequests: maxReq,
          timeWindow: target.timeWindow,
          burstCapacity: burst,
          status: 'Active',
          environment: target.environment || environment,
        });
        await refreshData();
      }
      setChatMessages((prev) =>
        prev.map((m) => (m.id === msgId ? { ...m, recommendationApplied: true } : m))
      );
      showToast(`Approved & applied recommendation to ${targetPolicyName}`);
    },
    [environment, isDemoMode, policies, refreshData, showToast]
  );

  return (
    <FlowguardContext.Provider
      value={{
        route,
        navigate,
        isAuthenticated,
        isDemoMode,
        authUser,
        userEmail: authUser?.email || 'guest@flowguard.io',
        login,
        register,
        enterOfflineDemoMode,
        logout,
        loadingData,
        refreshData,
        systemStatus,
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
        overview,
        analyticsReport,
        loadAnalyticsReport,
        policies,
        editingPolicyId,
        savePolicy,
        togglePolicyStatus,
        deletePolicy,
        trafficLogs,
        liveStreamPaused,
        toggleLiveStream,
        simulateTraffic,
        services,
        serviceFailures,
        anomalies,
        recommendations,
        approveRecommendation,
        rejectRecommendation,
        riskConsumers,
        incidents,
        selectedIncidentId,
        setSelectedIncidentId,
        createIncident,
        resolveIncident,
        plans,
        users,
        addUser,
        updateUserStatus,
        updateUserPlan,
        apiKeys,
        generateApiKey,
        regenerateApiKey,
        revokeApiKey,
        auditLogs,
        auditTotal,
        loadAuditLogs,
        addAuditEvent,
        settings,
        updateSettings,
        chatMessages,
        setChatMessages,
        sendGeminiMessage,
        applyChatRecommendation,
      }}
    >
      {children}
    </FlowguardContext.Provider>
  );
}

export function useFlowguard(): FlowguardContextValue {
  const ctx = useContext(FlowguardContext);
  if (!ctx) {
    throw new Error('useFlowguard must be used within FlowguardProvider');
  }
  return ctx;
}
