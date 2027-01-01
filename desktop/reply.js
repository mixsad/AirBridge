const crypto = require('crypto');
const http = require('http');
const https = require('https');

const REPLY_MAX_TEXT = 500;
const REPLY_ACK_TIMEOUT = 10000;
const REPLY_TAG_COMMAND = 'airbridge_reply_cmd';
const REPLY_TAG_ACK = 'airbridge_reply_ack';

/** 与 Android 端 ReplyProtocol 相同的信封：AES-256-GCM，IV 12 字节，密文尾部带 16 字节 tag。 */
function encryptReplyEnvelope(payload, key) {
  const iv = crypto.randomBytes(12);
  const cipher = crypto.createCipheriv('aes-256-gcm', key, iv);
  const encrypted = Buffer.concat([cipher.update(JSON.stringify(payload), 'utf8'), cipher.final()]);
  const data = Buffer.concat([encrypted, cipher.getAuthTag()]);
  return JSON.stringify({ v: 1, iv: iv.toString('base64'), data: data.toString('base64') });
}

function decryptReplyEnvelope(message, key) {
  let env;
  try {
    env = JSON.parse(String(message || ''));
  } catch (_) {
    return null;
  }
  if (!env || env.v !== 1 || typeof env.iv !== 'string' || typeof env.data !== 'string') return null;
  try {
    const iv = Buffer.from(env.iv, 'base64');
    const data = Buffer.from(env.data, 'base64');
    if (iv.length !== 12 || data.length < 17) return null;
    const tag = data.subarray(data.length - 16);
    const ciphertext = data.subarray(0, data.length - 16);
    const decipher = crypto.createDecipheriv('aes-256-gcm', key, iv);
    decipher.setAuthTag(tag);
    const plain = Buffer.concat([decipher.update(ciphertext), decipher.final()]).toString('utf8');
    const payload = JSON.parse(plain);
    return payload && typeof payload === 'object' ? payload : null;
  } catch (_) {
    return null;
  }
}

function replyRequest(method, urlString, body, headers, timeout = 15000) {
  return new Promise((resolve, reject) => {
    let url;
    try {
      url = new URL(urlString);
    } catch (_) {
      reject(new Error('服务器地址无效'));
      return;
    }
    const mod = url.protocol === 'https:' ? https : http;
    let done = false;
    let timer = null;
    const finish = (err, value) => {
      if (done) return;
      done = true;
      if (timer) clearTimeout(timer);
      if (err) reject(err);
      else resolve(value);
    };
    const req = mod.request(url, { method, headers: headers || {} }, (res) => {
      const chunks = [];
      let size = 0;
      res.on('data', (chunk) => {
        size += chunk.length;
        if (size <= 256 * 1024) chunks.push(chunk);
      });
      res.on('end', () => {
        finish(null, {
          statusCode: res.statusCode || 0,
          body: Buffer.concat(chunks).toString('utf8')
        });
      });
      res.on('error', (err) => finish(err));
    });
    req.on('error', (err) => finish(err));
    timer = setTimeout(() => {
      try { req.destroy(); } catch (_) {}
      finish(new Error('请求超时'));
    }, timeout);
    if (body) req.write(body);
    req.end();
  });
}

function parseControlLines(body) {
  const trimmed = String(body || '').trim();
  if (!trimmed) return [];
  if (trimmed.startsWith('[')) {
    try {
      const array = JSON.parse(trimmed);
      return Array.isArray(array) ? array : [];
    } catch (_) {
      return [];
    }
  }
  const out = [];
  for (const line of trimmed.split(/\r?\n/)) {
    if (!line.trim()) continue;
    try {
      out.push(JSON.parse(line));
    } catch (_) {}
  }
  return out;
}

/**
 * 接收端发送远程回复：把文字加密后发到 `<配对主题>-reply`，再轮询发送手机的加密回执。
 * 只允许回复历史里带 replyable 标记的短信 / 应用通知。
 */
