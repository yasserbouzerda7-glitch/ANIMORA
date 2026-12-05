// Supabase Edge Function: animedoc-proxy
// Secure server-side proxy for AnimeDoc API v2 (/api/v2/anime/).
// Secrets required in Supabase Edge Function environment:
//   - ANIMEDOC_API_KEY (server-side only; NEVER expose to Android client)
// Optional Supabase runtime env:
//   - SUPABASE_ANON_KEY (automatically injected by Supabase Edge Runtime)

const ANIMEDOC_BASE_URL = "https://api.animedoc.cloud/api/v2/anime";
const UPSTREAM_TIMEOUT_MS = 20_000;

const ALLOWED_CORS_HEADERS =
  "authorization, x-client-info, apikey, content-type";

type AllowedAction =
  | "status"
  | "home"
  | "section"
  | "trending"
  | "browse"
  | "suggest"
  | "search"
  | "detail"
  | "media-sources"
  | "stream-file";

const ALLOWED_ACTIONS = new Set<AllowedAction>([
  "status",
  "home",
  "section",
  "trending",
  "browse",
  "suggest",
  "search",
  "detail",
  "media-sources",
  "stream-file",
]);

function jsonResponse(
  status: number,
  body: Record<string, unknown>,
  corsHeaders: Record<string, string>,
): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      ...corsHeaders,
    },
  });
}

function buildCorsHeaders(req: Request): Record<string, string> {
  const origin = req.headers.get("origin");
  const headers: Record<string, string> = {
    "Access-Control-Allow-Headers": ALLOWED_CORS_HEADERS,
    "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
  };
  if (origin) {
    headers["Access-Control-Allow-Origin"] = origin;
    headers["Vary"] = "Origin";
  }
  return headers;
}

function isPrivateOrBlockedHost(hostname: string): boolean {
  const host = hostname.toLowerCase();
  if (
    host === "localhost" ||
    host === "127.0.0.1" ||
    host === "0.0.0.0" ||
    host === "::1" ||
    host === "[::1]" ||
    host === "169.254.169.254" ||
    host.endsWith(".internal") ||
    host.endsWith(".local")
  ) {
    return true;
  }
  if (host.startsWith("10.") || host.startsWith("192.168.")) return true;
  const match172 = host.match(/^172\.(\d+)\./);
  if (match172) {
    const second = Number(match172[1]);
    if (second >= 16 && second <= 31) return true;
  }
  return false;
}

function validateSafeHttpsUrl(raw: string): string | null {
  const trimmed = raw.trim();
  if (!trimmed || trimmed.length > 2048) return null;
  try {
    const parsed = new URL(trimmed);
    if (parsed.protocol !== "https:") return null;
    if (!parsed.hostname || isPrivateOrBlockedHost(parsed.hostname)) return null;
    if (parsed.username || parsed.password) return null;
    return parsed.toString();
  } catch {
    return null;
  }
}

function cleanStr(value: unknown, maxLen = 256): string | null {
  if (typeof value !== "string") return null;
  const trimmed = value.replace(/[\r\n\0]/g, "").trim();
  return trimmed.length > 0 ? trimmed.slice(0, maxLen) : null;
}

function cleanInt(value: unknown, min: number, max: number): number | null {
  const num =
    typeof value === "number"
      ? value
      : typeof value === "string" && value.trim() !== ""
      ? Number(value)
      : NaN;
  if (!Number.isFinite(num)) return null;
  const intVal = Math.trunc(num);
  if (intVal < min || intVal > max) return null;
  return intVal;
}

function verifyCallerAuthorized(req: Request): boolean {
  const expectedAnon = Deno.env.get("SUPABASE_ANON_KEY")?.trim();
  const providedApiKey = req.headers.get("apikey")?.trim();
  const authHeader = req.headers.get("authorization")?.trim();
  if (!expectedAnon) {
    // Running outside standard Supabase env (e.g. local self-hosted Deno test): allow if caller passed apikey or bearer token
    return Boolean(providedApiKey || authHeader);
  }
  if (providedApiKey && providedApiKey === expectedAnon) {
    return true;
  }
  if (authHeader && authHeader.toLowerCase().startsWith("bearer ")) {
    const token = authHeader.slice(7).trim();
    return token.length > 16;
  }
  return false;
}

