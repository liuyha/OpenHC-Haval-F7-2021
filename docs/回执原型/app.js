'use strict';

// 独立原型。只有外观和设置项保存在浏览器，会话与授权均在内存中模拟。
const root = document.documentElement;
const app = document.querySelector('#app');
const display = document.querySelector('#display');
const resolution = `${display.offsetWidth} × ${display.offsetHeight}`;

// 车机尺寸由 #display 定义。小窗口只缩放整个预览，内部控件的尺寸和位置保持不变。
function fitDisplay() {
  const scale = Math.min(1, window.innerWidth / display.offsetWidth, window.innerHeight / display.offsetHeight);
  root.style.setProperty('--preview-scale', scale);
}

const dialog = document.querySelector('#dialog');
const message = document.querySelector('#message');
const defaults = {
  skin: 'glass', mode: 'light', fps: 0, clarity: '标准', scale: 100,
  full: true, usb: false, keys: true, boot: false, silent: false,
  audio: true, mic: true, gain: 0, delay: 0, codec: 'PCM', split: true,
};
const vehicle = 'Haval F7 2021';
const version = '1.0.0';
// 车机的无线状态与 USB 投屏会话相互独立。原型不读取浏览器所在设备的硬件。
const radioExamples = [
  { name: '蓝牙', status: '已开启', glyph: 'bluetooth' },
  { name: 'Wi-Fi', status: '已连接', glyph: 'wifi-high' },
];
const skins = { glass: '玻璃拟态', soft: '新拟态', flat: '简约' };
const modes = { light: '高亮', dark: '暗黑' };
const categories = {
  display: ['投屏画面', 'monitor'], audio: ['声音设置', 'speaker-high'],
  appearance: ['主题设置', 'palette'],
  usb: ['USB 连接', 'usb'], keys: ['方向盘按键', 'steering-wheel'],
  boot: ['启动', 'power'], logs: ['诊断', 'file-text'], about: ['关于本机', 'info'],
};
const storageKey = 'openhc.prototype.v1';
const validChoices = {
  skin: Object.keys(skins), mode: Object.keys(modes), clarity: ['标准','高','最高'],
  codec: ['PCM','AAC'], scale: [100,85,75,65], fps: [0,30,60],
  delay: [0,50,100,150,200,300],
};
const prefs = { ...defaults };
try {
  const saved = JSON.parse(localStorage.getItem(storageKey));
  for (const key in prefs) {
    const value = saved?.[key];
    if (typeof value !== typeof defaults[key]) continue;
    if (validChoices[key] && !validChoices[key].includes(value)) continue;
    if (key === 'gain' && (!Number.isInteger(value) || value < 0 || value > 24)) continue;
    prefs[key] = value;
  }
} catch { /* 禁用本地存储时仍可在当前页面体验 */ }

let phase = 'idle';
let session = null;
let paired = false;
let vpnAllowed = false;
let page = 'home';
let toastTimer;
const icon = name => `<i class="icon i-${name}" aria-hidden="true"></i>`;
const primary = (action, label, glyph) =>
  `<button class="primary" data-action="${action}">${glyph ? icon(glyph) : ''}${label}</button>`;
const toggle = (key, name, disabled = false) =>
  `<button class="toggle" data-key="${key}" role="switch" aria-label="${name}"
     aria-checked="${prefs[key]}" ${disabled ? 'disabled' : ''}><span></span></button>`;

function toast(text) {
  clearTimeout(toastTimer);
  message.textContent = text;
  toastTimer = setTimeout(() => message.textContent = '', 2600);
}

const dateFormat = new Intl.DateTimeFormat('zh-CN', { year: 'numeric', month: 'long', day: 'numeric' });
const weekdayFormat = new Intl.DateTimeFormat('zh-CN', { weekday: 'long' });
const clockFormat = new Intl.DateTimeFormat('zh-CN', { hour: '2-digit', minute: '2-digit', hourCycle: 'h23' });

function updateClock() {
  const clock = app.querySelector('time');
  if (!clock) return;
  const now = new Date();
  const stamp = now.toISOString().slice(0, 16) + 'Z';
  if (clock.dateTime === stamp) return;
  clock.dateTime = stamp;
  clock.innerHTML = `<span>${dateFormat.format(now)}　${weekdayFormat.format(now)}</span>
    <strong>${clockFormat.format(now)}</strong>`;
}

