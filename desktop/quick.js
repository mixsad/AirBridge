'use strict';
// A paired phone keeps one outbound HTTPS request open on Wi-Fi. Dropping a
// file answers that request. The ordinary browser transfer server has no access.
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const https = require('node:https');
const crypto = require('node:crypto');
const dgram = require('node:dgram');
const { pipeline } = require('node:stream/promises');
const { Transform } = require('node:stream');
const QRCode = require('qrcode');
const { findLanAddress, sanitizeName } = require('./transfer');

const random = () => crypto.randomBytes(32).toString('hex');
const hash = value => crypto.createHash('sha256').update(value).digest('hex');
const privateIP = ip => /^(10\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.)/.test(ip || '');
const bits = ip => ip.split('.').reduce((a, v) => (a << 8) | Number(v), 0);
function lan() {
  const ip = findLanAddress();
  if (!privateIP(ip)) return null;
  return Object.values(os.networkInterfaces()).flat().find(item => item.address === ip);
}

function identity() {
  const forge = require('node-forge');
  const {privateKey, publicKey} = crypto.generateKeyPairSync('rsa', {
    modulusLength: 2048, privateKeyEncoding: {type: 'pkcs8', format: 'pem'},
    publicKeyEncoding: {type: 'spki', format: 'pem'}
  });
  const cert = forge.pki.createCertificate();
  cert.publicKey = forge.pki.publicKeyFromPem(publicKey);
  cert.serialNumber = '01' + crypto.randomBytes(15).toString('hex');
  cert.validity.notBefore = new Date(Date.now() - 86400000);
  cert.validity.notAfter.setFullYear(cert.validity.notAfter.getFullYear() + 10);
  const name = [{name: 'commonName', value: 'quick.airbridge.local'}];
  cert.setSubject(name);
  cert.setIssuer(name);
  cert.setExtensions([{name: 'subjectAltName', altNames: [{type: 2, value: name[0].value}]}]);
  cert.sign(forge.pki.privateKeyFromPem(privateKey), forge.md.sha256.create());
  return {key: privateKey, cert: forge.pki.certificateToPem(cert)};
}
function send(res, code, body = {}) {
  if (res.destroyed || res.writableEnded) return;
  res.writeHead(code, {'Content-Type': 'application/json', 'Cache-Control': 'no-store'});
  res.end(JSON.stringify(body));
}
function uniqueTarget(dir, raw) {
  const name = sanitizeName(raw).replace(/[. ]+$/, '') || 'file';
  const {name: stem, ext} = path.parse(name);
  if (/^(con|aux|prn|nul|com[1-9]|lpt[1-9])(\.|$)/i.test(name)) throw Error('文件名不可用');
  for (let n = 0; n < 10000; n++) {
    const dest = path.join(dir, n ? stem + ' (' + n + ')' + ext : name);
    if (!fs.existsSync(dest)) return dest;
  }
  throw Error('重名文件过多');
}

