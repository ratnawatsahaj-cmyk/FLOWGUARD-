/**
 * @license
 * SPDX-License-Identifier: Apache-2.0
 */

import { AppShell } from './components/AppShell';
import { FlowguardProvider, useFlowguard } from './context/FlowguardContext';
import { AiIntelligencePage } from './pages/AiIntelligencePage';
import { AnalyticsPage } from './pages/AnalyticsPage';
import { ApiKeysPage } from './pages/ApiKeysPage';
import { ApiTrafficPage } from './pages/ApiTrafficPage';
import { AuditLogsPage } from './pages/AuditLogsPage';
import { CreatePolicyPage } from './pages/CreatePolicyPage';
import { GeminiAssistantPage } from './pages/GeminiAssistantPage';
import { IncidentDetailsPage } from './pages/IncidentDetailsPage';
import { IncidentsPage } from './pages/IncidentsPage';
import { LoginPage } from './pages/LoginPage';
import { MicroservicesPage } from './pages/MicroservicesPage';
import { OverviewPage } from './pages/OverviewPage';
import { RateLimitingPage } from './pages/RateLimitingPage';
import { SettingsPage } from './pages/SettingsPage';
import { UsersPlansPage } from './pages/UsersPlansPage';

function ActiveScreen() {
  const { route } = useFlowguard();

  if (route === 'login') {
    return <LoginPage />;
  }

  return (
    <AppShell>
      {route === 'overview' && <OverviewPage />}
      {route === 'api-traffic' && <ApiTrafficPage />}
      {route === 'rate-limiting' && <RateLimitingPage />}
      {route === 'create-policy' && <CreatePolicyPage />}
      {route === 'microservices' && <MicroservicesPage />}
      {route === 'ai-intelligence' && <AiIntelligencePage />}
      {route === 'gemini-assistant' && <GeminiAssistantPage />}
      {route === 'incidents' && <IncidentsPage />}
      {route === 'incident-details' && <IncidentDetailsPage />}
      {route === 'analytics' && <AnalyticsPage />}
      {route === 'users-plans' && <UsersPlansPage />}
      {route === 'api-keys' && <ApiKeysPage />}
      {route === 'audit-logs' && <AuditLogsPage />}
      {route === 'settings' && <SettingsPage />}
    </AppShell>
  );
}

export default function App() {
  return (
    <FlowguardProvider>
      <ActiveScreen />
    </FlowguardProvider>
  );
}