function statusBar() {
  return `<div class="status-bar">
    ${radioExamples.map(({name, status, glyph}) => {
      const label = name + status + '（示例）';
      return `<span role="img" aria-label="${label}" title="${label}">${icon(glyph)}</span>`;
    }).join('')}
    <time></time>
  </div>`;
}

function header(settings = false) {
  const back = `<button class="back" data-action="back">${icon('arrow-left')}返回</button><h1>设置</h1>`;
  const brand = `<span class="mark">${icon('devices')}</span>
    <div class="brand">OpenHC <span class="separator">｜</span> <span class="vehicle">${vehicle}</span></div>`;
  return `<header><div class="identity">${settings ? back : brand}</div>${statusBar()}</header>`;
}

// 卡片在各阶段保留固定的状态、标题、提示和操作位置。
function connectionCard() {
  const steps = {
    idle: ['未连接', 'HiCar 有线投屏', '解锁手机并关闭 USB 调试，用数据线连接车机。', '开始有线连接', 'plugs-connected'],
    waiting: ['等待插线', '连接手机', '请将已解锁的手机接入车机的 USB 数据口。', '模拟插入手机', 'usb'],
    confirm: ['等待确认', '请在手机上点「连接」', '手机切换为 USB 网卡后，车机可能再次请求授权。', '模拟手机确认', 'device-mobile'],
    pin: ['首次配对', '输入连接码', '请在手机上输入以下六位连接码。', '模拟配对完成', 'check-circle'],
    connected: ['投屏中', 'HUAWEI Mate 60', session && `${resolution}　·　${session.fps || 60} fps　·　USB 有线连接`, '回到投屏画面', 'monitor-play'],
    denied: ['需要授权', '未获得 VPN 授权', '有线投屏需要通过虚拟网卡连接手机。', '去授权', 'shield-check'],
    replug: ['连接中断', '请拔线后重插', '未允许 USB 访问。拔下数据线，等 5 秒再插回。', '立即重试', 'arrow-clockwise'],
  };
  const [status, title, hint, action, glyph] = steps[phase];
  const code = phase === 'pin' ? `<div class="pin-code" aria-label="示例连接码 682419">
    ${[...'682419'].map(n => `<b>${n}</b>`).join('')}</div>` : '';
  const help = `<button class="help" data-action="help">${icon('question')}连接帮助</button>`;
  const stop = `<button class="secondary" data-action="stop">${phase === 'connected' ? '断开连接' : '停止'}</button>`;
  return `<section class="hero surface ${phase}" aria-label="有线投屏">
    <div class="hero-copy">
      <div class="status">${status}</div>
      <h1>${title}</h1>
      <p>${hint}</p>${code}
      <div class="actions">${primary('next', action, glyph)}${phase === 'idle' ? help : stop}</div>
    </div>
  </section>`;
}

function shortcut(category, summary) {
  const [title, glyph] = categories[category];
  return `<article class="shortcut surface ${category}">
    <button class="open-card" data-page="${category}">
      <span class="glyph">${icon(glyph)}</span>
      ${icon('caret-right')}
      <strong>${title}</strong>
      <span class="summary">${summary}</span>
    </button>
  </article>`;
}

function home() {
  return `<main class="shell home">
    ${header()}
    ${connectionCard()}
    <section class="shortcuts">
      <div class="section-heading">
        <h2>快捷设置</h2>
        <button data-page="display">${icon('gear-six')}全部设置${icon('caret-right')}</button>
      </div>
      <div class="cards">
        ${shortcut('display', resolution + ' · ' + (prefs.fps ? prefs.fps + ' fps' : '自动帧率'))}
        ${shortcut('audio', prefs.audio ? '车机播放 · ' + prefs.codec : '手机播放')}
        ${shortcut('appearance', skins[prefs.skin] + ' · ' + modes[prefs.mode] + '模式')}
        ${shortcut('about', 'OpenHC V ' + version)}
      </div>
    </section>
  </main>`;
}

function row(title, hint, control) {
  return `<div class="row"><div><h3>${title}</h3><p>${hint}</p></div>${control}</div>`;
}

function options(key, label, choices) {
  return `<div class="options" role="group" aria-label="${label}">
    ${choices.map(([value, text, glyph]) => `<button data-key="${key}" data-value="${value}"
      aria-pressed="${prefs[key] === value}">${glyph ? icon(glyph) : ''}${text}</button>`).join('')}
  </div>`;
}

