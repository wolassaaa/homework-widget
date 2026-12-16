const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { createStore } = require('../store.js');
const { createRefresher } = require('../refresher.js');
const { TokenInvalidError, MoodleError } = require('homework-widget-core');

const crypto = { encrypt: async s => Buffer.from(s, 'utf8').map(b => b ^ 1), decrypt: async b => Buffer.from(b).map(x => x ^ 1).toString('utf8') };
const store = () => createStore(fs.mkdtempSync(path.join(os.tmpdir(), 'hw-ref-')), crypto);
const snap = at => ({ fetchedAt: at, items: [{ id: 'assign:1' }], errors: [] });

test('no token gives no_token without calling Moodle', async () => {
  let called = false;
  const r = createRefresher({ store: store(), collectWithToken: async () => { called = true; }, now: () => 10 });
  assert.equal((await r.refresh()).state, 'no_token');
  assert.equal(called, false);
});

test('success saves snapshot and logs ok', async () => {
  const s = store();
  await s.setToken('T');
  const r = createRefresher({ store: s, collectWithToken: async (token) => { assert.equal(token, 'T'); return snap(20); }, now: () => 20 });
  const out = await r.refresh();
  assert.equal(out.state, 'ok');
  assert.equal(out.snapshot.fetchedAt, 20);
  assert.equal(s.loadSnapshot().fetchedAt, 20);
  assert.equal(s.tokenLog().lastOkAt, 20);
});

test('invalid token keeps the old snapshot and logs invalid', async () => {
  const s = store();
  await s.setToken('T');
  s.saveSnapshot(snap(5));
  const r = createRefresher({ store: s, collectWithToken: async () => { throw new TokenInvalidError(); }, now: () => 30 });
  const out = await r.refresh();
  assert.equal(out.state, 'token_invalid');
  assert.equal(out.snapshot.fetchedAt, 5);
  assert.equal(s.tokenLog().invalidAt, 30);
});

test('network failure is stale with the old fetch time', async () => {
  const s = store();
  await s.setToken('T');
  s.saveSnapshot(snap(5));
  const r = createRefresher({ store: s, collectWithToken: async () => { throw new MoodleError('x', 'network'); }, now: () => 40 });
  const out = await r.refresh();
  assert.equal(out.state, 'stale');
  assert.equal(out.staleSince, 5);
  assert.equal(out.snapshot.items.length, 1);
});

test('unexpected errors are stale too, never thrown', async () => {
  const s = store();
  await s.setToken('T');
  const r = createRefresher({ store: s, collectWithToken: async () => { throw new TypeError('bad'); }, now: () => 40 });
  const out = await r.refresh();
  assert.equal(out.state, 'stale');
  assert.equal(out.snapshot, null);
});

test('overlapping refreshes share one Moodle run', async () => {
  const s = store();
  await s.setToken('T');
  let runs = 0;
  const r = createRefresher({ store: s, collectWithToken: async () => { runs++; await new Promise(res => setTimeout(res, 20)); return snap(1); }, now: () => 1 });
  await Promise.all([r.refresh(), r.refresh()]);
  assert.equal(runs, 1);
});
