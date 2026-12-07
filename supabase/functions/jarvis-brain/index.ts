// Supabase Edge Function: jarvis-brain
// Unified Multi-Brain Router for J.A.R.V.I.S. (All 6 Brains)
// Uses Supabase Edge Secrets ONLY (never exposed to Android client):
//   1. GROQ_API_KEY       - Fast conversation, classification, low-latency Q&A
//   2. OPENROUTER_API_KEY - Deep reasoning, coding, math, engineering, planning (+ free/paid fallbacks)
//   3. COHERE_API_KEY     - Semantic reranking, embeddings & resilient chat fallback
//   4. TAVILY_API_KEY     - Web research, source discovery & URL content extraction
//   5. SERPER_API_KEY     - Google Search & News discovery
//   6. GEMINI_API_KEY     - Optional Gemini REST brain in Edge (primary Gemini also runs via Firebase AI Logic)
//   + Optional OPENAI_API_KEY secondary fallback
//
// Accepts BOTH payload schemas so existing and upgraded Android clients never 400/500:
//   Schema A (chat/message): { message, systemPrompt?, history?, messages?, provider?, mode?, search?, temperature? }
//   Schema B (structured action): { action: "health"|"chat"|"tavily_search"|"tavily_extract"|"serper_search"|"cohere_rerank"|"cohere_embed", ... }

import { serve } from "https://deno.land/std@0.224.0/http/server.ts";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type, x-jarvis-provider, x-jarvis-brain",
  "Access-Control-Allow-Methods": "POST, GET, OPTIONS",
};

type BrainName = "groq" | "openrouter" | "tavily" | "serper" | "cohere" | "gemini" | "openai";

const GROQ_MODELS = [
  "llama-3.3-70b-versatile",
  "llama-3.1-8b-instant",
];

const OPENROUTER_FALLBACK_MODELS = [
  "openrouter/free",
  "meta-llama/llama-3.3-70b-instruct:free",
  "deepseek/deepseek-chat-v3-0324:free",
  "openai/gpt-4o-mini",
  "meta-llama/llama-3.3-70b-instruct",
];

const COHERE_CHAT_MODELS = [
  "command-a-03-2025",
  "command-r-plus-08-2024",
  "command-r-08-2024",
];

interface ChatMsg {
  role: "system" | "user" | "assistant";
  content: string;
}

function jsonResponse(payload: unknown, status = 200) {
  return new Response(JSON.stringify(payload), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json" },
  });
}

function getSecretStatus(): Record<BrainName, boolean> {
  return {
    groq: Boolean(Deno.env.get("GROQ_API_KEY")?.trim()),
    openrouter: Boolean(Deno.env.get("OPENROUTER_API_KEY")?.trim()),
    tavily: Boolean(Deno.env.get("TAVILY_API_KEY")?.trim()),
    serper: Boolean(Deno.env.get("SERPER_API_KEY")?.trim()),
    cohere: Boolean(Deno.env.get("COHERE_API_KEY")?.trim()),
    gemini: Boolean(Deno.env.get("GEMINI_API_KEY")?.trim()),
    openai: Boolean(Deno.env.get("OPENAI_API_KEY")?.trim()),
  };
}

function availableProviderList(secrets: Record<BrainName, boolean>): string[] {
  const out: string[] = [];
  if (secrets.groq) out.push("Groq");
  if (secrets.openrouter) out.push("OpenRouter");
  if (secrets.cohere) out.push("Cohere");
  if (secrets.gemini) out.push("Gemini");
  if (secrets.openai) out.push("OpenAI");
  if (secrets.tavily) out.push("Tavily");
  if (secrets.serper) out.push("Serper");
  return out;
}

function normalizeMessages(body: Record<string, unknown>): ChatMsg[] {
  const out: ChatMsg[] = [];
  const sys = typeof body.systemPrompt === "string" ? body.systemPrompt.trim()
    : typeof body.system === "string" ? body.system.trim()
    : "";

  if (Array.isArray(body.messages) && body.messages.length > 0) {
    for (const raw of body.messages) {
      if (!raw || typeof raw !== "object") continue;
      const obj = raw as Record<string, unknown>;
      const roleRaw = String(obj.role || "user").toLowerCase();
      const role: ChatMsg["role"] = roleRaw === "system" ? "system"
        : roleRaw === "assistant" || roleRaw === "model" ? "assistant"
        : "user";
      const content = String(obj.content || "").trim();
      if (content) out.push({ role, content });
    }
  } else {
    if (sys) out.push({ role: "system", content: sys });
    const hist = Array.isArray(body.history) ? body.history
      : Array.isArray(body.conversation_history) ? body.conversation_history
      : [];
    for (const raw of hist) {
      if (!raw || typeof raw !== "object") continue;
      const obj = raw as Record<string, unknown>;
      const roleRaw = String(obj.role || "user").toLowerCase();
      const role: ChatMsg["role"] = roleRaw === "assistant" || roleRaw === "model" ? "assistant" : "user";
      const content = String(obj.content || "").trim();
      if (content) out.push({ role, content });
    }
  }

  const topMessage = typeof body.message === "string" ? body.message.trim() : "";
  if (topMessage) {
    const hasMatchingTail = out.length > 0 && out[out.length - 1].role === "user" && out[out.length - 1].content === topMessage;
    if (!hasMatchingTail) {
      out.push({ role: "user", content: topMessage });
    }
  }
  return out;
}

