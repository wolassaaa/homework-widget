'use strict';
const { TokenInvalidError } = require('homework-widget-core');

function createRefresher({ store, collectWithToken, now }) {
  let running = null;

  async function run() {
    const token = await store.getToken();
    const previous = store.loadSnapshot();
    if (!token) return { state: 'no_token', snapshot: previous };
    try {
      const snapshot = await collectWithToken(token);
      store.saveSnapshot(snapshot);
      store.logToken('ok', now());
      return { state: 'ok', snapshot };
    } catch (e) {
      if (e instanceof TokenInvalidError) {
        store.logToken('invalid', now());
        return { state: 'token_invalid', snapshot: previous };
      }
      return { state: 'stale', snapshot: previous, staleSince: previous ? previous.fetchedAt : null };
    }
  }

  return {
    refresh() {
      if (!running) running = run().finally(() => { running = null; });
      return running;
    },
  };
}

module.exports = { createRefresher };