function styleSamples() {
  return `<div class="samples" role="group" aria-label="卡片风格">
    ${Object.entries(skins).map(([key, name]) =>
      `<button data-key="skin" data-value="${key}" aria-pressed="${prefs.skin === key}">
        <span class="sample" data-skin="${key}" data-mode="${prefs.mode}" aria-hidden="true">
          <span class="sample-card surface">
            <span class="glyph">${icon('monitor')}</span>
            <span>投屏画面<small>${resolution}</small></span>
          </span>
        </span>
        <span class="sample-label">${name}${prefs.skin === key ? icon('check-circle') : ''}</span>
      </button>`).join('')}
  </div>`;
}

function aboutDevice() {
  const facts = [
    ['屏幕分辨率', resolution],
    ['投屏方式', 'HiCar · USB 有线'],
    ['投屏状态', phase === 'connected' ? '投屏中' : '未投屏'],
    ['系统版本', 'Android 10'],
    ...radioExamples.map(({name, status}) => [name, status]),
  ];
  return `<div class="device-banner">
      <h3>${vehicle}</h3>
      <p>OpenHC V ${version} · 构建号 10000</p>
      <p>Fork 自 GGBondLab/OpenHC 的 0.3.0 版本</p>
    </div>
    <dl class="device-facts">
      ${facts.map(([label, value]) => `<div><dt>${label}</dt><dd>${value}</dd></div>`).join('')}
    </dl>`;
}

function settingsContent() {
  const switchRow = (key, label, hint, disabled) => row(label, hint, toggle(key, label, disabled));
  const choiceRow = (key, label, hint, choices) => row(label, hint, options(key, label, choices));
  switch (page) {
    case 'display':
      return row('屏幕分辨率', '固定为车机原生尺寸', `<strong>${resolution}</strong>`) +
        choiceRow('fps', '帧率', '自动跟随车机屏幕刷新率', [[0,'自动'],[30,'30 fps'],[60,'60 fps']]) +
        choiceRow('clarity', '清晰度', '清晰度越高，手机越容易发热', [['标准','标准'],['高','高 · 12 Mbps'],['最高','最高 · 15 Mbps']]) +
        choiceRow('scale', '界面大小', '调整投屏文字和图标大小', [100,85,75,65].map(n => [n, n === 100 ? '标准' : n + '%'])) +
        switchRow('full', '全屏显示', '关闭后为车机底部导航栏留出空间');
    case 'audio':
      return switchRow('audio', '车机播放', '通过车机播放手机音乐、通话和导航播报') +
        switchRow('mic', '车机麦克风', '通话和语音助手使用车机麦克风，需要录音权限') +
        (prefs.audio ? choiceRow('delay', '声音延后', '声音比画面早时调高（毫秒）', [0,50,100,150,200,300].map(n => [n,n || '最低'])) +
        row('导航增益', '只提高导航播报音量', `<label class="gain"><input type="range" aria-label="导航增益" min="0" max="24" value="${prefs.gain}" data-key="gain">
          <output>+${prefs.gain} dB</output></label>`) +
        choiceRow('codec', '音频编码', '使用 PCM 没有声音时可尝试 AAC', [['PCM','PCM'],['AAC','AAC']]) +
        switchRow('split', '多声道分流', '将导航与音乐分开播放') : '');
    case 'usb':
      return switchRow('usb', '插线时不再弹窗', '插入手机后自动打开 OpenHC 并尝试连接') +
        note('首次连接时，在车机的 USB 授权弹窗中勾选「默认使用」。手机切换为 USB 网卡后，可能需要再勾选一次。') +
        `<button class="text-button" data-action="help">${icon('question')}连接帮助</button>`;
    case 'keys':
      return switchRow('keys', '方向盘按键控制手机音乐', '支持播放、暂停、上一首和下一首') +
        note('关闭后，按键继续执行车机原本的操作。不同车机的按键映射可能不同。');
    case 'boot':
      return switchRow('boot', '开机自动打开 OpenHC', '车机启动后等待插线') +
        switchRow('silent', '开机静默连接', prefs.boot ? '在后台等待，连上手机后再显示画面' : '请先开启「开机自动打开 OpenHC」', !prefs.boot) +
        note('部分车机需在系统中允许自启动和悬浮窗权限。首次使用静默连接前，请先完成一次有线连接授权。');
    case 'appearance':
      return `<div class="row style-row"><h3>卡片风格</h3>${styleSamples()}</div>` +
        choiceRow('mode', '明暗模式', '切换明暗时保留当前卡片风格', [['light',modes.light,'sun'],['dark',modes.dark,'moon']]);
    case 'about':
      return aboutDevice();
    case 'logs':
      return row('导出诊断日志', '原型仅导出本次演示的状态和设置', `<button class="secondary" data-action="export">${icon('download-simple')}导出</button>`) +
        note('这是离线交互原型，配对码、授权和投屏画面均为演示数据。');
  }
}

