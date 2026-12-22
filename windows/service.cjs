'use strict';
const {isMainThread} = require('node:worker_threads');
const netease = require('../electron/services/neteaseApi.cjs');
if (isMainThread) {
  console.log = console.error;
  const {app, handlers, mainWindow, write, notify, complete} = require('./host.cjs');
  const {parseAccelerator} = require('../electron/shortcuts.cjs');
  const config = require('../electron/storage/config.cjs');
  const local = require('../electron/ipc/s7.cjs');
  const input = require('node:readline').createInterface({ input:process.stdin, crlfDelay:Infinity });
  let started = false;
  async function start({key, previous}) {
    const state = await require('./profile.cjs').init(app.getPath('userData'), previous, Buffer.from(key,'base64'));
    require('../electron/ipc/index.cjs').registerAll({registerWindow:false});
    await local.registerAll(() => mainWindow);
    handlers.set('shortcuts:set-lyric', (_, value) => {
      const parsed = parseAccelerator(value);
      return parsed.ok ? require('./host.cjs').call('shortcut', parsed.accelerator) : parsed;
    });
    const shortcut = parseAccelerator(state.extra?.settings?.shortcuts?.desktopLyric || 'Ctrl+Alt+L');
    notify('ready', {node:process.versions.node, shortcut:shortcut.accelerator || 'Ctrl+Alt+L',
      bounds:state.windowBounds, maximized:!!state.maximized});
  }
  async function invoke({id, channel, args}) {
    const handle = handlers.get(channel);
    try {
      if (!handle || !Array.isArray(args)) throw Error('不支持的操作');
      const value = await handle({}, ...args);
      write({id, value});
    } catch (e) { write({id, error:e.message || '操作失败'}); }
  }
  input.on('line', line => {
    const data = JSON.parse(line.slice(1));
    switch (line[0]) {
      case '+':
        if (!started) {
          started = true;
          start(data).catch(e => { console.error(e); notify('failed'); });
        }
        break;
      case '!': complete(data); break;
      case '?': void invoke(data); break;
      case '-':
        try { config.save(data); netease.stop(); notify('closed'); }
        catch { notify('saveFailed'); }
        break;
    }
  });
  input.on('close', () => process.exit(0));
}
