const fs = require('fs');
const fsp = fs.promises;
const path = require('path');
const os = require('os');
const crypto = require('crypto');
const { execFile, spawn } = require('child_process');
const { net } = require('electron');

const REPO_URL = 'https://github.com/mixsad/AirBridge';
const RELEASES_URL = `${REPO_URL}/releases`;
const API_URL = 'https://api.github.com/repos/mixsad/AirBridge/releases/latest';
const RED_MARKER = '<!--ab-red-ring:7c1e-->';

function compareVersions(a, b) {
  const parts = (value) => String(value || '')
    .replace(/^v/i, '')
    .split('-')[0]
    .split('+')[0]
    .split('.')
    .map((n) => {
      const v = parseInt(n, 10);
      return Number.isFinite(v) ? v : 0;
    });
  const left = parts(a);
  const right = parts(b);
  for (let i = 0; i < Math.max(left.length, right.length); i += 1) {
    const l = left[i] || 0;
    const r = right[i] || 0;
    if (l !== r) return l > r ? 1 : -1;
  }
  return 0;
}

function cleanNotes(notes) {
  return String(notes || '').split(RED_MARKER).join('').trim();
}

function desktopAssetName(version, platform, arch) {
  const clean = String(version || '').trim().replace(/^v/i, '');
  if (!/^[0-9A-Za-z._-]+$/.test(clean)) return null;
  if (platform === 'darwin') {
    const target = arch === 'x64' ? 'x64' : 'arm64';
    return `AirBridge-Desktop-${clean}-mac-${target}.zip`;
  }
  if (platform === 'win32') return `AirBridge-Desktop-${clean}-win-x64.zip`;
  return null;
}

function selectAsset(assets, version, platform, arch) {
  const expected = desktopAssetName(version, platform, arch);
  if (!expected) return null;
  const list = Array.isArray(assets) ? assets : [];
  const exact = list.find((a) => a && a.name === expected);
  if (exact) return exact;
  const suffix = expected.replace(/^AirBridge-Desktop-[^-]+-/, '');
  return list.find((a) => a && typeof a.name === 'string' && a.name.startsWith('AirBridge-Desktop-') && a.name.endsWith(suffix)) || null;
}

function parseChecksums(text, assetName) {
  const lines = String(text || '').split(/\r?\n/);
  for (const line of lines) {
    const match = /^([0-9a-fA-F]{64})\s+\*?(.+)$/.exec(line.trim());
    if (!match) continue;
    const name = path.basename(match[2].trim());
    if (name === assetName) return match[1].toLowerCase();
  }
  return null;
}

function safeError(err, fallback) {
  if (!err) return fallback;
  const msg = String(err.message || '').trim();
  if (/ERR_NAME_NOT_RESOLVED|ERR_INTERNET_DISCONNECTED|ERR_CONNECTION|ERR_TIMED_OUT|ERR_PROXY/i.test(msg)) {
    return '网络连接失败，请检查网络或系统代理后重试';
  }
  return msg || fallback;
}

/** 用 Chromium 网络栈请求，自动使用系统代理，并支持重定向。 */
function netGetBuffer(url, options = {}) {
  const timeout = options.timeout || 15000;
  const maxBytes = options.maxBytes || 1024 * 1024;
  const headers = options.headers || {};
  return new Promise((resolve, reject) => {
    let done = false;
    const finish = (err, value) => {
      if (done) return;
      done = true;
      clearTimeout(timer);
      if (err) reject(err);
      else resolve(value);
    };
    const request = net.request({ method: 'GET', url, redirect: 'follow' });
    request.setHeader('User-Agent', headers['User-Agent'] || 'AirBridge-Desktop');
    for (const [key, value] of Object.entries(headers)) {
      if (key.toLowerCase() === 'user-agent') continue;
      request.setHeader(key, value);
    }
    const timer = setTimeout(() => {
      try { request.abort(); } catch (_) {}
      finish(new Error('请求超时'));
    }, timeout);
    request.on('response', (response) => {
      const chunks = [];
      let size = 0;
      response.on('data', (chunk) => {
        size += chunk.length;
        if (size > maxBytes) {
          try { request.abort(); } catch (_) {}
          finish(new Error('响应内容过大'));
          return;
        }
        chunks.push(chunk);
      });
      response.on('end', () => {
        finish(null, {
          status: response.statusCode || 0,
          headers: response.headers || {},
          body: Buffer.concat(chunks)
        });
      });
      response.on('error', (err) => finish(err));
    });
    request.on('error', (err) => finish(err));
    try {
      request.end();
    } catch (err) {
      finish(err);
    }
  });
}

