const http = require('http');
const fs = require('fs');
const fsp = fs.promises;
const path = require('path');
const os = require('os');
const crypto = require('crypto');
const QRCode = require('qrcode');

const DEFAULT_PORT = 8787;
const MAX_PAIR_BODY = 2048;
const MAX_PAIR_FAILURES = 8;
const MAX_UPLOAD_BYTES = 20 * 1024 * 1024 * 1024;
const MAX_JSON_BYTES = 4 * 1024 * 1024;

const MIME_BY_EXT = {
  '.jpg': 'image/jpeg', '.jpeg': 'image/jpeg', '.png': 'image/png', '.gif': 'image/gif',
  '.webp': 'image/webp', '.heic': 'image/heic', '.svg': 'image/svg+xml',
  '.mp4': 'video/mp4', '.mov': 'video/quicktime', '.mkv': 'video/x-matroska', '.webm': 'video/webm',
  '.mp3': 'audio/mpeg', '.m4a': 'audio/mp4', '.wav': 'audio/wav', '.flac': 'audio/flac',
  '.pdf': 'application/pdf', '.txt': 'text/plain; charset=utf-8', '.md': 'text/markdown; charset=utf-8',
  '.csv': 'text/csv; charset=utf-8', '.json': 'application/json', '.zip': 'application/zip',
  '.rar': 'application/vnd.rar', '.7z': 'application/x-7z-compressed', '.tar': 'application/x-tar',
  '.gz': 'application/gzip', '.apk': 'application/vnd.android.package-archive',
  '.exe': 'application/vnd.microsoft.portable-executable', '.dmg': 'application/x-apple-diskimage',
  '.doc': 'application/msword', '.docx': 'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
  '.xls': 'application/vnd.ms-excel', '.xlsx': 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
  '.ppt': 'application/vnd.ms-powerpoint',
  '.pptx': 'application/vnd.openxmlformats-officedocument.presentationml.presentation'
};

function mimeFor(name) {
  return MIME_BY_EXT[path.extname(String(name || '')).toLowerCase()] || 'application/octet-stream';
}

function cleanDeviceName() {
  try {
    const name = os.hostname().replace(/\.local$/i, '').trim();
    return name ? name.slice(0, 48) : '电脑端';
  } catch (_) {
    return '电脑端';
  }
}

/** 和安卓端 TransferStorage.sanitizeName 保持同一套规则。 */
function sanitizeName(raw) {
  const base = String(raw || '').split('/').pop().split('\\').pop().trim();
  let cleaned = '';
  for (const ch of base) {
    const code = ch.codePointAt(0);
    if (code < 0x20 || code === 0x7f) continue;
    cleaned += '<>:"|?*'.includes(ch) ? '_' : ch;
  }
  cleaned = cleaned.trim().replace(/^\.+|\.+$/g, '').slice(0, 120);
  return cleaned || 'file';
}

function splitName(name) {
  const dot = name.lastIndexOf('.');
  if (dot > 0) return { stem: name.slice(0, dot), ext: name.slice(dot) };
  return { stem: name, ext: '' };
}

function listNames(dir, name) {
  const { stem, ext } = splitName(name);
  const out = [];
  const base = path.join(dir, name);
  try {
    if (!fs.existsSync(base)) return out;
  } catch (_) {
    return out;
  }
  let index = 1;
  while (index < 200) {
    const candidate = path.join(dir, `${stem} (${index})${ext}`);
    try {
      if (!fs.existsSync(candidate)) return candidate;
    } catch (_) {}
    index += 1;
  }
  return path.join(dir, `${stem} (${Date.now()})${ext}`);
}

function uniqueExistingPath(dir, name) {
  const { stem, ext } = splitName(name);
  let candidate = path.join(dir, `${stem}${ext}`);
  let index = 1;
  while (fs.existsSync(candidate)) {
    candidate = path.join(dir, `${stem} (${index})${ext}`);
    index += 1;
  }
  return candidate;
}

function asciiFileName(name) {
  let out = '';
  for (const ch of String(name || '')) {
    const code = ch.codePointAt(0);
    out += (code >= 0x20 && code <= 0x7e && ch !== '"' && ch !== '\\') ? ch : '_';
  }
  return out || 'file';
}

