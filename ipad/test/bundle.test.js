'use strict';
// Runs dist/作业.js the way Scriptable would: no setTimeout, Moodle answered from the shared fixtures, a fixed clock.
const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('fs');
const path = require('path');
const vm = require('vm');
const { execFileSync } = require('child_process');
const { FIX, NOW } = require('../../core/test/fixtures.js');
const { W, texts, find } = require('./fake-scriptable.js');

execFileSync(process.execPath, [path.join(__dirname, '..', 'build.js')]);
const bundle = fs.readFileSync(path.join(__dirname, '..', '..', 'dist', '作业.js'), 'utf8');

/** a[0]=1&b[c]=2 → { a: [1], b: { c: 2 } }, numbers as numbers (what the fixtures compare against). */
function unflatten(body) {
  const out = {};
  for (const [k, raw] of new URLSearchParams(body)) {
    const v = /^-?\d+$/.test(raw) ? Number(raw) : raw;
    const parts = k.replace(/\]/g, '').split('[');
    let o = out;
    parts.forEach((p, i) => {
      if (i === parts.length - 1) o[p] = v;
      else o = o[p] = o[p] || (/^\d+$/.test(parts[i + 1]) ? [] : {});
    });
  }
  return out;
}

function scriptable({ token = 'TOKEN-abc', family = 'large', answer, inApp = false, taps = [], language = 'zh-Hans-HK' } = {}) {
  const keys = new Map(token ? [['homework-widget.token', token]] : []);
  const disk = new Map();
  const calls = [];
  const alerts = [];
  let widget = null, completed = false;
  class FixedDate extends Date {
    constructor(...a) { super(...(a.length ? a : [NOW * 1000])); }
    static now() { return NOW * 1000; }
  }
  class Request {
    constructor(url) { this.url = url; this.response = null; }
    async loadJSON() {
      const form = unflatten(this.body);
      calls.push({ url: this.url, method: this.method, fn: form.wsfunction, token: form.wstoken });
      this.response = { statusCode: 200 };
      if (answer) return answer(form);
      const v = FIX[form.wsfunction];
      if (v === undefined) return { exception: 'x', errorcode: 'not_in_fixture' };
      return typeof v === 'function' ? v(form) : v;
    }
  }
  const fm = {
    documentsDirectory: () => '/docs',
    joinPath: (a, b) => `${a}/${b}`,
    fileExists: p => disk.has(p) || p === '/docs/homework-widget',
    createDirectory: () => {},
    readString: p => disk.get(p),
    writeString: (p, s) => disk.set(p, s),
  };
  const sandbox = {
    console, Date: FixedDate, Promise, JSON, Math, Object, Array, String, Number, Error, TypeError, Map, Set, Symbol, encodeURIComponent,
    Timer: { schedule: (ms, repeats, fn) => { const t = setTimeout(fn, ms); return { invalidate: () => clearTimeout(t) }; } },
    config: { runsInWidget: !inApp, runsInApp: inApp, widgetFamily: inApp ? null : family },
    Script: { setWidget: w => { widget = w; }, complete: () => { completed = true; } },
    Keychain: { contains: k => keys.has(k), get: k => keys.get(k), set: (k, v) => keys.set(k, v), remove: k => keys.delete(k) },
    FileManager: { local: () => fm },
    Request,
    Device: { language: () => language.split('-')[0], preferredLanguages: () => [language] },
    Alert: class {
      constructor() { this.fields = []; this.actions = []; }
      addSecureTextField(placeholder) { this.fields.push(placeholder); }
      addAction(t) { this.actions.push(t); }
      addDestructiveAction(t) { this.actions.push(t); }
      addCancelAction(t) { this.cancel = t; }
      async presentAlert() { alerts.push(this.title); const tap = taps.shift(); this.typed = tap && tap.text; return tap ? tap.choose : -1; }
      textFieldValue() { return this.typed; }
    },
    ...W,
  };
  const run = () => vm.runInNewContext(`(async () => {\n${bundle}\n})()`, sandbox, { filename: '作业.js' });
  return { run, get widget() { return widget; }, get completed() { return completed; }, disk, calls, keys, alerts };
}

test('the bundle has no setTimeout dependency and keeps Scriptable metadata first', () => {
  assert.ok(bundle.startsWith('// Variables used by Scriptable.'));
  assert.ok(bundle.includes('const EXAM_KEYWORDS = ["exam"'));
});

