export type RouteId =
  | 'login'
  | 'overview'
  | 'api-traffic'
  | 'rate-limiting'
  | 'create-policy'
  | 'microservices'
  | 'ai-intelligence'
  | 'gemini-assistant'
  | 'incidents'
  | 'incident-details'
  | 'analytics'
  | 'users-plans'
  | 'api-keys'
  | 'audit-logs'
  | 'settings';

export type EnvironmentType = 'Production' | 'Staging' | 'Development';
export type TimeWindow = 'Last 24h' | 'Last 1h' | 'Last 15m' | 'Last 7d';

export type PolicyAlgorithm = 'Token Bucket' | 'Sliding Window' | 'Leaky Bucket' | 'Fixed Window';
export type PolicyScope = 'endpoint' | 'user' | 'ip' | 'plan';

export interface AuthUser {
  userCode: string;
  email: string;
  fullName: string;
  role: 'ADMIN' | 'USER' | string;
  plan: string;
  accountStatus: string;
}

export interface RateLimitPolicy {
  id: string;
  name: string;
  description: string;
  endpoint: string;
  scopeType: PolicyScope;
  scopeLabel: string;
  userOrKeyScope: string;
  ipCidr: string;
  planScope: string;
  algorithm: PolicyAlgorithm;
  maxRequests: number;
  timeWindow: '1 minute' | '1 second' | '1 hour';
  windowSeconds?: number;
  burstCapacity: number;
  utilization: number;
  blocked24h: number;
  status: 'Active' | 'Shadow' | 'Paused';
  environment?: string;
}

export interface TrafficLog {
  id: string;
  correlationId?: string;
  timestamp: string;
  method: 'GET' | 'POST' | 'PUT' | 'DELETE' | string;
  endpoint: string;
  userId: string;
  apiKeyPrefix: string;
  statusCode: number;
  statusText: string;
  latencyMs: number;
  decision?: string;
  ip: string;
  region: string;
  simulated?: boolean;
}

export interface ChartPoint {
  time: string;
  allowedCount: number;
  blockedCount: number;
  allowedRps: number;
  blockedRps: number;
}

export interface EndpointShare {
  endpoint: string;
  totalRequests: number;
  blockedRequests: number;
  sharePercent: number;
  avgLatencyMs: number;
}

export interface TopConsumer {
  userId: string;
  plan: string;
  totalRequests: number;
  blockedRequests: number;
}

export interface OverviewMetrics {
  environment: string;
  timeRange: string;
  totalRequests: number;
  allowedRequests: number;
  blockedRequests: number;
  requestsPerSecond: number;
  avgLatencyMs: number;
  p50LatencyMs: number;
  p95LatencyMs: number;
  p99LatencyMs: number;
  successRatePercent: number;
  errorRatePercent: number;
  blockedRatePercent: number;
  activeUsers: number;
  activeApiKeys: number;
  activeIncidents: number;
  series: ChartPoint[];
  endpointDistribution: EndpointShare[];
  topConsumers: TopConsumer[];
  status2xxCount: number;
  status4xxCount: number;
  status5xxCount: number;
}

export interface AnalyticsReport {
  range: string;
  totalVolume: number;
  blockedCount: number;
  blockedRatioPercent: number;
  medianLatencyMs: number;
  growthPercent: number;
  bars: Array<{ label: string; totalRequests: number; blockedRequests: number }>;
  planUsage: Array<{ plan: string; requests: number; sharePercent: number }>;
}

export interface SimulateTrafficResponse {
  totalSent: number;
  allowedCount: number;
  blockedCount: number;
  errorCount: number;
  avgLatencyMs: number;
  endpoint: string;
  limiterMode: string;
  anomaliesEvaluated: boolean;
}

export interface MicroserviceNode {
  id: string;
  name: string;
  slug: string;
  status: 'Healthy' | 'Degraded' | 'Critical';
  cpu: number;
  memory: number;
  rps: number;
  latencyMs: number;
  errorRate: string;
  pods: number;
}