function encodeFileName(name) {
  return encodeURIComponent(String(name || '')).replace(/['()*]/g, (c) => '%' + c.charCodeAt(0).toString(16).toUpperCase());
}

function findLanAddress() {
  const interfaces = os.networkInterfaces();
  const candidates = [];
  for (const [name, list] of Object.entries(interfaces)) {
    const lower = name.toLowerCase();
    if (/^(lo|utun|awdl|llw|bridge|vbox|docker|veth|tun|tap|ppp|zt)/.test(lower)) continue;
    for (const item of list || []) {
      const family = item.family === 'IPv4' || item.family === 4;
      if (!family || item.internal) continue;
      if (!item.address || item.address.startsWith('169.254.')) continue;
      candidates.push({ name: lower, address: item.address });
    }
  }
  const preferred = candidates.find((c) => /^(en|eth|wlan|wl|wi-fi|ethernet)/.test(c.name));
  return (preferred || candidates[0] || null)?.address || null;
}

function randomToken() {
  return crypto.randomBytes(16).toString('hex');
}

function randomCode() {
  return String(100000 + crypto.randomInt(900000));
}

function sendJson(res, status, reason, data) {
  const body = Buffer.from(JSON.stringify(data), 'utf8');
  res.writeHead(status, reason, {
    'Content-Type': 'application/json; charset=utf-8',
    'Content-Length': String(body.length),
    'Cache-Control': 'no-store',
    'X-Content-Type-Options': 'nosniff'
  });
  res.end(body);
}

function readBody(req, limit) {
  return new Promise((resolve, reject) => {
    let size = 0;
    const chunks = [];
    req.on('data', (chunk) => {
      size += chunk.length;
      if (size > limit) {
        reject(new Error('too_large'));
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });
    req.on('end', () => resolve(Buffer.concat(chunks)));
    req.on('error', reject);
    req.on('aborted', () => reject(new Error('aborted')));
  });
}

function parseJson(text) {
  try {
    const value = JSON.parse(text);
    return value && typeof value === 'object' ? value : null;
  } catch (_) {
    return null;
  }
}

/**
 * 解析手动输入 / 粘贴的连接信息：
 *  - http://192.168.1.5:8787/#c=123456
 *  - http://192.168.1.5:8787/?c=123456
 *  - airbridge://transfer?host=192.168.1.5&port=8787&code=123456
 *  - 192.168.1.5:8787 + 单独填写的 6 位配对码
 */
function parseTransferInput(address, codeInput) {
  const raw = String(address || '').trim();
  const typedCode = String(codeInput || '').replace(/\D/g, '').slice(0, 6);
  if (!raw && typedCode.length !== 6) return null;
  let host = '';
  let port = 0;
  let embeddedCode = '';
  try {
    if (/^airbridge:\/\//i.test(raw)) {
      const url = new URL(raw);
      if (!/^transfer$/i.test(url.hostname || '')) return null;
      const params = url.searchParams;
      host = (params.get('host') || '').trim();
      port = Number(params.get('port') || 0);
      embeddedCode = (params.get('code') || '').replace(/\D/g, '');
    } else if (raw) {
      const text = /^https?:\/\//i.test(raw) ? raw : `http://${raw}`;
      const url = new URL(text);
      if (url.protocol !== 'http:') return null;
      host = (url.hostname || '').trim();
      port = url.port ? Number(url.port) : 80;
      const hash = (url.hash || '').replace(/^#/, '');
      const fragParams = new URLSearchParams(hash);
      embeddedCode = (fragParams.get('c') || url.searchParams.get('c') || '').replace(/\D/g, '');
    }
  } catch (_) {
    return null;
  }
  const code = (embeddedCode || typedCode || '').replace(/\D/g, '');
  if (!host || !/^[0-9A-Za-z.\-]+$/.test(host)) return null;
  if (!Number.isInteger(port) || port < 1 || port > 65535) return null;
  if (!/^\d{6}$/.test(code)) return null;
  return { host, port, code };
}

function qrContent(host, port, code) {
  return `http://${host}:${port}/#c=${code}`;
}

/** 客户端模式：连接另一台设备（通常是手机）开启的局域网传输服务。 */
class TransferManager {
  constructor(options) {
    this.getSaveDir = options.getSaveDir;
    this.pagePath = options.pagePath;
    this.onChange = options.onChange || (() => {});
    this.host = this.emptyHost();
    this.client = this.emptyClient();
    this.hostServer = null;
    this.hostSession = null;
    this.hostSockets = new Set();
    this.hostStarting = false;
    this.clientSeq = 0;
    this.pollTimer = null;
    this.refreshing = false;
    this.sending = false;
    this.emitTimer = null;
    this.lastUploadNotify = 0;
    this.lastDownloadNotify = 0;
  }

  emptyHost() {
    return {
      status: 'stopped',
      message: '',
      address: '',
      host: '',
      port: 0,
      pairCode: '',
      qrDataUrl: '',
      device: cleanDeviceName(),
      shared: [],
      received: [],
      upload: null
    };
  }

  emptyClient() {
    return {
      status: 'idle',
      message: '',
      host: '',
      port: 0,
      device: '',
      files: [],
      outbox: [],
      upload: null,
      download: null,
      downloads: [],
      error: ''
    };
  }

  snapshot() {
    const client = this.client;
    return {
      host: {
        status: this.host.status,
        message: this.host.message,
        address: this.host.address,
        host: this.host.host,
        port: this.host.port,
        pairCode: this.host.pairCode,
        qrDataUrl: this.host.qrDataUrl,
        device: this.host.device,
        shared: this.host.shared.map((f) => ({ ...f })),
        received: this.host.received.map((f) => ({ ...f })),
        upload: this.host.upload ? { ...this.host.upload } : null
      },
      client: {
        status: client.status,
        message: client.message,
        host: client.host,
        port: client.port,
        device: client.device,
        files: client.files.map((f) => ({ ...f })),
        outbox: client.outbox.map((f) => ({ ...f })),
        upload: client.upload ? { ...client.upload } : null,
        download: client.download ? { ...client.download } : null,
        downloads: client.downloads.map((f) => ({ ...f })),
        error: client.error
      }
    };
  }

  notify(immediate) {
    if (immediate) {
      if (this.emitTimer) {
        clearTimeout(this.emitTimer);
        this.emitTimer = null;
      }
      this.onChange(this.snapshot());
      return;
    }
    if (this.emitTimer) return;
    this.emitTimer = setTimeout(() => {
      this.emitTimer = null;
      this.onChange(this.snapshot());
    }, 80);
  }

  /* ------------------------------ 作为主机 ------------------------------ */

  async startHost() {
    if (this.hostStarting || this.host.status === 'running' || this.host.status === 'starting') return;
    if (this.client.status !== 'idle') this.disconnect();
    this.hostStarting = true;
    this.host = { ...this.emptyHost(), status: 'starting' };
    this.notify(true);
    try {
      const address = findLanAddress();
      if (!address) throw new Error('请先连接 Wi-Fi 或插入网线，确认电脑和手机在同一个局域网');
      const session = {
        token: randomToken(),
        pairCode: randomCode(),
        device: cleanDeviceName(),
        host: address,
        port: 0,
        address: '',
        failedPairAttempts: 0,
        pending: new Set()
      };
      const server = http.createServer((req, res) => {
        this.handleHostRequest(session, req, res).catch(() => {
          try { sendJson(res, 500, 'Internal Server Error', { error: '服务器内部错误' }); } catch (_) {}
        });
      });
      server.on('connection', (socket) => {
        this.hostSockets.add(socket);
        socket.on('close', () => this.hostSockets.delete(socket));
      });
      server.on('clientError', (_err, socket) => {
        try { socket.end('HTTP/1.1 400 Bad Request\r\n\r\n'); } catch (_) {}
      });
      let port = DEFAULT_PORT;
      try {
        await this.listen(server, port, address);
      } catch (err) {
        if (err && err.code === 'EADDRINUSE') {
          port = 0;
          await this.listen(server, port, address);
        } else {
          throw err;
        }
      }
      const actual = server.address();
      session.port = typeof actual === 'object' && actual ? actual.port : port;
      session.address = `http://${address}:${session.port}`;
      const payload = qrContent(address, session.port, session.pairCode);
      let qrDataUrl = '';
      try {
        qrDataUrl = await QRCode.toDataURL(payload, {
          errorCorrectionLevel: 'M',
          margin: 1,
          width: 460,
          color: { dark: '#111113', light: '#FFFFFF' }
        });
      } catch (_) {}
      // 启动过程中被 stopHost 取消
      if (!this.hostStarting || this.host.status !== 'starting') {
        try { server.close(); } catch (_) {}
        return;
      }
      this.hostServer = server;
      this.hostSession = session;
      this.host = {
        ...this.emptyHost(),
        status: 'running',
        address: session.address,
        host: address,
        port: session.port,
        pairCode: session.pairCode,
        qrDataUrl,
        device: session.device
      };
      this.hostStarting = false;
      this.notify(true);
    } catch (err) {
      this.hostStarting = false;
      this.host = { ...this.emptyHost(), status: 'failed', message: (err && err.message) || '无法开启局域网传输' };
      this.notify(true);
    }
  }

  listen(server, port, host) {
    return new Promise((resolve, reject) => {
      const onError = (err) => {
        server.removeListener('listening', onListening);
        reject(err);
      };
      const onListening = () => {
        server.removeListener('error', onError);
        resolve();
      };
      server.once('error', onError);
      server.once('listening', onListening);
      server.listen(port, host);
    });
  }

  stopHost() {
    this.hostStarting = false;
    const server = this.hostServer;
    this.hostServer = null;
    this.hostSession = null;
    if (server) {
      try { server.close(); } catch (_) {}
    }
    for (const socket of this.hostSockets) {
      try { socket.destroy(); } catch (_) {}
    }
    this.hostSockets.clear();
    if (this.host.status !== 'stopped' || this.host.shared.length || this.host.received.length) {
      this.host = this.emptyHost();
      this.notify(true);
    }
  }

  addSharedFiles(filePaths) {
    const added = [];
    for (const raw of filePaths || []) {
      try {
        const stat = fs.statSync(raw);
        if (!stat.isFile()) continue;
        const name = path.basename(raw);
        const file = {
          id: crypto.randomBytes(4).toString('hex'),
          name,
          size: stat.size,
          mime: mimeFor(name),
          path: raw
        };
        this.host.shared.push(file);
        added.push({ id: file.id, name: file.name, size: file.size, mime: file.mime });
      } catch (_) {}
    }
    if (added.length) this.notify(true);
    return added;
  }

  removeSharedFile(id) {
    const before = this.host.shared.length;
    this.host.shared = this.host.shared.filter((f) => f.id !== id);
    if (this.host.shared.length !== before) this.notify(true);
  }

  authorized(session, url, req) {
    const fromQuery = url.searchParams.get('t') || '';
    const fromHeader = req.headers['x-airbridge-token'] || '';
    return fromQuery === session.token || fromHeader === session.token;
  }

  async handleHostRequest(session, req, res) {
    const method = String(req.method || 'GET').toUpperCase();
    let url;
    try {
      url = new URL(req.url || '/', `http://${session.host}:${session.port}`);
    } catch (_) {
      sendJson(res, 400, 'Bad Request', { error: '请求格式不正确' });
      return;
    }
    const pathname = url.pathname;
    const query = Object.fromEntries(url.searchParams.entries());

    if (method === 'GET' && pathname === '/') {
      this.serveTransferPage(res);
      return;
    }
    if (method === 'POST' && pathname === '/api/pair') {
      await this.handlePair(session, req, res);
      return;
    }
    if (method === 'GET' && pathname === '/api/info') {
      if (!this.authorized(session, url, req)) return this.unauthorized(res);
      sendJson(res, 200, 'OK', { device: session.device, address: session.address });
      return;
    }
    if (method === 'GET' && pathname === '/api/files') {
      if (!this.authorized(session, url, req)) return this.unauthorized(res);
      sendJson(res, 200, 'OK', {
        files: this.host.shared.map((f) => ({ id: f.id, name: f.name, size: f.size, mime: f.mime }))
      });
      return;
    }
    if ((method === 'GET' || method === 'HEAD') && pathname === '/api/download') {
      if (!this.authorized(session, url, req)) return this.unauthorized(res);
      this.handleHostDownload(res, query, method === 'HEAD');
      return;
    }
    if (method === 'POST' && pathname === '/api/upload') {
      if (!this.authorized(session, url, req)) return this.unauthorized(res);
      await this.handleHostUpload(session, req, res, query);
      return;
    }
    sendJson(res, 404, 'Not Found', { error: '没有这个接口' });
  }

  unauthorized(res) {
    sendJson(res, 401, 'Unauthorized', { error: '配对已失效，请重新输入配对码' });
  }

  serveTransferPage(res) {
    fs.readFile(this.pagePath, (err, data) => {
      if (err) {
        sendJson(res, 500, 'Internal Server Error', { error: '传输页面缺失' });
        return;
      }
      res.writeHead(200, 'OK', {
        'Content-Type': 'text/html; charset=utf-8',
        'Content-Length': String(data.length),
        'Cache-Control': 'no-store',
        'X-Content-Type-Options': 'nosniff',
        'Referrer-Policy': 'no-referrer'
      });
      res.end(data);
    });
  }

  async handlePair(session, req, res) {
    if (session.failedPairAttempts >= MAX_PAIR_FAILURES) {
      sendJson(res, 429, 'Too Many Requests', { error: '尝试次数太多，请在电脑上关闭传输再重新开启' });
      return;
    }
    const length = Number(req.headers['content-length'] || 0);
    if (!Number.isFinite(length) || length <= 0 || length > MAX_PAIR_BODY) {
      sendJson(res, 400, 'Bad Request', { error: '请求内容不正确' });
      return;
    }
    let body;
    try {
      body = await readBody(req, MAX_PAIR_BODY);
    } catch (_) {
      sendJson(res, 400, 'Bad Request', { error: '请求内容不正确' });
      return;
    }
    const json = parseJson(body.toString('utf8')) || {};
    const code = String(json.code || '').trim();
    if (code !== session.pairCode) {
      session.failedPairAttempts += 1;
      sendJson(res, 403, 'Forbidden', { error: '配对码不正确，请再看一眼电脑上显示的数字' });
      return;
    }
    session.failedPairAttempts = 0;
    sendJson(res, 200, 'OK', { token: session.token, device: session.device });
  }

  handleHostDownload(res, query, headOnly) {
    const id = String(query.id || '');
    const file = this.host.shared.find((f) => f.id === id);
    if (!file) {
      sendJson(res, 404, 'Not Found', { error: '文件不存在或已被移除' });
      return;
    }
    let stat;
    try {
      stat = fs.statSync(file.path);
    } catch (_) {
      sendJson(res, 404, 'Not Found', { error: '读取不到这个文件' });
      return;
    }
    if (!stat.isFile()) {
      sendJson(res, 404, 'Not Found', { error: '读取不到这个文件' });
      return;
    }
    res.writeHead(200, 'OK', {
      'Content-Type': file.mime || 'application/octet-stream',
      'Content-Length': String(stat.size),
      'Content-Disposition': `attachment; filename="${asciiFileName(file.name)}"; filename*=UTF-8''${encodeFileName(file.name)}`,
      'Cache-Control': 'no-store',
      'X-Content-Type-Options': 'nosniff'
    });
    if (headOnly) {
      res.end();
      return;
    }
    const stream = fs.createReadStream(file.path);
    stream.on('error', () => {
      try { res.destroy(); } catch (_) {}
    });
    stream.pipe(res);
  }

  reserveName(session, raw) {
    const base = sanitizeName(raw);
    const existing = new Set(this.host.received.map((f) => f.name));
    for (const name of session.pending) existing.add(name);
    let candidate = base;
    if (existing.has(candidate)) {
      const { stem, ext } = splitName(base);
      let index = 1;
      while (existing.has(`${stem} (${index})${ext}`)) index += 1;
      candidate = `${stem} (${index})${ext}`;
    }
    session.pending.add(candidate);
    return candidate;
  }

  async handleHostUpload(session, req, res, query) {
    const lengthHeader = req.headers['content-length'];
    const length = lengthHeader === undefined ? NaN : Number(lengthHeader);
    if (!Number.isFinite(length) || length < 0) {
      sendJson(res, 411, 'Length Required', { error: '缺少文件大小' });
      return;
    }
    if (length > MAX_UPLOAD_BYTES) {
      sendJson(res, 413, 'Payload Too Large', { error: '文件太大' });
      return;
    }
    const requested = String(query.name || '').trim() || 'file';
    const reserved = this.reserveName(session, requested);
    const contentType = String(req.headers['content-type'] || '').split(';')[0].trim() || 'application/octet-stream';
    let dir;
    try {
      dir = this.getSaveDir();
      await fsp.mkdir(dir, { recursive: true });
    } catch (_) {
      session.pending.delete(reserved);
      sendJson(res, 500, 'Internal Server Error', { error: '无法创建保存目录' });
      return;
    }
    const temp = path.join(dir, `.airbridge-${crypto.randomBytes(6).toString('hex')}.part`);
    let finished = false;
    let ws = null;
    try {
      ws = fs.createWriteStream(temp, { flags: 'wx' });
      let saved = 0;
      await new Promise((resolve, reject) => {
        let settled = false;
        const fail = (err) => {
          if (settled) return;
          settled = true;
          reject(err);
        };
        ws.on('error', fail);
        ws.on('finish', () => {
          if (settled) return;
          settled = true;
          resolve();
        });
        req.on('error', fail);
        req.on('aborted', () => fail(new Error('上传中断')));
        req.on('data', (chunk) => {
          saved += chunk.length;
          this.host.upload = { name: reserved, uploaded: saved, total: length };
          const now = Date.now();
          if (now - this.lastUploadNotify > 90 || saved >= length) {
            this.lastUploadNotify = now;
            this.notify();
          }
        });
        req.pipe(ws);
      });
      if (saved !== length) throw new Error('上传不完整');
      ws = null;
      const finalPath = uniqueExistingPath(dir, reserved);
      const finalName = path.basename(finalPath);
      await fsp.rename(temp, finalPath);
      finished = true;
      const stat = await fsp.stat(finalPath);
      const record = { name: finalName, size: stat.size, savedAt: Date.now(), path: finalPath };
      this.host.received.unshift(record);
      session.pending.delete(reserved);
      this.host.upload = null;
      this.notify(true);
      sendJson(res, 200, 'OK', { ok: true, name: finalName, size: stat.size });
    } catch (err) {
      if (ws) {
        try { ws.destroy(); } catch (_) {}
      }
      if (!finished) {
        try { await fsp.unlink(temp); } catch (_) {}
      }
      session.pending.delete(reserved);
      this.host.upload = null;
      this.notify(true);
      if (!res.headersSent) {
        sendJson(res, 500, 'Internal Server Error', { error: (err && err.message) || '保存失败' });
      }
    }
  }

  /* ------------------------------ 作为客户端 ------------------------------ */

  requestJson({ host, port, method = 'GET', path: pathname, headers = {}, body = null, timeout = 10000 }) {
    return new Promise((resolve, reject) => {
      const req = http.request({
        host,
        port,
        method,
        path: pathname,
        headers: {
          Host: `${host}:${port}`,
          Connection: 'close',
          ...headers,
          ...(body ? { 'Content-Length': String(Buffer.byteLength(body)) } : {})
        },
        timeout
      }, (res) => {
        const chunks = [];
        let size = 0;
        res.on('data', (chunk) => {
          size += chunk.length;
          if (size > MAX_JSON_BYTES) {
            req.destroy(new Error('响应内容过大'));
            return;
          }
          chunks.push(chunk);
        });
        res.on('end', () => {
          resolve({ status: res.statusCode || 0, headers: res.headers, body: Buffer.concat(chunks).toString('utf8') });
        });
        res.on('error', reject);
      });
      req.on('timeout', () => {
        req.destroy(Object.assign(new Error('连接超时'), { code: 'ETIMEDOUT' }));
      });
      req.on('error', reject);
      if (body) req.write(body);
      req.end();
    });
  }

  friendlyError(err, fallback) {
    if (!err) return fallback;
    const code = err.code || '';
    if (code === 'ETIMEDOUT' || /timeout/i.test(err.message || '')) return '连接超时，请确认两台设备在同一个 Wi-Fi';
    if (code === 'ECONNREFUSED') return '连接不上对方，对方可能已关闭传输';
    if (code === 'ENOTFOUND' || code === 'EAI_AGAIN') return '找不到对方的地址，请检查地址是否填写正确';
    if (code === 'EHOSTUNREACH' || code === 'ENETUNREACH') return '网络不可达，请确认两台设备在同一个局域网';
    return (err && err.message) || fallback;
  }

  errorFromHttp(response, fallback) {
    const parsed = parseJson(response.body || '');
    if (parsed && typeof parsed.error === 'string' && parsed.error.trim()) return parsed.error.trim();
    return fallback;
  }

  async connect(address, codeInput) {
    const link = parseTransferInput(address, codeInput);
    if (!link) {
      return { ok: false, error: '请填写对方显示的地址（形如 http://192.168.1.5:8787）和 6 位配对码' };
    }
    this.stopHost();
    const seq = ++this.clientSeq;
    this.stopPolling();
    this.client = {
      ...this.emptyClient(),
      status: 'connecting',
      host: link.host,
      port: link.port,
      message: ''
    };
    this.notify(true);
    try {
      const pair = await this.requestJson({
        host: link.host,
        port: link.port,
        method: 'POST',
        path: '/api/pair',
        headers: { 'Content-Type': 'application/json; charset=utf-8' },
        body: JSON.stringify({ code: link.code })
      });
      if (seq !== this.clientSeq) return { ok: false, error: '已取消' };
      if (pair.status < 200 || pair.status >= 300) {
        throw new Error(this.errorFromHttp(pair, '配对失败，请检查配对码是否正确'));
      }
      const data = parseJson(pair.body) || {};
      const token = typeof data.token === 'string' ? data.token : '';
      if (!token) throw new Error('对方返回的内容无法解析');
      const device = typeof data.device === 'string' && data.device.trim() ? data.device.trim() : '另一台设备';
      const files = await this.fetchFiles(link.host, link.port, token);
      if (seq !== this.clientSeq) return { ok: false, error: '已取消' };
      this.client = {
        ...this.emptyClient(),
        status: 'connected',
        host: link.host,
        port: link.port,
        device,
        files,
        token
      };
      this.startPolling(seq);
      this.notify(true);
      return { ok: true };
    } catch (err) {
      if (seq !== this.clientSeq) return { ok: false, error: '已取消' };
      const message = this.friendlyError(err, '连接失败，请确认两台设备在同一个 Wi-Fi');
      this.client = {
        ...this.client,
        status: 'failed',
        message,
        token: '',
        files: []
      };
      this.notify(true);
      return { ok: false, error: message };
    }
  }

  async fetchFiles(host, port, token) {
    const response = await this.requestJson({
      host,
      port,
      method: 'GET',
      path: '/api/files',
      headers: { 'X-AirBridge-Token': token }
    });
    if (response.status === 401) {
      throw new Error('连接已失效，请让对方重新开启传输后重新连接');
    }
    if (response.status < 200 || response.status >= 300) {
      throw new Error(this.errorFromHttp(response, '读取文件列表失败'));
    }
    const root = parseJson(response.body) || {};
    const files = Array.isArray(root.files) ? root.files : [];
    return files.map((item) => ({
      id: String(item.id || ''),
      name: String(item.name || '文件'),
      size: Number.isFinite(Number(item.size)) ? Number(item.size) : -1,
      mime: String(item.mime || 'application/octet-stream')
    })).filter((item) => item.id);
  }

  startPolling(seq) {
    this.stopPolling();
    this.pollTimer = setInterval(() => {
      if (seq !== this.clientSeq || this.client.status !== 'connected') return;
      this.refresh();
    }, 3000);
  }

  stopPolling() {
    if (this.pollTimer) {
      clearInterval(this.pollTimer);
      this.pollTimer = null;
    }
  }

  async refresh() {
    if (this.client.status !== 'connected' || this.refreshing) return;
    const seq = this.clientSeq;
    const { host, port, token } = this.client;
    this.refreshing = true;
    try {
      const files = await this.fetchFiles(host, port, token);
      if (seq !== this.clientSeq || this.client.status !== 'connected') return;
      const before = JSON.stringify(this.client.files);
      if (JSON.stringify(files) !== before) {
        this.client.files = files;
        this.notify(true);
      }
    } catch (err) {
      if (seq !== this.clientSeq || this.client.status !== 'connected') return;
      if (/失效/.test(err.message || '')) {
        this.stopPolling();
        this.client = { ...this.client, status: 'failed', message: err.message || '连接已失效，请重新连接', token: '', files: [] };
        this.notify(true);
      }
    } finally {
      this.refreshing = false;
    }
  }

  disconnect() {
    this.clientSeq += 1;
    this.stopPolling();
    const had = this.client.status !== 'idle' || this.client.outbox.length || this.client.downloads.length;
    this.client = this.emptyClient();
    this.sending = false;
    if (had) this.notify(true);
  }

  addOutboxFiles(filePaths) {
    if (this.client.status !== 'connected') return [];
    const added = [];
    for (const raw of filePaths || []) {
      try {
        const stat = fs.statSync(raw);
        if (!stat.isFile()) continue;
        const name = path.basename(raw);
        const item = {
          id: crypto.randomBytes(4).toString('hex'),
          name,
          size: stat.size,
          mime: mimeFor(name),
          path: raw,
          status: 'waiting',
          error: ''
        };
        this.client.outbox.push(item);
        added.push({ id: item.id, name: item.name, size: item.size });
      } catch (_) {}
    }
    if (added.length) {
      this.notify(true);
      this.sendPending();
    }
    return added;
  }

  retryOutboxFile(id) {
    const item = this.client.outbox.find((f) => f.id === id);
    if (!item || item.status !== 'failed') return;
    item.status = 'waiting';
    item.error = '';
    this.notify(true);
    this.sendPending();
  }

  removeOutboxFile(id) {
    this.client.outbox = this.client.outbox.filter((f) => f.id !== id);
    this.notify(true);
  }

  async sendPending() {
    if (this.sending) return;
    this.sending = true;
    try {
      while (this.client.status === 'connected') {
        const next = this.client.outbox.find((f) => f.status === 'waiting');
        if (!next) break;
        next.status = 'sending';
        next.error = '';
        this.notify();
        try {
          await this.uploadOne(next);
          if (this.client.outbox.includes(next)) {
            next.status = 'sent';
            next.error = '';
          }
          this.client.error = '';
        } catch (err) {
          if (this.client.outbox.includes(next)) {
            next.status = 'failed';
            next.error = this.friendlyError(err, '发送失败');
          }
        } finally {
          this.client.upload = null;
          this.notify(true);
        }
      }
    } finally {
      this.sending = false;
      if (this.client.status === 'connected' && this.client.outbox.some((f) => f.status === 'waiting')) {
        this.sendPending();
      }
    }
  }

  uploadOne(item) {
    const { host, port, token } = this.client;
    return new Promise((resolve, reject) => {
      let stat;
      try {
        stat = fs.statSync(item.path);
      } catch (_) {
        reject(new Error('文件不存在或已被移动'));
        return;
      }
      const size = stat.size;
      const req = http.request({
        host,
        port,
        method: 'POST',
        path: `/api/upload?name=${encodeURIComponent(item.name || 'file')}`,
        headers: {
          Host: `${host}:${port}`,
          'X-AirBridge-Token': token,
          'Content-Type': item.mime || 'application/octet-stream',
          'Content-Length': String(size),
          Connection: 'close'
        },
        timeout: 30000
      }, (res) => {
        const chunks = [];
        res.on('data', (chunk) => chunks.push(chunk));
        res.on('end', () => {
          const text = Buffer.concat(chunks).toString('utf8');
          if (res.statusCode >= 200 && res.statusCode < 300) {
            resolve();
            return;
          }
          const parsed = parseJson(text) || {};
          reject(new Error(parsed.error || `发送失败（HTTP ${res.statusCode}）`));
        });
        res.on('error', reject);
      });
      req.on('timeout', () => {
        req.destroy(Object.assign(new Error('发送超时'), { code: 'ETIMEDOUT' }));
      });
      req.on('error', reject);
      let sent = 0;
      let lastNotify = 0;
      const stream = fs.createReadStream(item.path);
      stream.on('error', (err) => {
        try { req.destroy(err); } catch (_) {}
        reject(err);
      });
      stream.on('data', (chunk) => {
        sent += chunk.length;
        const now = Date.now();
        if (now - lastNotify > 90 || sent >= size) {
          lastNotify = now;
          this.client.upload = { name: item.name || 'file', done: sent, total: size };
          this.notify();
        }
      });
      stream.pipe(req);
    });
  }

  async download(fileId) {
    if (this.client.status !== 'connected') return { ok: false, error: '还没有连接设备' };
    if (this.client.downloadingId) return { ok: false, error: '正在下载另一个文件，请稍候' };
    const file = this.client.files.find((f) => f.id === fileId);
    if (!file) return { ok: false, error: '文件不存在或已被移除' };
    const seq = this.clientSeq;
    this.client.downloadingId = fileId;
    this.client.error = '';
    let temp = '';
    try {
      const dir = this.getSaveDir();
      await fsp.mkdir(dir, { recursive: true });
      const finalPath = uniqueExistingPath(dir, sanitizeName(file.name));
      const finalName = path.basename(finalPath);
      temp = path.join(dir, `.airbridge-${crypto.randomBytes(6).toString('hex')}.part`);
      const { host, port, token } = this.client;
      await new Promise((resolve, reject) => {
        const req = http.request({
          host,
          port,
          method: 'GET',
          path: `/api/download?t=${encodeURIComponent(token)}&id=${encodeURIComponent(fileId)}`,
          headers: { Host: `${host}:${port}`, 'X-AirBridge-Token': token, Connection: 'close' },
          timeout: 60000
        }, (res) => {
          if (res.statusCode < 200 || res.statusCode >= 300) {
            const chunks = [];
            res.on('data', (c) => chunks.push(c));
            res.on('end', () => {
              const parsed = parseJson(Buffer.concat(chunks).toString('utf8')) || {};
              reject(new Error(parsed.error || `下载失败（HTTP ${res.statusCode}）`));
            });
            res.on('error', reject);
            return;
          }
          const total = Number(res.headers['content-length'] || file.size || 0);
          const ws = fs.createWriteStream(temp, { flags: 'wx' });
          let done = 0;
          let lastNotify = 0;
          let settled = false;
          const fail = (err) => {
            if (settled) return;
            settled = true;
            try { ws.destroy(); } catch (_) {}
            try { res.destroy(); } catch (_) {}
            try { req.destroy(); } catch (_) {}
            reject(err);
          };
          ws.on('error', fail);
          res.on('error', fail);
          res.on('data', (chunk) => {
            done += chunk.length;
            const now = Date.now();
            if (now - lastNotify > 90) {
              lastNotify = now;
              this.client.download = { name: finalName, done, total };
              this.notify();
            }
          });
          ws.on('finish', () => {
            if (settled) return;
            settled = true;
            if (total > 0 && done !== total) {
              reject(new Error('下载不完整，请重试'));
              return;
            }
            this.client.download = { name: finalName, done, total: total || done };
            resolve();
          });
          res.pipe(ws);
        });
        req.on('timeout', () => {
          req.destroy(Object.assign(new Error('下载超时'), { code: 'ETIMEDOUT' }));
        });
        req.on('error', reject);
        req.end();
      });
      await fsp.rename(temp, finalPath);
      temp = '';
      const stat = await fsp.stat(finalPath);
      if (seq === this.clientSeq) {
        this.client.downloads.unshift({ name: finalName, size: stat.size, savedAt: Date.now(), path: finalPath });
        this.client.download = null;
        this.client.error = '';
        this.notify(true);
      }
      return { ok: true, path: finalPath };
    } catch (err) {
      if (temp) {
        try { await fsp.unlink(temp); } catch (_) {}
      }
      if (seq === this.clientSeq) {
        this.client.download = null;
        this.client.downloadingId = '';
        const message = this.friendlyError(err, '下载失败');
        this.client.error = message;
        this.notify(true);
        return { ok: false, error: message };
      }
      return { ok: false, error: '已取消' };
    } finally {
      if (seq === this.clientSeq) this.client.downloadingId = '';
    }
  }

  dispose() {
    this.clientSeq += 1;
    this.stopPolling();
    this.stopHost();
    if (this.emitTimer) {
      clearTimeout(this.emitTimer);
      this.emitTimer = null;
    }
  }
}

module.exports = {
  TransferManager,
  parseTransferInput,
  sanitizeName,
  findLanAddress
};
