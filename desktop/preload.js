const { contextBridge, ipcRenderer } = require('electron');

const subscribe = (channel, callback) => {
  const listener = (_event, payload) => callback(payload);
  ipcRenderer.on(channel, listener);
  return () => ipcRenderer.removeListener(channel, listener);
};

contextBridge.exposeInMainWorld('airbridge', {
  getState: () => ipcRenderer.invoke('state:get'),
  onState: (callback) => subscribe('state:update', callback),
  onOpenMessage: (callback) => subscribe('open-message', callback),
  onPaired: (callback) => subscribe('paired', callback),
  resetPairing: () => ipcRenderer.invoke('pair:reset'),
  markRead: (id) => ipcRenderer.invoke('history:read', id),
  markAllRead: () => ipcRenderer.invoke('history:read-all'),
  clearHistory: () => ipcRenderer.invoke('history:clear'),
  updateSettings: (patch) => ipcRenderer.invoke('settings:update', patch),
  copyText: (text) => ipcRenderer.invoke('clip:copy', text),
  openExternal: (url) => ipcRenderer.invoke('open:external', url),

  // 局域网传文件
  getTransferState: () => ipcRenderer.invoke('transfer:get'),
  onTransfer: (callback) => subscribe('transfer:update', callback),
  startTransferHost: () => ipcRenderer.invoke('transfer:start-host'),
  stopTransferHost: () => ipcRenderer.invoke('transfer:stop-host'),
  shareFiles: () => ipcRenderer.invoke('transfer:share-files'),
  removeSharedFile: (id) => ipcRenderer.invoke('transfer:remove-shared', id),
  connectTransfer: (address, code) => ipcRenderer.invoke('transfer:connect', { address, code }),
  disconnectTransfer: () => ipcRenderer.invoke('transfer:disconnect'),
  refreshTransfer: () => ipcRenderer.invoke('transfer:refresh'),
  sendFiles: () => ipcRenderer.invoke('transfer:send-files'),
  retryOutbox: (id) => ipcRenderer.invoke('transfer:retry-outbox', id),
  removeOutbox: (id) => ipcRenderer.invoke('transfer:remove-outbox', id),
  downloadRemoteFile: (id) => ipcRenderer.invoke('transfer:download', id),
  openReceivedFile: (path) => ipcRenderer.invoke('transfer:open', path),
  showReceivedFile: (path) => ipcRenderer.invoke('transfer:show', path),

  // 设置：传输保存位置
  chooseTransferDir: () => ipcRenderer.invoke('settings:choose-transfer-dir'),
  resetTransferDir: () => ipcRenderer.invoke('settings:reset-transfer-dir'),
  openTransferDir: () => ipcRenderer.invoke('settings:open-transfer-dir'),

  // 联系作者
  sendFeedback: (payload) => ipcRenderer.invoke('feedback:send', payload),

  // 检查更新
  getUpdateState: () => ipcRenderer.invoke('update:get'),
  onUpdate: (callback) => subscribe('update:update', callback),
  checkUpdate: () => ipcRenderer.invoke('update:check'),
  downloadUpdate: () => ipcRenderer.invoke('update:download'),
  cancelUpdate: () => ipcRenderer.invoke('update:cancel'),
  installUpdate: () => ipcRenderer.invoke('update:install')
});