Deno.serve(async (req: Request): Promise<Response> => {
  const corsHeaders = buildCorsHeaders(req);

  if (req.method === "OPTIONS") {
    return new Response("ok", { status: 204, headers: corsHeaders });
  }

  if (req.method !== "GET" && req.method !== "POST") {
    return jsonResponse(
      405,
      { ok: false, error: "Method not allowed. Use GET or POST." },
      corsHeaders,
    );
  }

  if (!verifyCallerAuthorized(req)) {
    return jsonResponse(
      401,
      { ok: false, error: "Unauthorized caller: missing valid Supabase credentials." },
      corsHeaders,
    );
  }

  const apiKey = Deno.env.get("ANIMEDOC_API_KEY")?.trim();

  let payload: Record<string, unknown> = {};
  if (req.method === "POST") {
    try {
      const parsed = await req.json();
      if (parsed && typeof parsed === "object" && !Array.isArray(parsed)) {
        payload = parsed as Record<string, unknown>;
      }
    } catch {
      return jsonResponse(
        400,
        { ok: false, error: "Invalid JSON request body." },
        corsHeaders,
      );
    }
  } else {
    const url = new URL(req.url);
    url.searchParams.forEach((v, k) => {
      payload[k] = v;
    });
  }

  const rawAction =
    cleanStr(payload.action, 40) ??
    (req.method === "GET" ? "status" : "");

  if (!rawAction || !ALLOWED_ACTIONS.has(rawAction as AllowedAction)) {
    return jsonResponse(
      400,
      {
        ok: false,
        error: "Unsupported or missing AnimeDoc action.",
      },
      corsHeaders,
    );
  }

  const action = rawAction as AllowedAction;

  // Safe local backend health probe — consumes ZERO AnimeDoc daily quota and never leaks secret
  if (action === "status") {
    const keyConfigured = Boolean(apiKey && apiKey.length > 0);
    return jsonResponse(
      keyConfigured ? 200 : 503,
      {
        ok: keyConfigured,
        backendReachable: true,
        keyConfigured,
        endpoint: "status",
        planDailyQuota: 20,
        timestampMs: Date.now(),
        error: keyConfigured
          ? null
          : "ANIMEDOC_API_KEY secret is not configured in Edge Function secrets.",
      },
      corsHeaders,
    );
  }

  if (!apiKey) {
    return jsonResponse(
      503,
      {
        ok: false,
        backendReachable: true,
        keyConfigured: false,
        endpoint: action,
        error: "ANIMEDOC_API_KEY secret is not configured on the backend.",
      },
      corsHeaders,
    );
  }

  const paramsObj =
    payload.params && typeof payload.params === "object" && !Array.isArray(payload.params)
      ? (payload.params as Record<string, unknown>)
      : payload;

  let upstreamUrl = "";
  let upstreamMethod: "GET" | "POST" = "GET";
  let upstreamBody: string | undefined = undefined;

  switch (action) {
    case "home": {
      upstreamUrl = `${ANIMEDOC_BASE_URL}/home/`;
      break;
    }
    case "section": {
      const qs = new URLSearchParams();
      for (const key of ["id", "section", "genre", "kind", "country", "year", "sort"]) {
        const v = cleanStr(paramsObj[key], 128) ??
          (typeof paramsObj[key] === "number" ? String(paramsObj[key]) : null);
        if (v) qs.set(key, v);
      }
      const queryStr = qs.toString();
      upstreamUrl = queryStr
        ? `${ANIMEDOC_BASE_URL}/section/?${queryStr}`
        : `${ANIMEDOC_BASE_URL}/section/`;
      break;
    }
    case "trending": {
      const qs = new URLSearchParams();
      const page = cleanInt(paramsObj.page, 1, 1000) ?? 1;
      const perPage = cleanInt(paramsObj.perPage, 1, 100) ?? 20;
      qs.set("page", String(page));
      qs.set("perPage", String(perPage));
      upstreamUrl = `${ANIMEDOC_BASE_URL}/trending/?${qs.toString()}`;
      break;
    }
    case "browse": {
      const qs = new URLSearchParams();
      for (const key of ["channelId", "sort", "genre"]) {
        const v = cleanStr(paramsObj[key], 128) ??
          (typeof paramsObj[key] === "number" ? String(paramsObj[key]) : null);
        if (v) qs.set(key, v);
      }
      const page = cleanInt(paramsObj.page, 1, 1000);
      const perPage = cleanInt(paramsObj.perPage, 1, 100);
      if (page !== null) qs.set("page", String(page));
      if (perPage !== null) qs.set("perPage", String(perPage));
      const queryStr = qs.toString();
      upstreamUrl = queryStr
        ? `${ANIMEDOC_BASE_URL}/browse/?${queryStr}`
        : `${ANIMEDOC_BASE_URL}/browse/`;
      break;
    }
    case "suggest": {
      const keyword = cleanStr(paramsObj.keyword, 150);
      if (!keyword) {
        return jsonResponse(
          400,
          { ok: false, endpoint: action, error: "Missing required keyword parameter." },
          corsHeaders,
        );
      }
      const perPage = cleanInt(paramsObj.perPage, 1, 50) ?? 10;
      upstreamMethod = "POST";
      upstreamUrl = `${ANIMEDOC_BASE_URL}/suggest/`;
      upstreamBody = JSON.stringify({ keyword, perPage });
      break;
    }
    case "search": {
      const keyword = cleanStr(paramsObj.keyword, 150);
      if (!keyword) {
        return jsonResponse(
          400,
          { ok: false, endpoint: action, error: "Missing required keyword parameter." },
          corsHeaders,
        );
      }
      const page = cleanInt(paramsObj.page, 1, 1000) ?? 1;
      const perPage = cleanInt(paramsObj.perPage, 1, 50) ?? 10;
      const subjectType = cleanInt(paramsObj.subjectType, 0, 20);
      const bodyObj: Record<string, unknown> = { keyword, page, perPage };
      if (subjectType !== null) bodyObj.subjectType = subjectType;
      upstreamMethod = "POST";
      upstreamUrl = `${ANIMEDOC_BASE_URL}/search/`;
      upstreamBody = JSON.stringify(bodyObj);
      break;
    }
    case "detail": {
      const detailPath = cleanStr(paramsObj.detailPath, 256);
      if (!detailPath) {
        return jsonResponse(
          400,
          { ok: false, endpoint: action, error: "Missing required detailPath parameter." },
          corsHeaders,
        );
      }
      const qs = new URLSearchParams({ detailPath });
      upstreamUrl = `${ANIMEDOC_BASE_URL}/detail/?${qs.toString()}`;
      break;
    }
    case "media-sources": {
      const detailPath = cleanStr(paramsObj.detailPath, 256);
      const subjectId = cleanStr(paramsObj.subjectId, 128) ??
        (typeof paramsObj.subjectId === "number" ? String(paramsObj.subjectId) : null);
      const season = cleanInt(paramsObj.season, 0, 200);
      const episode = cleanInt(paramsObj.episode, 0, 5000);
      if (!detailPath || !subjectId || season === null || episode === null) {
        return jsonResponse(
          400,
          {
            ok: false,
            endpoint: action,
            error: "Missing required media-sources parameters (detailPath, subjectId, season, episode).",
          },
          corsHeaders,
        );
      }
      const qs = new URLSearchParams({
        detailPath,
        subjectId,
        season: String(season),
        episode: String(episode),
      });
      upstreamUrl = `${ANIMEDOC_BASE_URL}/media-sources/?${qs.toString()}`;
      break;
    }
    case "stream-file": {
      const rawUrl = cleanStr(paramsObj.url, 2048);
      const safeUrl = rawUrl ? validateSafeHttpsUrl(rawUrl) : null;
      if (!safeUrl) {
        return jsonResponse(
          400,
          {
            ok: false,
            endpoint: action,
            error: "Missing or unsafe HTTPS video url parameter for stream-file.",
          },
          corsHeaders,
        );
      }
      const qs = new URLSearchParams({ url: safeUrl });
      upstreamUrl = `${ANIMEDOC_BASE_URL}/stream-file/?${qs.toString()}`;
      break;
    }
  }

  const startedAt = Date.now();
  const abortController = new AbortController();
  const timeoutId = setTimeout(() => abortController.abort(), UPSTREAM_TIMEOUT_MS);

  try {
    const headers: Record<string, string> = {
      "Accept": "application/json",
      "X-API-Key": apiKey,
    };
    if (upstreamMethod === "POST") {
      headers["Content-Type"] = "application/json";
    }

    const upstreamRes = await fetch(upstreamUrl, {
      method: upstreamMethod,
      headers,
      body: upstreamBody,
      signal: abortController.signal,
    });
    const latencyMs = Date.now() - startedAt;
    const contentTypeHeader = upstreamRes.headers.get("content-type") ?? "";
    let rawText = "";
    let parsedData: unknown = null;

    if (action === "stream-file" && !contentTypeHeader.toLowerCase().includes("application/json")) {
      await upstreamRes.body?.cancel();
      parsedData = {
        available: upstreamRes.ok,
        statusCode: upstreamRes.status,
        contentType: contentTypeHeader || null,
      };
    } else {
      rawText = await upstreamRes.text();
      try {
        parsedData = rawText ? JSON.parse(rawText) : null;
      } catch {
        parsedData = null;
      }
    }

    const quotaLimit =
      upstreamRes.headers.get("x-ratelimit-limit") ??
      upstreamRes.headers.get("ratelimit-limit");
    const quotaRemaining =
      upstreamRes.headers.get("x-ratelimit-remaining") ??
      upstreamRes.headers.get("ratelimit-remaining");
    const quotaReset =
      upstreamRes.headers.get("x-ratelimit-reset") ??
      upstreamRes.headers.get("retry-after");

    return jsonResponse(
      upstreamRes.status,
      {
        ok: upstreamRes.ok,
        backendReachable: true,
        keyConfigured: true,
        httpStatus: upstreamRes.status,
        latencyMs,
        endpoint: action,
        quotaLimit,
        quotaRemaining,
        quotaReset,
        data: parsedData,
        error: upstreamRes.ok
          ? null
          : (parsedData && typeof parsedData === "object" && "message" in (parsedData as Record<string, unknown>))
          ? String((parsedData as Record<string, unknown>).message)
          : `Upstream HTTP ${upstreamRes.status}`,
      },
      corsHeaders,
    );
  } catch (err) {
    const latencyMs = Date.now() - startedAt;
    const isAbort = err instanceof Error && err.name === "AbortError";
    return jsonResponse(
      isAbort ? 504 : 502,
      {
        ok: false,
        backendReachable: true,
        keyConfigured: true,
        httpStatus: isAbort ? 504 : 502,
        latencyMs,
        endpoint: action,
        error: isAbort
          ? "Upstream AnimeDoc request timed out."
          : "Failed to reach AnimeDoc API from secure backend.",
      },
      corsHeaders,
    );
  } finally {
    clearTimeout(timeoutId);
  }
});
