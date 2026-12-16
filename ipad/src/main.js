'use strict';
// Entry point inside Scriptable. In a widget: refresh and draw. In the app: paste / refresh / clear the token.
const { createClient } = require('../../core/src/moodle.js');
const { collect } = require('../../core/src/collect.js');
const { widgetModel, SITE } = require('./model.js');
const { createStore, refresh } = require('./refresh.js');
const { render } = require('./render.js');

const encode = form => Object.entries(form).map(([k, v]) => `${encodeURIComponent(k)}=${encodeURIComponent(v)}`).join('&');

async function run(env) {
  const { config, Script, Keychain, FileManager, Request, Alert, W, keywords, sleep } = env;
  const nowSec = () => Math.floor(Date.now() / 1000);

  const fm = FileManager.local();
  const dir = fm.joinPath(fm.documentsDirectory(), 'homework-widget');
  if (!fm.fileExists(dir)) fm.createDirectory(dir, true);
  const files = {
    read: name => { const p = fm.joinPath(dir, name); return fm.fileExists(p) ? fm.readString(p) : null; },
    write: (name, text) => fm.writeString(fm.joinPath(dir, name), text),
  };
  const store = createStore({ keychain: Keychain, files });

  async function post(url, form) {
    const req = new Request(url);
    req.method = 'POST';
    req.headers = { 'Content-Type': 'application/x-www-form-urlencoded' };
    req.body = encode(form);
    req.timeoutInterval = 15;
    const json = await req.loadJSON();
    const status = req.response && req.response.statusCode;
    if (status && (status < 200 || status >= 300)) throw new Error(`http_${status}`);
    return json;
  }

  const collectFn = token => collect(
    createClient({ siteUrl: SITE, token, post, sleep, now: () => Date.now() }),
    { siteUrl: SITE, now: nowSec(), keywords },
  );
  const tz = -new Date().getTimezoneOffset();

  async function draw(family) {
    const result = await refresh({ store, collectFn, now: nowSec });
    const model = widgetModel({ hasToken: !!store.getToken(), state: { state: result.state }, snapshot: result.snapshot, now: nowSec(), tzOffsetMinutes: tz });
    const widget = render(model, family, W);
    widget.refreshAfterDate = new Date(Date.now() + 30 * 60 * 1000);
    return { widget, result };
  }

  async function askToken() {
    const a = new Alert();
    a.title = '粘贴 Moodle 令牌';
    a.message = '电脑上打开 Moodle → 右上角头像 → 偏好设置 → 安全密钥，复制 "Moodle mobile web service" 那一行。';
    a.addSecureTextField('令牌', '');
    a.addAction('保存');
    a.addCancelAction('取消');
    if (await a.presentAlert() !== 0) return false;
    const token = a.textFieldValue(0);
    if (!String(token || '').trim()) return false;
    store.setToken(token, nowSec());
    return true;
  }

  if (config.runsInWidget) {
    const { widget } = await draw(config.widgetFamily);
    Script.setWidget(widget);
    Script.complete();
    return;
  }

  // In the Scriptable app.
  if (!store.getToken() && !(await askToken())) { Script.complete(); return; }
  for (;;) {
    const log = store.tokenLog();
    const fmt = t => (t ? new Date(t * 1000).toLocaleString() : '—');
    const menu = new Alert();
    menu.title = '作业小组件';
    menu.message = `令牌：已保存\n开始使用 ${fmt(log.setAt)}\n最近成功 ${fmt(log.lastOkAt)}\n失效 ${log.invalidAt ? fmt(log.invalidAt) : '未失效'}`;
    menu.addAction('立即刷新并预览');
    menu.addAction('重新粘贴令牌');
    menu.addDestructiveAction('清除令牌');
    menu.addCancelAction('关闭');
    const choice = await menu.presentAlert();
    if (choice === 0) {
      const { widget, result } = await draw('large');
      if (result.state !== 'ok') {
        const note = new Alert();
        note.title = result.state === 'token_invalid' ? '令牌失效了' : '这次没连上 Moodle';
        note.message = result.state === 'token_invalid' ? '请重新粘贴令牌。' : '显示的是上次的数据。';
        note.addAction('好');
        await note.presentAlert();
      }
      await widget.presentLarge();
    } else if (choice === 1) {
      await askToken();
    } else if (choice === 2) {
      store.clearToken();
      break;
    } else {
      break;
    }
  }
  Script.complete();
}

module.exports = { run };