async function fetchWithTimeout(url: string, init: RequestInit, timeoutMs = 15000): Promise<Response> {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  try {
    return await fetch(url, { ...init, signal: controller.signal });
  } finally {
    clearTimeout(timer);
  }
}

async function callGroq(messages: ChatMsg[], temperature: number, requestedModel?: string) {
  const key = Deno.env.get("GROQ_API_KEY")?.trim();
  if (!key) throw new Error("GROQ_API_KEY not configured");

  const models = requestedModel
    ? [requestedModel, ...GROQ_MODELS.filter((m) => m !== requestedModel)]
    : GROQ_MODELS;

  let lastErr = "Groq unavailable";
  for (const modelId of models) {
    const resp = await fetchWithTimeout("https://api.groq.com/openai/v1/chat/completions", {
      method: "POST",
      headers: {
        "Authorization": `Bearer ${key}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        model: modelId,
        messages,
        temperature,
        stream: false,
      }),
    });
    const data = await resp.json();
    const reply = data?.choices?.[0]?.message?.content?.trim();
    if (resp.ok && reply) {
      return {
        ...data,
        success: true,
        reply,
        provider: "groq",
        primary_provider: "Groq",
        providers_used: ["Groq"],
        model: data.model || modelId,
      };
    }
    lastErr = data?.error?.message || `Groq HTTP ${resp.status}`;
  }
  throw new Error(lastErr);
}

async function callOpenRouter(messages: ChatMsg[], temperature: number, requestedModel?: string) {
  const key = Deno.env.get("OPENROUTER_API_KEY")?.trim();
  if (!key) throw new Error("OPENROUTER_API_KEY not configured");

  const models = requestedModel
    ? [requestedModel, ...OPENROUTER_FALLBACK_MODELS.filter((m) => m !== requestedModel)]
    : OPENROUTER_FALLBACK_MODELS;

  let lastErr = "OpenRouter unavailable";
  for (const modelId of models) {
    try {
      const resp = await fetchWithTimeout("https://openrouter.ai/api/v1/chat/completions", {
        method: "POST",
        headers: {
          "Authorization": `Bearer ${key}`,
          "Content-Type": "application/json",
          "X-Title": "J.A.R.V.I.S. Multi-Brain Orchestrator",
        },
        body: JSON.stringify({
          model: modelId,
          messages,
          temperature,
          stream: false,
        }),
      });
      const data = await resp.json();
      const reply = data?.choices?.[0]?.message?.content?.trim();
      if (resp.ok && reply) {
        return {
          ...data,
          success: true,
          reply,
          provider: "openrouter",
          primary_provider: "OpenRouter",
          providers_used: ["OpenRouter"],
          model: data.model || modelId,
        };
      }
      lastErr = data?.error?.message || `OpenRouter HTTP ${resp.status}`;
    } catch (err) {
      lastErr = err instanceof Error ? err.message : String(err);
    }
  }
  throw new Error(lastErr);
}

async function callCohereChat(messages: ChatMsg[], temperature: number, requestedModel?: string) {
  const key = Deno.env.get("COHERE_API_KEY")?.trim();
  if (!key) throw new Error("COHERE_API_KEY not configured");

  const cohereMessages = messages.map((m) => ({ role: m.role, content: m.content }));
  const models = requestedModel
    ? [requestedModel, ...COHERE_CHAT_MODELS.filter((m) => m !== requestedModel)]
    : COHERE_CHAT_MODELS;

  let lastErr = "Cohere unavailable";
  for (const modelId of models) {
    const resp = await fetchWithTimeout("https://api.cohere.com/v2/chat", {
      method: "POST",
      headers: {
        "Authorization": `Bearer ${key}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        model: modelId,
        messages: cohereMessages,
        temperature,
      }),
    });
    const data = await resp.json();
    const textParts = data?.message?.content;
    const reply = Array.isArray(textParts)
      ? textParts.map((p: Record<string, unknown>) => String(p?.text || "")).join("").trim()
      : String(data?.text || "").trim();
    if (resp.ok && reply) {
      return {
        success: true,
        reply,
        provider: "cohere",
        primary_provider: "Cohere",
        providers_used: ["Cohere"],
        model: modelId,
        choices: [{ message: { role: "assistant", content: reply } }],
      };
    }
    lastErr = data?.message || `Cohere HTTP ${resp.status}`;
  }
  throw new Error(lastErr);
}

