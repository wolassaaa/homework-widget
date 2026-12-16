const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { createStore } = require('../store.js');

const fakeCrypto = {
  encrypt: async s => Buffer.from(s.split('').reverse().join('') + '#x', 'utf8').map(b => b ^ 0x5a),
  decrypt: async b => Buffer.from(b).map(x => x ^ 0x5a).toString('utf8').slice(0, -2).split('').reverse().join(''),
};
const tmpdir = () => fs.mkdtempSync(path.join(os.tmpdir(), 'hw-store-'));

test('token round-trips through crypto and never hits disk in plain text', async () => {
  const dir = tmpdir();
  const s = createStore(dir, fakeCrypto);
  assert.equal(await s.getToken(), null);
  await s.setToken('SECRET123');
  assert.equal(await s.getToken(), 'SECRET123');
  for (const f of fs.readdirSync(dir)) {
    assert.ok(!fs.readFileSync(path.join(dir, f), 'latin1').includes('SECRET123'), f);
  }
});

test('token log keeps first set, last ok and invalid time', () => {
  const s = createStore(tmpdir(), fakeCrypto);
  s.logToken('set', 100); s.logToken('ok', 200); s.logToken('ok', 300); s.logToken('invalid', 400);
  assert.deepEqual(s.tokenLog(), { setAt: 100, lastOkAt: 300, invalidAt: 400 });
  s.logToken('set', 500);
  assert.deepEqual(s.tokenLog(), { setAt: 500, lastOkAt: null, invalidAt: null });
});

test('token log and snapshot survive restart', () => {
  const dir = tmpdir();
  const s = createStore(dir, fakeCrypto);
  s.saveSnapshot({ fetchedAt: 1, items: [], errors: [] });
  s.logToken('set', 7);
  const again = createStore(dir, fakeCrypto);
  assert.equal(again.loadSnapshot().fetchedAt, 1);
  assert.equal(again.tokenLog().setAt, 7);
});

test('settings default and persist', () => {
  const dir = tmpdir();
  const s = createStore(dir, fakeCrypto);
  assert.deepEqual(s.getSettings().keywords.slice(0, 2), ['exam', 'midterm']);
  assert.equal(s.getSettings().openAtLogin, true);
  s.saveSettings({ keywords: ['quiz9'], openAtLogin: false });
  assert.deepEqual(createStore(dir, fakeCrypto).getSettings(), { keywords: ['quiz9'], openAtLogin: false });
});

test('corrupt snapshot file reads as null instead of crashing', () => {
  const dir = tmpdir();
  fs.writeFileSync(path.join(dir, 'snapshot.json'), '{not json');
  assert.equal(createStore(dir, fakeCrypto).loadSnapshot(), null);
});
