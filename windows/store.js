'use strict';
const fs = require('node:fs');
const path = require('node:path');
const { DEFAULT_EXAM_KEYWORDS } = require('homework-widget-core');

const EMPTY_LOG = { setAt: null, lastOkAt: null, invalidAt: null };

function createStore(dir, crypto) {
  fs.mkdirSync(dir, { recursive: true });
  const file = name => path.join(dir, name);
  const readJson = name => {
    try { return JSON.parse(fs.readFileSync(file(name), 'utf8')); } catch (_) { return null; }
  };
  const writeJson = (name, value) => {
    const tmp = file(name + '.tmp');
    fs.writeFileSync(tmp, JSON.stringify(value));
    fs.renameSync(tmp, file(name));
  };

  return {
    async setToken(token) {
      fs.writeFileSync(file('token.bin'), await crypto.encrypt(String(token).trim()));
    },
    async getToken() {
      let raw;
      try { raw = fs.readFileSync(file('token.bin')); } catch (_) { return null; }
      try { return await crypto.decrypt(raw); } catch (_) { return null; }
    },
    saveSnapshot(snapshot) { writeJson('snapshot.json', snapshot); },
    loadSnapshot() { return readJson('snapshot.json'); },
    logToken(event, at) {
      const log = event === 'set' ? { ...EMPTY_LOG, setAt: at } : { ...EMPTY_LOG, ...readJson('token-log.json') };
      if (event === 'ok') log.lastOkAt = at;
      if (event === 'invalid' && log.invalidAt === null) log.invalidAt = at;
      writeJson('token-log.json', log);
    },
    tokenLog() { return { ...EMPTY_LOG, ...readJson('token-log.json') }; },
    getSettings() {
      return { keywords: [...DEFAULT_EXAM_KEYWORDS], openAtLogin: true, ...readJson('settings.json') };
    },
    saveSettings(settings) { writeJson('settings.json', settings); },
  };
}

module.exports = { createStore };
