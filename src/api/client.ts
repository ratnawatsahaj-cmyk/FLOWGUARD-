import {
  AiRecommendation,
  AnalyticsReport,
  AnomalyItem,
  ApiKeyItem,
  AuditLogEvent,
  AuthUser,
  ConsumerUser,
  GeminiStructuredResponse,
  IncidentItem,
  MicroserviceNode,
  OverviewMetrics,
  RateLimitPolicy,
  RiskConsumer,
  ServiceFailure,
  SimulateTrafficResponse,
  SubscriptionPlan,
  SystemStatus,
  TrafficLog,
  WorkspaceSettings,
} from '../types/flowguard';

const TOKEN_STORAGE_KEY = 'flowguard_tokens_v1';
const API_BASE = (import.meta.env.VITE_API_BASE_URL || '').replace(/\/+$/, '');

function apiUrl(path: string): string {
  return API_BASE ? `${API_BASE}${path}` : path;
}

interface StoredAuth {
  accessToken: string;
  refreshToken: string;
  user: AuthUser;
}

export class ApiError extends Error {
  status: number;
  correlationId?: string;

  constructor(message: string, status: number, correlationId?: string) {
    super(message);
    this.status = status;
    this.correlationId = correlationId;
  }
}

export function getStoredAuth(): StoredAuth | null {
  try {
    const raw = localStorage.getItem(TOKEN_STORAGE_KEY);
    if (!raw) return null;
    return JSON.parse(raw) as StoredAuth;
  } catch {
    return null;
  }
}

export function setStoredAuth(auth: StoredAuth | null): void {
  if (!auth) {
    localStorage.removeItem(TOKEN_STORAGE_KEY);
    return;
  }
  localStorage.setItem(TOKEN_STORAGE_KEY, JSON.stringify(auth));
}

let refreshPromise: Promise<string | null> | null = null;

async function tryRefreshToken(): Promise<string | null> {
  if (refreshPromise) return refreshPromise;
  const current = getStoredAuth();
  if (!current?.refreshToken) return null;

  refreshPromise = (async () => {
    try {
      const res = await fetch(apiUrl('/api/v1/auth/refresh'), {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ refreshToken: current.refreshToken }),
      });
      if (!res.ok) {
        setStoredAuth(null);
        return null;
      }
      const txt = await res.text();
      if (!txt) return null;
      const data = JSON.parse(txt);
      setStoredAuth({
        accessToken: data.accessToken,
        refreshToken: data.refreshToken,
        user: data.user,
      });
      return data.accessToken as string;
    } catch {
      return null;
    } finally {
      refreshPromise = null;
    }
  })();

  return refreshPromise;
}

async function request<T>(path: string, init: RequestInit = {}, retryOnAuth = true): Promise<T> {
  const stored = getStoredAuth();
  const headers = new Headers(init.headers || {});
  if (!headers.has('Content-Type') && init.body) {
    headers.set('Content-Type', 'application/json');
  }
  if (stored?.accessToken && !headers.has('Authorization')) {
    headers.set('Authorization', `Bearer ${stored.accessToken}`);
  }

  const res = await fetch(apiUrl(path), { ...init, headers });

  if (res.status === 401 && retryOnAuth && stored?.refreshToken) {
    const refreshed = await tryRefreshToken();
    if (refreshed) {
      headers.set('Authorization', `Bearer ${refreshed}`);
      return request<T>(path, { ...init, headers }, false);
    }
  }

  if (res.status === 204) {
    return undefined as T;
  }

  const text = await res.text();
  let data: Record<string, any> | null = null;
  if (text) {
    try {
      data = JSON.parse(text);
    } catch {
      const snippet = text.replace(/\s+/g, ' ').trim().slice(0, 140);
      const hint = !API_BASE && res.status === 404
        ? ' Configure VITE_API_BASE_URL to point to your deployed Render backend URL.'
        : '';
      throw new ApiError(
        `Server returned non-JSON response (${res.status}): ${snippet || res.statusText}.${hint}`,
        res.status
      );
    }
  }

  if (!res.ok) {
    const msg = data?.message || data?.error || `Request failed (${res.status})`;
    throw new ApiError(msg, res.status, data?.correlationId);
  }
  return data as T;
}

