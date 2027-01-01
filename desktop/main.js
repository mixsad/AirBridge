const {
  app,
  BrowserWindow,
  Menu,
  Tray,
  Notification,
  clipboard,
  dialog,
  ipcMain,
  nativeImage,
  nativeTheme,
  net,
  powerMonitor,
  shell
} = require('electron');
const path = require('path');
const fs = require('fs');
const os = require('os');
const crypto = require('crypto');
const http = require('http');
const https = require('https');
const QRCode = require('qrcode');
const { TransferManager, parseTransferInput } = require('./transfer');
const { QuickDrop } = require('./quick');
const { Updater } = require('./updater');
const { sendRemoteReply } = require('./reply');

const APP_NAME = 'AirBridge';
const APP_ID = 'com.airbridge.desktop';
const MAX_HISTORY = 600;
const AUTHOR_EMAIL = '2980792623@qq.com';
const AUTHOR_GITHUB = 'https://github.com/mixsad';
const REPO_URL = 'https://github.com/mixsad/AirBridge';
const ISSUES_URL = 'https://github.com/mixsad/AirBridge/issues';
const LICENSE_URL = 'https://github.com/mixsad/AirBridge/blob/main/LICENSE';
const FEEDBACK_ENDPOINT = process.env.AIRBRIDGE_FEEDBACK_API || 'https://37poofp0r0dlggzm3v4.traesite.cn/feedback';
const FEEDBACK_MAX = 1000;

if (process.env.AIRBRIDGE_DESKTOP_DATA) {
  app.setPath('userData', process.env.AIRBRIDGE_DESKTOP_DATA);
}
app.setName(APP_NAME);
if (process.platform === 'win32') {
  app.setAppUserModelId(APP_ID);
}

const gotLock = app.requestSingleInstanceLock();
if (!gotLock) {
  app.quit();
}

let mainWindow = null;
let tray = null;
let isQuitting = false;
let store = null;
let config = null;
let qrDataUrl = '';
let status = 'connecting';
let lastError = '';
let streamRequest = null;
let reconnectTimer = null;
let reconnectDelay = 1500;
let seenIds = new Set();
let historyDirty = false;
let historySaveTimer = null;
let activeNotifications = new Set();
let transfer = null;
let quick = null;
let updater = null;
const ALLOWED_TYPES = new Set(['sms', 'notification', 'call', 'missed_call', 'text', 'test']);

function defaultTransferDir() {
  return path.join(app.getPath('downloads'), 'AirBridge');
}

function getTransferDir() {
  const dir = store && store.settings && store.settings.transferDir;
  return typeof dir === 'string' && dir.trim() ? dir : defaultTransferDir();
}

function sendToWindow(channel, payload) {
  if (mainWindow && !mainWindow.isDestroyed()) {
    mainWindow.webContents.send(channel, payload);
  }
}

function netPostJson(url, body, headers, timeout = 15000) {
  return new Promise((resolve, reject) => {
    let done = false;
    let request = null;
    const finish = (err, value) => {
      if (done) return;
      done = true;
      clearTimeout(timer);
      if (err) reject(err);
      else resolve(value);
    };
    request = net.request({ method: 'POST', url, redirect: 'follow' });
    request.setHeader('Content-Type', 'application/json; charset=utf-8');
    for (const [key, value] of Object.entries(headers || {})) request.setHeader(key, value);
    const timer = setTimeout(() => {
      try { request.abort(); } catch (_) {}
      finish(new Error('请求超时'));
    }, timeout);
    request.on('response', (response) => {
      const chunks = [];
      let size = 0;
      response.on('data', (chunk) => {
        size += chunk.length;
        if (size > 256 * 1024) return;
        chunks.push(chunk);
      });
      response.on('end', () => {
        finish(null, {
          status: response.statusCode || 0,
          body: Buffer.concat(chunks).toString('utf8')
        });
      });
      response.on('error', (err) => finish(err));
    });
    request.on('error', (err) => finish(err));
    try {
      request.write(body);
      request.end();
    } catch (err) {
      finish(err);
    }
  });
}

function storePath() {
  return path.join(app.getPath('userData'), 'store.json');
}

