'use strict';
const P = window.hw.present;
const KIND = { assignment: '作业', quiz: '测验', exam: '考试' };
const BUCKETS = ['已过期', '今天', '本周', '之后'];
const RED_FULL = 72 * 3600;

let state = null;
let view = 'widget';

const $ = id => document.getElementById(id);
const el = (tag, cls, text) => {
  const node = document.createElement(tag);
  if (cls) node.className = cls;
  if (text !== undefined) node.textContent = text;
  return node;
};
const nowS = () => Math.floor(Date.now() / 1000);
const hhmm = s => new Date(s * 1000).toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit', hour12: false });
const mmdd = s => new Date(s * 1000).toLocaleString('zh-CN', { month: 'numeric', day: 'numeric', hour: '2-digit', minute: '2-digit', hour12: false });
const pending = i => i.status !== 'submitted';

function dot(item) {
  if (item.status === 'submitted') return el('span', 'dot done', '✓');
  if (item.status === 'unknown') return el('span', 'dot unknown', '?');
  return el('span', item.kind === 'exam' ? 'dot exam' : 'dot');
}

function row(item, now) {
  const r = el('div', 'row' + (pending(item) ? '' : ' done'));
  r.title = item.url;
  r.addEventListener('click', () => window.hw.openUrl(item.url));
  r.append(dot(item));
  const body = el('div', 'body');
  body.append(el('div', 'name', item.title));
  const status = item.status === 'submitted' ? '已交' : item.status === 'unknown' ? '状态未知' : '';
  body.append(el('div', 'meta', [item.course, KIND[item.kind] || '作业', status].filter(Boolean).join(' · ')));
  r.append(body);
  const level = P.urgency(item, now);
  const time = el('div', 'time ' + level, item.dueAt ? P.formatRemaining(item.dueAt, now) : '无截止时间');
  if (level === 'red' && item.dueAt > now) {
    const bar = el('div', 'bar');
    const fill = el('span');
    fill.style.width = Math.round(Math.max(0, Math.min(1, 1 - (item.dueAt - now) / RED_FULL)) * 100) + '%';
    bar.append(fill);
    time.append(bar);
  }
  r.append(time);
  return r;
}

function renderWidget(main, items, now) {
  const dated = P.sortItems(items.filter(i => i.dueAt));
  if (!dated.length) { main.append(el('div', 'empty', '没有要交的作业')); return; }
  const tz = -new Date().getTimezoneOffset();
  for (const name of BUCKETS) {
    const inBucket = dated.filter(i => P.bucket(i.dueAt, now, tz) === name);
    if (!inBucket.length) continue;
    main.append(el('div', 'group', name));
    for (const item of inBucket) main.append(row(item, now));
  }
}

function renderCourses(main, items, now) {
  const groups = P.groupByCourse(items);
  if (!groups.length) { main.append(el('div', 'empty', '没有要交的作业')); return; }
  for (const g of groups) {
    const box = el('section', 'course');
    const left = g.items.filter(pending).length;
    box.append(el('h2', '', `${g.course} ${g.courseName || ''}`.trim()));
    box.append(el('div', 'meta', left ? `${left} 项未交` : '都交了'));
    for (const item of g.items) box.append(row(item, now));
    main.append(box);
  }
}