class QuickDrop {
  constructor({dataDir, getSaveDir, onChange, network = lan}) {
    this.file = path.join(dataDir, 'quick-device.json');
    this.getSaveDir = getSaveDir;
    this.onChange = onChange;
    this.network = network;
    this.queue = [];
    this.history = [];
    this.sockets = new Set();
    this.lastSeen = 0;
    this.error = '';
    try {
      const data = JSON.parse(fs.readFileSync(this.file, 'utf8'));
      if (data.cert && data.key && data.phone?.hash) this.data = data;
    } catch {}
    this.timer = setInterval(() => this.tick(), 2000);
    this.timer.unref();
    this.tick();
  }
  get phone() { return this.data?.phone; }
  get online() {
    return !!(this.phone && this.server && (this.poll || this.upload || this.sending || Date.now() - this.lastSeen < 6500));
  }
  snapshot() {
    const active = this.upload || this.queue[0];
    const visible = ({id, name, size, done, speed, status, incoming}) =>
      ({id, name, size, done, speed, status, incoming});
    return {phone: this.phone?.name || '', online: this.online, error: this.error,
      qr: this.qr || '', expires: this.expires || 0, pending: this.queue.length,
      active: active ? visible(active) : null, history: this.history.map(visible)};
  }
  emit() {
    this.wasOnline = this.online;
    this.onChange(this.snapshot());
  }
  tick() {
    if (this.expires && Date.now() >= this.expires) this.closePairing();
    if (this.phone || this.invite) {
      const net = this.network();
      if (net?.address !== this.net?.address || net?.netmask !== this.net?.netmask) this.stopServer();
      if (!this.server && net) this.listen(net);
      if (!net && this.error !== '请连接局域网') {
        this.error = '请连接局域网';
        this.emit();
      }
    }
    const job = this.queue[0];
    if (job && !this.sending && Date.now() - job.touched > 60000) {
      // A waiting batch has one expiry, not another minute per file.
      const expired = this.queue.splice(0);
      for (const item of expired) this.record(item, 'timeout');
    }
    if (this.wasOnline !== this.online) this.emit();
  }
  openPairing() {
    if (this.phone) return;
    if (!this.data) this.data = identity();
    this.invite = random();
    this.expires = Date.now() + 120000;
    this.qr = '';
    this.error = '';
    this.tick();
    if (this.server?.listening) this.makeQR();
    this.emit();
  }
  closePairing() {
    this.invite = this.qr = '';
    this.expires = 0;
    if (!this.phone) this.stopServer();
    this.emit();
  }
  async makeQR() {
    const {invite, net, port} = this;
    if (!invite || !net || !port) return;
    const query = new URLSearchParams({ip: net.address, port, pin: this.pin, invite,
      name: os.hostname().replace(/\.local$/i, '').slice(0, 36)});
    const qr = await QRCode.toDataURL('airbridge://quick?' + query, {margin: 2, width: 600, errorCorrectionLevel: 'M'});
    if (this.invite === invite && this.net === net) { this.qr = qr; this.emit(); }
  }
  listen(net) {
    this.net = net;
    this.pin = hash(new crypto.X509Certificate(this.data.cert).raw);
    const server = this.server = https.createServer({
      key: this.data.key, cert: this.data.cert, minVersion: 'TLSv1.2',
      requestTimeout: 0, headersTimeout: 12000, handshakeTimeout: 10000
    }, (req, res) => {
      this.route(req, res).catch(() => {
        if (!res.headersSent) send(res, 500);
        else res.destroy();
      });
    });
    server.maxConnections = 12;
    server.setTimeout(50000, socket => socket.destroy());
    server.on('connection', socket => {
      if (!this.sameLAN(socket.remoteAddress)) return socket.destroy();
      this.sockets.add(socket);
      socket.on('close', () => this.sockets.delete(socket));
    });
    server.on('error', err => {
      if (server !== this.server) return;
      if (err.code === 'EADDRINUSE' && !server.listening && !server.usedFallback) {
        server.usedFallback = true;
        return server.listen(0, net.address);
      }
      this.stopServer();
      this.error = '无法开启快投，请检查局域网权限';
      this.emit();
    });
    server.on('listening', () => {
      if (server !== this.server) return server.close();
      this.port = server.address().port;
      this.error = '';
      if (this.invite) this.makeQR();
      this.discovery();
      this.emit();
    });
    server.listen(43877, net.address);
  }
  sameLAN(ip) {
    return this.net && privateIP(ip) && ((bits(ip) ^ bits(this.net.address)) & bits(this.net.netmask)) === 0;
  }
  // Only an already paired device knows which fingerprint to look for.
  // Discovery never carries credentials. The phone still verifies the full TLS pin.
  discovery() {
    const sock = this.udp = dgram.createSocket({type: 'udp4', reuseAddr: true});
    sock.on('error', () => { try { sock.close(); } catch {} });
    sock.on('message', (msg, remote) => {
      if (!this.phone || !this.sameLAN(remote.address) || msg.toString() !== 'ABQ1:' + this.pin.slice(0, 20)) return;
      sock.send(Buffer.from('ABQ1:' + this.port), remote.port, remote.address, () => {});
    });
    sock.bind(43878);
  }
  stopServer() {
    this.server?.close();
    this.server = this.net = null;
    this.port = 0;
    if (this.udp) { try { this.udp.close(); } catch {} this.udp = null; }
    for (const socket of this.sockets) socket.destroy();
    this.poll = null;
    this.lastSeen = 0;
    this.qr = '';
  }
  forget() {
    fs.rmSync(this.file, {force: true});
    this.queue = [];
    this.history = [];
    this.data = this.upload = this.sending = null;
    this.error = '';
    this.closePairing();
  }
  enqueue(paths) {
    if (!this.phone) return {error: '请先绑定主力机，再拖入文件'};
    const files = [];
    for (const file of paths) {
      try {
        const st = fs.lstatSync(file);
        if (!st.isFile() || !path.isAbsolute(file)) continue;
        files.push({id: random(), path: file, name: path.basename(file), size: st.size,
          mtime: st.mtimeMs, done: 0, speed: 0, status: 'waiting', touched: Date.now()});
      } catch {}
    }
    if (!files.length) return {error: '请选择本机文件，暂不支持文件夹或快捷链接'};
    this.queue.push(...files);
    this.wake();
    this.emit();
    return {added: files.length, skipped: paths.length - files.length};
  }
  cancel() {
    this.queue = [];
    this.sending?.destroy();
    this.sending = null;
    this.emit();
  }
  finish(job, status) {
    if (this.queue[0] !== job) return;
    this.queue.shift();
    if (this.queue.length) this.queue[0].touched = Date.now();
    this.record(job, status);
  }
  record(job, status) {
    job.status = status;
    this.history.unshift(job);
    this.history.length = Math.min(this.history.length, 30);
    this.emit();
  }
  meter(job) {
    let last = Date.now(), base = 0;
    job.done = job.speed = 0;
    return new Transform({transform: (part, _, cb) => {
      job.done += part.length;
      const now = job.touched = Date.now();
      if (now - last >= 120) {
        job.speed = Math.round((job.done - base) * 1000 / (now - last));
        base = job.done;
        last = now;
        this.emit();
      }
      cb(null, part);
    }});
  }
  wake() {
    if (!this.poll || !this.queue.length) return;
    const job = this.queue[0];
    job.touched = Date.now();
    send(this.poll, 200, {id: job.id, name: job.name, size: job.size});
    this.poll = null;
  }
  async route(req, res) {
    const url = new URL(req.url, 'https://quick.airbridge.local');
    const {pathname, searchParams} = url;
    const auth = req.headers.authorization;
    if (pathname === '/claim' && req.method === 'POST') {
      const key = req.headers['x-phone-key'];
      if (!this.invite || Date.now() >= this.expires || this.phone ||
          auth !== 'Bearer ' + this.invite || !/^[0-9a-f]{64}$/.test(key || '')) return send(res, 403);
      const name = (searchParams.get('name') || 'Android').replace(/[\x00-\x1f]/g, '').slice(0, 48);
      const data = {...this.data, phone: {name, hash: hash(key)}};
      fs.writeFileSync(this.file + '.new', JSON.stringify(data), {mode: 0o600});
      fs.renameSync(this.file + '.new', this.file);
      this.data = data;
      this.lastSeen = Date.now();
      this.closePairing();
      return send(res, 200);
    }
    if (!this.phone || !auth?.startsWith('Bearer ') || hash(auth.slice(7)) !== this.phone.hash) return send(res, 403);
    this.lastSeen = Date.now();
    if (req.method === 'POST' && pathname === '/unlink') {
      const paired = this.phone;
      res.on('finish', () => { if (this.phone === paired) this.forget(); });
      return send(res, 200);
    }
    if (req.method === 'GET' && pathname === '/next') {
      if (!this.queue.length && searchParams.has('hello')) {
        this.emit();
        return send(res, 200);
      }
      if (this.poll) send(this.poll, 200);
      this.poll = res;
      const timeout = setTimeout(() => send(res, 200), 19000);
      res.on('close', () => {
        clearTimeout(timeout);
        if (this.poll === res) this.poll = null;
      });
      this.wake();
      if (!this.wasOnline) this.emit();
      return;
    }
    if (req.method === 'POST' && pathname === '/push') return this.receive(req, res, searchParams.get('name'));
    const job = this.queue[0];
    if (!job || job.id !== searchParams.get('id')) return send(res, 404);
    if (req.method === 'POST' && pathname === '/receipt') {
      this.finish(job, searchParams.get('ok') === '1' ? 'saved' : 'failed');
      return send(res, 200);
    }
    if (req.method !== 'GET' || pathname !== '/pull' || this.sending) return send(res, 409);
    const st = fs.lstatSync(job.path, {throwIfNoEntry: false});
    if (!st?.isFile() || st.size !== job.size || st.mtimeMs !== job.mtime) {
      this.finish(job, 'changed');
      return send(res, 410);
    }
    this.sending = res;
    job.status = 'sending';
    res.writeHead(200, {'Content-Type':'application/octet-stream', 'Content-Length': job.size});
    this.emit();
    try {
      await pipeline(fs.createReadStream(job.path), this.meter(job), res);
      if (this.queue[0] === job) job.status = 'saving';
    } catch {
      job.status = 'waiting';
    } finally {
      if (this.sending === res) this.sending = null;
      this.emit();
    }
  }
  async receive(req, res, name) {
    if (this.upload) return send(res, 409);
    const size = Number(req.headers['content-length'] ?? -1);
    const dir = this.getSaveDir();
    fs.mkdirSync(dir, {recursive: true});
    const dest = uniqueTarget(dir, name);
    const job = this.upload = {id: random(), name: path.basename(dest), size, path: dest, incoming: true, status: 'receiving'};
    const tmp = path.join(dir, '.airbridge-' + job.id + '.part');
    this.emit();
    try {
      await pipeline(req, this.meter(job), fs.createWriteStream(tmp, {flags: 'wx', mode: 0o600}));
      if (this.upload !== job || !req.complete || (size >= 0 && size !== job.done)) throw Error('incomplete');
      // Use an exclusive target. Never overwrite an existing file.
      try { fs.linkSync(tmp, dest); } catch (e) {
        if (e.code === 'EEXIST') throw e;
        fs.copyFileSync(tmp, dest, fs.constants.COPYFILE_EXCL);
      }
      job.size = job.done;
      this.record(job, 'received');
      send(res, 200);
    } catch {
      if (this.upload === job) this.record(job, 'failed');
      send(res, 500);
    } finally {
      try { fs.rmSync(tmp, {force: true}); } catch {}
      if (this.upload === job) this.upload = null;
      this.emit();
    }
  }
  dispose() { clearInterval(this.timer); this.stopServer(); }
}
module.exports = {QuickDrop};
