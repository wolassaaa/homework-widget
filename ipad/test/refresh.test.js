'use strict';
const test = require('node:test');
const assert = require('node:assert/strict');
const { createStore, refresh } = require('../src/refresh.js');
const { TokenInvalidError, MoodleError } = require('../../core/src/moodle.js');

function memory() {
  const keys = new Map(), files = new Map();
  return {
    keys, files,
    keychain: { contains: k => keys.has(k), get: k => keys.get(k), set: (k, v) => keys.set(k, v), remove: k => keys.delete(k) },
    files: Object.assign(files, { read: n => (files.has(n) ? files.get(n) : null), write: (n, s) => files.set(n, s) }),
  };
}
const snap = at => ({ fetchedAt: at, items: [{ id: 'assign:1', title: '数据库', status: 'not_submitted', dueAt: 5 }], errors: [] });

test('token is trimmed, kept in the keychain and never in files', () => {
  const mem = memory();
  const s = createStore(mem);
  assert.equal(s.getToken(), null);
  s.setToken('  SECRET123 ', 7);
  s.saveSnapshot(snap(1));
  s.saveState('ok', null);
  assert.equal(s.getToken(), 'SECRET123');
  for (const [, v] of mem.files) assert.ok(!String(v).includes('SECRET123'));
  assert.deepEqual(s.tokenLog(), { setAt: 7, lastOkAt: null, invalidAt: null });
});

test('empty token clears it', () => {
  const s = createStore(memory());
  s.setToken('T', 1);
  s.setToken('   ', 2);
  assert.equal(s.getToken(), null);
});

test('corrupt files read as nothing', () => {
  const mem = memory();
  mem.files.set('snapshot.json', '{oops');
  mem.files.set('state.json', '[');
  const s = createStore(mem);
  assert.equal(s.loadSnapshot(), null);
  assert.deepEqual(s.loadState(), { state: 'no_token', staleSince: null });
});

test('token log keeps first set, last ok, first invalid', () => {
  const s = createStore(memory());
  s.logToken('set', 100); s.logToken('ok', 200); s.logToken('ok', 300); s.logToken('invalid', 400); s.logToken('invalid', 450);
  assert.deepEqual(s.tokenLog(), { setAt: 100, lastOkAt: 300, invalidAt: 400 });
});

test('no token: nothing is fetched', async () => {
  let called = false;
  const r = await refresh({ store: createStore(memory()), collectFn: async () => { called = true; }, now: () => 9 });
  assert.equal(r.state, 'no_token');
  assert.equal(called, false);
});

test('success saves snapshot, state and logs ok', async () => {
  const s = createStore(memory());
  s.setToken('T', 1);
  const r = await refresh({ store: s, collectFn: async t => { assert.equal(t, 'T'); return snap(20); }, now: () => 20 });
  assert.equal(r.state, 'ok');
  assert.equal(s.loadSnapshot().fetchedAt, 20);
  assert.equal(s.tokenLog().lastOkAt, 20);
});

test('invalid token keeps the snapshot', async () => {
  const s = createStore(memory());
  s.setToken('T', 1);
  s.saveSnapshot(snap(5));
  const r = await refresh({ store: s, collectFn: async () => { throw new TokenInvalidError(); }, now: () => 30 });
  assert.equal(r.state, 'token_invalid');
  assert.equal(r.snapshot.fetchedAt, 5);
  assert.equal(s.tokenLog().invalidAt, 30);
  assert.equal(s.loadState().state, 'token_invalid');
});

test('network failure is stale with the old fetch time', async () => {
  const s = createStore(memory());
  s.setToken('T', 1);
  s.saveSnapshot(snap(5));
  const r = await refresh({ store: s, collectFn: async () => { throw new MoodleError('x', 'network'); }, now: () => 40 });
  assert.deepEqual([r.state, r.staleSince], ['stale', 5]);
});

test('unexpected errors are stale, never thrown', async () => {
  const s = createStore(memory());
  s.setToken('T', 1);
  const r = await refresh({ store: s, collectFn: async () => { throw new TypeError('bad'); }, now: () => 40 });
  assert.equal(r.state, 'stale');
  assert.equal(r.snapshot, null);
});

test('a walk that runs out of time is stale', async () => {
  const s = createStore(memory());
  s.setToken('T', 1);
  s.saveSnapshot(snap(5));
  const r = await refresh({ store: s, collectFn: () => new Promise(() => {}), now: () => 40, timeoutMs: 30 });
  assert.equal(r.state, 'stale');
  assert.equal(r.snapshot.fetchedAt, 5);
});
