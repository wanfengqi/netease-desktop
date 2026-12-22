'use strict';
const { app, BrowserWindow, safeStorage, screen, dialog } = require('electron');
const path = require('node:path');
const fs = require('node:fs');
const config = require('./storage/config.cjs');
const localMedia = require('./services/localMedia.cjs');
const netease = require('./services/neteaseApi.cjs');
const registry = require('./windows/registry.cjs');
const lyricWin = require('./windows/lyricWin.cjs');
const miniMode = require('./windows/miniMode.cjs');
const { createShortcuts } = require('./shortcuts.cjs');
const { createTray } = require('./tray.cjs');
const { registerAll } = require('./ipc/index.cjs');

const separate = app.commandLine.hasSwitch('user-data-dir');
const legacy = separate ? app.getPath('userData') : path.join(app.getPath('appData'), 'netease-desktop');
app.setName('晚风音乐');
if (process.platform === 'win32') app.setAppUserModelId('com.dsh.netease.tide');
// 3.0.0 用户原地升级，保持旧配置、曲库和单实例锁路径。
if (!separate) app.setPath('userData', path.join(app.getPath('appData'), 'netease-desktop-tide'));
const dir = app.getPath('userData');
const devServerUrl = !app.isPackaged && process.env.VITE_DEV_SERVER_URL || '';
const preloadPath = path.join(__dirname, 'preload.cjs');
localMedia.registerPrivileges();
app.commandLine.appendSwitch('disable-background-media-suspend');

let shortcuts, tray;
function present() {
  const win = registry.getMini() || registry.getMain();
  if (!win) return;
  if (win.isMinimized()) win.restore();
  win.show();
  win.focus();
}
function windowBounds() {
  const saved = config.load().windowBounds;
  const valid = saved && ['x','y','width','height'].every(k => Number.isInteger(saved[k]));
  const area = (valid ? screen.getDisplayMatching(saved) : screen.getPrimaryDisplay()).workArea;
  const width = Math.min(area.width, Math.max(880, saved?.width || 1240));
  const height = Math.min(area.height, Math.max(520, saved?.height || 810));
  return {
    width, height, minWidth: Math.min(area.width,880), minHeight: Math.min(area.height,520),
    x: valid ? Math.max(area.x,Math.min(area.x+area.width-width,saved.x)) : undefined,
    y: valid ? Math.max(area.y,Math.min(area.y+area.height-height,saved.y)) : undefined,
  };
}
function createWindow() {
  const win = new BrowserWindow({
    ...windowBounds(), backgroundColor:'#121316', title:app.name,
    icon:path.join(__dirname, '..', 'assets', 'icon.ico'), show:false, frame:false,
    webPreferences:{preload:preloadPath, contextIsolation:true, nodeIntegration:false, sandbox:true, backgroundThrottling:false},
  });
  registry.setMain(win);
  win.once('ready-to-show', () => {
    if (config.load().maximized) win.maximize();
    win.show();
  });
  win.on('close', () => {
    try {
      const bounds=win.getNormalBounds();
      if (bounds.width >= 880) config.save({ windowBounds:bounds, maximized:win.isMaximized() });
    } catch { console.warn('[window] 无法保存窗口位置'); }
  });
  win.on('closed', () => {
    registry.setMain(null);
    lyricWin.destroyLyricWindow();
    miniMode.destroyMiniWindow();
  });
  if (devServerUrl) void win.loadURL(devServerUrl);
  else void win.loadFile(path.join(__dirname, '..', 'dist', 'index.html'));
}
async function start() {
  config.init(dir,legacy,safeStorage);
  if (!separate && !fs.existsSync(config.nextPath())) {
    for (const name of ['next-local-library.json','next-downloads.json']) {
      const src=path.join(legacy,name), dest=path.join(dir,name);
      if (fs.existsSync(src) && !fs.existsSync(dest)) fs.copyFileSync(src,dest,fs.constants.COPYFILE_EXCL);
    }
  }
  const configured = config.load().extra?.settings?.shortcuts?.desktopLyric;
  localMedia.handleRequests(dir);
  const send = command => {
    if (command === 'lyric' && lyricWin.isLocked()) { lyricWin.applyLock(false); return; }
    registry.getMain()?.webContents.send('system:command', command);
  };
  shortcuts = createShortcuts({send});
  shortcuts.registerMedia();
  shortcuts.setLyric(typeof configured === 'string' ? configured : 'CommandOrControl+Alt+L');
  tray = createTray({getWindow:()=>registry.getMini() || registry.getMain(),send});
  registerAll({shortcuts, tray:{ok:tray.ok,error:tray.error ?? '',menuItems:tray.menuItems}});
  await require('./ipc/s7.cjs').registerAll(registry.getMain);
  lyricWin.configure({devServerUrl,preloadPath});
  miniMode.configure({devServerUrl,preloadPath});
  require('./ipc/lyrics.cjs').registerAll();
  createWindow();
}
if (!app.requestSingleInstanceLock()) app.quit();
else {
  app.on('second-instance', present);
  app.on('web-contents-created', (_event, contents) => {
    contents.setWindowOpenHandler(() => ({action:'deny'}));
    contents.on('will-navigate', event => event.preventDefault());
  });
  app.whenReady().then(start).catch(error => {
    dialog.showErrorBox('播放器启动失败',error.message);
    app.quit();
  });
  app.on('window-all-closed', () => app.quit());
  app.on('will-quit', () => {
    shortcuts?.dispose();
    tray?.destroy?.();
    netease.stop();
  });
}