function newConfig() {
  let name = 'AirBridge Desktop';
  try {
    name = os.hostname().replace(/\.local$/i, '').slice(0, 48) || name;
  } catch (_) {}
  return {
    v: 1,
    server: 'https://ntfy.sh',
    topic: 'airbridge-' + crypto.randomBytes(12).toString('hex'),
    key: crypto.randomBytes(32).toString('base64'),
    name,
    token: '',
    paired: false,
    pairedAt: Date.now()
  };
}

function sanitizeHistoryItem(item) {
  if (!item || typeof item !== 'object' || typeof item.id !== 'string') return null;
  const id = cleanText(item.id, 64);
  if (!id) return null;
  const receivedAt = finiteNumber(item.receivedAt, Date.now());
  const timestamp = finiteNumber(item.timestamp, receivedAt);
  return {
    id,
    type: ALLOWED_TYPES.has(item.type) ? item.type : 'notification',
    source: cleanText(item.source, 200),
    title: cleanText(item.title, 400) || 'AirBridge',
    body: cleanText(item.body, 6000),
    code: item.code ? cleanText(item.code, 16) : '',
    simSlot: finiteNumber(item.simSlot, -1),
    timestamp,
    receivedAt,
    read: !!item.read,
    replyable: item.replyable === true
  };
}

function loadStore() {
  const fallback = {
    config: null,
    settings: { autoLaunch: false, notifications: true, transferDir: '' },
    history: [],
    installId: ''
  };
  try {
    const raw = fs.readFileSync(storePath(), 'utf8');
    const parsed = JSON.parse(raw);
    const safe = {
      config: parsed && typeof parsed.config === 'object' && parsed.config ? parsed.config : null,
      settings: Object.assign({}, fallback.settings, parsed && parsed.settings ? parsed.settings : {}),
      history: Array.isArray(parsed && parsed.history)
        ? parsed.history.map(sanitizeHistoryItem).filter(Boolean).slice(0, MAX_HISTORY)
        : [],
      installId: typeof (parsed && parsed.installId) === 'string' ? parsed.installId : ''
    };
    if (typeof safe.installId !== 'string' || !/^[0-9a-f]{16,64}$/.test(safe.installId)) {
      safe.installId = crypto.randomBytes(12).toString('hex');
    }
    if (safe.config) {
      if (typeof safe.config.server !== 'string' || !safe.config.server.startsWith('https://')) safe.config.server = 'https://ntfy.sh';
      if (typeof safe.config.topic !== 'string' || !safe.config.topic) safe.config.topic = newConfig().topic;
      let keyOk = false;
      try { keyOk = Buffer.from(String(safe.config.key || ''), 'base64').length === 32; } catch (_) {}
      if (!keyOk) safe.config.key = crypto.randomBytes(32).toString('base64');
      if (typeof safe.config.name !== 'string' || !safe.config.name) safe.config.name = 'AirBridge Desktop';
      if (typeof safe.config.token !== 'string') safe.config.token = '';
      safe.config.paired = !!safe.config.paired;
    }
    return safe;
  } catch (_) {
    return fallback;
  }
}

function persistStore() {
  try {
    fs.mkdirSync(app.getPath('userData'), { recursive: true });
    const tmp = storePath() + '.tmp';
    fs.writeFileSync(tmp, JSON.stringify(store), 'utf8');
    fs.renameSync(tmp, storePath());
  } catch (_) {}
}

function scheduleHistorySave() {
  historyDirty = true;
  if (historySaveTimer) return;
  historySaveTimer = setTimeout(() => {
    historySaveTimer = null;
    if (historyDirty) {
      historyDirty = false;
      persistStore();
    }
  }, 250);
}

function pairingPayload() {
  const payload = {
    app: 'airbridge-desktop',
    v: 1,
    server: config.server,
    topic: config.topic,
    key: config.key,
    name: config.name
  };
  if (config.token) payload.token = config.token;
  return payload;
}

async function refreshQr() {
  qrDataUrl = await QRCode.toDataURL(JSON.stringify(pairingPayload()), {
    errorCorrectionLevel: 'L',
    margin: 1,
    width: 560,
    color: { dark: '#111113', light: '#FFFFFF' }
  });
}