async function sendRemoteReply(options = {}) {
  const { history, config, messageId, text } = options;
  const timeoutMs = Number.isFinite(options.timeoutMs) ? options.timeoutMs : REPLY_ACK_TIMEOUT;
  const pollStart = Number.isFinite(options.pollStartMs) ? options.pollStartMs : 500;
  const pollMax = Number.isFinite(options.pollMaxMs) ? options.pollMaxMs : 800;

  const id = String(messageId || '').trim();
  const body = String(text || '').trim().slice(0, REPLY_MAX_TEXT);
  if (!id) return { ok: false, error: '消息不存在' };
  if (!body) return { ok: false, error: '先输入要回复的内容' };
  const target = Array.isArray(history) ? history.find((item) => item && item.id === id) : null;
  if (!target || target.replyable !== true || !['sms', 'notification'].includes(target.type)) {
    return { ok: false, error: '这条消息不支持回复' };
  }
  if (!config || !config.topic || !config.key) return { ok: false, error: '还没有完成配对' };

  const server = String(config.server || '').replace(/\/+$/, '');
  const controlTopic = `${config.topic}-reply`;
  const token = String(config.token || '');
  const key = Buffer.from(String(config.key || ''), 'base64');
  if (key.length !== 32) return { ok: false, error: '配对密钥无效，请重新扫码配对' };

  const nonce = crypto.randomBytes(12).toString('base64');
  const now = Date.now();
  let envelope;
  try {
    envelope = encryptReplyEnvelope({ messageId: id, text: body, ts: now, nonce }, key);
  } catch (_) {
    return { ok: false, error: '回复加密失败' };
  }

  const publishHeaders = {
    'Content-Type': 'text/plain; charset=utf-8',
    Tags: REPLY_TAG_COMMAND
  };
  if (token) publishHeaders.Authorization = `Bearer ${token}`;
  let published;
  try {
    published = await replyRequest(
      'POST',
      `${server}/${encodeURIComponent(controlTopic)}`,
      envelope,
      publishHeaders
    );
  } catch (err) {
    return { ok: false, error: `回复发送失败：${(err && err.message) || '网络错误'}` };
  }
  if (published.statusCode < 200 || published.statusCode >= 300) {
    return { ok: false, error: '回复发送失败，请检查网络或主题配置' };
  }

  const since = Math.floor(now / 1000) - 1;
  const deadline = Date.now() + Math.max(0, timeoutMs);
  let interval = Math.max(0, pollStart);
  while (Date.now() < deadline) {
    const pollHeaders = { Accept: 'application/x-ndjson' };
    if (token) pollHeaders.Authorization = `Bearer ${token}`;
    try {
      const polled = await replyRequest(
        'GET',
        `${server}/${encodeURIComponent(controlTopic)}/json?poll=1&since=${since}`,
        null,
        pollHeaders
      );
      if (polled.statusCode === 200) {
        for (const evt of parseControlLines(polled.body)) {
          if (!evt || (evt.event && evt.event !== 'message')) continue;
          const tags = Array.isArray(evt.tags) ? evt.tags : [];
          if (!tags.some((tag) => String(tag).toLowerCase() === REPLY_TAG_ACK)) continue;
          const ack = decryptReplyEnvelope(evt.message, key);
          if (!ack || ack.forNonce !== nonce) continue;
          if (ack.ok === true) return { ok: true };
          return { ok: false, reason: typeof ack.reason === 'string' ? ack.reason : '' };
        }
      }
    } catch (_) {}
    const wait = Math.max(0, Math.min(interval, deadline - Date.now()));
    if (wait <= 0) break;
    await new Promise((resolve) => setTimeout(resolve, wait));
    interval = Math.min(interval + 200, Math.max(pollStart, pollMax));
  }
  return { ok: false, timeout: true };
}

module.exports = {
  REPLY_MAX_TEXT,
  REPLY_ACK_TIMEOUT,
  REPLY_TAG_COMMAND,
  REPLY_TAG_ACK,
  encryptReplyEnvelope,
  decryptReplyEnvelope,
  parseControlLines,
  sendRemoteReply
};
