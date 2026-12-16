'use strict';
const { app, BrowserWindow, Tray, Menu, ipcMain, shell, safeStorage, net, nativeImage, powerMonitor } = require('electron');
const path = require('node:path');
const core = require('homework-widget-core');
const { createStore } = require('./store.js');
const { createRefresher } = require('./refresher.js');

const SITE = 'https://buelearning.hkbu.edu.hk';
const REFRESH_MS = 15 * 60 * 1000;
const FAKE = process.env.HW_FAKE === '1';
const nowSeconds = () => Math.floor(Date.now() / 1000);

if (!app.requestSingleInstanceLock()) app.quit();

let win = null;
let tray = null;
let store = null;
let refresher = null;
let current = { state: 'no_token', snapshot: null };

const crypto = {
  encrypt: s => safeStorage.encryptStringAsync(s),
  decrypt: async b => (await safeStorage.decryptStringAsync(b)).result,
};

async function post(url, form) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), 30000);
  try {
    const res = await net.fetch(url, {
      method: 'POST',
      headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
      body: new URLSearchParams(form).toString(),
      signal: controller.signal,
    });
    if (!res.ok) throw new Error(`http ${res.status}`);
    return await res.json();
  } finally {
    clearTimeout(timer);
  }
}

async function collectWithToken(token) {
  const keywords = store.getSettings().keywords;
  if (FAKE) {
    const { fakeClient } = require('homework-widget-core/test/fake-client.js');
    const { FIX, NOW } = require('homework-widget-core/test/fixtures.js');
    const snap = await core.collect(fakeClient(FIX), { siteUrl: SITE, now: NOW, keywords });
    const shift = nowSeconds() - NOW;
    return { ...snap, fetchedAt: nowSeconds(), items: snap.items.map(i => ({ ...i, dueAt: i.dueAt && i.dueAt + shift })) };
  }
  const client = core.createClient({
    siteUrl: SITE, token, post,
    sleep: ms => new Promise(r => setTimeout(r, ms)), now: () => Date.now(),
  });
  return core.collect(client, { siteUrl: SITE, now: nowSeconds(), keywords });
}

function publicState() {
  return { ...current, tokenLog: store.tokenLog(), settings: store.getSettings(), now: nowSeconds() };
}

function broadcast() {
  if (win && !win.isDestroyed()) win.webContents.send('hw:state', publicState());
}

async function refresh() {
  current = await refresher.refresh();
  broadcast();
  return publicState();
}

function applySettings(settings) {
  if (app.isPackaged) app.setLoginItemSettings({ openAtLogin: !!settings.openAtLogin });
  if (win) win.setAlwaysOnTop(!!settings.alwaysOnTop);
}

function createWindow() {
  const settings = store.getSettings();
  const bounds = settings.bounds || {};
  win = new BrowserWindow({
    width: bounds.width || 360, height: bounds.height || 520, x: bounds.x, y: bounds.y,
    minWidth: 300, minHeight: 320,
    frame: false, skipTaskbar: true, show: false, alwaysOnTop: !!settings.alwaysOnTop,
    backgroundMaterial: 'mica', backgroundColor: '#00000000',
    title: '作业小组件',
    webPreferences: { preload: path.join(__dirname, 'preload.js'), contextIsolation: true, nodeIntegration: false, sandbox: false },
  });
  win.loadFile(path.join(__dirname, 'renderer', 'index.html'));
  win.once('ready-to-show', () => win.show());
  const saveBounds = () => store.saveSettings({ ...store.getSettings(), bounds: win.getBounds() });
  win.on('moved', saveBounds);
  win.on('resized', saveBounds);
  win.webContents.setWindowOpenHandler(() => ({ action: 'deny' }));
  win.webContents.on('will-navigate', e => e.preventDefault());
}

function trayIcon() {
  const size = 16;
  const buf = Buffer.alloc(size * size * 4);
  for (let y = 0; y < size; y++) for (let x = 0; x < size; x++) {
    const i = (y * size + x) * 4;
    const corner = (x < 2 || x > 13) && (y < 2 || y > 13);
    buf[i] = 0x2d; buf[i + 1] = 0x2d; buf[i + 2] = 0xa3; buf[i + 3] = corner ? 0 : 255; // BGRA, seal red
  }
  return nativeImage.createFromBitmap(buf, { width: size, height: size });
}

function buildTray() {
  tray = new Tray(trayIcon());
  tray.setToolTip('作业小组件');
  const menu = () => Menu.buildFromTemplate([
    { label: '显示 / 隐藏', click: () => (win.isVisible() ? win.hide() : win.show()) },
    { label: '置顶', type: 'checkbox', checked: !!store.getSettings().alwaysOnTop, click: item => {
      const s = { ...store.getSettings(), alwaysOnTop: item.checked };
      store.saveSettings(s); applySettings(s); broadcast();
    } },
    { label: '刷新', click: () => refresh() },
    { type: 'separator' },
    { label: '退出', click: () => app.quit() },
  ]);
  tray.on('click', () => (win.isVisible() ? win.hide() : win.show()));
  tray.on('right-click', () => tray.popUpContextMenu(menu()));
}

ipcMain.handle('hw:getState', () => publicState());
ipcMain.handle('hw:refresh', () => refresh());
ipcMain.handle('hw:setToken', async (_e, token) => {
  const value = String(token || '').trim();
  if (!value) return publicState();
  await store.setToken(value);
  store.logToken('set', nowSeconds());
  return refresh();
});
ipcMain.handle('hw:openUrl', (_e, url) => {
  if (typeof url === 'string' && url.startsWith(SITE + '/')) shell.openExternal(url);
});
ipcMain.handle('hw:saveSettings', (_e, partial) => {
  const next = { ...store.getSettings() };
  if (partial && Array.isArray(partial.keywords)) {
    next.keywords = partial.keywords.map(k => String(k).trim()).filter(Boolean);
  }
  if (partial && 'openAtLogin' in partial) next.openAtLogin = !!partial.openAtLogin;
  if (partial && 'alwaysOnTop' in partial) next.alwaysOnTop = !!partial.alwaysOnTop;
  store.saveSettings(next);
  applySettings(next);
  return refresh();
});
ipcMain.handle('hw:hide', () => win && win.hide());

app.on('second-instance', () => { if (win) { win.show(); win.focus(); } });
app.on('window-all-closed', e => e.preventDefault());

app.whenReady().then(async () => {
  store = createStore(app.getPath('userData'), crypto);
  refresher = createRefresher({ store, collectWithToken, now: nowSeconds });
  current = { state: (await store.getToken()) ? 'stale' : 'no_token', snapshot: store.loadSnapshot(),
    staleSince: (store.loadSnapshot() || {}).fetchedAt || null };
  createWindow();
  buildTray();
  applySettings(store.getSettings());
  refresh();
  setInterval(refresh, REFRESH_MS);
  powerMonitor.on('resume', () => refresh());
});