async function callGeminiEdge(messages: ChatMsg[], temperature: number, requestedModel?: string) {
  const key = Deno.env.get("GEMINI_API_KEY")?.trim();
  if (!key) throw new Error("GEMINI_API_KEY not configured");

  const systemText = messages.filter((m) => m.role === "system").map((m) => m.content).join("\n\n");
  const contents = messages
    .filter((m) => m.role !== "system")
    .map((m) => ({
      role: m.role === "assistant" ? "model" : "user",
      parts: [{ text: m.content }],
    }));

  const modelId = requestedModel || "gemini-2.5-flash";
  const url = `https://generativelanguage.googleapis.com/v1beta/models/${modelId}:generateContent?key=${encodeURIComponent(key)}`;
  const bodyPayload: Record<string, unknown> = {
    contents,
    generationConfig: { temperature },
  };
  if (systemText) {
    bodyPayload.systemInstruction = { parts: [{ text: systemText }] };
  }

  const resp = await fetchWithTimeout(url, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(bodyPayload),
  });
  const data = await resp.json();
  const reply = data?.candidates?.[0]?.content?.parts
    ?.map((p: Record<string, unknown>) => String(p?.text || ""))
    .join("")
    .trim();
  if (!resp.ok || !reply) {
    throw new Error(data?.error?.message || `Gemini HTTP ${resp.status}`);
  }
  return {
    success: true,
    reply,
    provider: "gemini",
    primary_provider: "Gemini",
    providers_used: ["Gemini"],
    model: modelId,
    choices: [{ message: { role: "assistant", content: reply } }],
  };
}