function netDownloadToFile(url, targetPath, options = {}) {
  const timeout = options.timeout || 60000;
  const onProgress = options.onProgress || (() => {});
  return new Promise((resolve, reject) => {
    let done = false;
    let responseStream = null;
    let writeStream = null;
    let downloaded = 0;
    let total = -1;
    const cleanup = () => {
      if (writeStream) {
        try { writeStream.destroy(); } catch (_) {}
        writeStream = null;
      }
    };
    const finish = (err, value) => {
      if (done) return;
      done = true;
      clearTimeout(timer);
      if (err) {
        cleanup();
        reject(err);
      } else {
        resolve(value);
      }
    };
    const request = net.request({ method: 'GET', url, redirect: 'follow' });
    request.setHeader('User-Agent', options.userAgent || 'AirBridge-Desktop');
    if (options.referer) request.setHeader('Referer', options.referer);
    let timer = setTimeout(() => {
      try { request.abort(); } catch (_) {}
      if (responseStream) {
        try { responseStream.destroy(); } catch (_) {}
      }
      finish(new Error('下载超时'));
    }, timeout);
    const bump = () => {
      clearTimeout(timer);
      timer = setTimeout(() => {
        try { request.abort(); } catch (_) {}
        finish(new Error('下载超时'));
      }, timeout);
    };
    options.abortHook = () => {
      try { request.abort(); } catch (_) {}
      cleanup();
      finish(new Error('已取消下载'));
    };
    request.on('response', (response) => {
      responseStream = response;
      if ((response.statusCode || 0) !== 200) {
        finish(new Error(`下载失败（HTTP ${response.statusCode}）`));
        return;
      }
      const len = Number(response.headers['content-length']);
      total = Number.isFinite(len) && len > 0 ? len : -1;
      writeStream = fs.createWriteStream(targetPath, { flags: 'wx' });
      writeStream.on('error', (err) => finish(err));
      writeStream.on('finish', () => {
        if (done) return;
        if (total > 0 && downloaded !== total) {
          finish(new Error('下载不完整，请重试'));
          return;
        }
        finish(null, { size: downloaded, total });
      });
      response.on('data', (chunk) => {
        if (done) return;
        bump();
        downloaded += chunk.length;
        writeStream.write(chunk);
        onProgress(downloaded, total);
      });
      response.on('end', () => {
        if (done) return;
        try { writeStream.end(); } catch (_) {}
      });
      response.on('error', (err) => finish(err));
      response.on('aborted', () => finish(new Error('连接中断，请重试')));
    });
    request.on('error', (err) => finish(err));
    try {
      request.end();
    } catch (err) {
      finish(err);
    }
  });
}

function hashFile(filePath) {
  return new Promise((resolve, reject) => {
    const hash = crypto.createHash('sha256');
    const stream = fs.createReadStream(filePath);
    stream.on('error', reject);
    stream.on('data', (chunk) => hash.update(chunk));
    stream.on('end', () => resolve(hash.digest('hex')));
  });
}

function runCommand(command, args, timeout = 120000) {
  return new Promise((resolve, reject) => {
    execFile(command, args, { timeout, maxBuffer: 4 * 1024 * 1024 }, (err, stdout, stderr) => {
      if (err) {
        err.message = (stderr && String(stderr).trim()) || err.message;
        reject(err);
        return;
      }
      resolve({ stdout, stderr });
    });
  });
}