export interface ServiceFailure {
  id: string;
  service: string;
  type: string;
  detail: string;
  timeUtc: string;
  severity: 'warning' | 'danger';
}

export interface AnomalyItem {
  id: string;
  anomalyType: string;
  severity: string;
  affectedEndpoint: string;
  affectedUser: string;
  riskScore: number;
  observedValue: number;
  baselineMean: number;
  baselineStdDev: number;
  zScore: number;
  evidence: string;
  recommendedAction: string;
  detectedAt: string;
}

export interface AiRecommendation {
  id: string;
  title: string;
  confidence: number;
  expectedImpact: string;
  problem: string;
  suggestedConfig: string;
  targetPolicyId: string;
  suggestedMaxRequests: number;
  suggestedBurst: number;
  status: 'Pending Approval' | 'Approved' | 'Rejected';
}

export interface RiskConsumer {
  userId: string;
  riskScore: number;
  anomalyType: string;
  frequency: string;
  recommendedAction: string;
  severity: 'danger' | 'warning' | 'success';
}

export interface IncidentTimelineEvent {
  timeUtc: string;
  tone: 'danger' | 'warning' | 'primary' | 'success';
  message: string;
}

export interface IncidentItem {
  id: string;
  title: string;
  shortTitle: string;
  severity: 'Critical' | 'High' | 'Medium';
  status: 'Active' | 'Resolved';
  statusDetail: string;
  service: string;
  affectedServices: string;
  detectedAt: string;
  detectedTimeShort: string;
  endpoint: string;
  description: string;
  aiSummary: string;
  rootCause: string;
  remediationSteps: string[];
  targetPolicyId?: string;
  timeline: IncidentTimelineEvent[];
}

export interface SubscriptionPlan {
  code: string;
  name: string;
  maxRequestsPerMinute: number;
  burstCapacity: number;
  monthlyQuota: number;
  priceMonthlyUsd: number;
  description: string;
}

export interface ConsumerUser {
  id: string;
  email: string;
  fullName?: string;
  plan: 'Free' | 'Pro' | 'Enterprise' | string;
  usage24h: number;
  rateLimit: string;
  role: string;
  accountStatus: 'Throttled' | 'Active' | 'Suspended' | string;
}

export interface ApiKeyItem {
  id: string;
  name: string;
  maskedPrefix: string;
  associatedUser: string;
  createdAt: string;
  lastUsed: string;
  permissions: string;
  usage24h: number;
  status: 'Active' | 'Revoked' | 'Expired';
  expiresAt?: string | null;
}

export interface AuditLogEvent {
  id: string;
  timestamp: string;
  actor: string;
  action: string;
  category: 'Policy' | 'API Key' | 'AI' | 'Incident' | 'Auth' | 'User' | 'Settings' | string;
  resource: string;
  ipAddress: string;
  status: 'Success' | 'Failed';
}

export interface GeminiStructuredResponse {
  toolsUsed: string[];
  monitoringData: string;
  systemInfo: string;
  analysis: string;
  geminiLive?: boolean;
  recommendation?: {
    title: string;
    description: string;
    targetPolicyName: string;
    suggestedMaxRequests: number;
    suggestedBurst: number;
  } | null;
}

export interface ChatMessage {
  id: string;
  role: 'user' | 'assistant' | 'error';
  text?: string;
  structured?: GeminiStructuredResponse;
  recommendationApplied?: boolean;
  timestamp: string;
}

export interface WorkspaceSettings {
  platformName: string;
  timezone: string;
  orgSlug: string;
  enforceHardwareMfa: boolean;
  maskSecrets: boolean;
  pagerDutyWebhook: boolean;
  slackAlerts: boolean;
  redisSyncIntervalMs: number;
  requireAdminApprovalForAi: boolean;
  anomalySensitivity: number;
}

export interface SystemStatus {
  status: string;
  activeProfile: string;
  databaseUp: boolean;
  redisUp: boolean;
  kafkaEnabled: boolean;
  kafkaUp: boolean;
  geminiConfigured: boolean;
  limiterMode: string;
  eventPipelineMode: string;
  demoModeEnabled: boolean;
}
