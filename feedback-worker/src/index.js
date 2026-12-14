/**
 * AirBridge 反馈中转。
 *
 * App 只把反馈 POST 到这里，Bark 的 Device Key 存在 Worker 的环境变量里，
 * 不会出现在 APK 中。作者 iPhone 会直接收到一条推送。
 */

const KINDS = new Set(["feature", "app"]);
const MAX_CONTENT = 1000;
const MAX_BODY_BYTES = 8 * 1024;

function json(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "access-control-allow-origin": "*",
      "access-control-allow-headers": "content-type",
      "access-control-allow-methods": "POST, OPTIONS"
    }
  });
}

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") return json({ ok: true });
    if (request.method !== "POST") return json({ ok: false, error: "method_not_allowed" }, 405);

    const length = Number(request.headers.get("content-length") || 0);
    if (length > MAX_BODY_BYTES) return json({ ok: false, error: "too_large" }, 413);

    let body;
    try {
      body = await request.json();
    } catch {
      return json({ ok: false, error: "invalid_json" }, 400);
    }
    if (!body || typeof body !== "object") return json({ ok: false, error: "invalid_json" }, 400);

    // 蜜罐：正常 App 始终留空，机器人会填
    if (typeof body.website === "string" && body.website.trim() !== "") {
      return json({ ok: true });
    }

    const kind = String(body.kind || "feature");
    const content = String(body.content || "").trim();
    const contact = String(body.contact || "").trim().slice(0, 200);

    if (!KINDS.has(kind)) return json({ ok: false, error: "invalid_kind" }, 400);
    if (content.length < 1 || content.length > MAX_CONTENT) {
      return json({ ok: false, error: "invalid_content" }, 400);
    }

    const kindLabel = kind === "app" ? "定制 App" : "期望功能";
    const meta = [
      contact ? `联系方式：${contact}` : "",
      `v${body.version || "?"}（${body.versionCode || "?"}）· ${body.device || "?"} · SDK ${body.sdk || "?"}`,
      new Date(Number(body.submittedAt) || Date.now()).toISOString()
    ].filter(Boolean).join("\n");

    const barkServer = (env.BARK_SERVER || "https://api.day.app").replace(/\/+$/, "");
    const deviceKey = env.BARK_DEVICE_KEY || "";
    // 常见错误：把整条 https://api.day.app/KEY/... 粘进来。Key 只应该是字母数字和 -_。
    if (!deviceKey || !/^[A-Za-z0-9_-]+$/.test(deviceKey)) {
      console.error("invalid_bark_device_key");
      return json({ ok: false, error: "invalid_key_format" }, 500);
    }
    const barkUrl = `${barkServer}/${deviceKey}`;

    const response = await fetch(barkUrl, {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({
        title: `[AirBridge] ${kindLabel}`,
        body: `${content}\n\n${meta}`,
        group: "AirBridge 许愿",
        level: "active",
        isArchive: 1
      })
    });

    if (!response.ok) {
      // 只记录状态码。不要打印响应体或 URL，避免 Device Key 进日志。
      console.error("bark_failed", response.status);
      return json({ ok: false, error: "push_failed", upstream: response.status }, 502);
    }

    return json({ ok: true });
  }
};
