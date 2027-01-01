(() => {
  const $ = (id) => document.getElementById(id);
  const els = {
    navItems: Array.from(document.querySelectorAll('.nav-item')),
    views: {
      messages: $('view-messages'),
      transfer: $('view-transfer'),
      pairing: $('view-pairing'),
      settings: $('view-settings')
    },
    topTitle: $('topTitle'),
    topSub: $('topSub'),
    topActions: $('topActions'),
    unreadBadge: $('unreadBadge'),
    connPill: $('connPill'),
    connText: $('connText'),
    filters: $('filters'),
    searchInput: $('searchInput'),
    messageGroups: $('messageGroups'),
    emptyMessages: $('emptyMessages'),
    emptyTitle: $('emptyTitle'),
    emptyText: $('emptyText'),
    emptyPairBtn: $('emptyPairBtn'),
    transferBody: $('transferBody'),
    qrImage: $('qrImage'),
    qrStatus: $('qrStatus'),
    qrStatusText: $('qrStatusText'),
    qrCaption: $('qrCaption'),
    resetPairBtn: $('resetPairBtn'),
    resetPairLabel: $('resetPairLabel'),
    settingsResetPair: $('settingsResetPair'),
    settingsResetLabel: $('settingsResetLabel'),
    infoName: $('infoName'),
    infoServer: $('infoServer'),
    infoTopic: $('infoTopic'),
    infoPaired: $('infoPaired'),
    switchAutoLaunch: $('switchAutoLaunch'),
    switchNotifications: $('switchNotifications'),
    historyCount: $('historyCount'),
    clearHistoryBtn: $('clearHistoryBtn'),
    clearHistoryLabel: $('clearHistoryLabel'),
    aboutVersion: $('aboutVersion'),
    versionCurrent: $('versionCurrent'),
    versionPlatform: $('versionPlatform'),
    updateCard: $('updateCard'),
    checkUpdateBtn: $('checkUpdateBtn'),
    checkUpdateLabel: $('checkUpdateLabel'),
    openReleasesBtn: $('openReleasesBtn'),
    updateStatus: $('updateStatus'),
    updatePlaceholder: $('updatePlaceholder'),
    updateNotes: $('updateNotes'),
    updateProgressWrap: $('updateProgressWrap'),
    updateProgressLabel: $('updateProgressLabel'),
    updateProgressPct: $('updateProgressPct'),
    updateProgressBar: $('updateProgressBar'),
    updateProgressBytes: $('updateProgressBytes'),
    updateCancelBtn: $('updateCancelBtn'),
    updateActions: $('updateActions'),
    updateDownloadBtn: $('updateDownloadBtn'),
    updateInstallBtn: $('updateInstallBtn'),
    transferDirText: $('transferDirText'),
    transferDirBox: $('transferDirBox'),
    chooseTransferDirBtn: $('chooseTransferDirBtn'),
    resetTransferDirBtn: $('resetTransferDirBtn'),
    openTransferDirBtn: $('openTransferDirBtn'),
    authorCard: $('authorCard'),
    feedbackKinds: $('feedbackKinds'),
    feedbackText: $('feedbackText'),
    feedbackContact: $('feedbackContact'),
    feedbackCount: $('feedbackCount'),
    feedbackSendBtn: $('feedbackSendBtn'),
    feedbackSendLabel: $('feedbackSendLabel'),
    feedbackMailBtn: $('feedbackMailBtn'),
    feedbackMsg: $('feedbackMsg'),
    detailDrawer: $('detailDrawer'),
    drawerScrim: $('drawerScrim'),
    detailTypeBadge: $('detailTypeBadge'),
    detailTitle: $('detailTitle'),
    detailMeta: $('detailMeta'),
    detailBody: $('detailBody'),
    detailCode: $('detailCode'),
    detailCodeValue: $('detailCodeValue'),
    copyDetailCode: $('copyDetailCode'),
    copyDetailAll: $('copyDetailAll'),
    detailReply: $('detailReply'),
    replyText: $('replyText'),
    replyCount: $('replyCount'),
    replyStatus: $('replyStatus'),
    replySendBtn: $('replySendBtn'),
    replySendLabel: $('replySendLabel'),
    closeDrawer: $('closeDrawer'),
    toastWrap: $('toastWrap')
  };

  let state = null;
  let transferState = null;
  let updateState = null;
  let currentView = 'messages';
  let filter = 'all';
  let query = '';
  let selectedId = null;
  let currentDetail = null;
  let resetArmed = false;
  let resetTimer = null;
  let clearArmed = false;
  let clearTimer = null;
  let replyForId = null;
  let replyText = '';
  let replyBusy = false;
  let replyStatus = null;
  let replySeq = 0;

  let transferAddress = '';
  let transferCode = '';
  let transferError = '';
  let feedbackKind = 'feature';
  let feedbackText = '';
  let feedbackContact = '';
  let feedbackSending = false;
  let feedbackResult = null;

  const REPO_URL = 'https://github.com/mixsad/AirBridge';
  const RELEASES_URL = 'https://github.com/mixsad/AirBridge/releases';
  const AUTHOR_EMAIL = '2980792623@qq.com';

  const TYPE_META = {
    sms: { label: '短信', icon: 'i-sms', tone: '' },
    notification: { label: '通知', icon: 'i-bell', tone: 'violet' },
    call: { label: '来电', icon: 'i-phone', tone: 'orange' },
    missed_call: { label: '未接来电', icon: 'i-phone-off', tone: 'red' },
    text: { label: '文字', icon: 'i-messages', tone: '' },
    test: { label: '测试', icon: 'i-bolt', tone: 'green' }
  };

  function metaFor(type) {
    return TYPE_META[type] || TYPE_META.notification;
  }

  function esc(value) {
    return String(value == null ? '' : value)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  function pad(n) {
    return String(n).padStart(2, '0');
  }

  function formatSize(bytes) {
    const value = Number(bytes);
    if (!Number.isFinite(value) || value < 0) return '未知大小';
    if (value < 1024) return `${value} B`;
    if (value < 1024 * 1024) return `${(value / 1024).toFixed(value < 10240 ? 1 : 0)} KB`;
    if (value < 1024 * 1024 * 1024) return `${(value / 1024 / 1024).toFixed(value < 10485760 ? 1 : 0)} MB`;
    return `${(value / 1024 / 1024 / 1024).toFixed(2)} GB`;
  }

  function dayKey(ts) {
    const d = new Date(ts);
    return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
  }

  function dayLabel(ts) {
    const d = new Date(ts);
    const today = new Date();
    const yesterday = new Date();
    yesterday.setDate(today.getDate() - 1);
    if (dayKey(ts) === dayKey(today.getTime())) return '今天';
    if (dayKey(ts) === dayKey(yesterday.getTime())) return '昨天';
    return `${d.getFullYear()}年${d.getMonth() + 1}月${d.getDate()}日`;
  }

  function timeLabel(ts) {
    const d = new Date(ts);
    return `${pad(d.getHours())}:${pad(d.getMinutes())}`;
  }

  function fullTime(ts) {
    const d = new Date(ts);
    return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`;
  }

  function toast(text) {
    const node = document.createElement('div');
    node.className = 'toast';
    node.textContent = text;
    els.toastWrap.appendChild(node);
    requestAnimationFrame(() => node.classList.add('show'));
    setTimeout(() => {
      node.classList.remove('show');
      setTimeout(() => node.remove(), 240);
    }, 2200);
  }

  async function copy(text, message) {
    try {
      await window.airbridge.copyText(text);
      toast(message || '已复制');
    } catch (_) {
      toast('复制失败');
    }
  }

  function switchView(name, immediate) {
    if (!els.views[name]) return;
    currentView = name;
    window.signal.view(name);
    document.body.dataset.view = name;
    if (name !== 'transfer') window.quickUI.leave();
    els.navItems.forEach((btn) => btn.classList.toggle('active', btn.dataset.view === name));
    Object.entries(els.views).forEach(([key, el]) => {
      const active = key === name;
      el.classList.toggle('active', active);
      if (active && !immediate) {
        el.style.animation = 'none';
        void el.offsetWidth;
        el.style.animation = '';
      }
    });
    renderTopbar();
    if (name === 'transfer') renderTransfer();
    if (name === 'pairing') renderPairing();
    if (name === 'settings') renderSettings();
    if (name === 'messages') renderMessages();
  }

  function renderChrome() {
    const unread = state.history.filter((m) => !m.read).length;
    els.unreadBadge.hidden = unread === 0;
    els.unreadBadge.textContent = unread > 99 ? '99+' : String(unread);

    const paired = state.config && state.config.paired;
    const waiting = !paired && state.history.length === 0;
    window.quickUI.connection(waiting ? 'unpaired' : state.status);
    els.connPill.classList.remove('ok', 'warn', 'err');
    els.connPill.title = state.lastError || '消息转发服务';
    if (state.status === 'error') {
      els.connPill.classList.add('err');
      els.connText.textContent = '消息重连中';
    } else if (waiting) {
      els.connPill.classList.add('warn');
      els.connText.textContent = '消息未配对';
    } else if (state.status === 'connected') {
      els.connPill.classList.add('ok');
      els.connText.textContent = '消息已连接';
    } else if (state.status === 'connecting') {
      els.connPill.classList.add('warn');
      els.connText.textContent = '消息连接中';
    } else {
      els.connPill.classList.add('err');
      els.connText.textContent = '消息重连中';
    }
  }

  function renderTopbar() {
    if (currentView === 'messages') {
      const unread = state.history.filter((m) => !m.read).length;
      els.topTitle.textContent = '消息';
      els.topSub.textContent = state.history.length
        ? `共 ${state.history.length} 条${unread ? ` · ${unread} 条未读` : ' · 全部已读'}`
        : '备用机的消息，也会落到这里';
      els.topActions.innerHTML = state.history.length
        ? `<button class="btn btn-secondary small" id="markAllBtn" ${unread ? '' : 'disabled'}><svg class="icon"><use href="#i-check"/></svg>全部已读</button>`
        : '';
      const markAll = $('markAllBtn');
      if (markAll) {
        markAll.addEventListener('click', async () => {
          const next = await window.airbridge.markAllRead();
          applyState(next, false);
        });
      }
    } else if (currentView === 'transfer') {
      els.topTitle.textContent = '传输';
      els.topSub.textContent = '';
      els.topActions.innerHTML = '';
    } else if (currentView === 'pairing') {
      els.topTitle.textContent = '消息配对';
      els.topSub.textContent = '文件快投请在「传输」中绑定主力机';
      els.topActions.innerHTML = '';
    } else {
      els.topTitle.textContent = '设置';
      els.topSub.textContent = '传输、通知、更新与作者';
      els.topActions.innerHTML = '';
    }
  }

  function filteredMessages() {
    const q = query.trim().toLowerCase();
    return state.history.filter((m) => {
      if (filter === 'code' && !m.code) return false;
      if (filter === 'sms' && m.type !== 'sms') return false;
      if (filter === 'notification' && m.type !== 'notification') return false;
      if (filter === 'call' && m.type !== 'call' && m.type !== 'missed_call') return false;
      if (!q) return true;
      const haystack = `${m.title || ''}\n${m.body || ''}\n${m.source || ''}\n${m.code || ''}`.toLowerCase();
      return haystack.includes(q);
    });
  }

  function renderMessages() {
    if (!state) return;
    const list = filteredMessages().sort((a, b) => {
      const ta = a.timestamp || a.receivedAt || 0;
      const tb = b.timestamp || b.receivedAt || 0;
      return tb - ta;
    });
    const hasHistory = state.history.length > 0;
    const isFiltering = filter !== 'all' || query.trim() !== '';

    if (list.length === 0) {
      els.messageGroups.innerHTML = '';
      els.emptyMessages.hidden = false;
      if (!hasHistory) {
        els.emptyTitle.textContent = '还没有消息';
        els.emptyText.textContent = '用 AirBridge 扫描配对二维码后，备用机的短信、验证码和来电提醒会同步出现在这里。';
        els.emptyPairBtn.dataset.action = 'pair';
        els.emptyPairBtn.innerHTML = '<svg class="icon"><use href="#i-qr"/></svg>查看配对二维码';
      } else {
        els.emptyTitle.textContent = '没有匹配的消息';
        els.emptyText.textContent = '换个关键词，或者清除筛选条件再看看。';
        els.emptyPairBtn.dataset.action = 'clear-filter';
        els.emptyPairBtn.innerHTML = '清除筛选';
      }
      return;
    }

    els.emptyMessages.hidden = true;
    const groups = [];
    for (const msg of list) {
      const key = dayKey(msg.timestamp || msg.receivedAt);
      let group = groups[groups.length - 1];
      if (!group || group.key !== key) {
        group = { key, label: dayLabel(msg.timestamp || msg.receivedAt), items: [] };
        groups.push(group);
      }
      group.items.push(msg);
    }

    let index = 0;
    let html = '';
    for (const group of groups) {
      html += `<div class="day-label">${esc(group.label)}</div>`;
      html += '<div class="message-group">';
      for (const m of group.items) {
        const meta = metaFor(m.type);
        const selected = selectedId === m.id ? ' selected' : '';
        const unread = m.read ? '' : ' unread';
        const delay = Math.min(index, 8) * 18;
        index += 1;
        html += `
          <div class="msg-item${unread}${selected}" data-id="${esc(m.id)}" style="animation-delay:${delay}ms">
            <div class="type-icon ${meta.tone}"><svg class="icon"><use href="#${meta.icon}"/></svg></div>
            <div class="msg-main">
              <div class="msg-top">
                ${m.read ? '' : '<span class="unread-dot"></span>'}
                <span class="msg-title">${esc(m.title)}</span>
              </div>
              <div class="msg-body">${esc(m.body || '（无正文）')}</div>
              <div class="msg-foot">
                <span class="type-tag">${meta.label}</span>
                ${m.code ? `<button class="code-pill" data-copy="${esc(m.code)}" title="复制验证码"><svg class="icon"><use href="#i-copy"/></svg>${esc(m.code)}</button>` : ''}
              </div>
            </div>
            <div class="msg-side"><span class="msg-time">${timeLabel(m.timestamp || m.receivedAt)}</span></div>
          </div>`;
      }
      html += '</div>';
    }
    els.messageGroups.innerHTML = html;
  }

  function renderPairing() {
    if (!state || !state.config) return;
    const nextQr = state.qrDataUrl || '';
    if (els.qrImage.getAttribute('src') !== nextQr) els.qrImage.src = nextQr;
    const paired = state.config.paired;
    els.qrStatus.classList.toggle('paired', paired);
    els.qrStatusText.textContent = paired ? `已配对 · ${state.config.name}` : '等待扫码';
    els.qrCaption.textContent = paired
      ? '手机已经配对成功；重新生成配对码会让旧手机需要重新扫码。'
      : '用 AirBridge 安卓端扫描这个二维码';
  }

  /* ------------------------------ 传输页 ------------------------------ */

  function progressHtml(label, name, done, total, percent) {
    const pct = total > 0 ? Math.min(100, Math.round((done / total) * 100)) : (percent || 0);
    const bytes = total > 0 ? `${formatSize(done)} / ${formatSize(total)}` : formatSize(done);
    return `
      <div class="tf-progress-card">
        <div class="tf-progress-head">
          <span class="tf-progress-label">${esc(label)}</span>
          <span class="tf-progress-pct">${pct}%</span>
        </div>
        <div class="tf-progress-name">${esc(name)}</div>
        <div class="progress-track"><i style="width:${pct}%"></i></div>
        <div class="tf-progress-bytes">${bytes}</div>
      </div>`;
  }

  function emptyHint(text) {
    return `<div class="tf-empty">${esc(text)}</div>`;
  }

  function sharedRow(file) {
    return `
      <div class="tf-file-card">
        <span class="tf-file-icon"><svg class="icon"><use href="#i-file"/></svg></span>
        <div class="tf-file-main">
          <div class="tf-file-name">${esc(file.name)}</div>
          <div class="tf-file-sub">${formatSize(file.size)}</div>
        </div>
        <button class="icon-btn subtle" data-action="tf-remove-shared" data-id="${esc(file.id)}" title="移除" aria-label="移除">
          <svg class="icon"><use href="#i-close"/></svg>
        </button>
      </div>`;
  }

  function hostReceivedRow(file) {
    return `
      <div class="tf-file-card">
        <span class="tf-file-icon"><svg class="icon"><use href="#i-download"/></svg></span>
        <div class="tf-file-main">
          <div class="tf-file-name">${esc(file.name)}</div>
          <div class="tf-file-sub">已保存 · ${formatSize(file.size)}</div>
        </div>
        <div class="tf-file-actions">
          <button class="btn btn-secondary small" data-action="tf-open" data-path="${esc(file.path)}">打开</button>
          <button class="btn btn-ghost small" data-action="tf-show" data-path="${esc(file.path)}">文件夹</button>
        </div>
      </div>`;
  }

  function outboxRow(file) {
    let sub = '';
    let actions = '';
    if (file.status === 'sent') {
      sub = `已发送 · ${formatSize(file.size)}`;
    } else if (file.status === 'failed') {
      sub = `发送失败${file.error ? ` · ${esc(file.error)}` : ''}`;
      actions += `<button class="btn btn-secondary small" data-action="tf-retry-outbox" data-id="${esc(file.id)}">重试</button>`;
    } else if (file.status === 'sending') {
      sub = `正在发送… · ${formatSize(file.size)}`;
    } else {
      sub = `等待发送 · ${formatSize(file.size)}`;
    }
    if (file.status !== 'sending') {
      actions += `<button class="icon-btn subtle" data-action="tf-remove-outbox" data-id="${esc(file.id)}" title="移除" aria-label="移除"><svg class="icon"><use href="#i-close"/></svg></button>`;
    }
    const cls = file.status === 'failed' ? ' failed' : (file.status === 'sent' ? ' sent' : '');
    return `
      <div class="tf-file-card${cls}">
        <span class="tf-file-icon"><svg class="icon"><use href="#i-upload"/></svg></span>
        <div class="tf-file-main">
          <div class="tf-file-name">${esc(file.name)}</div>
          <div class="tf-file-sub">${sub}</div>
        </div>
        <div class="tf-file-actions">${actions}</div>
      </div>`;
  }

  function remoteRow(file, downloading) {
    return `
      <div class="tf-file-card">
        <span class="tf-file-icon"><svg class="icon"><use href="#i-file"/></svg></span>
        <div class="tf-file-main">
          <div class="tf-file-name">${esc(file.name)}</div>
          <div class="tf-file-sub">${formatSize(file.size)}</div>
        </div>
        <button class="btn btn-secondary small" data-action="tf-download" data-id="${esc(file.id)}" ${downloading ? 'disabled' : ''}>
          <svg class="icon"><use href="#i-download"/></svg>
          下载
        </button>
      </div>`;
  }

  function downloadRow(file) {
    return `
      <div class="tf-file-card">
        <span class="tf-file-icon"><svg class="icon"><use href="#i-check-circle"/></svg></span>
        <div class="tf-file-main">
          <div class="tf-file-name">${esc(file.name)}</div>
          <div class="tf-file-sub">已保存 · ${formatSize(file.size)}</div>
        </div>
        <div class="tf-file-actions">
          <button class="btn btn-secondary small" data-action="tf-open" data-path="${esc(file.path)}">打开</button>
          <button class="btn btn-ghost small" data-action="tf-show" data-path="${esc(file.path)}">文件夹</button>
        </div>
      </div>`;
  }

  function hostSectionsHtml(host) {
    const sharedList = host.shared.length
      ? host.shared.map(sharedRow).join('')
      : emptyHint('还没有共享文件。点「选择文件」，选中的文件会出现在另一台设备的页面里，点一下就能下载。');
    const uploadHtml = host.upload
      ? progressHtml(`正在接收 · ${host.upload.name}`, host.upload.name, host.upload.uploaded, host.upload.total)
      : '';
    const receivedList = host.received.length
      ? host.received.map(hostReceivedRow).join('')
      : emptyHint('手机或浏览器传过来的文件会出现在这里，并自动保存到设置里的保存位置。');
    const dir = (state.settings && state.settings.transferDir) || '';
    return `
      <div class="tf-sections-grid">
        <div class="tf-section">
          <div class="tf-section-head">
            <div>
              <div class="tf-section-title">共享给另一台设备</div>
              <div class="tf-section-sub">对方的浏览器或 AirBridge 里会列出这些文件</div>
            </div>
            <button class="btn btn-secondary small" data-action="tf-share-files">
              <svg class="icon"><use href="#i-upload"/></svg>
              选择文件
            </button>
          </div>
          <div class="tf-list">${sharedList}</div>
        </div>
        <div class="tf-section">
          <div class="tf-section-head">
            <div>
              <div class="tf-section-title">收到的文件</div>
              <div class="tf-section-sub">自动保存到设置里的保存位置</div>
            </div>
          </div>
          ${uploadHtml}
          <div class="tf-list">${receivedList}</div>
        </div>
      </div>
      <div class="tf-save-hint">
        <svg class="icon"><use href="#i-folder"/></svg>
        <span>保存位置：</span>
        <button class="tf-link" data-action="tf-go-settings" title="去设置里修改">${esc(dir)}</button>
      </div>`;
  }

  function hostCardHtml(host) {
    const statusMap = {
      stopped: { text: '未开启', cls: '' },
      starting: { text: '正在开启…', cls: 'warn' },
      running: { text: '已开启 · 同一 Wi-Fi 下可访问', cls: 'ok' },
      failed: { text: '开启失败', cls: 'err' }
    };
    const st = statusMap[host.status] || statusMap.stopped;
    const head = `
      <div class="tf-head">
        <span class="tf-icon"><svg class="icon"><use href="#i-wifi"/></svg></span>
        <div class="tf-head-copy">
          <div class="tf-title">局域网传文件</div>
          <div class="tf-sub tf-sub-${st.cls || 'muted'}">${st.text}</div>
        </div>
      </div>`;

    if (host.status === 'running') {
      const codePretty = String(host.pairCode || '').replace(/(\d{3})(\d{3})/, '$1 $2');
      return `
        <div class="glass transfer-card host-running">
          ${head}
          <div class="qr-layout">
            <div class="qr-frame small">
              <span class="qr-pulse"></span>
              <img src="${esc(host.qrDataUrl || '')}" alt="局域网传输二维码" width="196" height="196">
            </div>
            <div class="host-info">
              <div class="eyebrow">电脑端传输已开启</div>
              <h3>用手机扫码连接</h3>
              <p class="tf-desc">安卓手机用 AirBridge「传输 → 扫码连接设备」扫码，或用相机扫码直接打开浏览器页面。</p>
              <div class="tf-address-box">
                <span class="tf-label">也可以用浏览器打开</span>
                <div class="tf-address-line">
                  <code>${esc(host.address)}</code>
                  <button class="icon-btn" data-action="tf-copy-address" title="复制地址" aria-label="复制地址">
                    <svg class="icon"><use href="#i-copy"/></svg>
                  </button>
                </div>
              </div>
              <div class="tf-code-line">
                <span>配对码</span>
                <strong class="tf-code">${esc(codePretty)}</strong>
              </div>
              <p class="tf-hint">传输时请保持手机浏览器页面或 AirBridge 在前台。</p>
              <div class="tf-actions">
                <button class="btn btn-secondary" data-action="tf-copy-address">
                  <svg class="icon"><use href="#i-copy"/></svg>
                  复制地址
                </button>
                <button class="btn btn-secondary" data-action="tf-stop-host">关闭传输</button>
              </div>
            </div>
          </div>
        </div>`;
    }

    let body = '';
    if (host.status === 'starting') {
      body = `<div class="tf-loading"><span class="spinner"></span>正在准备局域网地址…</div>`;
    } else if (host.status === 'failed') {
      body = `
        <p class="tf-error">${esc(host.message || '无法开启局域网传输')}</p>
        <div class="tf-actions column">
          <button class="btn btn-primary full" data-action="tf-start-host">重新开启</button>
        </div>`;
    } else {
      body = `
        <p class="tf-desc">开启后，用手机扫码即可临时互传文件。</p>
        <div class="tf-actions">
          <button class="btn btn-primary full" data-action="tf-start-host">
            <svg class="icon"><use href="#i-wifi"/></svg>
            开启局域网传输
          </button>
        </div>
        <div class="tf-feature-row">
          <span><svg class="icon"><use href="#i-check"/></svg>同一 Wi-Fi 直连</span>
          <span><svg class="icon"><use href="#i-check"/></svg>扫码即连</span>
          <span><svg class="icon"><use href="#i-check"/></svg>不经过服务器</span>
        </div>`;
    }
    return `<div class="glass transfer-card">${head}${body}</div>`;
  }

  function connectCardHtml(client) {
    const error = transferError ? `<div class="tf-error-box">${esc(transferError)}</div>` : '';
    const failed = client.status === 'failed';
    const heading = failed ? '连接失败' : '连接另一台设备';
    const desc = failed
      ? `${client.message || '连接失败'}。请确认两台设备连在同一个 Wi-Fi，且对方还开着传输页面。`
      : '填写对方的地址与配对码，或直接粘贴完整链接。';
    return `
      <div class="glass transfer-card">
        <div class="tf-head">
          <span class="tf-icon alt"><svg class="icon"><use href="#i-link"/></svg></span>
          <div class="tf-head-copy">
            <div class="tf-title">${heading}</div>
            <div class="tf-sub tf-sub-${failed ? 'err' : 'muted'}">${failed ? '请检查后重试' : '连接手机或另一台电脑'}</div>
          </div>
        </div>
        <p class="tf-desc">${esc(desc)}</p>
        <div class="tf-form">
          <label class="tf-field">
            <span>对方地址</span>
            <input id="tfAddress" class="glass-input mono" type="text" placeholder="http://192.168.1.5:8787" value="${esc(transferAddress)}" autocomplete="off" spellcheck="false">
          </label>
          <label class="tf-field code">
            <span>配对码</span>
            <input id="tfCode" class="glass-input mono" type="text" inputmode="numeric" maxlength="6" placeholder="6 位数字" value="${esc(transferCode)}" autocomplete="one-time-code">
          </label>
        </div>
        ${error}
        <div class="tf-actions">
          <button class="btn btn-primary" data-action="tf-connect">
            <svg class="icon"><use href="#i-arrow"/></svg>
            ${failed ? '重新连接' : '连接'}
          </button>
          ${failed ? '<button class="btn btn-secondary" data-action="tf-disconnect">关闭</button>' : ''}
        </div>
        <p class="tf-hint">手机扫描上面电脑出示的二维码，也能反过来连上电脑。</p>
      </div>`;
  }

  function connectedHtml(client) {
    const uploadHtml = client.upload
      ? progressHtml(`正在发送 · ${client.upload.name}`, client.upload.name, client.upload.done, client.upload.total)
      : '';
    const outboxList = client.outbox.length
      ? client.outbox.map(outboxRow).join('')
      : emptyHint('点「选择文件」，选中的文件会自动发送到对方设备。');
    const downloadHtml = client.download
      ? progressHtml(`正在下载 · ${client.download.name}`, client.download.name, client.download.done, client.download.total)
      : '';
    const errorHtml = client.error ? `<div class="tf-error-box">${esc(client.error)}</div>` : '';
    const filesList = client.files.length
      ? client.files.map((f) => remoteRow(f, !!client.download)).join('')
      : emptyHint('对方还没有共享文件。让对方在 AirBridge「传输」页选择文件后点「刷新」。');
    const downloadsHtml = client.downloads.length
      ? `
        <div class="tf-section">
          <div class="tf-section-title">已收到的文件</div>
          <div class="tf-list">${client.downloads.map(downloadRow).join('')}</div>
        </div>`
      : '';
    const dir = (state.settings && state.settings.transferDir) || '';
    return `
      <div class="glass transfer-card tf-conn-card">
        <div class="tf-head">
          <span class="tf-icon ok"><svg class="icon"><use href="#i-link"/></svg></span>
          <div class="tf-head-copy">
            <div class="tf-title">已连接 ${esc(client.device)}</div>
            <div class="tf-sub tf-sub-ok">两台设备在同一局域网内直传，文件不经过任何服务器。</div>
          </div>
          <button class="btn btn-secondary small" data-action="tf-disconnect">断开连接</button>
        </div>
      </div>
      <div class="tf-section">
        <div class="tf-section-head">
          <div class="tf-section-title">发送给 ${esc(client.device)}</div>
          <button class="btn btn-secondary small" data-action="tf-send-files">
            <svg class="icon"><use href="#i-upload"/></svg>
            选择文件
          </button>
        </div>
        ${uploadHtml}
        <div class="tf-list">${outboxList}</div>
      </div>
      <div class="tf-section">
        <div class="tf-section-head">
          <div class="tf-section-title">${esc(client.device)} 共享的文件</div>
          <button class="btn btn-ghost small" data-action="tf-refresh">
            <svg class="icon"><use href="#i-refresh"/></svg>
            刷新
          </button>
        </div>
        ${downloadHtml}
        ${errorHtml}
        <div class="tf-list">${filesList}</div>
      </div>
      ${downloadsHtml}
      <div class="tf-save-hint">
        <svg class="icon"><use href="#i-folder"/></svg>
        <span>保存位置：</span>
        <button class="tf-link" data-action="tf-go-settings">${esc(dir)}</button>
      </div>`;
  }

  function connectingHtml(client) {
    return `
      <div class="glass transfer-card tf-center-card">
        <span class="tf-icon big"><span class="spinner"></span></span>
        <div class="tf-title">正在连接另一台设备…</div>
        <p class="tf-desc center">${esc(client.host)}:${esc(client.port)} · 请确认两台设备在同一个 Wi-Fi，且对方还开着传输页面。</p>
        <button class="btn btn-secondary" data-action="tf-cancel-connect">取消</button>
      </div>`;
  }

  function renderTransfer() {
    if (!els.transferBody) return;
    if (!transferState || !state) {
      els.transferBody.innerHTML = '<div class="glass transfer-card"><div class="tf-loading"><span class="spinner"></span>正在准备传输…</div></div>';
      return;
    }
    const { host, client } = transferState;
    const active = document.activeElement;
    let focusId = '';
    let selStart = null;
    if (active && els.transferBody.contains(active) && active.id) {
      focusId = active.id;
      if (typeof active.selectionStart === 'number') selStart = active.selectionStart;
    }

    let html = '';
    if (client.status === 'connecting') {
      html = connectingHtml(client);
    } else if (client.status === 'connected') {
      html = connectedHtml(client);
    } else if (client.status === 'failed') {
      html = `<div class="transfer-single">${connectCardHtml(client)}</div>`;
    } else {
      if (host.status === 'running') {
        html = hostCardHtml(host) + hostSectionsHtml(host);
      } else {
        html = `<div class="transfer-grid">${hostCardHtml(host)}${connectCardHtml(client)}</div>` + hostSectionsHtml(host);
      }
    }
    els.transferBody.innerHTML = html;

    if (focusId) {
      const node = document.getElementById(focusId);
      if (node) {
        node.focus();
        if (selStart !== null) {
          try { node.setSelectionRange(selStart, selStart); } catch (_) {}
        }
      }
    }
  }

  /* ------------------------------ 设置页 ------------------------------ */

  function renderMarkdown(md) {
    const inline = (text) => esc(text)
      .replace(/\*\*(.+?)\*\*/g, '<strong>$1</strong>')
      .replace(/`([^`]+)`/g, '<code>$1</code>');
    const lines = String(md || '').split(/\r?\n/);
    let html = '';
    let inList = false;
    const closeList = () => {
      if (inList) {
        html += '</ul>';
        inList = false;
      }
    };
    for (const raw of lines) {
      const line = raw.trim();
      if (!line) {
        closeList();
        continue;
      }
      const heading = /^(#{1,4})\s+(.*)$/.exec(line);
      if (heading) {
        closeList();
        html += `<h4>${inline(heading[2])}</h4>`;
        continue;
      }
      const item = /^[-*]\s+(.*)$/.exec(line);
      if (item) {
        if (!inList) {
          html += '<ul>';
          inList = true;
        }
        html += `<li>${inline(item[1])}</li>`;
        continue;
      }
      if (/^-{3,}$/.test(line)) {
        closeList();
        continue;
      }
      closeList();
      html += `<p>${inline(line)}</p>`;
    }
    closeList();
    return html;
  }

  function renderUpdate(u) {
    if (!els.updateStatus) return;
    const current = state ? state.version : '';
    const data = u || { phase: 'idle', currentVersion: current };
    const phase = data.phase || 'idle';

    els.checkUpdateBtn.disabled = ['checking', 'downloading', 'verifying', 'installing'].includes(phase);
    els.checkUpdateLabel.textContent = phase === 'checking' ? '正在检查…' : '检查更新';

    let statusHtml = '';
    let statusClass = 'info';
    if (phase === 'checking') {
      statusHtml = '正在检查更新…';
    } else if (phase === 'uptodate') {
      statusHtml = '<svg class="icon"><use href="#i-check-circle"/></svg>已是最新版本';
      statusClass = 'ok';
    } else if (phase === 'available') {
      if (data.assetName) {
        statusHtml = `发现新版本 v${esc(data.version)}${data.assetSize ? ` · ${formatSize(data.assetSize)}` : ''}`;
      } else {
        statusHtml = esc(data.message || `发现新版本 v${data.version}，但还没有当前平台的安装包`);
        statusClass = 'err';
      }
    } else if (phase === 'downloading') {
      statusHtml = `正在下载 v${esc(data.version)}…`;
    } else if (phase === 'verifying') {
      statusHtml = '正在校验安装包…';
    } else if (phase === 'ready') {
      statusHtml = `<svg class="icon"><use href="#i-check-circle"/></svg>v${esc(data.version)} 下载完成，已通过校验`;
      statusClass = 'ok';
    } else if (phase === 'installing') {
      statusHtml = '正在安装，应用即将重启…';
    } else if (phase === 'error') {
      statusHtml = `${esc(data.message || '操作失败')} <button class="tf-link" data-action="update-open-release">打开 GitHub 发布页</button>`;
      statusClass = 'err';
    }
    if (statusHtml) {
      els.updateStatus.hidden = false;
      els.updateStatus.className = `update-status ${statusClass}`;
      els.updateStatus.innerHTML = statusHtml;
    } else {
      els.updateStatus.hidden = true;
      els.updateStatus.className = 'update-status';
      els.updateStatus.innerHTML = '';
    }

    const hasRelease = !!data.version && ['available', 'downloading', 'verifying', 'ready', 'installing', 'error'].includes(phase);
    const notesText = hasRelease ? String(data.notes || '').trim() : '';
    const notesVisible = !!notesText;
    if (notesVisible) {
      els.updateNotes.hidden = false;
      els.updateNotes.innerHTML = `
        <div class="update-notes-head">
          <span>v${esc(data.version)} 更新内容</span>
          <span class="update-notes-date">${esc(String(data.publishedAt || '').slice(0, 10))}</span>
        </div>
        <div class="update-notes-body">${renderMarkdown(notesText)}</div>`;
    } else {
      els.updateNotes.hidden = true;
      els.updateNotes.innerHTML = '';
    }

    const showProgress = ['downloading', 'verifying'].includes(phase);
    if (showProgress) {
      const total = Number(data.total || 0);
      const done = Number(data.downloaded || 0);
      const pct = phase === 'verifying' ? 100 : (total > 0 ? Math.min(100, Math.floor((done / total) * 100)) : (data.percent || 0));
      els.updateProgressWrap.hidden = false;
      els.updateProgressLabel.textContent = phase === 'verifying' ? '正在校验安装包' : '正在下载';
      els.updateProgressPct.textContent = `${pct}%`;
      els.updateProgressBar.style.width = `${pct}%`;
      els.updateProgressBytes.textContent = phase === 'verifying'
        ? formatSize(done || total)
        : (total > 0 ? `${formatSize(done)} / ${formatSize(total)}` : formatSize(done));
      els.updateCancelBtn.hidden = phase !== 'downloading';
    } else {
      els.updateProgressWrap.hidden = true;
    }

    const canDownload = (phase === 'available' || phase === 'error') && !!data.version && !!data.assetName;
    const canInstall = phase === 'ready';
    els.updateActions.hidden = !(canDownload || canInstall);
    els.updateDownloadBtn.hidden = !canDownload;
    els.updateDownloadBtn.innerHTML = `<svg class="icon"><use href="#i-download"/></svg><span>${phase === 'error' && data.downloaded > 0 ? '重新下载' : '下载并安装'}</span>`;
    els.updateInstallBtn.hidden = !canInstall;
    els.updateInstallBtn.disabled = phase === 'installing';

    const showPlaceholder = !notesVisible && !showProgress;
    els.updatePlaceholder.hidden = !showPlaceholder;
    if (showPlaceholder) {
      if (phase === 'checking') els.updatePlaceholder.textContent = '正在从 GitHub 获取最新版本信息…';
      else if (phase === 'uptodate') els.updatePlaceholder.textContent = '当前已经是最新版本，有新版本时会在这里显示更新内容。';
      else if (phase === 'available') els.updatePlaceholder.textContent = '这个版本没有附带更新说明，可以直接下载安装。';
      else if (phase === 'ready' || phase === 'installing') els.updatePlaceholder.textContent = '安装包已准备好并通过校验，安装后应用会自动重启。';
      else if (phase === 'error') els.updatePlaceholder.textContent = '可以重试检查更新，或者打开 GitHub 发布页手动下载。';
      else els.updatePlaceholder.textContent = '点「检查更新」看看有没有新版本；发现新版本后会在右侧显示更新内容，并可直接下载安装。';
    }
  }

  function renderSettings() {
    if (!state) return;
    const c = state.config;
    els.infoName.textContent = c.name || '—';
    els.infoServer.textContent = c.server || '—';
    els.infoTopic.textContent = c.topic || '—';
    els.infoTopic.title = c.topic || '';
    els.infoPaired.textContent = c.paired ? '已配对' : '等待扫码';
    els.switchAutoLaunch.setAttribute('aria-checked', state.settings.autoLaunch ? 'true' : 'false');
    els.switchNotifications.setAttribute('aria-checked', state.settings.notifications ? 'true' : 'false');
    els.historyCount.textContent = `${state.history.length} 条`;
    els.aboutVersion.textContent = `版本 ${state.version || '0.15.30'}`;
    els.versionCurrent.textContent = state.version || '0.15.30';
    const platformLabel = state.platform === 'darwin' ? 'macOS' : (state.platform === 'win32' ? 'Windows' : (state.platform || '—'));
    els.versionPlatform.textContent = state.arch ? `${platformLabel} · ${state.arch}` : platformLabel;

    const dir = (state.settings && state.settings.transferDir) || '—';
    els.transferDirText.textContent = dir;
    els.transferDirText.title = dir;
    els.transferDirBox.title = dir;

    els.feedbackKinds.querySelectorAll('.chip').forEach((chip) => {
      chip.classList.toggle('active', chip.dataset.kind === feedbackKind);
    });
    if (els.feedbackText.value !== feedbackText) els.feedbackText.value = feedbackText;
    if (els.feedbackContact.value !== feedbackContact) els.feedbackContact.value = feedbackContact;
    els.feedbackCount.textContent = `${feedbackText.length} / 1000`;
    els.feedbackSendBtn.disabled = feedbackSending;
    els.feedbackSendLabel.textContent = feedbackSending ? '发送中…' : '发送给作者';
    if (feedbackResult && feedbackResult.message) {
      els.feedbackMsg.hidden = false;
      els.feedbackMsg.className = `feedback-msg ${feedbackResult.ok ? 'ok' : 'err'}`;
      els.feedbackMsg.textContent = feedbackResult.message;
    } else {
      els.feedbackMsg.hidden = true;
      els.feedbackMsg.textContent = '';
    }

    renderUpdate(updateState);
  }

  function renderDrawerIfOpen() {
    if (!selectedId || !els.detailDrawer.classList.contains('open')) return;
    const msg = state.history.find((m) => m.id === selectedId);
    if (msg) populateDetail(msg);
    else closeDrawer();
  }

  function renderAll() {
    renderChrome();
    renderTopbar();
    renderPairing();
    renderTransfer();
    renderSettings();
    renderMessages();
    renderDrawerIfOpen();
  }

  function applyState(next, initial) {
    const prev = state;
    state = next;
    document.body.classList.toggle('platform-darwin', state.platform === 'darwin');
    if (initial) {
      currentView = (!state.config.paired && state.history.length === 0) ? 'transfer' : 'messages';
      renderChrome();
      switchView(currentView, true);
    } else {
      if (prev && !prev.config.paired && state.config.paired) {
        if (currentView === 'pairing') switchView('messages');
        toast('配对成功，电脑端已连接');
      }
      renderAll();
    }
  }

  function metaItem(label, value) {
    return `<div class="meta-item"><label>${esc(label)}</label><strong>${esc(value)}</strong></div>`;
  }

  function populateDetail(msg) {
    currentDetail = msg;
    const meta = metaFor(msg.type);
    els.detailTypeBadge.className = `drawer-type ${meta.tone}`;
    els.detailTypeBadge.innerHTML = `<svg class="icon"><use href="#${meta.icon}"/></svg>${meta.label}`;
    els.detailTitle.textContent = msg.title || 'AirBridge';

    const source = msg.source && msg.source !== 'call' && msg.source !== 'test' && msg.source !== 'text'
      ? msg.source
      : (msg.type === 'call' || msg.type === 'missed_call' ? '电话'
        : (msg.type === 'test' ? '测试消息' : (msg.type === 'text' ? '文字消息' : '—')));
    const sim = msg.simSlot >= 0 ? `SIM ${msg.simSlot + 1}` : '—';
    els.detailMeta.innerHTML =
      metaItem('来源', source) +
      metaItem('时间', fullTime(msg.timestamp || msg.receivedAt)) +
      metaItem('类型', meta.label) +
      metaItem('卡槽', sim);

    els.detailBody.textContent = msg.body || '（无正文）';
    if (msg.code) {
      els.detailCode.hidden = false;
      els.detailCodeValue.textContent = msg.code;
    } else {
      els.detailCode.hidden = true;
      els.detailCodeValue.textContent = '';
    }
    renderReplyUi();
  }

  function replyReasonText(reason) {
    switch (reason) {
      case 'expired': return '该消息已过期，无法回复';
      case 'notification_gone': return '发送手机上的原通知已消失，无法快捷回复';
      case 'redacted': return '通知内容被系统隐藏，无法确认要回复的会话';
      case 'unsupported': return '该通知不支持快捷回复';
      case 'listener_off': return '发送手机未开启通知读取或远程回复';
      default: return '回复失败，请在发送手机上重试';
    }
  }

  function renderReplyUi() {
    const msg = currentDetail;
    const canReply = !!(msg && msg.replyable === true && (msg.type === 'sms' || msg.type === 'notification'));
    els.detailReply.hidden = !canReply;
    if (!canReply) return;
    if (els.replyText.value !== replyText) els.replyText.value = replyText;
    els.replyText.disabled = replyBusy;
    els.replyCount.textContent = `${replyText.length} / 500`;
    els.replySendBtn.disabled = replyBusy || !replyText.trim();
    els.replySendLabel.textContent = replyBusy ? '发送中…' : '发送回复';
    if (replyStatus && replyStatus.text) {
      els.replyStatus.hidden = false;
      els.replyStatus.textContent = replyStatus.text;
      els.replyStatus.className = `reply-status ${replyStatus.tone || ''}`.trim();
    } else {
      els.replyStatus.hidden = true;
      els.replyStatus.textContent = '';
      els.replyStatus.className = 'reply-status';
    }
  }

  async function sendReply() {
    if (replyBusy || !currentDetail) return;
    const text = replyText.trim();
    if (!text) return;
    const id = currentDetail.id;
    const token = ++replySeq;
    replyBusy = true;
    replyStatus = { tone: '', text: '发送中，等待发送手机确认…' };
    renderReplyUi();
    let result;
    try {
      result = await window.airbridge.sendReply(id, text);
    } catch (_) {
      result = { ok: false, error: '回复发送失败，请重试' };
    }
    if (token !== replySeq || selectedId !== id) return;
    replyBusy = false;
    if (result && result.ok) {
      replyText = '';
      replyStatus = { tone: 'ok', text: '已回复' };
    } else if (result && result.timeout) {
      replyStatus = { tone: 'error', text: '未收到发送手机确认，请检查通知是否仍在' };
    } else if (result && result.reason) {
      replyStatus = { tone: 'error', text: replyReasonText(result.reason) };
    } else {
      replyStatus = { tone: 'error', text: (result && result.error) || '回复发送失败，请稍后重试' };
    }
    renderReplyUi();
  }

  async function openDetail(id) {
    const msg = state.history.find((m) => m.id === id);
    if (!msg) return;
    if (replyForId !== id) {
      replyForId = id;
      replyText = '';
      replyStatus = null;
      replyBusy = false;
      replySeq++;
    }
    selectedId = id;
    populateDetail(msg);
    els.detailDrawer.classList.add('open');
    els.drawerScrim.classList.add('open');
    els.detailDrawer.setAttribute('aria-hidden', 'false');
    renderMessages();
    if (!msg.read) {
      msg.read = true;
      renderChrome();
      renderTopbar();
      try {
        const next = await window.airbridge.markRead(id);
        applyState(next, false);
      } catch (_) {}
    }
  }

  function closeDrawer() {
    selectedId = null;
    currentDetail = null;
    els.detailDrawer.classList.remove('open');
    els.drawerScrim.classList.remove('open');
    els.detailDrawer.setAttribute('aria-hidden', 'true');
    if (state) renderMessages();
  }

  function resetResetArm() {
    resetArmed = false;
    els.resetPairLabel.textContent = '重新生成配对码';
    els.settingsResetLabel.textContent = '重新生成配对码';
    if (resetTimer) {
      clearTimeout(resetTimer);
      resetTimer = null;
    }
  }

  async function handleResetPair() {
    if (!resetArmed) {
      resetArmed = true;
      els.resetPairLabel.textContent = '再点一次确认';
      els.settingsResetLabel.textContent = '再点一次确认';
      resetTimer = setTimeout(resetResetArm, 2800);
      toast('重新生成后旧配对会失效，需要重新扫码');
      return;
    }
    resetResetArm();
    closeDrawer();
    const next = await window.airbridge.resetPairing();
    applyState(next, false);
    switchView('pairing');
    toast('已生成新的配对码');
  }

  async function handleClearHistory() {
    if (!clearArmed) {
      clearArmed = true;
      els.clearHistoryLabel.textContent = '再点一次确认清空';
      clearTimer = setTimeout(() => {
        clearArmed = false;
        els.clearHistoryLabel.textContent = '清空本地历史';
      }, 2800);
      return;
    }
    clearArmed = false;
    if (clearTimer) clearTimeout(clearTimer);
    els.clearHistoryLabel.textContent = '清空本地历史';
    const next = await window.airbridge.clearHistory();
    applyState(next, false);
    toast('本地历史已清空');
  }

  /* ------------------------------ 传输交互 ------------------------------ */

  async function handleTransferAction(action, dataset) {
    if (!window.airbridge) return;
    if (action === 'tf-start-host') {
      const next = await window.airbridge.startTransferHost();
      if (next) transferState = next;
      transferError = '';
      renderTransfer();
    } else if (action === 'tf-stop-host') {
      const next = await window.airbridge.stopTransferHost();
      if (next) transferState = next;
      renderTransfer();
    } else if (action === 'tf-copy-address') {
      const address = transferState && transferState.host && transferState.host.address;
      if (address) copy(address, '地址已复制');
    } else if (action === 'tf-share-files') {
      const res = await window.airbridge.shareFiles();
      if (res && res.state) transferState = res.state;
      if (res && !res.canceled && res.added === 0) toast('没有选中可共享的文件');
      renderTransfer();
    } else if (action === 'tf-remove-shared') {
      const next = await window.airbridge.removeSharedFile(dataset.id || '');
      if (next) transferState = next;
      renderTransfer();
    } else if (action === 'tf-connect') {
      transferError = '';
      renderTransfer();
      const res = await window.airbridge.connectTransfer(transferAddress.trim(), transferCode.trim());
      if (res && res.state) transferState = res.state;
      if (res && !res.ok) {
        transferError = res.error || '连接失败，请检查地址和配对码';
      } else {
        transferCode = '';
        transferError = '';
      }
      renderTransfer();
    } else if (action === 'tf-cancel-connect' || action === 'tf-disconnect') {
      const next = await window.airbridge.disconnectTransfer();
      if (next) transferState = next;
      transferError = '';
      renderTransfer();
    } else if (action === 'tf-refresh') {
      const next = await window.airbridge.refreshTransfer();
      if (next) transferState = next;
      renderTransfer();
    } else if (action === 'tf-send-files') {
      const res = await window.airbridge.sendFiles();
      if (res && res.state) transferState = res.state;
      if (res && res.error) toast(res.error);
      renderTransfer();
    } else if (action === 'tf-retry-outbox') {
      const next = await window.airbridge.retryOutbox(dataset.id || '');
      if (next) transferState = next;
      renderTransfer();
    } else if (action === 'tf-remove-outbox') {
      const next = await window.airbridge.removeOutbox(dataset.id || '');
      if (next) transferState = next;
      renderTransfer();
    } else if (action === 'tf-download') {
      const res = await window.airbridge.downloadRemoteFile(dataset.id || '');
      if (res && res.state) transferState = res.state;
      if (res && res.ok) toast('下载完成');
      else toast((res && res.error) || '下载失败');
      renderTransfer();
    } else if (action === 'tf-open') {
      const res = await window.airbridge.openReceivedFile(dataset.path || '');
      if (res && !res.ok) toast(res.error || '无法打开文件');
    } else if (action === 'tf-show') {
      await window.airbridge.showReceivedFile(dataset.path || '');
    } else if (action === 'tf-go-settings') {
      switchView('settings');
    }
  }

  /* ------------------------------ 设置交互 ------------------------------ */

  async function submitFeedback() {
    if (feedbackSending) return;
    const content = feedbackText.trim();
    if (!content) {
      feedbackResult = { ok: false, message: '先写一下想要的功能或问题' };
      renderSettings();
      return;
    }
    feedbackSending = true;
    feedbackResult = null;
    renderSettings();
    const res = await window.airbridge.sendFeedback({ kind: feedbackKind, content, contact: feedbackContact.trim() });
    feedbackSending = false;
    if (res && res.ok) {
      feedbackResult = { ok: true, message: '已发送给作者，感谢反馈' };
      feedbackText = '';
    } else {
      feedbackResult = { ok: false, message: (res && res.error) || '发送失败，请稍后再试或改用邮件发送' };
    }
    renderSettings();
  }

  function openMailto() {
    const subject = feedbackKind === 'app' ? '[AirBridge Desktop] 想请你做一个 App' : '[AirBridge Desktop] 期望功能';
    const version = state ? state.version : '';
    const platform = state ? `${state.platform} ${state.arch || ''}`.trim() : '';
    const body = `${feedbackText.trim() || '（在这里写下你的想法）'}\n\n联系方式：${feedbackContact.trim() || '（未填写）'}\n\n---\nApp 版本：${version}\n运行平台：${platform}`;
    window.airbridge.openExternal(`mailto:${AUTHOR_EMAIL}?subject=${encodeURIComponent(subject)}&body=${encodeURIComponent(body)}`);
  }

  async function handleUpdateAction(action) {
    if (action === 'update-download') {
      updateState = { ...(updateState || {}), phase: 'downloading', downloaded: 0, percent: 0 };
      renderUpdate(updateState);
      const res = await window.airbridge.downloadUpdate();
      if (res && res.state) updateState = res.state;
      if (res && !res.ok && res.error && res.error !== '已取消下载') toast(res.error);
      renderUpdate(updateState);
    } else if (action === 'update-install') {
      const res = await window.airbridge.installUpdate();
      if (res && res.state) updateState = res.state;
      if (res && !res.ok && res.error) toast(res.error);
      renderUpdate(updateState);
    } else if (action === 'update-open-release') {
      const url = (updateState && updateState.htmlUrl) || RELEASES_URL;
      window.airbridge.openExternal(url);
    }
  }

  function bindEvents() {
    els.navItems.forEach((btn) => {
      btn.addEventListener('click', () => switchView(btn.dataset.view));
    });

    els.filters.addEventListener('click', (e) => {
      const chip = e.target.closest('.chip');
      if (!chip) return;
      filter = chip.dataset.filter;
      els.filters.querySelectorAll('.chip').forEach((c) => c.classList.toggle('active', c === chip));
      renderMessages();
    });

    els.searchInput.addEventListener('input', () => {
      query = els.searchInput.value;
      renderMessages();
    });

    els.messageGroups.addEventListener('click', (e) => {
      const copyBtn = e.target.closest('.code-pill');
      if (copyBtn) {
        e.stopPropagation();
        copy(copyBtn.dataset.copy, '验证码已复制');
        return;
      }
      const item = e.target.closest('.msg-item');
      if (item) openDetail(item.dataset.id);
    });

    els.emptyPairBtn.addEventListener('click', () => {
      if (els.emptyPairBtn.dataset.action === 'pair') {
        switchView('pairing');
      } else {
        filter = 'all';
        query = '';
        els.searchInput.value = '';
        els.filters.querySelectorAll('.chip').forEach((c) => c.classList.toggle('active', c.dataset.filter === 'all'));
        renderMessages();
      }
    });

    // 传输页事件委托
    els.transferBody.addEventListener('click', (e) => {
      const trigger = e.target.closest('[data-action]');
      if (!trigger) return;
      e.preventDefault();
      handleTransferAction(trigger.dataset.action, trigger.dataset);
    });
    els.transferBody.addEventListener('input', (e) => {
      const target = e.target;
      if (!target || !target.id) return;
      if (target.id === 'tfAddress') {
        transferAddress = target.value;
      } else if (target.id === 'tfCode') {
        const digits = target.value.replace(/\D/g, '').slice(0, 6);
        transferCode = digits;
        if (target.value !== digits) target.value = digits;
      }
      if (transferError) {
        transferError = '';
        const box = els.transferBody.querySelector('.tf-error-box');
        if (box) box.remove();
      }
    });

    els.resetPairBtn.addEventListener('click', handleResetPair);
    els.settingsResetPair.addEventListener('click', handleResetPair);
    els.clearHistoryBtn.addEventListener('click', handleClearHistory);

    els.switchAutoLaunch.addEventListener('click', async () => {
      const next = await window.airbridge.updateSettings({ autoLaunch: !state.settings.autoLaunch });
      applyState(next, false);
    });
    els.switchNotifications.addEventListener('click', async () => {
      const next = await window.airbridge.updateSettings({ notifications: !state.settings.notifications });
      applyState(next, false);
    });

    els.chooseTransferDirBtn.addEventListener('click', async () => {
      const res = await window.airbridge.chooseTransferDir();
      if (res && res.error) toast(res.error);
      if (res && res.state) applyState(res.state, false);
    });
    els.resetTransferDirBtn.addEventListener('click', async () => {
      const next = await window.airbridge.resetTransferDir();
      applyState(next, false);
      toast('已恢复默认保存位置');
    });
    els.openTransferDirBtn.addEventListener('click', async () => {
      const res = await window.airbridge.openTransferDir();
      if (res && !res.ok) toast(res.error || '无法打开文件夹');
    });

    els.authorCard.addEventListener('click', (e) => {
      const link = e.target.closest('[data-open-url]');
      if (link) {
        window.airbridge.openExternal(link.dataset.openUrl);
      }
    });
    els.feedbackKinds.addEventListener('click', (e) => {
      const chip = e.target.closest('.chip');
      if (!chip) return;
      feedbackKind = chip.dataset.kind === 'app' ? 'app' : 'feature';
      renderSettings();
    });
    els.feedbackText.addEventListener('input', () => {
      feedbackText = els.feedbackText.value.slice(0, 1000);
      els.feedbackCount.textContent = `${feedbackText.length} / 1000`;
      if (feedbackResult && !feedbackResult.ok) {
        feedbackResult = null;
        els.feedbackMsg.hidden = true;
      }
    });
    els.feedbackContact.addEventListener('input', () => {
      feedbackContact = els.feedbackContact.value;
    });
    els.feedbackSendBtn.addEventListener('click', submitFeedback);
    els.feedbackMailBtn.addEventListener('click', openMailto);

    els.openReleasesBtn.addEventListener('click', () => {
      window.airbridge.openExternal(RELEASES_URL);
    });
    els.checkUpdateBtn.addEventListener('click', async () => {
      updateState = { ...(updateState || {}), phase: 'checking' };
      renderUpdate(updateState);
      const res = await window.airbridge.checkUpdate();
      if (res && res.state) updateState = res.state;
      else if (res && res.error) toast(res.error);
      renderUpdate(updateState);
    });
    els.updateDownloadBtn.addEventListener('click', () => handleUpdateAction('update-download'));
    els.updateInstallBtn.addEventListener('click', () => handleUpdateAction('update-install'));
    els.updateCard.addEventListener('click', (e) => {
      const trigger = e.target.closest('[data-action]');
      if (!trigger) return;
      if (trigger.closest('#updateDownloadBtn') && trigger.closest('#updateDownloadBtn').disabled) return;
      e.preventDefault();
      handleUpdateAction(trigger.dataset.action);
    });
    els.updateCancelBtn.addEventListener('click', async () => {
      const next = await window.airbridge.cancelUpdate();
      if (next) updateState = next;
      renderUpdate(updateState);
    });

    els.closeDrawer.addEventListener('click', closeDrawer);
    els.drawerScrim.addEventListener('click', closeDrawer);
    els.copyDetailCode.addEventListener('click', () => {
      if (currentDetail && currentDetail.code) copy(currentDetail.code, '验证码已复制');
    });
    els.copyDetailAll.addEventListener('click', () => {
      if (!currentDetail) return;
      copy(`${currentDetail.title || ''}\n${currentDetail.body || ''}`.trim(), '全文已复制');
    });
    els.replyText.addEventListener('input', () => {
      replyText = els.replyText.value.slice(0, 500);
      if (els.replyText.value !== replyText) els.replyText.value = replyText;
      if (!replyBusy) replyStatus = null;
      renderReplyUi();
    });
    els.replyText.addEventListener('keydown', (e) => {
      if (e.isComposing) return;
      if (e.key === 'Enter' && (e.metaKey || e.ctrlKey)) {
        e.preventDefault();
        sendReply();
      }
    });
    els.replySendBtn.addEventListener('click', sendReply);
    window.addEventListener('keydown', (e) => {
      if (e.key === 'Escape' && !e.isComposing) {
        if (document.activeElement === els.replyText) {
          els.replyText.blur();
        } else {
          closeDrawer();
        }
      }
    });
  }

  async function start() {
    bindEvents();
    await window.quickUI.start({switchView, toast, formatSize, esc});
    const initial = await window.airbridge.getState();
    try {
      transferState = await window.airbridge.getTransferState();
    } catch (_) {}
    try {
      updateState = await window.airbridge.getUpdateState();
    } catch (_) {}
    applyState(initial, true);
    window.airbridge.onState((next) => applyState(next, false));
    window.airbridge.onOpenMessage((id) => {
      switchView('messages');
      openDetail(id);
    });
    window.airbridge.onPaired(() => {
      if (currentView === 'pairing') switchView('messages');
    });
    window.airbridge.onTransfer((next) => {
      transferState = next;
      if (currentView === 'transfer') renderTransfer();
    });
    window.airbridge.onUpdate((next) => {
      updateState = next;
      if (currentView === 'settings') renderUpdate(next);
    });
  }

  start();
})();