function note(text) {
  return `<p class="notice">${icon('info')}${text}</p>`;
}

const settingsHints = {
  appearance: '更改立即生效', usb: '更改立即生效', boot: '下次启动生效',
  about: '系统版本、蓝牙和 Wi-Fi 状态为示例', logs: '',
};

function settings() {
  const hint = settingsHints[page] ?? '下次连接生效';
  return `<main class="shell settings">
    ${header(true)}
    <div class="settings-body">
      <nav class="surface" aria-label="设置分类">
        ${Object.entries(categories).map(([key, [label, glyph]]) =>
          `<button data-page="${key}" aria-current="${page === key ? 'page' : 'false'}">${icon(glyph)}${label}</button>`).join('')}
      </nav>
      <section class="details surface">
        <div class="details-title"><h2>${categories[page][0]}</h2><span>${hint}</span></div>
        <div class="rows">${settingsContent()}</div>
      </section>
    </div>
  </main>`;
}

// 投屏由手机提供，此处只示意触控区域和保持会话的返回操作。
function projection() {
  return `<main class="screen ${session.full ? '' : 'inset'}" style="--ui-scale:${session.scale / 100}">
    <div class="map" aria-hidden="true"></div>
    <button class="back surface" data-action="back">${icon('arrow-left')}返回首页</button>
    <div class="directions">${icon('arrow-bend-up-right')}<div><strong>300 米</strong><p>右转进入滨河路</p></div></div>
    <div class="trip surface"><strong>12 分钟</strong><span>6.2 公里</span></div>
    <div class="demo">HiCar 投屏示意</div>
  </main>`;
}

function showDialog(title, content, footer) {
  dialog.innerHTML = `<div class="dialog-heading"><h2 id="dialog-title">${title}</h2>
      <button data-action="close" aria-label="关闭">${icon('x')}</button></div>
    ${content}<div class="dialog-actions">${footer}</div>`;
  dialog.showModal();
}

function help() {
  showDialog('连接帮助', `<ol>
    <li><b>准备手机和数据线</b><p>解锁支持 HiCar 的华为或荣耀手机，关闭 USB 调试。请使用能传输数据的 USB 线。</p></li>
    <li><b>连接车机</b><p>点「开始有线连接」，允许 VPN 授权。接入车机 USB 数据口后，按提示允许访问手机和 USB 网卡。</p></li>
    <li><b>确认配对</b><p>在手机上点「连接」，输入车机上的六位连接码。配对成功后可免码回连。</p></li>
    </ol>${note('只充电或连接失败时，拔线等 5 秒再插回。请在停车时设置和测试。')}`,
    primary('close', '知道了'));
}

function permission(kind) {
  const vpn = kind === 'vpn';
  const hint = vpn ? 'OpenHC 需要建立应用专用的虚拟网卡，通过 USB 与手机通信。' :
    '允许 OpenHC 访问已接入的手机。手机切换为 USB 网卡后，系统可能再次请求授权。';
  const remember = prefs.usb && !vpn ? '<label class="remember"><input type="checkbox" id="remember" checked>默认使用 OpenHC</label>' : '';
  showDialog(vpn ? '允许 VPN 连接？' : '允许 USB 访问？',
    `<p>${hint}</p>${remember}${note('此处仅模拟车机授权，不会更改系统设置。')}`,
    `<button class="secondary" data-action="deny-${kind}">拒绝</button>${primary('allow-' + kind, '允许')}`);
}

