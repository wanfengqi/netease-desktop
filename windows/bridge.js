(() => {
  'use strict';
  if (window !== window.top || location.origin !== 'http://wanfeng.invalid') return;
  const port = chrome.webview;
  let id = 0, exitWrite;
  const calls = new Map(), events = new Map();
  const ipcRenderer = {
    invoke(channel, ...args) {
      return new Promise((resolve,reject) => {
        const n = ++id;
        calls.set(n, {resolve, reject});
        try { port.postMessage({id:n, channel, args}); }
        catch (e) { calls.delete(n); reject(e); }
      });
    },
    send(channel, ...args) { port.postMessage({channel, args}); },
    sendSync(channel, patch) {
      if (channel !== 'config:exit') return false;
      exitWrite = this.invoke('config:save', patch);
      return true;
    },
    on(channel, listener) {
      if (!events.has(channel)) events.set(channel, new Set());
      events.get(channel).add(listener);
    },
    removeListener(channel, listener) { events.get(channel)?.delete(listener); },
  };
  port.addEventListener('message', async ({data}) => {
    if (data.event === 'host:close') {
      exitWrite = null;
      window.dispatchEvent(new Event('beforeunload'));
      try { await exitWrite; ipcRenderer.send('win:flushed'); }
      catch { ipcRenderer.send('win:save-failed'); }
    } else if (data.event) {
      for (const fn of events.get(data.event) || []) fn(null, data.value);
    } else {
      const task = calls.get(data.id);
      if (!task) return;
      calls.delete(data.id);
      if (data.error) task.reject(new Error(data.error));
      else task.resolve(data.value);
    }
  });
  const contextBridge = {
    exposeInMainWorld(key, value) { Object.defineProperty(window, key, {value}); },
  };
  // INSERT_PRELOAD
})();
