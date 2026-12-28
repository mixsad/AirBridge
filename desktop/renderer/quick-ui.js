(() => {
  const $ = id => document.getElementById(id);
  const api = window.airbridge;
  let state, nav, toast, size, esc, forgetUntil = 0, timer;
  let relay = 'unpaired', receiptTimer;
  const icons = id => '<svg class="icon"><use href="#i-'+id+'"/></svg>';
  const labels = {saved:'已保存至手机', received:'已收到', failed:'传输失败', timeout:'未送达 · 请重新拖入',
    changed:'源文件已变动', waiting:'等待手机连接', sending:'正在发送', receiving:'正在接收', saving:'等待手机保存'};
  function action(name, id) {
    api.quick(name, id).then(result => {
      if (result?.error) toast(result.error);
      if (result?.skipped) toast('已跳过文件夹或不可用的文件');
    }).catch(() => toast('无法完成操作，请重试'));
  }
  function mode(quick) {
    $('quickBody').hidden = !quick;
    $('transferBody').hidden = quick;
    $('quickTab').setAttribute('aria-pressed',quick);
    $('legacyTab').setAttribute('aria-pressed',!quick);
    $('transferMode').classList.toggle('legacy',!quick);
    $('quickBody').parentNode.scrollTop = 0;
    if (!quick) leave();
  }
  function leave() {
    if (state?.expires) action('close');
    forgetUntil = 0;
  }
  function openQuick() {
    nav('transfer');
    mode(true);
  }
  function caption() {
    const {phone, online, active} = state;
    const moving = active?.status === 'sending' || active?.status === 'receiving';
    const percent = active?.size > 0 ? Math.min(100,Math.floor(active.done * 100 / active.size)) : null;
    const speed = moving && active.speed ? ' · ' + size(active.speed) + '/s' : '';
    const listening = relay === 'connected';
    const title = $('signalTitle');
    if (active) {
      title.textContent = labels[active.status] + (moving && percent !== null ? '  ' + percent + '%' : '');
      $('signalInfo').textContent = active.name + speed;
    } else if (relay !== 'unpaired') {
      title.textContent = listening ? (receiptTimer ? '已收到转发消息' : '正在监听转发消息')
        : relay === 'connecting' ? '正在连接消息服务' : '监听中断，正在重连';
      $('signalInfo').textContent = !phone ? '拖入文件，即刻快投'
        : online ? '拖入文件，发送至 ' + phone : '主力机离线 · 等待同一局域网';
    } else {
      title.textContent = phone ? '拖入文件，发送至 ' + phone : '拖入文件，即刻快投';
      $('signalInfo').textContent = !phone ? '绑定主力机后，在任意页面拖放'
        : online ? '主力机已连接 · 点按也可选择文件' : '主力机离线 · 等待同一局域网';
    }
    return {percent, speed};
  }
  function connection(status) {
    if (status === relay) return;
    relay = status;
    clearTimeout(receiptTimer);
    receiptTimer = null;
    window.signal.listen(status);
    caption();
  }
  function received() {
    if (relay !== 'connected' || document.hidden) return;
    window.signal.receive();
    clearTimeout(receiptTimer);
    receiptTimer = setTimeout(() => { receiptTimer = null; caption(); }, 1800);
    caption();
  }
  function render(next) {
    const done = state && next.history[0]?.id !== state.history[0]?.id ? next.history[0] : null;
    state = next;
    const {phone, online, active, history, pending, qr, error} = state;
    const ok = done && ['saved','received'].includes(done.status);
    window.signal.transfer(active, ok);
    if (done) toast(labels[done.status] + ' · ' + done.name);
    const {percent, speed} = caption();
    const body = $('quickBody');
    if (!phone) {
      body.innerHTML = `<div class="onboard">
        ${qr ? '<img class="quick-qr" src="'+qr+'" alt="主力机快投配对码">' :
          '<div class="duet">'+icons('laptop')+'<span><i></i><i></i><i></i></span>'+icons('phone-small')+'</div>'}
        <h2>${qr ? '用主力机扫码' : '绑定你的主力机'}</h2>
        <p>${esc(error) || (qr ? '打开安卓端「传输」→「扫码绑定电脑」' : '首次扫码绑定，之后拖入文件即可发送。')}</p>
        ${qr ? '<button data-quick="pair" class="btn btn-ghost">'+icons('refresh')+'刷新二维码 <span id="ttl"></span></button>' :
          '<button class="btn btn-primary" data-quick="pair">'+icons('qr')+'显示二维码</button>'}
        <small>${icons('lock')}文件仅通过局域网加密传输</small></div>`;
      countdown();
      return;
    }
    const armed = Date.now() < forgetUntil;
    const rows = history.map(file => `<div class="arrival">
      ${icons(file.incoming?'download':'upload')}<div><strong>${esc(file.name)}</strong>
      <small>${labels[file.status]} · ${size(file.size)}</small></div>
      ${file.status==='received'?'<button class="icon-btn" title="在文件夹显示" data-quick="reveal" data-id="'+file.id+'">'+icons('folder')+'</button>':''}</div>`).join('');
    body.innerHTML = `<div class="device">
      ${icons('phone-small')}<div><strong>${esc(phone)}</strong><small class="${online?'online':''}">${online?'已连接':esc(error)||'等待连接'}</small></div>
      <button class="btn btn-ghost small" data-quick="forget">${armed?'确认解除':'解除绑定'}</button></div>
      ${active ? `<div class="sending"><strong>${esc(active.name)}</strong>
        <progress max="100" ${percent !== null ? 'value="'+percent+'"' : ''}></progress>
        <small>${labels[active.status]} · ${size(active.done)}${active.size>=0?' / '+size(active.size):''}${speed}</small></div>` : ''}
      <div class="quick-actions"><button class="btn btn-primary" data-quick="choose">${icons('upload')}选择文件</button>
        ${pending?'<button class="btn btn-secondary" data-quick="cancel">取消发送 ('+pending+')</button>':''}</div>
      <p class="quick-hint">${online?'文件自动保存至手机，重名文件会保留两份。':'请在手机上开启快投。离线时，拖入的文件会等待 60 秒。'}</p>
      ${rows?'<h3>本次传输</h3>'+rows:''}`;
  }
  function countdown() {
    if ($('ttl')) $('ttl').textContent = ' · '+Math.max(0,Math.ceil((state.expires-Date.now())/1000))+'s';
  }
  function drag(on) {
    document.body.classList.toggle('dragging', on);
    window.signal.drag(on);
  }
  async function start(helpers) {
    ({switchView: nav, toast, formatSize:size, esc} = helpers);
    $('appearance').onclick = () => api.updateSettings({appearance: matchMedia('(prefers-color-scheme: dark)').matches?'light':'dark'});
    $('quickTab').onclick = () => mode(true);
    $('legacyTab').onclick = () => mode(false);
    $('dropTarget').onclick = () => {
      if (state.phone) action('choose');
      else { openQuick(); if (!state.qr) action('pair'); }
    };
    $('quickBody').onclick = e => {
      const el = e.target.closest('[data-quick]');
      if (!el) return;
      if (el.dataset.quick === 'forget' && Date.now() >= forgetUntil) {
        forgetUntil = Date.now()+3800;
        render(state);
        setTimeout(() => render(state), 3900);
        return;
      }
      action(el.dataset.quick, el.dataset.id);
      forgetUntil = 0;
    };
    document.addEventListener('dragover', e => {
      e.preventDefault();
      if (!e.dataTransfer.types.includes('Files')) return;
      e.dataTransfer.dropEffect = 'copy';
      drag(true);
      clearTimeout(timer);
      timer = setTimeout(() => drag(false), 550);
    });
    window.addEventListener('dragleave', e => { if (!e.relatedTarget) drag(false); });
    window.addEventListener('drop',e => {e.preventDefault(); drag(false);});
    window.addEventListener('quick-drop',e => {
      openQuick();
      if (e.detail?.error) toast(e.detail.error);
      if (e.detail?.skipped) toast('已跳过文件夹或不可用的文件');
      if (!state.phone && !state.qr) action('pair');
    });
    setInterval(countdown,1000);
    render(await api.quickState());
    api.onQuick(render);
    api.onReceived(received);
  }
  window.quickUI = {start, leave, connection};
})();
