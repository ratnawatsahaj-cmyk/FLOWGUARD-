import 'dotenv/config';
import express from 'express';
import path from 'path';
import { fileURLToPath } from 'url';
import { GoogleGenAI, Type } from '@google/genai';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

const PORT = Number(process.env.PORT) || 3000;

interface ChatRequestBody {
  message?: string;
  history?: Array<{ role: 'user' | 'model'; text: string }>;
  context?: {
    environment?: string;
    timeRange?: string;
    activeIncidents?: Array<{
      id: string;
      title: string;
      severity: string;
      status: string;
      service: string;
      summary: string;
    }>;
    policies?: Array<{
      id: string;
      name: string;
      endpoint: string;
      algorithm: string;
      maxRequests: number;
      window: string;
      burst: number;
      utilization: number;
      status: string;
    }>;
    riskConsumers?: Array<{
      userId: string;
      riskScore: number;
      anomalyType: string;
      frequency: string;
    }>;
    services?: Array<{
      name: string;
      status: string;
      cpu: number;
      memory: number;
      rps: number;
      latencyMs: number;
      errorRate: string;
    }>;
  };
}

function getGeminiClient(): GoogleGenAI {
  const apiKey = process.env.GEMINI_API_KEY;
  if (!apiKey) {
    throw new Error('GEMINI_API_KEY is not configured. Please add it in Settings > Secrets.');
  }
  return new GoogleGenAI({
    apiKey,
    httpOptions: {
      headers: {
        'User-Agent': 'aistudio-build',
      },
    },
  });
}

async function startServer() {
  const app = express();
  app.use(express.json({ limit: '1mb' }));

  app.get('/api/health', (_req, res) => {
    res.json({ status: 'ok', service: 'flowguard-control-plane' });
  });

  app.post('/api/gemini/chat', async (req, res) => {
    try {
      const { message, history = [], context = {} } = (req.body || {}) as ChatRequestBody;
      if (!message || !message.trim()) {
        res.status(400).json({ error: 'Prompt message is required.' });
        return;
      }

      const ai = getGeminiClient();

      const systemInstruction = `You are FLOWGUARD Operational Copilot, an SRE and API gateway diagnostics assistant.
Analyze the user's question using ONLY the live telemetry context provided below.
Be concise, technical, and accurate. Always ground monitoringData and systemInfo in the exact numbers, endpoints, user IDs, incidents, and policies from the context.
If the user asks about a problem that can be mitigated by adjusting a rate-limit policy, include an actionable recommendation object (human-in-the-loop: never auto-applied). If no policy change is needed, set recommendation to null.

LIVE CONTROL PLANE CONTEXT:
${JSON.stringify(context, null, 2)}`;

      const historyText = history
        .slice(-6)
        .map((h) => `${h.role === 'user' ? 'SRE' : 'Copilot'}: ${h.text}`)
        .join('\n');

      const prompt = historyText
        ? `Previous conversation:\n${historyText}\n\nCurrent SRE Question: ${message.trim()}`
        : message.trim();

      const response = await ai.models.generateContent({
        model: 'gemini-4-hydrogen',
        contents: prompt,
        config: {
          systemInstruction,
          responseMimeType: 'application/json',
          responseSchema: {
            type: Type.OBJECT,
            properties: {
              toolsUsed: {
                type: Type.ARRAY,
                items: { type: Type.STRING },
                description: 'Names of telemetry tools consulted, e.g. query_metrics, fetch_incidents, inspect_policies, check_risk_scores.',
              },
              monitoringData: {
                type: Type.STRING,
                description: 'Concise factual metrics excerpt from the telemetry context (1-2 sentences).',
              },
              systemInfo: {
                type: Type.STRING,
                description: 'Concise retrieved system state, user/IP burst details, or service health excerpt (1-2 sentences).',
              },
              analysis: {
                type: Type.STRING,
                description: 'Clear root-cause or operational analysis answering the SRE question (2-3 sentences).',
              },
              recommendation: {
                type: Type.OBJECT,
                nullable: true,
                description: 'Optional human-approved rate-limit policy adjustment proposal, or null if none needed.',
                properties: {
                  title: { type: Type.STRING },
                  description: { type: Type.STRING },
                  targetPolicyName: { type: Type.STRING },
                  suggestedMaxRequests: { type: Type.INTEGER },
                  suggestedBurst: { type: Type.INTEGER },
                },
              },
            },
            required: ['toolsUsed', 'monitoringData', 'systemInfo', 'analysis'],
          },
        },
      });

      const rawText = (response.text ?? '{}').trim();
      const parsed = JSON.parse(rawText);
      res.json(parsed);
    } catch (err: unknown) {
      const errorObj = err as { status?: number; message?: string };
      const status = typeof errorObj?.status === 'number' && errorObj.status >= 400 ? errorObj.status : 500;
      const errMsg = errorObj?.message || 'Failed to query Gemini Operational Copilot.';
      res.status(status).json({ error: errMsg });
    }
  });

  if (process.env.NODE_ENV !== 'production') {
    const { createServer } = await import('vite');
    const vite = await createServer({
      server: {
        middlewareMode: true,
        hmr: process.env.DISABLE_HMR !== 'true',
      },
      appType: 'spa',
    });
    app.use(vite.middlewares);
  } else {
    const distPath = path.resolve(__dirname, 'dist');
    app.use(express.static(distPath));
    app.get('*', (_req, res) => {
      res.sendFile(path.join(distPath, 'index.html'));
    });
  }

  app.listen(PORT, '0.0.0.0', () => {
    console.log(`FLOWGUARD server listening on http://0.0.0.0:${PORT}`);
  });
}

startServer().catch((err) => {
  console.error('Failed to start FLOWGUARD server:', err);
  process.exit(1);
});