function publicState() {
  return {
    config: {
      server: config.server,
      topic: config.topic,
      name: config.name,
      paired: config.paired,
      pairedAt: config.pairedAt
    },
    qrDataUrl,
    status,
    lastError,
    history: store.history,
    settings: store.settings,
    version: app.getVersion(),
    platform: process.platform,
    arch: process.arch
  };
}

function broadcast() {
  if (mainWindow && !mainWindow.isDestroyed()) {
    mainWindow.webContents.send('state:update', publicState());
  }
  updateTrayMenu();
  updateDockBadge();
}

function updateDockBadge() {
  if (process.platform !== 'darwin' || !app.dock) return;
  const unread = store.history.filter((m) => !m.read).length;
  try {
    if (unread > 0) app.dock.setBadge(String(unread));
    else app.dock.setBadge('');
  } catch (_) {}
}

function showWindow() {
  if (!mainWindow || mainWindow.isDestroyed()) {
    createWindow();
    return;
  }
  if (mainWindow.isMinimized()) mainWindow.restore();
  mainWindow.show();
  mainWindow.focus();
}

function updateTrayMenu() {
  if (!tray) return;
  const contextMenu = Menu.buildFromTemplate([
    { label: '打开 AirBridge', click: showWindow },
    { type: 'separator' },
    { label: '退出', click: () => { isQuitting = true; app.quit(); } }
  ]);
  tray.setContextMenu(contextMenu);
}

function createTray() {
  if (tray) return;
  const iconName = process.platform === 'darwin' ? 'trayTemplate.png' : 'tray.png';
  const iconPath = path.join(__dirname, 'renderer', 'assets', iconName);
  let image = nativeImage.createFromPath(iconPath);
  if (process.platform === 'darwin' && !image.isEmpty()) {
    image.setTemplateImage(true);
  }
  tray = new Tray(image.isEmpty() ? nativeImage.createEmpty() : image);
  tray.setToolTip('AirBridge');
  tray.on('click', showWindow);
  updateTrayMenu();
}

function applyAutoLaunch(enabled) {
  if (!app.isPackaged) return;
  try {
    app.setLoginItemSettings({
      openAtLogin: !!enabled,
      openAsHidden: false
    });
  } catch (_) {}
}

function decryptEnvelope(message) {
  let env;
  try {
    env = JSON.parse(String(message || ''));
  } catch (_) {
    return null;
  }
  if (!env || env.airbridge !== 1 || typeof env.iv !== 'string' || typeof env.data !== 'string') {
    return null;
  }
  try {
    const iv = Buffer.from(env.iv, 'base64');
    const data = Buffer.from(env.data, 'base64');
    if (iv.length !== 12 || data.length < 17) return null;
    const tag = data.subarray(data.length - 16);
    const ciphertext = data.subarray(0, data.length - 16);
    const key = Buffer.from(config.key, 'base64');
    const decipher = crypto.createDecipheriv('aes-256-gcm', key, iv);
    decipher.setAuthTag(tag);
    const plain = Buffer.concat([decipher.update(ciphertext), decipher.final()]).toString('utf8');
    const payload = JSON.parse(plain);
    if (!payload || typeof payload !== 'object') return null;
    return payload;
  } catch (_) {
    return null;
  }
}

function cleanText(value, max) {
  if (value === null || value === undefined) return '';
  return String(value).slice(0, max || 4000);
}

function finiteNumber(value, fallback) {
  if (value === null || value === undefined || value === '' || typeof value === 'boolean') return fallback;
  const n = Number(value);
  return Number.isFinite(n) ? n : fallback;
}

