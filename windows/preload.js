'use strict';
const { contextBridge, ipcRenderer } = require('electron');
const { formatRemaining, urgency, bucket, sortItems, groupByCourse } = require('homework-widget-core');

contextBridge.exposeInMainWorld('hw', {
  getState: () => ipcRenderer.invoke('hw:getState'),
  refresh: () => ipcRenderer.invoke('hw:refresh'),
  setToken: token => ipcRenderer.invoke('hw:setToken', token),
  openUrl: url => ipcRenderer.invoke('hw:openUrl', url),
  saveSettings: partial => ipcRenderer.invoke('hw:saveSettings', partial),
  hide: () => ipcRenderer.invoke('hw:hide'),
  onState: cb => ipcRenderer.on('hw:state', (_e, state) => cb(state)),
  present: { formatRemaining, urgency, bucket, sortItems, groupByCourse },
});
