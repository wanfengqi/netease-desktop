import { test } from 'vitest';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const root = path.resolve(fileURLToPath(new URL('../../..', import.meta.url)));
const pkg = JSON.parse(fs.readFileSync(path.join(root, 'package.json'), 'utf8'));

test('production entry, renderer pages and application icons exist', () => {
  assert.equal(pkg.main, 'electron/main.cjs');
  for (const file of [pkg.main, 'electron/preload.cjs', 'dist/index.html', 'dist/lyric.html', 'dist/mini.html', 'dist/icon.png', 'assets/icon.ico', 'assets/icon.png']) {
    assert.ok(fs.statSync(path.join(root, file)).size > 0, file + ' must exist and be non-empty');
  }
});

test('packaging includes only the new application and builds renderer first', () => {
  assert.equal(pkg.scripts.build, 'npm run build:windows');
  assert.match(pkg.scripts['build:windows'], /^npm run build:renderer && node windows\/build\.mjs && pwsh\.exe/);
  for (const name of ['build:dir', 'build:electron']) assert.match(pkg.scripts[name], /^npm run build:renderer && electron-builder/);
  for (const pattern of ['electron/**/*', 'dist/**/*', 'assets/**/*', 'node_modules/**/*']) assert.ok(pkg.build.files.includes(pattern));
  for (const pattern of ['!legacy/**', '!docs/**', '!shots/**', '!tools/**', '!electron/**/__tests__/**']) assert.ok(pkg.build.files.includes(pattern));
  assert.equal(pkg.build.nsis.createDesktopShortcut, false);
  assert.equal(pkg.build.productName, '晚风音乐');
  assert.equal(pkg.build.nsis.shortcutName, pkg.build.productName);
});

test('window titles, tray and compiled renderer use the same brand while keeping the previous profile', () => {
  const name = pkg.build.productName;
  const read = file=>fs.readFileSync(path.join(root, file), 'utf8');
  for(const [page,suffix] of [['index',''],['mini',' · 迷你'],['lyric',' · 桌面歌词']]) {
    const html=read('dist/'+page+'.html');
    assert.ok(html.includes('<title>'+name+suffix+'</title>'),page);
    assert.match(html,/href="\.\/icon\.png"/);
  }
  const main=read('electron/main.cjs');
  assert.ok(main.includes("app.setName('"+name+"')"));
  assert.ok(main.includes("path.join(app.getPath('appData'), 'netease-desktop-tide')"));
  assert.match(read('electron/tray.cjs'),/setToolTip\(app\.name\)/);
  for (const file of fs.readdirSync(path.join(root,'dist/assets')).filter(x=>x.endsWith('.js'))) {
    assert.doesNotMatch(read('dist/assets/'+file),/听潮音乐|网易云音乐桌面版|网易云音乐 · (?:迷你|桌面歌词)/);
  }
});

test('the Windows icon contains multiple-resolution PNGs and matches the in-app artwork', () => {
  const ico=fs.readFileSync(path.join(root,'assets/icon.ico'));
  const png=fs.readFileSync(path.join(root,'assets/icon.png'));
  assert.equal(ico.readUInt32LE(0),65536);
  assert.ok(png.readUInt32BE(16)>=256);
  assert.equal(png.readUInt32BE(20),png.readUInt32BE(16));
  assert.ok(pkg.build.extraFiles.some(f=>f.from===pkg.build.win.icon && f.to===pkg.build.productName+'.ico'));
  const frames=new Map();
  for(let i=0;i<ico.readUInt16LE(4);i++) {
    const pos=6+i*16, size=ico[pos]||256;
    const offset=ico.readUInt32LE(pos+12);
    const image=ico.subarray(offset,offset+ico.readUInt32LE(pos+8));
    assert.equal(image.readUInt32BE(0),0x89504e47);
    assert.equal(image.readUInt32BE(16),size);
    assert.equal(image.readUInt32BE(20),size);
    assert.ok([2,6].includes(image[25]));
    frames.set(size,image);
  }
  for (const size of [16,20,24,32,40,48,64,96,128,256]) assert.ok(frames.has(size),String(size));
  assert.deepEqual(fs.readFileSync(path.join(root,'dist/icon.png')),frames.get(128));
});

test('worker and dependencies are unpacked and window targets are production-relative', () => {
  const unpack = pkg.build.asarUnpack;
  const wholeTree = unpack.includes('node_modules/**/*');
  let listed = false;
  try {
    const childManifest = JSON.parse(
      fs.readFileSync(path.join(root, 'node_modules/NeteaseCloudMusicApi/package.json'), 'utf8'),
    );
    const needed = ['NeteaseCloudMusicApi', ...Object.keys(childManifest.dependencies || {})];
    listed = needed.every((m) => unpack.includes(`node_modules/${m}/**/*`));
  } catch {
    listed = false;
  }
  assert.ok(
    wholeTree || listed,
    'asarUnpack 必须覆盖 API 工作线程及其依赖：整包 node_modules/**/* 或逐个列出（实际 ' + JSON.stringify(unpack) + '）',
  );
  for (const file of ['electron/main.cjs', 'electron/windows/lyricWin.cjs', 'electron/windows/miniMode.cjs']) {
    const source = fs.readFileSync(path.join(root, file), 'utf8');
    assert.match(source, /dist/);
    assert.doesNotMatch(source, /loadFile\([^)]*src/);
  }
  const main = fs.readFileSync(path.join(root, 'electron/main.cjs'), 'utf8');
  const tray = fs.readFileSync(path.join(root, 'electron/tray.cjs'), 'utf8');
  assert.match(main, /'assets', 'icon.ico'/);
  assert.match(tray, /'assets',\s*'icon.ico'/);
});