function handleNtfyMessage(evt) {
  if (!evt || evt.event !== 'message') return;
  const id = cleanText(evt.id, 64);
  if (!id || seenIds.has(id)) return;
  const payload = decryptEnvelope(evt.message);
  if (!payload) return;

  seenIds.add(id);
  if (seenIds.size > 1200) {
    seenIds = new Set(Array.from(seenIds).slice(-600));
  }

  const type = ALLOWED_TYPES.has(payload.type) ? payload.type : 'notification';
  const record = {
    id,
    type,
    source: cleanText(payload.source, 200),
    title: cleanText(payload.title, 400) || 'AirBridge',
    body: cleanText(payload.body, 6000),
    code: payload.code ? cleanText(payload.code, 16) : '',
    simSlot: finiteNumber(payload.simSlot, -1),
    timestamp: finiteNumber(payload.timestamp, Date.now()),
    receivedAt: Date.now(),
    read: false,
    replyable: payload.replyable === true
  };

  const dupe = store.history.some((m) => m.id === id);
  if (!dupe) {
    store.history.unshift(record);
    if (store.history.length > MAX_HISTORY) store.history.length = MAX_HISTORY;
  }

  // 电脑离线后重连时 ntfy 会补发缓存消息：超过 90 秒的旧消息只入库，不弹系统通知
  const eventTime = Number(evt.time) * 1000;
  const delayed = Number.isFinite(eventTime) && eventTime > 0 && Date.now() - eventTime > 90000;

  let justPaired = false;
  if (!config.paired) {
    config.paired = true;
    config.pairedAt = Date.now();
    justPaired = true;
  }
  scheduleHistorySave();
  broadcast();

  // Only a fresh delivery drives the signal pulse. History replays and
  // notification preferences do not represent new traffic.
  if (!dupe && !delayed) sendToWindow('relay:received');

  if (!dupe && !delayed && store.settings.notifications && Notification.isSupported()) {
    const n = new Notification({
      title: record.title,
      body: (record.body || record.title).slice(0, 180),
      silent: false
    });
    const release = () => activeNotifications.delete(n);
    activeNotifications.add(n);
    n.on('close', release);
    n.on('failed', release);
    n.on('click', () => {
      release();
      showWindow();
      if (mainWindow && !mainWindow.isDestroyed()) {
        mainWindow.webContents.send('open-message', record.id);
      }
    });
    n.show();
  }

  if (justPaired && mainWindow && !mainWindow.isDestroyed()) {
    mainWindow.webContents.send('paired', record.id);
  }
}

function setStatus(next, error) {
  const changed = status !== next || lastError !== (error || '');
  status = next;
  lastError = error || '';
  if (changed) broadcast();
}

function scheduleReconnect() {
  if (reconnectTimer) return;
  setStatus('error', '连接断开，正在重试');
  const delay = reconnectDelay;
  reconnectDelay = Math.min(reconnectDelay * 1.7, 12000);
  reconnectTimer = setTimeout(() => {
    reconnectTimer = null;
    connectStream();
  }, delay);
}

function stopStream() {
  if (reconnectTimer) {
    clearTimeout(reconnectTimer);
    reconnectTimer = null;
  }
  const current = streamRequest;
  streamRequest = null;
  if (current) {
    try { current.destroy(); } catch (_) {}
  }
}

function connectStream() {
  stopStream();
  reconnectDelay = 1500;
  let url;
  try {
    const base = config.server.replace(/\/+$/, '');
    url = new URL(`${base}/${encodeURIComponent(config.topic)}/json?since=15m`);
  } catch (_) {
    setStatus('error', '服务器地址无效');
    return;
  }
  setStatus('connecting');
  const mod = url.protocol === 'https:' ? https : http;
  const headers = { Accept: 'application/x-ndjson' };
  if (config.token) headers.Authorization = `Bearer ${config.token}`;

  const req = mod.request(url, { method: 'GET', headers }, (res) => {
    if (streamRequest !== req) {
      res.resume();
      return;
    }
    if (res.statusCode !== 200) {
      res.resume();
      scheduleReconnect();
      return;
    }
    reconnectDelay = 1500;
    setStatus('connected');
    let buffer = '';
    res.setEncoding('utf8');
    res.on('data', (chunk) => {
      if (streamRequest !== req) return;
      buffer += chunk;
      if (buffer.length > 2 * 1024 * 1024) buffer = buffer.slice(-1024 * 1024);
      let index;
      while ((index = buffer.indexOf('\n')) >= 0) {
        const line = buffer.slice(0, index).trim();
        buffer = buffer.slice(index + 1);
        if (!line) continue;
        try {
          handleNtfyMessage(JSON.parse(line));
        } catch (_) {}
      }
    });
    // 被主动替换掉的旧请求会触发 end/error，不能用它影响当前连接
    res.on('end', () => { if (streamRequest === req) scheduleReconnect(); });
    res.on('error', () => { if (streamRequest === req) scheduleReconnect(); });
  });
  req.on('error', () => { if (streamRequest === req) scheduleReconnect(); });
  req.end();
  streamRequest = req;
}

