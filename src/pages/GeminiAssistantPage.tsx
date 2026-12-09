import React, { useEffect, useRef, useState } from 'react';
import { useFlowguard } from '../context/FlowguardContext';

const SUGGESTED_PROMPTS = [
  'Why is my Payment API experiencing high latency?',
  'Identify the top suspicious API consumers.',
  'Explain why user_102 was rate limited.',
  'Analyse the latest traffic spike.',
  'Recommend an improved rate-limit configuration.',
  "Summarize today's incidents.",
];

export function GeminiAssistantPage() {
  const { chatMessages, sendGeminiMessage, applyChatRecommendation, systemStatus } = useFlowguard();

  const [input, setInput] = useState('');
  const [loading, setLoading] = useState(false);
  const [activeSession, setActiveSession] = useState<'inc-4821' | 'user-102'>('inc-4821');
  const feedRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    if (feedRef.current) {
      feedRef.current.scrollTop = feedRef.current.scrollHeight;
    }
  }, [chatMessages, loading]);

  const sendMessage = async (promptText: string) => {
    const trimmed = promptText.trim();
    if (!trimmed || loading) return;
    setInput('');
    setLoading(true);
    try {
      await sendGeminiMessage(trimmed);
    } finally {
      setLoading(false);
    }
  };

  const handleFormSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    void sendMessage(input);
  };

  return (
    <>
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-sp-md">
        <div className="flex items-center gap-sp-sm">
          <span className="material-symbols-outlined text-[22px] text-on-secondary-container">auto_awesome</span>
          <div>
            <h1 className="font-headline text-headline-lg text-on-surface">Gemini Operational Copilot</h1>
            <p className="font-body text-body-sm text-on-surface-muted">
              Backend-grounded diagnostics via Gemini function calling (`getTrafficMetrics`, `getIncidentDetails`, `getAnomalyDetails`).
            </p>
          </div>
        </div>
        <span
          className={`px-sp-md py-sp-xs rounded-xs font-mono text-mono-sm whitespace-nowrap shrink-0 ${
            systemStatus?.geminiConfigured
              ? 'bg-success-container text-on-success-container'
              : 'bg-warning-container text-on-warning-container'
          }`}
        >
          {systemStatus?.geminiConfigured
            ? 'Gemini API Key Configured'
            : 'GEMINI_API_KEY Unset (Grounded Fallback)'}
        </span>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-sp-lg items-start">
        <aside className="lg:col-span-4 bg-surface-card border border-border rounded p-sp-lg flex flex-col gap-sp-lg">
          <div>
            <h2 className="font-title text-title-sm text-on-surface mb-sp-sm">Suggested Investigations</h2>
            <div className="flex flex-col gap-sp-xs">
              {SUGGESTED_PROMPTS.map((prompt) => (
                <button
                  key={prompt}
                  type="button"
                  disabled={loading}
                  onClick={() => void sendMessage(prompt)}
                  className="text-left p-sp-sm rounded-sm bg-surface-input border border-border hover:border-secondary font-body text-body-sm text-on-surface transition-colors disabled:opacity-50"
                >
                  {prompt}
                </button>
              ))}
            </div>
          </div>

          <div className="border-t border-border pt-sp-md">
            <h3 className="font-body text-label-sm text-on-surface-muted uppercase mb-sp-sm">Recent Sessions</h3>
            <div className="flex flex-col gap-sp-xs font-body text-body-sm text-on-surface-muted">
              <button
                type="button"
                onClick={() => {
                  setActiveSession('inc-4821');
                  void sendMessage('Summarize INC-4821 root cause and mitigation status.');
                }}
                className={`text-left px-sp-sm py-sp-xs rounded-xs transition-colors ${
                  activeSession === 'inc-4821' ? 'bg-surface-elevated text-on-surface' : 'hover:bg-surface-elevated'
                }`}
              >
                INC-4821 Root Cause Analysis
              </button>
              <button
                type="button"
                onClick={() => {
                  setActiveSession('user-102');
                  void sendMessage('Inspect user_102 burst behavior and risk score.');
                }}
                className={`text-left px-sp-sm py-sp-xs rounded-xs transition-colors ${
                  activeSession === 'user-102' ? 'bg-surface-elevated text-on-surface' : 'hover:bg-surface-elevated'
                }`}
              >
                user_102 Burst Investigation
              </button>
            </div>
          </div>
        </aside>

        <section className="lg:col-span-8 bg-surface-card border border-border rounded flex flex-col h-[640px]">
          <div ref={feedRef} className="flex-1 p-sp-xl flex flex-col gap-sp-lg overflow-y-auto">
            {chatMessages.map((msg) => {
              if (msg.role === 'user') {
                return (
                  <div key={msg.id} className="self-end max-w-xl bg-primary-container border border-primary/30 rounded p-sp-md">
                    <span className="font-body text-body-md text-on-primary-container">{msg.text}</span>
                  </div>
                );
              }

              if (msg.role === 'error') {
                return (
                  <article key={msg.id} className="bg-danger-container/40 border border-danger/50 rounded p-sp-lg flex flex-col gap-sp-xs">
                    <div className="flex items-center gap-sp-xs font-title text-title-sm text-on-danger-container">
                      <span className="material-symbols-outlined text-[18px]">error</span>
                      Gemini Request Error
                    </div>
                    <p className="font-body text-body-sm text-on-surface">{msg.text}</p>
                  </article>
                );
              }

              const st = msg.structured;
              if (!st) return null;

              return (
                <article key={msg.id} className="bg-surface-input border border-border rounded p-sp-lg flex flex-col gap-sp-md">
                  <div className="flex flex-wrap items-center justify-between gap-sp-sm border-b border-border pb-sp-sm">
                    <span className="inline-flex items-center gap-sp-xs font-title text-title-sm text-on-secondary-container">
                      <span className="material-symbols-outlined text-[18px]">auto_awesome</span>
                      {st.geminiLive ? 'Gemini Live Analysis' : 'Backend-Grounded Analysis'}
                    </span>
                    <div className="flex flex-wrap items-center gap-sp-xs font-mono text-mono-sm">
                      {(st.toolsUsed || []).map((tool) => (
                        <span key={tool} className="px-sp-xs py-0.5 rounded-xs bg-success-container text-on-success-container">
                          ✓ {tool}
                        </span>
                      ))}
                    </div>
                  </div>

                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-sp-sm font-mono text-mono-sm">
                    <div className="p-sp-sm rounded-xs bg-surface-card border border-border">
                      <span className="text-primary block mb-sp-xs">[Actual Monitoring Data]</span>
                      <span className="text-on-surface-muted">{st.monitoringData}</span>
                    </div>
                    <div className="p-sp-sm rounded-xs bg-surface-card border border-border">
                      <span className="text-warning block mb-sp-xs">[Retrieved System Info]</span>
                      <span className="text-on-surface-muted">{st.systemInfo}</span>
                    </div>
                  </div>

                  <p className="font-body text-body-sm text-on-surface">
                    <strong>Analysis:</strong> {st.analysis}
                  </p>

                  {st.recommendation && (
                    <div className="p-sp-md rounded-sm bg-secondary-container/40 border border-secondary/40 flex flex-col sm:flex-row sm:items-center justify-between gap-sp-md">
                      <div>
                        <span className="font-body text-label-sm text-on-secondary-container uppercase block">
                          {st.recommendation.title || 'AI Recommendation (Requires Approval)'}
                        </span>
                        <span className="font-body text-body-sm text-on-surface">{st.recommendation.description}</span>
                      </div>
                      <button
                        type="button"
                        disabled={msg.recommendationApplied}
                        onClick={() =>
                          void applyChatRecommendation(
                            msg.id,
                            st.recommendation!.targetPolicyName,
                            st.recommendation!.suggestedMaxRequests,
                            st.recommendation!.suggestedBurst
                          )
                        }
                        className={`px-sp-md py-sp-xs rounded-sm font-body text-label-lg shrink-0 whitespace-nowrap ${
                          msg.recommendationApplied
                            ? 'bg-success-container text-on-success-container cursor-default'
                            : 'bg-primary-action text-on-primary-action hover:bg-primary'
                        }`}
                      >
                        {msg.recommendationApplied ? 'Approved & Applied' : 'Approve Change'}
                      </button>
                    </div>
                  )}
                </article>
              );
            })}

            {loading && (
              <div className="bg-surface-input border border-border rounded p-sp-lg flex items-center gap-sp-sm text-on-secondary-container font-body text-body-sm">
                <span className="material-symbols-outlined text-[18px] animate-spin">progress_activity</span>
                Invoking backend telemetry tools and synthesizing analysis...
              </div>
            )}
          </div>

          <form onSubmit={handleFormSubmit} className="p-sp-md border-t border-border flex items-center gap-sp-sm bg-surface-sidebar rounded-b">
            <input
              type="text"
              value={input}
              onChange={(e) => setInput(e.target.value)}
              disabled={loading}
              placeholder="Ask Gemini about latency, rate limits, users, or incidents..."
              className="flex-1 px-sp-md py-sp-sm rounded-sm bg-surface-input border border-border text-on-surface font-body text-body-md focus:border-secondary focus:outline-none"
            />
            <button
              type="submit"
              disabled={loading || !input.trim()}
              className="px-sp-lg py-sp-sm rounded-sm bg-primary-action text-on-primary-action font-body text-label-lg hover:bg-primary disabled:opacity-50"
            >
              Send
            </button>
          </form>
        </section>
      </div>
    </>
  );
}
