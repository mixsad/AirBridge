import http from "node:http";
import fs from "node:fs";

/**
 * AirBridge 反馈中转（国内可达）。
 *
 * 直接把反馈推送到 Bark。Bark Device Key 优先读环境变量，
 * 其次读同目录下的 bark.key 文件（部署时由 build.sh 复制进 dist/）。
 * 这样 Key 不会出现在 APK、仓库或部署命令的输出里。
 */

const PORT = Number(process.env.PORT || 8000);
const MAX_BODY = 8 * 1024;
const MAX_CONTENT = 1000;
const KINDS = new Set(["feature", "app"]);

// 发送限制：每小时最多 2 条，24 小时最多 4 条。
const HOUR_MS = 60 * 60 * 1000;
const DAY_MS = 24 * HOUR_MS;
const LIMIT_HOUR = 2;
const LIMIT_DAY = 4;
const MAX_BUCKETS = 5000;
const buckets = new Map();

const UPSTREAM_URL = (process.env.UPSTREAM_URL || "").trim();
const BARK_SERVER = (process.env.BARK_SERVER || "https://api.day.app").replace(/\/+$/, "");
const BARK_DEVICE_KEY = (process.env.BARK_DEVICE_KEY || readKeyFile()).trim();

function clientKey(req) {
  const install = String(req.headers["x-airbridge-install"] || "").trim();
  if (install) return `install:${install.slice(0, 64)}`;
  const forwarded = String(req.headers["x-forwarded-for"] || "").split(",")[0].trim();
  return `ip:${forwarded || req.socket.remoteAddress || "unknown"}`;
}

/** 返回 { allowed } 或 { allowed:false, scope, retryAfter }。计数只保留最近 24 小时。 */
function checkRate(req, now = Date.now()) {
  const key = clientKey(req);
  const list = (buckets.get(key) || []).filter((time) => now - time < DAY_MS);
  const hourCount = list.filter((time) => now - time < HOUR_MS).length;

  if (hourCount >= LIMIT_HOUR) {
    const oldest = Math.min(...list.filter((time) => now - time < HOUR_MS));
    return {
      allowed: false,
      scope: "hour",
      retryAfter: Math.max(1, Math.ceil((oldest + HOUR_MS - now) / 1000))
    };
  }
  if (list.length >= LIMIT_DAY) {
    const oldest = Math.min(...list);
    return {
      allowed: false,
      scope: "day",
      retryAfter: Math.max(1, Math.ceil((oldest + DAY_MS - now) / 1000))
    };
  }

  list.push(now);
  buckets.delete(key);
  buckets.set(key, list);
  if (buckets.size > MAX_BUCKETS) {
    buckets.delete(buckets.keys().next().value);
  }
  return { allowed: true };
}

function rateLimited(res, scope, retryAfter) {
  const body = JSON.stringify({
    ok: false,
    error: "rate_limited",
    scope,
    retry_after_seconds: retryAfter
  });
  res.writeHead(429, {
    "content-type": "application/json; charset=utf-8",
    "content-length": Buffer.byteLength(body),
    "retry-after": String(retryAfter),
    "access-control-allow-origin": "*"
  });
  res.end(body);
}

function readKeyFile() {
  try {
    return fs.readFileSync(new URL("./bark.key", import.meta.url), "utf8").trim();
  } catch {
    return "";
  }
}

function reply(res, status, data) {
  const body = JSON.stringify(data);
  res.writeHead(status, {
    "content-type": "application/json; charset=utf-8",
    "content-length": Buffer.byteLength(body),
    "access-control-allow-origin": "*",
    "access-control-allow-headers": "content-type",
    "access-control-allow-methods": "POST, OPTIONS"
  });
  res.end(body);
}

async function readBody(req) {
  let size = 0;
  const chunks = [];
  for await (const chunk of req) {
    size += chunk.length;
    if (size > MAX_BODY) throw new Error("too_large");
    chunks.push(chunk);
  }
  return Buffer.concat(chunks).toString("utf8");
}

function validate(data) {
  if (!data || typeof data !== "object") return "invalid_json";
  if (typeof data.website === "string" && data.website.trim() !== "") return "honeypot";
  const kind = String(data.kind || "feature");
  const content = String(data.content || "").trim();
  if (!KINDS.has(kind)) return "invalid_kind";
  if (content.length < 1 || content.length > MAX_CONTENT) return "invalid_content";
  return null;
}

async function forwardToWorker(data) {
  const response = await fetch(UPSTREAM_URL, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify(data)
  });
  return { status: response.status, text: await response.text() };
}

async function pushBark(data) {
  if (!/^[A-Za-z0-9_-]+$/.test(BARK_DEVICE_KEY)) {
    return { status: 500, text: JSON.stringify({ ok: false, error: "invalid_key_format" }) };
  }
  const kindLabel = data.kind === "app" ? "定制 App" : "期望功能";
  const contact = String(data.contact || "").trim();
  const meta = [
    contact ? `联系方式：${contact}` : "",
    `v${data.version || "?"}（${data.versionCode || "?"}）· ${data.device || "?"} · SDK ${data.sdk || "?"}`,
    new Date(Number(data.submittedAt) || Date.now()).toISOString()
  ].filter(Boolean).join("\n");

  const response = await fetch(`${BARK_SERVER}/${BARK_DEVICE_KEY}`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({
      title: `[AirBridge] ${kindLabel}`,
      body: `${String(data.content).trim()}\n\n${meta}`,
      group: "AirBridge 许愿",
      level: "active",
      isArchive: 1
    })
  });
  if (!response.ok) {
    console.error("bark_failed", response.status);
    return {
      status: 502,
      text: JSON.stringify({ ok: false, error: "push_failed", upstream: response.status })
    };
  }
  return { status: 200, text: JSON.stringify({ ok: true }) };
}

const server = http.createServer(async (req, res) => {
  try {
    if (req.method === "OPTIONS") return reply(res, 200, { ok: true });
    if (req.method === "GET" && (req.url === "/" || req.url === "/health")) {
      return reply(res, 200, { ok: true, service: "airbridge-feedback-relay" });
    }
    if (req.method !== "POST" || !req.url.startsWith("/feedback")) {
      return reply(res, 404, { ok: false, error: "not_found" });
    }

    let raw;
    try {
      raw = await readBody(req);
    } catch {
      return reply(res, 413, { ok: false, error: "too_large" });
    }

    let data;
    try {
      data = JSON.parse(raw);
    } catch {
      return reply(res, 400, { ok: false, error: "invalid_json" });
    }

    const invalid = validate(data);
    if (invalid === "honeypot") return reply(res, 200, { ok: true });
    if (invalid) return reply(res, 400, { ok: false, error: invalid });

    const rate = checkRate(req);
    if (!rate.allowed) return rateLimited(res, rate.scope, rate.retryAfter);

    const result = UPSTREAM_URL ? await forwardToWorker(data) : await pushBark(data);
    res.writeHead(result.status, {
      "content-type": "application/json; charset=utf-8",
      "access-control-allow-origin": "*"
    });
    res.end(result.text);
  } catch (error) {
    console.error("relay_error", error?.message || error);
    reply(res, 502, { ok: false, error: "upstream_error" });
  }
});

server.listen(PORT, "0.0.0.0", () => {
  console.log(`feedback relay listening on ${PORT}`);
});