function createWindow() {
  const isMac = process.platform === 'darwin';
  mainWindow = new BrowserWindow({
    width: 1140,
    height: 768,
    minWidth: 920,
    minHeight: 640,
    show: false,
    title: APP_NAME,
    backgroundColor: nativeTheme.shouldUseDarkColors ? '#080A10' : '#F9FAFD',
    titleBarStyle: isMac ? 'hiddenInset' : 'default',
    trafficLightPosition: isMac ? { x: 18, y: 17 } : undefined,
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      spellcheck: false
    }
  });
  mainWindow.webContents.on('will-navigate', event => event.preventDefault());
  mainWindow.webContents.setWindowOpenHandler(() => ({ action: 'deny' }));
  mainWindow.loadFile(path.join(__dirname, 'renderer', 'index.html'));
  mainWindow.once('ready-to-show', () => {
    if (mainWindow && !mainWindow.isDestroyed()) mainWindow.show();
  });
  mainWindow.on('close', (event) => {
    if (!isQuitting) {
      event.preventDefault();
      mainWindow.hide();
    }
  });
  mainWindow.on('closed', () => {
    mainWindow = null;
  });
}

function setupMenu() {
  if (process.platform !== 'darwin') {
    Menu.setApplicationMenu(null);
    return;
  }
  const template = [
    {
      label: 'AirBridge',
      submenu: [
        { role: 'about', label: '关于 AirBridge' },
        { type: 'separator' },
        { role: 'hide', label: '隐藏 AirBridge' },
        { role: 'hideOthers', label: '隐藏其他' },
        { role: 'unhide', label: '全部显示' },
        { type: 'separator' },
        { role: 'quit', label: '退出 AirBridge' }
      ]
    },
    {
      label: '编辑',
      submenu: [
        { role: 'undo', label: '撤销' },
        { role: 'redo', label: '重做' },
        { type: 'separator' },
        { role: 'cut', label: '剪切' },
        { role: 'copy', label: '复制' },
        { role: 'paste', label: '粘贴' },
        { role: 'selectAll', label: '全选' }
      ]
    },
    {
      label: '窗口',
      submenu: [
        { role: 'minimize', label: '最小化' },
        { role: 'zoom', label: '缩放' },
        { role: 'front', label: '前置全部窗口' }
      ]
    }
  ];
  Menu.setApplicationMenu(Menu.buildFromTemplate(template));
}