test('large widget from the fixtures', async () => {
  const s = scriptable();
  await s.run();
  assert.ok(s.completed);
  const t = texts(s.widget);
  assert.ok(t.includes('数据库作业 3'));
  assert.ok(t.includes('5 小时'));
  assert.ok(t.includes('Midterm Exam'));
  assert.ok(t.includes('项没交'));
  assert.equal(t[0], String(t.find(x => /^\d+$/.test(x))));
  // Every call is a POST to the school's REST endpoint with the token.
  assert.ok(s.calls.length > 5);
  for (const c of s.calls) {
    assert.equal(c.url, 'https://buelearning.hkbu.edu.hk/webservice/rest/server.php');
    assert.equal(c.method, 'POST');
    assert.equal(c.token, 'TOKEN-abc');
  }
  // Links only to Moodle; nothing on disk holds the token.
  for (const n of find(s.widget, n => n.url)) assert.ok(n.url.startsWith('https://buelearning.hkbu.edu.hk/'));
  for (const [, v] of s.disk) assert.ok(!v.includes('TOKEN-abc'));
  assert.ok(s.widget.refreshAfterDate instanceof Date || typeof s.widget.refreshAfterDate === 'object');
});

test('invalid token: notice, old data kept on disk', async () => {
  const s = scriptable();
  await s.run();
  const before = s.disk.get('/docs/homework-widget/snapshot.json');
  const again = scriptable({ answer: () => ({ exception: 'moodle_exception', errorcode: 'invalidtoken' }) });
  again.disk.set('/docs/homework-widget/snapshot.json', before);
  await again.run();
  assert.ok(texts(again.widget).some(x => x.includes('令牌失效')));
  assert.equal(again.disk.get('/docs/homework-widget/snapshot.json'), before);
});

test('no network: last data, no crash', async () => {
  const s = scriptable();
  await s.run();
  const snap = s.disk.get('/docs/homework-widget/snapshot.json');
  const off = scriptable({ answer: () => { throw new Error('offline'); } });
  off.disk.set('/docs/homework-widget/snapshot.json', snap);
  await off.run();
  assert.ok(texts(off.widget).includes('数据库作业 3'));
});

test('no token: asks to paste, calls nothing', async () => {
  const s = scriptable({ token: null, family: 'medium' });
  await s.run();
  assert.equal(s.calls.length, 0);
  assert.ok(texts(s.widget).some(x => x.includes('粘贴')));
});

test('small widget opens the nearest item', async () => {
  const s = scriptable({ family: 'small' });
  await s.run();
  assert.ok(s.widget.url.startsWith('https://buelearning.hkbu.edu.hk/mod/'));
  assert.ok(texts(s.widget).includes('5 小时'));
});

test('in the app without a token: paste, preview, close', async () => {
  const previews = [];
  const s = scriptable({ token: null, inApp: true, taps: [{ choose: 0, text: '  NEWTOKEN ' }, { choose: 0 }, { choose: 3 }] });
  const origPresent = W.ListWidget.prototype.presentLarge;
  W.ListWidget.prototype.presentLarge = async function () { previews.push(this); };
  try { await s.run(); } finally { W.ListWidget.prototype.presentLarge = origPresent; }
  assert.deepEqual(s.alerts, ['粘贴 Moodle 令牌', '作业小组件', '作业小组件']);
  assert.equal(s.keys.get('homework-widget.token'), 'NEWTOKEN');
  assert.equal(previews.length, 1);
  assert.ok(texts(previews[0]).includes('数据库作业 3'));
  assert.ok(s.completed);
});

test('in the app: cancelling the paste stores nothing and fetches nothing', async () => {
  const s = scriptable({ token: null, inApp: true, taps: [{ choose: 1 }] });
  await s.run();
  assert.equal(s.keys.size, 0);
  assert.equal(s.calls.length, 0);
});

test('in the app: clear token removes it', async () => {
  const s = scriptable({ inApp: true, taps: [{ choose: 2 }] });
  await s.run();
  assert.equal(s.keys.has('homework-widget.token'), false);
});

test('follows the system language: English iPad', async () => {
  const s = scriptable({ language: 'en-HK' });
  await s.run();
  const t = texts(s.widget);
  assert.ok(t.includes('to hand in'));
  assert.ok(t.includes('5 h'));
  assert.ok(t.includes('数据库作业 3'), 'course titles stay as Moodle wrote them');
});
