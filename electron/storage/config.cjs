'use strict';
const fs = require('node:fs');
const path = require('node:path');
const { migrateLegacyConfig, defaultConfig, normalizeEqualizer } = require('./migrate.cjs');

let file, legacy, vault, cache;
function init(dir, legacyDir = dir, safeStorage) {
  file = path.join(dir, 'tide-config.json');
  legacy = legacyDir;
  vault = safeStorage;
  cache = null;
  fs.mkdirSync(dir, { recursive: true });
  return file;
}

function read(filePath) {
  try {
    const value = JSON.parse(fs.readFileSync(filePath, 'utf8').replace(/^\uFEFF/, ''));
    if (value && typeof value === 'object' && !Array.isArray(value)) return value;
  } catch (error) {
    if (error.code !== 'ENOENT') console.warn('[config] 无法读取', path.basename(filePath));
  }
  return null;
}

const legacyPath = () => path.join(legacy, 'config.json');
const v2Path = () => path.join(legacy, 'next-config.json');
const songKey = song => song && song.id != null ? (song.source || 'netease') + ':' + song.id : '';

function importedSong(song) {
  const artists = Array.isArray(song.artists) ? song.artists : [];
  return {
    ...song,
    source: song.source || 'netease',
    name: song.name || '未命名歌曲',
    album: song.album || {name:'',picUrl:''},
    artistText: song.artistText || artists.map(a=>a?.name).filter(Boolean).join(' / '),
    artists, duration: Number(song.duration) || 0,
  };
}

function mergeSongs(primary, secondary) {
  const songs = new Map();
  for (const song of [...primary, ...secondary]) {
    const k = songKey(song);
    if (k && !songs.has(k)) songs.set(k, importedSong(song));
  }
  return [...songs.values()];
}

// 两个版本在同一台机器上交替用过。只在首次导入时按文件修改时间选活动队列。
function importPrevious() {
  const v1 = read(legacyPath());
  const v2 = read(v2Path());
  const newerV1 = v1 && (!v2 || fs.statSync(legacyPath()).mtimeMs > fs.statSync(v2Path()).mtimeMs);
  const first = migrateLegacyConfig(newerV1 ? v1 : v2).config;
  const other = migrateLegacyConfig(newerV1 ? v2 : v1).config;
  const extra = { ...v2?.extra };
  const themes = read(path.join(legacy,'themes.json'));
  const colors = [];
  for (const entry of Object.values(themes?.custom || {})) {
    const color = entry?.vars?.['--accent'];
    if (typeof color !== 'string' || !/^#[a-f0-9]{6}$/i.test(color)) continue;
    colors.push({name:String(entry.name || color).slice(0,60),color:color.toLowerCase()});
    if (newerV1 && themes.current?.toLowerCase?.() === 'custom-'+color.slice(1).toLowerCase()) {
      extra.settings={...extra.settings,theme:themes.current.toLowerCase()};
    }
  }
  if (colors.length) extra.themeColors=colors;
  if (newerV1 || !extra.queueKey) extra.queueKey = songKey(first.queue[first.queueIndex]);
  if (newerV1) delete extra.resumeTime;
  const migratedFrom = newerV1 ? legacyPath() : v2 ? v2Path() : '';
  return {
    ...first, extra, migratedFrom,
    queue: first.queue.map(importedSong),
    favorites: mergeSongs(first.favorites, other.favorites),
    recent: mergeSongs(first.recent, other.recent).slice(0, 30),
    searchHistory: [...new Set([...first.searchHistory, ...other.searchHistory])].slice(0, 20),
  };
}

function write(data) {
  const { cookie, ...stored } = data;
  if (cookie && vault?.isEncryptionAvailable()) {
    stored.encryptedCookie = vault.encryptString(cookie).toString('base64');
  }
  const temp = file + '.tmp';
  fs.writeFileSync(temp, JSON.stringify(stored), { encoding: 'utf8', flush: true });
  if (fs.existsSync(file)) {
    // 退出登录后备份也不能恢复上一次的登录态。
    if (cache?.cookie !== cookie) fs.copyFileSync(temp, file + '.bak');
    else fs.copyFileSync(file, file + '.bak');
  }
  fs.renameSync(temp, file);
}

function load() {
  if (cache) return cache;
  let stored = read(file);
  if (!stored) {
    stored = read(file + '.bak');
    if (fs.existsSync(file)) fs.renameSync(file, file + '.damaged-' + Date.now());
  }
  if (stored) {
    const { encryptedCookie, ...values } = stored;
    cache = { ...defaultConfig(), ...values, equalizer: normalizeEqualizer(values.equalizer), cookie: '' };
    if (encryptedCookie) {
      try { cache.cookie = vault.decryptString(Buffer.from(encryptedCookie,'base64')); }
      catch { console.warn('[config] 登录凭据不可用，请重新登录'); }
    }
    if (!fs.existsSync(file)) write(cache);
  } else {
    const fresh = importPrevious();
    if (fresh.migratedFrom) write(fresh);
    cache = fresh;
  }
  return cache;
}

function save(patch) {
  const current = load();
  const next = { ...current, ...patch, version: current.version, migratedFrom: current.migratedFrom, updatedAt: Date.now() };
  if (patch?.equalizer) next.equalizer = normalizeEqualizer(patch.equalizer);
  write(next);
  cache = next;
  return next;
}

function migrateReport() {
  const migrated = fs.existsSync(file);
  const source = fs.existsSync(v2Path()) ? v2Path() : legacyPath();
  return {
    status: migrated ? 'already-migrated' : fs.existsSync(source) ? 'pending-migration' : 'no-legacy',
    file: migrated ? file : source,
    keys: Object.keys(cache || {}),
  };
}
module.exports = { init, load, save, nextPath: () => file, legacyPath, migrateReport };
