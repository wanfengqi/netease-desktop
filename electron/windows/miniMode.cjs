/** 迷你窗只负责控制，音频始终在主窗口播放。 */
'use strict';

const path = require('node:path');
const { app, BrowserWindow } = require('electron');
const registry = require('./registry.cjs');

const MINI_WIDTH = 378;
const MINI_HEIGHT = 108;

let miniWin = null;
/** 进入迷你模式前主窗的位置尺寸；退出时原样还原 */
let savedBounds = null;
let preloadPath = '';
let devServerUrl = '';

function configure(options) {
  preloadPath = options.preloadPath;
  devServerUrl = options.devServerUrl || '';
}

/** dev 走 vite 的 mini.html，prod 走 dist/mini.html（vite 第三入口） */
function pageTarget() {
  if (devServerUrl) {
    const base = devServerUrl.endsWith('/') ? devServerUrl : devServerUrl + '/';
    return { kind: 'url', value: base + 'mini.html' };
  }
  return { kind: 'file', value: path.join(__dirname, '..', '..', 'dist', 'mini.html') };
}

function isMini() {
  return Boolean(registry.getMini());
}

function createMiniWindow(mainWin) {
  const saved = mainWin.getBounds();
  savedBounds = { x: saved.x, y: saved.y, width: saved.width, height: saved.height };

  const win = new BrowserWindow({
    width: MINI_WIDTH,
    height: MINI_HEIGHT,
    minWidth: MINI_WIDTH,
    minHeight: MINI_HEIGHT,
    maxWidth: MINI_WIDTH,
    maxHeight: MINI_HEIGHT,
    frame: false,
    resizable: false,
    maximizable: false,
    fullscreenable: false,
    show: false,
    backgroundColor: '#14151a',
    title: app.name + ' · 迷你',
    icon: path.join(__dirname, '..', '..', 'assets', 'icon.ico'),
    // 迷你模式是"应用正在用的窗口"，要留在任务栏里，否则主窗被藏起来后无处可找
    skipTaskbar: false,
    webPreferences: {
      preload: preloadPath,
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true,
      backgroundThrottling: false,
    },
  });

  const target = pageTarget();
  if (target.kind === 'url') {
    void win.loadURL(target.value);
  } else {
    void win.loadFile(target.value);
  }

  win.once('ready-to-show', () => {
    if (mainWin.isDestroyed()) return;
    mainWin.hide();
    // 显示在原来主窗的左上角附近（不强制，用户可拖动）
    win.setPosition(savedBounds.x, savedBounds.y);
    win.show();
    mainWin.webContents.send('mini:enter');
    mainWin.webContents.send('mini:request-state');
  });

  win.on('closed', () => {
    if (registry.getMini() === win) registry.setMini(null);
    miniWin = null;
    restoreMain(mainWin);
  });

  registry.setMini(win);
  miniWin = win;
  return win;
}

function restoreMain(mainWin) {
  const main = mainWin && !mainWin.isDestroyed() ? mainWin : registry.getMain();
  if (!main) return false;
  savedBounds = null;
  if (!main.isVisible()) main.show();
  main.focus();
  main.webContents.send('mini:exit');
  return true;
}

function enter(mainWin) {
  const main = mainWin && !mainWin.isDestroyed() ? mainWin : registry.getMain();
  if (!main) return false;
  if (isMini()) return true;
  createMiniWindow(main);
  return true;
}

function exit(mainWin) {
  const win = registry.getMini();
  if (win) {
    win.close();
    return true;
  }
  return restoreMain(mainWin);
}

function send(payload) {
  const win = registry.getMini();
  if (!win || win.webContents.isDestroyed()) return false;
  win.webContents.send('mini:data', payload);
  return true;
}

function destroyMiniWindow() {
  const win = registry.getMini();
  if (win) {
    registry.setMini(null);
    miniWin = null;
    win.destroy();
  }
}

module.exports = {
  configure,
  enter,
  exit,
  isMini,
  send,
  destroyMiniWindow,
  MINI_WIDTH,
  MINI_HEIGHT,
};
