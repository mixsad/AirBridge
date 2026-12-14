/**
 * AirBridge 反馈中转。
 *
 * App 只把反馈 POST 到这里，邮件 API Key 存在 Worker 的环境变量里，
 * 不会出现在 APK 中。收件地址默认 2980792623@qq.com，可在 wrangler.toml 改。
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

    const meta = [
      `类型：${kind === "app" ? "定制 App" : "期望功能"}`,
      `App 版本：${body.version || "?"} (${body.versionCode || "?"})`,
      `机型：${body.device || "?"}`,
      `系统：Android SDK ${body.sdk || "?"}`,
      `时间：${new Date(Number(body.submittedAt) || Date.now()).toISOString()}`,
      `联系方式：${contact || "（未填）"}`
    ].join("\n");

    const mail = {
      from: env.FROM || "AirBridge Feedback <onboarding@resend.dev>",
      to: [env.TO || "2980792623@qq.com"],
      subject: `[AirBridge] ${kind === "app" ? "定制 App 请求" : "期望功能"} · v${body.version || "?"}`,
      text: `${content}\n\n---\n${meta}`
    };
    if (contact.includes("@")) mail.reply_to = contact;

    const response = await fetch("https://api.resend.com/emails", {
      method: "POST",
      headers: {
        authorization: `Bearer ${env.RESEND_API_KEY}`,
        "content-type": "application/json"
      },
      body: JSON.stringify(mail)
    });

    if (!response.ok) {
      // 只记录到 Worker 日志，不把上游细节回给客户端
      console.error("resend_failed", response.status, await response.text());
      return json({ ok: false, error: "mail_failed" }, 502);
    }

    return json({ ok: true });
  }
};