export const authApi = {
  login: (email: string, password: string) =>
    request<{ accessToken: string; refreshToken: string; expiresInMs: number; user: AuthUser }>(
      '/api/v1/auth/login',
      { method: 'POST', body: JSON.stringify({ email, password }) },
      false
    ),
  register: (email: string, fullName: string, password: string, planCode = 'FREE') =>
    request<{ accessToken: string; refreshToken: string; expiresInMs: number; user: AuthUser }>(
      '/api/v1/auth/register',
      { method: 'POST', body: JSON.stringify({ email, fullName, password, planCode }) },
      false
    ),
  logout: (refreshToken?: string) =>
    request<{ status: string }>('/api/v1/auth/logout', {
      method: 'POST',
      body: JSON.stringify({ refreshToken: refreshToken || null }),
    }),
  me: () => request<AuthUser>('/api/v1/auth/me'),
  demoConfig: () =>
    request<{ demoEnabled: boolean; adminEmail?: string; userEmail?: string }>('/api/v1/auth/demo-config', {}, false),
};

export const systemApi = {
  status: () => request<SystemStatus>('/api/v1/system/status', {}, false),
};

export const policiesApi = {
  list: (environment?: string) =>
    request<RateLimitPolicy[]>(
      `/api/v1/policies${environment ? `?environment=${encodeURIComponent(environment)}` : ''}`
    ),
  create: (payload: Record<string, unknown>) =>
    request<RateLimitPolicy>('/api/v1/policies', { method: 'POST', body: JSON.stringify(payload) }),
  update: (id: string, payload: Record<string, unknown>) =>
    request<RateLimitPolicy>(`/api/v1/policies/${encodeURIComponent(id)}`, {
      method: 'PUT',
      body: JSON.stringify(payload),
    }),
  toggle: (id: string) =>
    request<RateLimitPolicy>(`/api/v1/policies/${encodeURIComponent(id)}/toggle`, { method: 'PATCH' }),
  remove: (id: string) =>
    request<void>(`/api/v1/policies/${encodeURIComponent(id)}`, { method: 'DELETE' }),
};

export const usersApi = {
  list: () => request<ConsumerUser[]>('/api/v1/users'),
  listPlans: () => request<SubscriptionPlan[]>('/api/v1/plans'),
  create: (email: string, plan: string, fullName?: string) =>
    request<ConsumerUser>('/api/v1/users', {
      method: 'POST',
      body: JSON.stringify({ email, plan, fullName }),
    }),
  updateStatus: (userCode: string, accountStatus: string) =>
    request<ConsumerUser>(`/api/v1/users/${encodeURIComponent(userCode)}/status`, {
      method: 'PATCH',
      body: JSON.stringify({ accountStatus }),
    }),
  updatePlan: (userCode: string, plan: string) =>
    request<ConsumerUser>(`/api/v1/users/${encodeURIComponent(userCode)}/plan`, {
      method: 'PATCH',
      body: JSON.stringify({ plan }),
    }),
};

export const apiKeysApi = {
  list: () => request<ApiKeyItem[]>('/api/v1/api-keys'),
  create: (name: string, userId?: string, permissions?: string, expiresInDays?: number) =>
    request<{ key: ApiKeyItem; rawSecret: string }>('/api/v1/api-keys', {
      method: 'POST',
      body: JSON.stringify({ name, userId, permissions, expiresInDays }),
    }),
  rotate: (id: string) =>
    request<{ key: ApiKeyItem; rawSecret: string }>(`/api/v1/api-keys/${encodeURIComponent(id)}/rotate`, {
      method: 'POST',
    }),
  revoke: (id: string) =>
    request<ApiKeyItem>(`/api/v1/api-keys/${encodeURIComponent(id)}/revoke`, { method: 'POST' }),
};