function renderSettings(main) {
  const s = state.settings;
  const wrap = el('div', 'settings');
  wrap.append(el('label', '', 'Moodle 令牌'));
  const token = el('input');
  token.type = 'password';
  token.placeholder = state.state === 'no_token' ? '粘贴令牌' : '已保存，粘贴新令牌可替换';
  wrap.append(token);
  wrap.append(el('div', 'help', '在 buelearning.hkbu.edu.hk 点右上角头像 → 偏好设置 → 安全密钥，复制 “Moodle mobile web service” 那一行的密钥。令牌只加密保存在这台电脑上。'));
  const save = el('button', 'primary', '保存并刷新');
  save.addEventListener('click', async () => {
    if (!token.value.trim()) { token.focus(); return; }
    save.textContent = '正在连接…';
    apply(await window.hw.setToken(token.value));
    token.value = '';
    if (state.state === 'ok') { view = 'widget'; render(); }
  });
  wrap.append(save);

  wrap.append(el('label', '', '考试关键词'));
  const kw = el('input');
  kw.type = 'text';
  kw.value = s.keywords.join(', ');
  wrap.append(kw);
  wrap.append(el('div', 'help', '名称里含这些词的作业或测验会标成考试（紫圈），用逗号分隔。'));

  const boot = el('label', 'check');
  const bootBox = el('input');
  bootBox.type = 'checkbox';
  bootBox.checked = !!s.openAtLogin;
  boot.append(bootBox, document.createTextNode('开机自动启动'));
  wrap.append(boot);

  const saveOther = el('button', 'secondary', '保存设置');
  saveOther.addEventListener('click', async () => {
    apply(await window.hw.saveSettings({ keywords: kw.value.split(/[,，]/), openAtLogin: bootBox.checked }));
    saveOther.textContent = '已保存';
  });
  wrap.append(saveOther);

  const log = state.tokenLog;
  wrap.append(el('label', '', '令牌记录'));
  const lines = el('div', 'log');
  lines.append(el('div', '', '首次使用：' + (log.setAt ? mmdd(log.setAt) : '—')));
  lines.append(el('div', '', '最近成功：' + (log.lastOkAt ? mmdd(log.lastOkAt) : '—')));
  lines.append(el('div', '', '失效时间：' + (log.invalidAt ? mmdd(log.invalidAt) : '未失效')));
  wrap.append(lines);

  if (state.state !== 'no_token') {
    const back = el('button', 'secondary', '返回');
    back.addEventListener('click', () => { view = 'widget'; render(); });
    wrap.append(back);
  }
  main.append(wrap);
}

function renderBanner() {
  const b = $('banner');
  b.className = '';
  b.onclick = null;
  if (state.state === 'stale') {
    b.textContent = state.staleSince ? `连不上 Moodle，显示的是 ${hhmm(state.staleSince)} 的旧数据` : '连不上 Moodle，稍后会自动重试';
  } else if (state.state === 'token_invalid') {
    b.textContent = '令牌失效，请重新粘贴';
    b.className = 'link';
    b.onclick = () => { view = 'settings'; render(); };
  } else {
    b.hidden = true;
    return;
  }
  b.hidden = false;
}

function render(rebuildSettings = true) {
  if (!state) return;
  const now = nowS();
  const items = (state.snapshot && state.snapshot.items) || [];
  const left = items.filter(pending).length;
  if (state.state === 'no_token') view = 'settings';
  $('title').textContent = view === 'settings' ? '设置' : view === 'courses' ? `按科目 · ${left} 项未交` : `还剩 ${left} 项未交`;
  $('updated').textContent = state.snapshot ? '更新于 ' + hhmm(state.snapshot.fetchedAt) : '';
  $('btn-pin').classList.toggle('on', !!state.settings.alwaysOnTop);
  renderBanner();
  if (view === 'settings' && !rebuildSettings) return;
  const main = $('view');
  main.replaceChildren();
  if (view === 'settings') renderSettings(main);
  else if (view === 'courses') renderCourses(main, items, now);
  else renderWidget(main, items, now);
}

function leaveSetupIfReady(next) {
  if (view === 'settings' && state && state.state === 'no_token' && next.state !== 'no_token') view = 'widget';
}
function apply(next) { leaveSetupIfReady(next); state = next; render(); }

$('title').addEventListener('click', () => {
  if (view === 'settings') return;
  view = view === 'widget' ? 'courses' : 'widget';
  render();
});
$('btn-refresh').addEventListener('click', async () => apply(await window.hw.refresh()));
$('btn-pin').addEventListener('click', async () => apply(await window.hw.saveSettings({ alwaysOnTop: !state.settings.alwaysOnTop })));
$('btn-settings').addEventListener('click', () => { view = view === 'settings' ? 'widget' : 'settings'; render(); });
$('btn-hide').addEventListener('click', () => window.hw.hide());
window.hw.onState(next => { const wasSetup = view === 'settings' && state && state.state === 'no_token'; leaveSetupIfReady(next); state = next; render(!wasSetup ? false : true); });
window.hw.getState().then(apply);
setInterval(() => render(false), 60 * 1000);