function render(preserve = false) {
  const rowsTop = preserve ? document.querySelector('.rows')?.scrollTop : 0;
  const active = document.activeElement;
  const focusIndex = preserve ? [...app.querySelectorAll('button,input')].indexOf(active) : -1;
  root.dataset.skin = prefs.skin;
  root.dataset.mode = prefs.mode;
  app.innerHTML = page === 'home' ? home() : page === 'projection' ? projection() : settings();
  updateClock();
  if (categories[page]) {
    document.querySelector('.rows').scrollTop = rowsTop || 0;
  }
  if (focusIndex >= 0) app.querySelectorAll('button,input')[focusIndex]?.focus({preventScroll:true});
}

function route() {
  if (dialog.open) dialog.close();
  const target = location.hash.slice(1);
  if (Object.hasOwn(categories, target)) page = target;
  else if (target === 'projection' && phase === 'connected') page = 'projection';
  else {
    page = 'home';
    if (target) history.replaceState(null, '', location.href.split('#')[0]);
  }
  render();
  window.scrollTo(0, 0);
}

function openPage(target) {
  if (page === 'home') history.pushState({fromHome: true}, '', '#' + target);
  else history.replaceState(history.state, '', '#' + target);
  route();
  app.querySelector('[aria-current="page"], .screen .back')?.focus({preventScroll:true});
}

function back() {
  if (history.state?.fromHome) history.back();
  else {
    history.replaceState(null, '', location.href.split('#')[0]);
    route();
  }
}

function changeSetting(key, value) {
  const previous = prefs[key];
  if (typeof previous === 'boolean') prefs[key] = !previous;
  else prefs[key] = typeof previous === 'number' ? Number(value) : value;
  if (key === 'boot' && !prefs.boot) prefs.silent = false;
  try { localStorage.setItem(storageKey, JSON.stringify(prefs)); } catch { /* 内存模式 */ }
  if (key === 'gain') return;
  render(true);
  if (key === 'usb' && prefs.usb) toast('首次授权时请勾选「默认使用」');
  if (session && !['skin','mode','boot','silent','usb'].includes(key) && session[key] !== prefs[key]) {
    toast('已保存，下次连接生效');
  }
}

function setPhase(next) {
  phase = next;
  if (phase === 'idle') session = null;
  render();
  app.querySelector('[data-action="next"]')?.focus({preventScroll:true});
}

let usbAllowed = false;
function startProjection() {
  paired = true;
  phase = 'connected';
  openPage('projection');
}

function nextStep() {
  switch (phase) {
    case 'idle':
    case 'denied':
      if (!vpnAllowed) return permission('vpn');
      session = { ...prefs };
      return setPhase('waiting');
    case 'replug':
      return setPhase('waiting');
    case 'waiting':
      if (prefs.usb && usbAllowed && paired) return startProjection();
      return permission('usb');
    case 'confirm': return setPhase('pin');
    case 'pin':
    case 'connected': return startProjection();
  }
}

function exportDemo() {
  const data = { demo: true, version, resolution, phase, preferences: prefs };
  const file = new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' });
  const link = document.createElement('a');
  link.href = URL.createObjectURL(file);
  link.download = 'OpenHC-demo.json';
  link.click();
  setTimeout(() => URL.revokeObjectURL(link.href), 1500);
}

document.addEventListener('click', event => {
  const target = event.target.closest('button');
  if (!target) return;
  const {action, page: targetPage, key, value} = target.dataset;
  if (targetPage) return openPage(targetPage);
  if (key) return changeSetting(key, value);
  if (dialog.open) dialog.close();
  switch (action) {
    case 'help': return help();
    case 'next': return nextStep();
    case 'back': return back();
    case 'stop': return setPhase('idle');
    case 'deny-vpn': return setPhase('denied');
    case 'allow-vpn':
      vpnAllowed = true;
      return nextStep();
    case 'deny-usb': return setPhase('replug');
    case 'allow-usb':
      usbAllowed = !!dialog.querySelector('#remember')?.checked;
      return paired ? startProjection() : setPhase('confirm');
    case 'export': return exportDemo();
  }
});

app.addEventListener('input', event => {
  if (event.target.dataset.key !== 'gain') return;
  changeSetting('gain', event.target.value);
  event.target.nextElementSibling.textContent = '+' + prefs.gain + ' dB';
});

document.addEventListener('keydown', event => {
  if (event.key === 'Escape' && !dialog.open && page !== 'home') back();
});
window.addEventListener('popstate', route);
window.addEventListener('resize', fitDisplay);
fitDisplay();
setInterval(updateClock, 1000);
route();