export const trafficApi = {
  logs: (environment: string, limit = 60) =>
    request<TrafficLog[]>(
      `/api/v1/traffic/logs?environment=${encodeURIComponent(environment)}&limit=${limit}`
    ),
  simulate: (payload: { endpoint: string; count: number; userId: string; apiKey?: string; burstSpike: boolean }) =>
    request<SimulateTrafficResponse>('/api/v1/traffic/simulate', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),
};

export const analyticsApi = {
  overview: (environment: string, timeRange: string) =>
    request<OverviewMetrics>(
      `/api/v1/analytics/overview?environment=${encodeURIComponent(environment)}&timeRange=${encodeURIComponent(timeRange)}`
    ),
  reports: (environment: string, range: string) =>
    request<AnalyticsReport>(
      `/api/v1/analytics/reports?environment=${encodeURIComponent(environment)}&range=${encodeURIComponent(range)}`
    ),
  exportCsvUrl: (environment: string, range: string) =>
    apiUrl(`/api/v1/analytics/reports/export?environment=${encodeURIComponent(environment)}&range=${encodeURIComponent(range)}`),
};

export const servicesApi = {
  list: () => request<MicroserviceNode[]>('/api/v1/services'),
  failures: () => request<ServiceFailure[]>('/api/v1/services/failures'),
};

export const intelligenceApi = {
  anomalies: () => request<AnomalyItem[]>('/api/v1/intelligence/anomalies'),
  riskConsumers: () => request<RiskConsumer[]>('/api/v1/intelligence/risk-consumers'),
  recommendations: () => request<AiRecommendation[]>('/api/v1/intelligence/recommendations'),
  approve: (id: string) =>
    request<AiRecommendation>(`/api/v1/intelligence/recommendations/${encodeURIComponent(id)}/approve`, {
      method: 'POST',
    }),
  reject: (id: string) =>
    request<AiRecommendation>(`/api/v1/intelligence/recommendations/${encodeURIComponent(id)}/reject`, {
      method: 'POST',
    }),
};

export const incidentsApi = {
  list: () => request<IncidentItem[]>('/api/v1/incidents'),
  get: (id: string) => request<IncidentItem>(`/api/v1/incidents/${encodeURIComponent(id)}`),
  create: (payload: {
    title: string;
    severity: string;
    service: string;
    endpoint: string;
    description: string;
    rootCause?: string;
    targetPolicyId?: string;
  }) =>
    request<IncidentItem>('/api/v1/incidents', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),
  updateStatus: (id: string, status: string, note?: string) =>
    request<IncidentItem>(`/api/v1/incidents/${encodeURIComponent(id)}/status`, {
      method: 'PATCH',
      body: JSON.stringify({ status, note }),
    }),
};

export const geminiApi = {
  chat: (payload: {
    message: string;
    history: Array<{ role: string; text: string }>;
    environment: string;
    timeRange: string;
  }) =>
    request<GeminiStructuredResponse>('/api/v1/gemini/chat', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),
};

export const auditApi = {
  list: (category?: string, search?: string, page = 1, size = 8) => {
    const params = new URLSearchParams();
    if (category) params.set('category', category);
    if (search) params.set('search', search);
    params.set('page', String(page));
    params.set('size', String(size));
    return request<{ items: AuditLogEvent[]; totalElements: number; page: number; totalPages: number }>(
      `/api/v1/audit-logs?${params.toString()}`
    );
  },
};

export const settingsApi = {
  get: () => request<WorkspaceSettings>('/api/v1/settings'),
  update: (payload: WorkspaceSettings) =>
    request<WorkspaceSettings>('/api/v1/settings', {
      method: 'PUT',
      body: JSON.stringify(payload),
    }),
};
