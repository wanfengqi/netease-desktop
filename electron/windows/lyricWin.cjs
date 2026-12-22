/** 置顶歌词窗口。锁定时由应用统一注册的歌词快捷键解锁。 */
'use strict';

const path = require('node:path');
const { app, BrowserWindow } = require('electron');
const registry = require('../windows/registry.cjs');

let locked = false;
let devServerUrl = '';
let preloadPath = '';

function configure(options) {
  devServerUrl = options.devServerUrl || '';
  preloadPath = options.preloadPath;
}

function isOpen() {
  return Boolean(registry.getLyric());
}

function isLocked() {
  return locked;
}

/** 歌词窗的页面地址：dev 走 vite，prod 走 dist/lyric.html（vite 多入口产物） */
function pageTarget() {
  if (devServerUrl) {
    const base = devServerUrl.endsWith('/') ? devServerUrl : devServerUrl + '/';
    return { kind: 'url', value: base + 'lyric.html' };
  }
  return { kind: 'file', value: path.join(__dirname, '..', '..', 'dist', 'lyric.html') };
}

function applyLock(next) {
  const win = registry.getLyric();
  locked = Boolean(next);
  if (win) {
    // forward: true —— 锁定后仍把鼠标移动事件转发给窗口，工具栏才能浮出来（只是收不到点击）
    win.setIgnoreMouseEvents(locked, { forward: true });
  }
  win?.webContents.send('lyric:locked', locked);
  return locked;
}

function createLyricWindow(mainWin) {
  const existing = registry.getLyric();
  if (existing) {
    existing.show();
    return existing;
  }

  const win = new BrowserWindow({
    title: app.name + ' · 桌面歌词',
    icon: path.join(__dirname, '..', '..', 'assets', 'icon.ico'),
    width: 820,
    height: 150,
    minWidth: 320,
    minHeight: 90,
    frame: false,
    transparent: true,
    resizable: true,
    hasShadow: false,
    // 不占任务栏：桌面歌词是"贴在桌面上的一层字"，不是应用窗口
    skipTaskbar: true,
    alwaysOnTop: true,
    show: false,
    backgroundColor: '#00000000',
    webPreferences: {
      preload: preloadPath,
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true,
      // 歌词要跟着 500ms 一次的进度更新，被遮挡时不能降频
      backgroundThrottling: false,
    },
  });

  // 'screen-saver' 层级高于普通置顶，能压在多数全屏应用之上（旧版同做法）
  win.setAlwaysOnTop(true, 'screen-saver');
  win.setSkipTaskbar(true);

  const target = pageTarget();
  if (target.kind === 'url') {
    void win.loadURL(target.value);
  } else {
    void win.loadFile(target.value);
  }

  win.once('ready-to-show', () => {
    win.show();
    registry.getMain()?.webContents.send('lyric:window-ready');
  });

  win.on('closed', () => {
    registry.clearLyric(win);
    applyLock(false);
    const main = registry.getMain();
    main?.webContents.send('lyric:closed');
  });

  registry.setLyric(win);
  return win;
}

function closeLyricWindow() {
  const win = registry.getLyric();
  if (win) win.close();
}

function destroyLyricWindow() {
  const win = registry.getLyric();
  if (win) {
    // 主窗口已关，不能再走 close()（可能触发 'closed' 里的 mainWin 通知链），直接销毁
    win.destroy();
  }
}

function toggleLyricWindow(mainWin) {
  if (isOpen()) {
    closeLyricWindow();
    return false;
  }
  createLyricWindow(mainWin);
  return true;
}

function send(payload) {
  const win = registry.getLyric();
  if (!win || win.webContents.isDestroyed()) return false;
  win.webContents.send('lyric:data', payload);
  return true;
}

module.exports = {
  configure,
  createLyricWindow,
  closeLyricWindow,
  destroyLyricWindow,
  toggleLyricWindow,
  isOpen,
  isLocked,
  applyLock,
  send,
};