/** 软件内检查更新 + 下载校验 + 替换安装。 */
class Updater {
  constructor(options) {
    this.app = options.app;
    this.onChange = options.onChange || (() => {});
    this.quitApp = options.quit || (() => { try { this.app.quit(); } catch (_) {} });
    this.windowGetter = options.getWindow || (() => null);
    this.feedUrl = options.feedUrl || process.env.AIRBRIDGE_UPDATE_API || API_URL;
    this.state = this.idleState();
    this.abortDownload = null;
    this.tempRoot = () => path.join(os.tmpdir(), 'airbridge-update');
  }

  idleState() {
    return {
      phase: 'idle',
      currentVersion: this.app.getVersion(),
      version: '',
      name: '',
      notes: '',
      publishedAt: '',
      htmlUrl: RELEASES_URL,
      assetName: '',
      assetSize: 0,
      downloaded: 0,
      total: 0,
      percent: 0,
      message: ''
    };
  }

  setState(patch) {
    this.state = { ...this.state, ...patch };
    this.onChange(this.snapshot());
  }

  snapshot() {
    return { ...this.state };
  }

  busy() {
    return ['checking', 'downloading', 'verifying', 'installing'].includes(this.state.phase);
  }

  allowedAssetUrl(url) {
    const value = String(url || '');
    if (/^https:\/\//.test(value)) return true;
    return /^http:\/\/127\.0\.0\.1(?::\d+)?\//.test(value) && /^http:\/\/127\.0\.0\.1(?::\d+)?\//.test(this.feedUrl);
  }

  async check() {
    if (this.busy()) return { ok: false, error: '正在处理中' };
    const current = this.app.getVersion();
    this.state = { ...this.idleState(), currentVersion: current, phase: 'checking' };
    this.onChange(this.snapshot());
    try {
      const response = await netGetBuffer(this.feedUrl, {
        timeout: 15000,
        maxBytes: 2 * 1024 * 1024,
        headers: {
          Accept: 'application/vnd.github+json',
          'User-Agent': `AirBridge-Desktop/${current}`
        }
      });
      if (response.status !== 200) {
        throw new Error(`GitHub 返回 HTTP ${response.status}`);
      }
      let release;
      try {
        release = JSON.parse(response.body.toString('utf8'));
      } catch (_) {
        throw new Error('GitHub 返回的内容无法解析');
      }
      const rawTag = String((release && release.tag_name) || '').trim();
      const latest = rawTag.replace(/^v/i, '');
      if (!latest) throw new Error('Release 里没有版本号');
      const notes = cleanNotes(release.body || '');
      const base = {
        currentVersion: current,
        version: latest,
        name: String(release.name || `AirBridge ${latest}`),
        notes,
        publishedAt: String(release.published_at || ''),
        htmlUrl: String(release.html_url || RELEASES_URL),
        platform: process.platform,
        arch: process.arch
      };
      if (compareVersions(latest, current) <= 0) {
        this.state = { ...this.idleState(), ...base, phase: 'uptodate', version: current, message: '已是最新版本' };
        this.onChange(this.snapshot());
        return { ok: true, state: this.snapshot() };
      }
      const asset = selectAsset(release.assets, latest, process.platform, process.arch);
      this.state = {
        ...this.idleState(),
        ...base,
        phase: 'available',
        assetName: asset ? String(asset.name) : '',
        assetSize: asset ? Number(asset.size || 0) : 0,
        message: asset ? '' : '这个版本还没有提供当前电脑平台的安装包'
      };
      this._release = release;
      this._asset = asset;
      this.onChange(this.snapshot());
      return { ok: true, state: this.snapshot() };
    } catch (err) {
      this.state = {
        ...this.idleState(),
        currentVersion: current,
        phase: 'error',
        message: safeError(err, '检查更新失败')
      };
      this.onChange(this.snapshot());
      return { ok: false, error: this.state.message, state: this.snapshot() };
    }
  }

  async download() {
    if (!['available', 'error'].includes(this.state.phase) || !this._release || !this._asset) {
      return { ok: false, error: '当前没有可下载的更新' };
    }
    const release = this._release;
    const asset = this._asset;
    const version = this.state.version;
    const platform = process.platform;
    const dir = path.join(this.tempRoot(), `v${version}`);
    const safeVersion = String(version).replace(/[^0-9A-Za-z._-]/g, '');
    let zipPath = '';
    let extractDir = '';
    try {
      await fsp.rm(dir, { recursive: true, force: true });
      await fsp.mkdir(dir, { recursive: true });
      zipPath = path.join(dir, asset.name);
      extractDir = path.join(dir, 'extracted');
      const downloadUrl = String(asset.browser_download_url || '');
      if (!this.allowedAssetUrl(downloadUrl)) throw new Error('安装包地址无效');
      this.setState({
        phase: 'downloading',
        version,
        name: String(release.name || `AirBridge ${version}`),
        notes: cleanNotes(release.body || ''),
        publishedAt: String(release.published_at || ''),
        htmlUrl: String(release.html_url || RELEASES_URL),
        assetName: String(asset.name || ''),
        assetSize: Number(asset.size || 0),
        downloaded: 0,
        total: Number(asset.size || 0) > 0 ? Number(asset.size) : -1,
        percent: 0,
        message: ''
      });
      let lastEmit = 0;
      const userAgent = `AirBridge-Desktop/${this.app.getVersion()}`;
      await new Promise((resolve, reject) => {
        let aborted = false;
        const requestOptions = {
          userAgent,
          timeout: 60000,
          onProgress: (downloaded, total) => {
            const now = Date.now();
            if (now - lastEmit > 100) {
              lastEmit = now;
              const pct = total > 0 ? Math.min(100, Math.floor((downloaded / total) * 100)) : 0;
              this.setState({ downloaded, total: total > 0 ? total : this.state.total, percent: pct });
            }
          }
        };
        netDownloadToFile(downloadUrl, zipPath, requestOptions).then(resolve, reject);
        this.abortDownload = () => {
          if (aborted) return;
          aborted = true;
          if (requestOptions.abortHook) requestOptions.abortHook();
        };
      });
      this.abortDownload = null;
      this.setState({ phase: 'verifying', percent: 100, downloaded: this.state.total > 0 ? this.state.total : this.state.downloaded, message: '正在校验安装包…' });
      await this.verifyChecksum(release, asset, zipPath, userAgent);
      await fsp.mkdir(extractDir, { recursive: true });
      await this.extract(zipPath, extractDir, platform);
      const extracted = await this.locateExtracted(extractDir, platform);
      this._installed = { zipPath, extractDir, target: extracted, version };
      this.setState({ phase: 'ready', message: '下载完成，可以安装并重启' });
      return { ok: true, state: this.snapshot() };
    } catch (err) {
      this.abortDownload = null;
      const message = err && err.message === '已取消下载' ? '已取消下载' : safeError(err, '下载更新失败');
      if (err && err.message === '已取消下载') {
        this.setState({ phase: 'available', percent: 0, downloaded: 0, message: '' });
        return { ok: false, error: '已取消下载', state: this.snapshot() };
      }
      try { await fsp.rm(dir, { recursive: true, force: true }); } catch (_) {}
      this.setState({ phase: 'error', message });
      return { ok: false, error: message, state: this.snapshot() };
    }
  }

  async verifyChecksum(release, asset, zipPath, userAgent) {
    const assets = Array.isArray(release.assets) ? release.assets : [];
    const sumAsset = assets.find((a) => a && /^SHA256SUMS(\.txt)?$/i.test(String(a.name || '')));
    if (!sumAsset || !this.allowedAssetUrl(sumAsset.browser_download_url)) {
      throw new Error('发布包里缺少校验文件，无法确认安装包完整性');
    }
    const response = await netGetBuffer(sumAsset.browser_download_url, {
      timeout: 20000,
      maxBytes: 256 * 1024,
      headers: { 'User-Agent': userAgent }
    });
    if (response.status !== 200) throw new Error('读取校验文件失败');
    const expected = parseChecksums(response.body.toString('utf8'), asset.name);
    if (!expected) throw new Error('校验文件里没有这个安装包的记录');
    const actual = await hashFile(zipPath);
    if (actual !== expected) throw new Error('安装包校验失败，请重新下载');
  }

  async extract(zipPath, destDir, platform) {
    if (platform === 'darwin') {
      await runCommand('/usr/bin/ditto', ['-x', '-k', zipPath, destDir], 180000);
      return;
    }
    if (platform === 'win32') {
      const quote = (value) => `'${String(value).replace(/'/g, "''")}'`;
      const script = `Expand-Archive -LiteralPath ${quote(zipPath)} -DestinationPath ${quote(destDir)} -Force`;
      await runCommand('powershell.exe', ['-NoProfile', '-ExecutionPolicy', 'Bypass', '-Command', script], 240000);
      return;
    }
    throw new Error('当前系统不支持自动安装更新');
  }

  async locateExtracted(extractDir, platform) {
    if (platform === 'darwin') {
      const candidates = [];
      const top = await fsp.readdir(extractDir, { withFileTypes: true });
      for (const entry of top) {
        const full = path.join(extractDir, entry.name);
        if (entry.isDirectory() && entry.name.endsWith('.app')) candidates.push(full);
        if (entry.isDirectory() && !entry.name.endsWith('.app')) {
          try {
            const nested = await fsp.readdir(full, { withFileTypes: true });
            for (const item of nested) {
              if (item.isDirectory() && item.name.endsWith('.app')) candidates.push(path.join(full, item.name));
            }
          } catch (_) {}
        }
      }
      const appPath = candidates.find((p) => path.basename(p) === 'AirBridge.app') || candidates[0];
      if (!appPath) throw new Error('更新包内容不完整');
      return appPath;
    }
    if (platform === 'win32') {
      const entries = await fsp.readdir(extractDir, { withFileTypes: true });
      const topExe = entries.find((e) => e.isFile() && /\.exe$/i.test(e.name) && /^AirBridge\.exe$/i.test(e.name));
      if (topExe) return extractDir;
      for (const entry of entries) {
        if (!entry.isDirectory()) continue;
        const nested = path.join(extractDir, entry.name);
        try {
          const list = await fsp.readdir(nested);
          if (list.some((name) => /^AirBridge\.exe$/i.test(name))) return nested;
        } catch (_) {}
      }
      throw new Error('更新包内容不完整');
    }
    throw new Error('当前系统不支持自动安装更新');
  }

  cancel() {
    if (this.state.phase !== 'downloading') return;
    if (this.abortDownload) {
      try { this.abortDownload(); } catch (_) {}
    }
  }

  async install() {
    if (this.state.phase !== 'ready' || !this._installed) {
      return { ok: false, error: '还没有下载完成' };
    }
    const devMode = !this.app.isPackaged || /node_modules[\\/]electron/.test(process.execPath);
    if (devMode) {
      const message = '开发模式下不会自动替换应用，请在打包后的应用中安装更新';
      this.setState({ message });
      return { ok: false, error: message, state: this.snapshot() };
    }
    const platform = process.platform;
    const logDir = path.join(this.tempRoot(), 'logs');
    const logPath = path.join(logDir, `install-${Date.now()}.log`);
    const pid = process.pid;
    try {
      await fsp.mkdir(logDir, { recursive: true });
      if (platform === 'darwin') {
        const currentApp = path.resolve(path.dirname(process.execPath), '../..');
        const newApp = this._installed.target;
        if (!currentApp.endsWith('.app') || !fs.existsSync(currentApp)) throw new Error('找不到当前应用位置');
        const scriptPath = path.join(this._installed.extractDir, 'install-mac.sh');
        const script = [
          '#!/bin/sh',
          'PID="$1"',
          'APP="$2"',
          'NEW="$3"',
          'LOG="$4"',
          'i=0',
          'while kill -0 "$PID" 2>/dev/null; do',
          '  i=$((i+1))',
          '  if [ "$i" -gt 400 ]; then break; fi',
          '  sleep 0.2',
          'done',
          'sleep 0.4',
          'rm -rf "$APP.old"',
          'if [ -e "$APP" ]; then',
          '  mv "$APP" "$APP.old" >>"$LOG" 2>&1 || { echo "move-old-failed" >>"$LOG"; exit 1; }',
          'fi',
          'if mv "$NEW" "$APP" >>"$LOG" 2>&1; then',
          '  rm -rf "$APP.old"',
          '  open "$APP" >>"$LOG" 2>&1',
          '  echo "ok" >>"$LOG"',
          'else',
          '  if [ -e "$APP.old" ]; then mv "$APP.old" "$APP" >>"$LOG" 2>&1; fi',
          '  echo "move-new-failed" >>"$LOG"',
          '  exit 1',
          'fi'
        ].join('\n');
        await fsp.writeFile(scriptPath, script, { mode: 0o755 });
        this.setState({ phase: 'installing', message: '正在安装，应用即将重启…' });
        const child = spawn('/bin/sh', [scriptPath, String(pid), currentApp, newApp, logPath], {
          detached: true,
          stdio: 'ignore'
        });
        child.unref();
        setTimeout(() => this.quitApp(), 350);
        return { ok: true, state: this.snapshot() };
      }
      if (platform === 'win32') {
        const appDir = path.dirname(process.execPath);
        const exeName = path.basename(process.execPath);
        const newDir = this._installed.target;
        const scriptPath = path.join(this._installed.extractDir, 'install-win.ps1');
        const ps = [
          'param([int]$ProcessId, [string]$AppDir, [string]$NewDir, [string]$ExeName, [string]$LogPath)',
          'try { Wait-Process -Id $ProcessId -Timeout 60 -ErrorAction SilentlyContinue } catch {}',
          'Start-Sleep -Milliseconds 900',
          'try {',
          "  Copy-Item -Path (Join-Path $NewDir '*') -Destination $AppDir -Recurse -Force -ErrorAction Stop",
          '  Start-Process -FilePath (Join-Path $AppDir $ExeName)',
          '  Add-Content -LiteralPath $LogPath -Value "ok"',
          '} catch {',
          '  Add-Content -LiteralPath $LogPath -Value ("failed: " + $_.Exception.Message)',
          '}'
        ].join('\r\n');
        await fsp.writeFile(scriptPath, ps, 'utf8');
        this.setState({ phase: 'installing', message: '正在安装，应用即将重启…' });
        const child = spawn('powershell.exe', [
          '-NoProfile', '-ExecutionPolicy', 'Bypass', '-File', scriptPath,
          '-ProcessId', String(pid), '-AppDir', appDir, '-NewDir', newDir, '-ExeName', exeName, '-LogPath', logPath
        ], { detached: true, stdio: 'ignore', windowsHide: true });
        child.unref();
        setTimeout(() => this.quitApp(), 350);
        return { ok: true, state: this.snapshot() };
      }
      throw new Error('当前系统不支持自动安装更新');
    } catch (err) {
      const message = safeError(err, '安装更新失败');
      this.setState({ phase: 'error', message });
      return { ok: false, error: message, state: this.snapshot() };
    }
  }

  dispose() {
    this.cancel();
  }
}

module.exports = {
  Updater,
  compareVersions,
  cleanNotes,
  desktopAssetName,
  selectAsset,
  parseChecksums,
  RELEASES_URL,
  REPO_URL
};
