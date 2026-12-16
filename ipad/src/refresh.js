'use strict';
// Token in the Keychain, everything else in small JSON files. Port of Android Store + Refresher.
const { TokenInvalidError } = require('../../core/src/moodle.js');

const TOKEN_KEY = 'homework-widget.token';

function createStore({ keychain, files }) {
  const read = name => {
    try {
      const text = files.read(name);
      return text === null || text === undefined ? null : JSON.parse(text);
    } catch (_) {
      return null;
    }
  };
  const write = (name, value) => files.write(name, JSON.stringify(value));
  const tokenLog = () => ({ setAt: null, lastOkAt: null, invalidAt: null, ...(read('token-log.json') || {}) });
  const logToken = (event, at) => {
    const log = event === 'set' ? { setAt: at, lastOkAt: null, invalidAt: null } : tokenLog();
    if (event === 'ok') log.lastOkAt = at;
    if (event === 'invalid' && log.invalidAt === null) log.invalidAt = at;
    write('token-log.json', log);
  };
  return {
    getToken: () => (keychain.contains(TOKEN_KEY) ? String(keychain.get(TOKEN_KEY) || '') || null : null),
    setToken(token, at) {
      const value = String(token || '').trim();
      if (!value) { if (keychain.contains(TOKEN_KEY)) keychain.remove(TOKEN_KEY); return; }
      keychain.set(TOKEN_KEY, value);
      logToken('set', at);
    },
    clearToken() { if (keychain.contains(TOKEN_KEY)) keychain.remove(TOKEN_KEY); },
    loadSnapshot: () => read('snapshot.json'),
    saveSnapshot: snapshot => write('snapshot.json', snapshot),
    loadState: () => {
      const s = read('state.json');
      return s && typeof s === 'object' && !Array.isArray(s) && typeof s.state === 'string' ? s : { state: 'no_token', staleSince: null };
    },
    saveState: (state, staleSince) => write('state.json', { state, staleSince }),
    tokenLog,
    logToken,
  };
}

const TIMEOUT = Symbol('timeout');

/** Never throws: an invalid token or any failure keeps the last snapshot. */
async function refresh({ store, collectFn, now, timeoutMs = 20000 }) {
  const token = store.getToken();
  const previous = store.loadSnapshot();
  let result;
  if (!token) {
    result = { state: 'no_token', snapshot: previous, staleSince: null };
  } else {
    let timer;
    try {
      const timeout = new Promise(resolve => { timer = setTimeout(() => resolve(TIMEOUT), timeoutMs); });
      const snapshot = await Promise.race([collectFn(token), timeout]);
      if (snapshot === TIMEOUT) throw new Error('timeout');
      store.saveSnapshot(snapshot);
      store.logToken('ok', now());
      result = { state: 'ok', snapshot, staleSince: null };
    } catch (e) {
      if (e instanceof TokenInvalidError) {
        store.logToken('invalid', now());
        result = { state: 'token_invalid', snapshot: previous, staleSince: null };
      } else {
        result = { state: 'stale', snapshot: previous, staleSince: previous ? previous.fetchedAt : null };
      }
    } finally {
      clearTimeout(timer);
    }
  }
  store.saveState(result.state, result.staleSince);
  return result;
}

module.exports = { createStore, refresh, TOKEN_KEY };