async function callOpenAI(messages: ChatMsg[], temperature: number, model?: string) {
  const key = Deno.env.get("OPENAI_API_KEY")?.trim();
  if (!key) throw new Error("OPENAI_API_KEY not configured");

  const chosenModel = model || "gpt-4o-mini";
  const resp = await fetchWithTimeout("https://api.openai.com/v1/chat/completions", {
    method: "POST",
    headers: {
      "Authorization": `Bearer ${key}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({
      model: chosenModel,
      messages,
      temperature,
      stream: false,
    }),
  });
  const data = await resp.json();
  const reply = data?.choices?.[0]?.message?.content?.trim();
  if (!resp.ok || !reply) {
    throw new Error(data?.error?.message || `OpenAI HTTP ${resp.status}`);
  }
  return {
    ...data,
    success: true,
    reply,
    provider: "openai",
    primary_provider: "OpenAI",
    providers_used: ["OpenAI"],
    model: data.model || chosenModel,
  };
}

async function callTavilySearch(query: string, deep: boolean, maxResults: number) {
  const key = Deno.env.get("TAVILY_API_KEY")?.trim();
  if (!key) throw new Error("TAVILY_API_KEY not configured");

  const resp = await fetchWithTimeout("https://api.tavily.com/search", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({
      api_key: key,
      query,
      search_depth: deep ? "advanced" : "basic",
      include_answer: true,
      include_raw_content: false,
      max_results: Math.min(Math.max(maxResults || 5, 1), 10),
    }),
  });
  const data = await resp.json();
  if (!resp.ok) throw new Error(data?.detail || `Tavily HTTP ${resp.status}`);
  return { provider: "tavily", success: true, ...data };
}

async function callTavilyExtract(urls: string[]) {
  const key = Deno.env.get("TAVILY_API_KEY")?.trim();
  if (!key) throw new Error("TAVILY_API_KEY not configured");

  const resp = await fetchWithTimeout("https://api.tavily.com/extract", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ api_key: key, urls: urls.slice(0, 5) }),
  });
  const data = await resp.json();
  if (!resp.ok) throw new Error(data?.detail || `Tavily Extract HTTP ${resp.status}`);
  return { provider: "tavily", success: true, ...data };
}

async function callSerperSearch(query: string, isNews: boolean, num: number) {
  const key = Deno.env.get("SERPER_API_KEY")?.trim();
  if (!key) throw new Error("SERPER_API_KEY not configured");

  const endpoint = isNews ? "https://google.serper.dev/news" : "https://google.serper.dev/search";
  const resp = await fetchWithTimeout(endpoint, {
    method: "POST",
    headers: {
      "X-API-KEY": key,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({ q: query, num: Math.min(Math.max(num || 6, 1), 10) }),
  });
  const data = await resp.json();
  if (!resp.ok) throw new Error(data?.message || `Serper HTTP ${resp.status}`);
  return { provider: "serper", success: true, ...data };
}

async function callCohereRerank(query: string, documents: string[], topN: number) {
  const key = Deno.env.get("COHERE_API_KEY")?.trim();
  if (!key) throw new Error("COHERE_API_KEY not configured");

  const resp = await fetchWithTimeout("https://api.cohere.com/v2/rerank", {
    method: "POST",
    headers: {
      "Authorization": `Bearer ${key}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({
      model: "rerank-v3.5",
      query,
      documents: documents.slice(0, 30),
      top_n: Math.min(Math.max(topN || 5, 1), documents.length),
    }),
  });
  const data = await resp.json();
  if (!resp.ok) throw new Error(data?.message || `Cohere Rerank HTTP ${resp.status}`);
  return { provider: "cohere", success: true, ...data };
}

async function callCohereEmbed(texts: string[], inputType: string) {
  const key = Deno.env.get("COHERE_API_KEY")?.trim();
  if (!key) throw new Error("COHERE_API_KEY not configured");

  const resp = await fetchWithTimeout("https://api.cohere.com/v2/embed", {
    method: "POST",
    headers: {
      "Authorization": `Bearer ${key}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({
      model: "embed-english-v3.0",
      texts: texts.slice(0, 20),
      input_type: inputType || "search_query",
      embedding_types: ["float"],
    }),
  });
  const data = await resp.json();
  if (!resp.ok) throw new Error(data?.message || `Cohere Embed HTTP ${resp.status}`);
  return { provider: "cohere", success: true, ...data };
}

serve(async (req: Request) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }

  try {
    const body = (await req.json().catch(() => ({}))) as Record<string, unknown>;
    const action = String(body.action || body.task || "chat").toLowerCase();

    if (action === "health" || action === "health_check" || body.ping === true) {
      const configured = getSecretStatus();
      const onlineProbe: Record<string, boolean> = { ...configured };

      if (body.verifyLive === true || body.verify_providers === true) {
        const probeMsg: ChatMsg[] = [{ role: "user", content: "Reply OK" }];
        await Promise.all([
          configured.groq
            ? callGroq(probeMsg, 0.0).then(() => { onlineProbe.groq = true; }).catch(() => { onlineProbe.groq = false; })
            : Promise.resolve(),
          configured.openrouter
            ? callOpenRouter(probeMsg, 0.0).then(() => { onlineProbe.openrouter = true; }).catch(() => { onlineProbe.openrouter = false; })
            : Promise.resolve(),
          configured.cohere
            ? callCohereChat(probeMsg, 0.0).then(() => { onlineProbe.cohere = true; }).catch(() => { onlineProbe.cohere = false; })
            : Promise.resolve(),
          configured.gemini
            ? callGeminiEdge(probeMsg, 0.0).then(() => { onlineProbe.gemini = true; }).catch(() => { onlineProbe.gemini = false; })
            : Promise.resolve(),
        ]);
      }

      return jsonResponse({
        ok: true,
        success: true,
        function: "jarvis-brain",
        configured,
        live: onlineProbe,
        available_providers: availableProviderList(configured),
        timestamp: Date.now(),
      });
    }

    if (action === "tavily_search") {
      const q = String(body.query || body.message || "").trim();
      return jsonResponse(await callTavilySearch(q, Boolean(body.deep), Number(body.max_results || 6)));
    }
    if (action === "tavily_extract") {
      const urls = Array.isArray(body.urls) ? body.urls.map(String) : [];
      return jsonResponse(await callTavilyExtract(urls));
    }
    if (action === "serper_search") {
      const q = String(body.query || body.message || "").trim();
      return jsonResponse(await callSerperSearch(q, Boolean(body.is_news), Number(body.num || 6)));
    }
    if (action === "cohere_rerank") {
      const docs = Array.isArray(body.documents) ? body.documents.map(String) : [];
      const q = String(body.query || body.message || "").trim();
      return jsonResponse(await callCohereRerank(q, docs, Number(body.top_n || 5)));
    }
    if (action === "cohere_embed") {
      const texts = Array.isArray(body.texts) ? body.texts.map(String) : [];
      return jsonResponse(await callCohereEmbed(texts, String(body.input_type || "search_query")));
    }

    // Chat / Reasoning / Search-Augmented Completion across all configured brains
    const messages = normalizeMessages(body);
    if (messages.length === 0) {
      return jsonResponse({ success: false, error: "Message is empty or missing" }, 400);
    }

    const totalLen = messages.reduce((acc, m) => acc + m.content.length, 0);
    if (totalLen > 60000) {
      return jsonResponse({ success: false, error: "Message exceeds allowed length (60000 chars)" }, 400);
    }

    // Optional live search augmentation when search=true
    const searchProviders: string[] = [];
    let searchUsed = false;
    if (body.search === true || body.use_search === true) {
      const query = String(body.query || body.message || messages[messages.length - 1].content).slice(0, 300);
      const [tavilyRes, serperRes] = await Promise.all([
        callTavilySearch(query, false, 4).catch(() => null),
        callSerperSearch(query, false, 4).catch(() => null),
      ]);
      const snippets: string[] = [];
      if (tavilyRes && Array.isArray(tavilyRes.results)) {
        searchProviders.push("Tavily");
        searchUsed = true;
        for (const r of tavilyRes.results.slice(0, 4)) {
          snippets.push(`[Tavily] ${r.title} (${r.url}): ${String(r.content || "").slice(0, 260)}`);
        }
      }
      if (serperRes && Array.isArray(serperRes.organic)) {
        searchProviders.push("Serper");
        searchUsed = true;
        for (const r of serperRes.organic.slice(0, 4)) {
          snippets.push(`[Serper] ${r.title} (${r.link}): ${String(r.snippet || "").slice(0, 240)}`);
        }
      }
      if (snippets.length > 0) {
        messages.unshift({
          role: "system",
          content: `LIVE SEARCH RESULTS:\n${snippets.join("\n")}\nCite exact URLs only from above.`,
        });
      }
    }

    const temperature = typeof body.temperature === "number" ? body.temperature : 0.35;
    const requestedModel = typeof body.model === "string" && body.model.trim() ? body.model.trim() : undefined;
    const explicit = String(body.provider || body.brain || "auto").toLowerCase();
    const secrets = getSecretStatus();

    const defaultChain = explicit === "openrouter"
      ? ["openrouter", "groq", "gemini", "cohere", "openai"]
      : explicit === "cohere"
      ? ["cohere", "groq", "openrouter", "gemini", "openai"]
      : explicit === "gemini"
      ? ["gemini", "groq", "openrouter", "cohere", "openai"]
      : explicit === "openai"
      ? ["openai", "openrouter", "groq", "cohere", "gemini"]
      : ["groq", "openrouter", "cohere", "gemini", "openai"];

    const requestedProviders: string[] = Array.isArray(body.providers) && body.providers.length > 0
      ? [...new Set([...body.providers.map((p: unknown) => String(p).toLowerCase()), ...defaultChain])]
      : defaultChain;

    const errors: string[] = [];
    for (let idx = 0; idx < requestedProviders.length; idx++) {
      const p = requestedProviders[idx];
      try {
        let out: Record<string, unknown> | null = null;
        if (p === "groq" && secrets.groq) out = await callGroq(messages, temperature, requestedModel);
        else if (p === "openrouter" && secrets.openrouter) out = await callOpenRouter(messages, temperature, requestedModel);
        else if (p === "cohere" && secrets.cohere) out = await callCohereChat(messages, temperature, requestedModel);
        else if (p === "gemini" && secrets.gemini) out = await callGeminiEdge(messages, temperature, requestedModel);
        else if (p === "openai" && secrets.openai) out = await callOpenAI(messages, temperature, requestedModel);
        else continue;

        if (out) {
          return jsonResponse({
            ...out,
            available_providers: availableProviderList(secrets),
            search_used: searchUsed,
            search_providers: searchProviders,
            mode: idx === 0 ? "primary" : "fallback",
          });
        }
      } catch (err) {
        errors.push(`${p}: ${err instanceof Error ? err.message : String(err)}`);
      }
    }

    return jsonResponse({
      success: false,
      reply: "Jarvis encountered an upstream AI provider error. Please try again.",
      error: `All configured AI providers failed: ${errors.join(" | ")}`,
      available_providers: availableProviderList(secrets),
    }, 502);
  } catch (err) {
    return jsonResponse({
      success: false,
      error: err instanceof Error ? err.message : "Unhandled jarvis-brain error",
    }, 500);
  }
});