function setupIpc() {
  ipcMain.handle('state:get', () => publicState());

  ipcMain.handle('pair:reset', async () => {
    stopStream();
    for (const n of activeNotifications) {
      try { n.close(); } catch (_) {}
    }
    activeNotifications.clear();
    config = newConfig();
    store.config = config;
    store.history = [];
    seenIds = new Set();
    persistStore();
    await refreshQr();
    connectStream();
    broadcast();
    return publicState();
  });

  ipcMain.handle('history:read', (event, id) => {
    const item = store.history.find((m) => m.id === id);
    if (item && !item.read) {
      item.read = true;
      scheduleHistorySave();
      broadcast();
    }
    return publicState();
  });

  ipcMain.handle('history:read-all', () => {
    let changed = false;
    for (const item of store.history) {
      if (!item.read) {
        item.read = true;
        changed = true;
      }
    }
    if (changed) {
      scheduleHistorySave();
      broadcast();
    }
    return publicState();
  });

  ipcMain.handle('history:clear', () => {
    store.history = [];
    scheduleHistorySave();
    broadcast();
    return publicState();
  });

  ipcMain.handle('settings:update', (event, patch) => {
    if (patch && typeof patch === 'object') {
      if (typeof patch.autoLaunch === 'boolean') {
        store.settings.autoLaunch = patch.autoLaunch;
        applyAutoLaunch(patch.autoLaunch);
      }
      if (['dark', 'light'].includes(patch.appearance)) {
        nativeTheme.themeSource = store.settings.appearance = patch.appearance;
      }
      if (typeof patch.notifications === 'boolean') {
        store.settings.notifications = patch.notifications;
      }
      persistStore();
      broadcast();
    }
    return publicState();
  });

  ipcMain.handle('reply:send', async (event, payload) => {
    if (event.senderFrame !== mainWindow?.webContents.mainFrame) {
      return { ok: false, error: '无效请求' };
    }
    return sendRemoteReply({
      history: store ? store.history : [],
      config,
      messageId: payload && payload.messageId,
      text: payload && payload.text
    });
  });

  ipcMain.handle('clip:copy', (event, text) => {
    clipboard.writeText(String(text || ''));
    return true;
  });

  ipcMain.handle('open:external', (event, url) => {
    if (typeof url === 'string' && (/^https:\/\//.test(url) || url.startsWith(`mailto:${AUTHOR_EMAIL}`))) {
      shell.openExternal(url);
    }
    return true;
  });

  ipcMain.handle('quick:get', () => quick.snapshot());
  ipcMain.handle('quick:action', async (event, action, id) => {
    if (event.senderFrame !== mainWindow?.webContents.mainFrame) return;
    switch (action) {
      case 'pair': quick.openPairing(); break;
      case 'close': quick.closePairing(); break;
      case 'forget': quick.forget(); break;
      case 'cancel': quick.cancel(); break;
      case 'reveal': {
        const file = quick.history.find(item => item.id === id && item.status === 'received');
        if (file) shell.showItemInFolder(file.path);
        break;
      }
      case 'choose': {
        if (!quick.phone) return {error:'请先绑定主力机'};
        const phone = quick.phone;
        const result = await dialog.showOpenDialog(mainWindow, {properties:['openFile','multiSelections']});
        if (result.canceled || quick.phone !== phone) return {};
        return quick.enqueue(result.filePaths);
      }
    }
    return {};
  });
  ipcMain.handle('quick:drop', (event, paths) => {
    if (event.senderFrame !== mainWindow?.webContents.mainFrame || !Array.isArray(paths)) return;
    return quick.enqueue(paths);
  });

  ipcMain.handle('transfer:get', () => (transfer ? transfer.snapshot() : null));

  ipcMain.handle('transfer:start-host', async () => {
    if (transfer) await transfer.startHost();
    return transfer ? transfer.snapshot() : null;
  });

  ipcMain.handle('transfer:stop-host', () => {
    if (transfer) transfer.stopHost();
    return transfer ? transfer.snapshot() : null;
  });

  ipcMain.handle('transfer:share-files', async () => {
    const result = await dialog.showOpenDialog(mainWindow, {
      title: '选择要共享给另一台设备的文件',
      properties: ['openFile', 'multiSelections']
    });
    if (result.canceled || !result.filePaths.length) {
      return { canceled: true, state: transfer ? transfer.snapshot() : null };
    }
    const added = transfer ? transfer.addSharedFiles(result.filePaths) : [];
    return { canceled: false, added: added.length, state: transfer ? transfer.snapshot() : null };
  });

  ipcMain.handle('transfer:remove-shared', (event, id) => {
    if (transfer) transfer.removeSharedFile(String(id || ''));
    return transfer ? transfer.snapshot() : null;
  });

  ipcMain.handle('transfer:connect', async (event, payload) => {
    const address = payload && typeof payload.address === 'string' ? payload.address : '';
    const code = payload && typeof payload.code === 'string' ? payload.code : '';
    if (!transfer) return { ok: false, error: '传输服务还没准备好' };
    if (!parseTransferInput(address, code)) {
      return {
        ok: false,
        error: '请填写对方显示的地址（形如 http://192.168.1.5:8787）和 6 位配对码',
        state: transfer.snapshot()
      };
    }
    const result = await transfer.connect(address, code);
    return { ...result, state: transfer.snapshot() };
  });

  ipcMain.handle('transfer:disconnect', () => {
    if (transfer) transfer.disconnect();
    return transfer ? transfer.snapshot() : null;
  });

  ipcMain.handle('transfer:refresh', () => {
    if (transfer) transfer.refresh();
    return transfer ? transfer.snapshot() : null;
  });

  ipcMain.handle('transfer:send-files', async () => {
    if (!transfer || transfer.client.status !== 'connected') {
      return { canceled: true, error: '还没有连接设备', state: transfer ? transfer.snapshot() : null };
    }
    const result = await dialog.showOpenDialog(mainWindow, {
      title: '选择要发送给对方的文件',
      properties: ['openFile', 'multiSelections']
    });
    if (result.canceled || !result.filePaths.length) {
      return { canceled: true, state: transfer.snapshot() };
    }
    const added = transfer.addOutboxFiles(result.filePaths);
    return { canceled: false, added: added.length, state: transfer.snapshot() };
  });

  ipcMain.handle('transfer:retry-outbox', (event, id) => {
    if (transfer) transfer.retryOutboxFile(String(id || ''));
    return transfer ? transfer.snapshot() : null;
  });

  ipcMain.handle('transfer:remove-outbox', (event, id) => {
    if (transfer) transfer.removeOutboxFile(String(id || ''));
    return transfer ? transfer.snapshot() : null;
  });

  ipcMain.handle('transfer:download', async (event, id) => {
    if (!transfer) return { ok: false, error: '传输服务还没准备好' };
    const result = await transfer.download(String(id || ''));
    return { ...result, state: transfer.snapshot() };
  });

  ipcMain.handle('transfer:open', async (event, filePath) => {
    const target = String(filePath || '');
    if (!transfer || !transferKnownPath(target)) return { ok: false, error: '文件不存在或已被移除' };
    try {
      const error = await shell.openPath(target);
      return error ? { ok: false, error } : { ok: true };
    } catch (err) {
      return { ok: false, error: (err && err.message) || '无法打开文件' };
    }
  });

  ipcMain.handle('transfer:show', (event, filePath) => {
    const target = String(filePath || '');
    if (!transfer || !transferKnownPath(target)) return false;
    try { shell.showItemInFolder(target); } catch (_) {}
    return true;
  });

  ipcMain.handle('settings:choose-transfer-dir', async () => {
    const current = getTransferDir();
    const result = await dialog.showOpenDialog(mainWindow, {
      title: '选择传输文件保存位置',
      defaultPath: current,
      properties: ['openDirectory', 'createDirectory']
    });
    if (result.canceled || !result.filePaths.length) {
      return { canceled: true, state: publicState() };
    }
    const dir = result.filePaths[0];
    try {
      fs.mkdirSync(dir, { recursive: true });
    } catch (_) {
      return { canceled: false, error: '无法写入这个文件夹，请换一个位置', state: publicState() };
    }
    store.settings.transferDir = dir;
    persistStore();
    broadcast();
    return { canceled: false, state: publicState() };
  });

  ipcMain.handle('settings:reset-transfer-dir', () => {
    const dir = defaultTransferDir();
    try { fs.mkdirSync(dir, { recursive: true }); } catch (_) {}
    store.settings.transferDir = dir;
    persistStore();
    broadcast();
    return publicState();
  });

  ipcMain.handle('settings:open-transfer-dir', async () => {
    const dir = getTransferDir();
    try {
      fs.mkdirSync(dir, { recursive: true });
      await shell.openPath(dir);
      return { ok: true };
    } catch (err) {
      return { ok: false, error: (err && err.message) || '无法打开文件夹' };
    }
  });

  ipcMain.handle('feedback:send', async (event, payload) => {
    const kind = payload && payload.kind === 'app' ? 'app' : 'feature';
    const content = String((payload && payload.content) || '').trim();
    const contact = String((payload && payload.contact) || '').trim().slice(0, 120);
    if (!content) return { ok: false, error: '先写一下想要的功能' };
    if (content.length > FEEDBACK_MAX) return { ok: false, error: `内容最多 ${FEEDBACK_MAX} 个字` };
    const body = JSON.stringify({
      kind,
      content,
      contact,
      version: app.getVersion(),
      versionCode: 0,
      device: `${os.platform()} ${os.arch()}`,
      sdk: 0,
      submittedAt: Date.now(),
      website: ''
    });
    try {
      const response = await netPostJson(FEEDBACK_ENDPOINT, body, {
        'X-AirBridge-Install': store.installId || ''
      });
      if (response.status === 429) {
        let info = {};
        try { info = JSON.parse(response.body || '{}'); } catch (_) {}
        const rule = info.scope === 'day' ? '24 小时最多 4 条' : '每小时最多 2 条';
        const minutes = Math.max(1, Math.ceil(Number(info.retry_after_seconds || 0) / 60));
        return { ok: false, error: `发送太频繁：${rule}。请 ${minutes} 分钟后再试。` };
      }
      if (response.status >= 200 && response.status < 300) return { ok: true };
      let info = {};
      try { info = JSON.parse(response.body || '{}'); } catch (_) {}
      const map = {
        invalid_content: `内容需要在 1 到 ${FEEDBACK_MAX} 个字之间`,
        invalid_kind: '反馈类型不正确',
        too_large: '内容太长了'
      };
      return { ok: false, error: map[info.error] || `提交失败（HTTP ${response.status}），可以改用邮件发送` };
    } catch (err) {
      return { ok: false, error: `提交失败：${(err && err.message) || '网络错误'}` };
    }
  });

  ipcMain.handle('update:get', () => (updater ? updater.snapshot() : null));
  ipcMain.handle('update:check', async () => {
    if (!updater) return { ok: false, error: '更新服务还没准备好' };
    return updater.check();
  });
  ipcMain.handle('update:download', async () => {
    if (!updater) return { ok: false, error: '更新服务还没准备好' };
    return updater.download();
  });
  ipcMain.handle('update:cancel', () => {
    if (updater) updater.cancel();
    return updater ? updater.snapshot() : null;
  });
  ipcMain.handle('update:install', async () => {
    if (!updater) return { ok: false, error: '更新服务还没准备好' };
    return updater.install();
  });
}

function transferKnownPath(target) {
  if (!transfer || !target) return false;
  const snapshot = transfer.snapshot();
  const known = new Set([
    ...snapshot.host.received.map((f) => f.path),
    ...snapshot.client.downloads.map((f) => f.path)
  ]);
  return known.has(target);
}

app.on('second-instance', () => showWindow());

app.whenReady().then(async () => {
  if (!gotLock) return;
  store = loadStore();
  nativeTheme.themeSource = store.settings.appearance === 'light' ? 'light' : 'dark';
  config = store.config && store.config.server && store.config.topic && store.config.key
    ? store.config
    : newConfig();
  store.config = config;
  if (typeof store.settings.transferDir !== 'string' || !store.settings.transferDir.trim()) {
    store.settings.transferDir = defaultTransferDir();
  }
  if (!store.installId) store.installId = crypto.randomBytes(12).toString('hex');
  for (const item of store.history) {
    if (item && item.id) seenIds.add(item.id);
  }
  try { fs.mkdirSync(store.settings.transferDir, { recursive: true }); } catch (_) {}

  quick = new QuickDrop({
    dataDir: app.getPath('userData'), getSaveDir: getTransferDir,
    onChange: state => sendToWindow('quick:update', state)
  });
  transfer = new TransferManager({
    getSaveDir: getTransferDir,
    pagePath: path.join(__dirname, 'renderer', 'transfer.html'),
    onChange: (snapshot) => sendToWindow('transfer:update', snapshot)
  });
  updater = new Updater({
    app,
    onChange: (snapshot) => sendToWindow('update:update', snapshot),
    quit: () => {
      isQuitting = true;
      app.quit();
    }
  });

  await refreshQr();
  persistStore();

  setupMenu();
  setupIpc();
  createWindow();
  createTray();
  applyAutoLaunch(store.settings.autoLaunch);
  connectStream();

  powerMonitor.on('resume', () => {
    stopStream();
    connectStream();
  });
});

app.on('before-quit', () => {
  isQuitting = true;
  stopStream();
  if (quick) quick.dispose();
  if (transfer) transfer.dispose();
  if (updater) updater.dispose();
  if (historySaveTimer) {
    clearTimeout(historySaveTimer);
    historySaveTimer = null;
  }
  if (historyDirty) persistStore();
});

app.on('window-all-closed', () => {
  // 保持托盘运行；退出由菜单触发
});

app.on('activate', () => showWindow());
