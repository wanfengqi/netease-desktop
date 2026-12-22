'use strict';
const fs = require('node:fs/promises');
const path = require('node:path');
const mm = require('music-metadata');
const media = require('./localMedia.cjs');
const EXTENSIONS = new Set(['.mp3', '.flac', '.m4a', '.aac', '.ogg', '.opus', '.webm', '.wav', '.wma', '.ape']);
const SKIPPED = new Set(['node_modules', '.git', '$recycle.bin', 'system volume information', 'windows', 'program files', 'program files (x86)', 'appdata']);
function fallback(filePath) {
  const base = path.basename(filePath, path.extname(filePath));
  const split = base.split(/\s+-\s+/, 2);
  return { name: split.length === 2 ? split[1] : base, artistText: split.length === 2 ? split[0] : '未知歌手' };
}
async function atomicWrite(file, value) {
  const temp = file + '.' + require('node:crypto').randomUUID() + '.tmp';
  try {
    await fs.writeFile(temp, JSON.stringify(value, null, 2), {encoding:'utf8', flag:'wx', flush:true});
    await fs.rename(temp, file);
  } catch (e) {
    if (e.code !== 'EEXIST') await fs.unlink(temp).catch(()=>{});
    throw e;
  }
}
class LocalLibrary {
  constructor() { this.userData = ''; this.directories = []; this.songs = new Map(); this.progressListeners = new Set(); this.active = null; }
  init(userData) { this.userData = userData; this.file = path.join(userData, 'next-local-library.json'); }
  async load() {
    let saved = { directories: [], songs: [] };
    try { saved = JSON.parse(await fs.readFile(this.file, 'utf8')); } catch (error) { if (error.code !== 'ENOENT') console.warn('[local] load failed', error.message); }
    this.directories = Array.isArray(saved.directories) ? saved.directories.filter((x) => typeof x === 'string') : [];
    this.songs = new Map(Array.isArray(saved.songs) ? saved.songs.filter((x) => x && typeof x.localPath === 'string').map((x) => [x.localPath, x]) : []);
    for (const p of this.songs.keys()) media.registerFile(p);
    return this.state();
  }
  state() { return { ok: true, directories: [...this.directories], songs: Array.from(this.songs.values()), scanning: Boolean(this.active), progress: this.active?.progress ?? null }; }
  onProgress(fn) { this.progressListeners.add(fn); return () => this.progressListeners.delete(fn); }
  emit(progress) { if (this.active) this.active.progress = progress; for (const fn of this.progressListeners) fn({ ok: true, ...progress }); }
  async addDirectory(directory) {
    if (this.active) throw new Error('请先等待扫描完成');
    const resolved = path.resolve(directory);
    const stat = await fs.stat(resolved);
    if (!stat.isDirectory()) throw new Error('所选路径不是目录');
    if (!this.directories.includes(resolved)) this.directories.push(resolved);
    await this.save(); return this.state();
  }
  async removeDirectory(directory) {
    if (this.active) throw new Error('请先等待扫描完成');
    this.directories = this.directories.filter((x) => x !== directory);
    for (const song of this.songs.values()) if (!this.inRoots(song.localPath, this.directories)) { this.songs.delete(song.localPath); media.unregisterFile(song.localPath); }
    await this.save(); return this.state();
  }
  inRoots(file, roots) { return roots.some((root) => { const rel = path.relative(root, file); return rel === '' || (!rel.startsWith('..') && !path.isAbsolute(rel)); }); }
  async lyrics(filePath) {
    if (!this.songs.has(filePath)) return '';
    const lyricPath = filePath.slice(0, -path.extname(filePath).length) + '.lrc';
    const info = await fs.lstat(lyricPath).catch(() => null);
    if (!info?.isFile() || info.size > 1024 * 1024) return '';
    const data = await fs.readFile(lyricPath);
    if (data[0] === 0xff && data[1] === 0xfe) return data.toString('utf16le');
    try { return new TextDecoder('utf-8',{fatal:true}).decode(data); }
    catch { return new TextDecoder('gb18030').decode(data); }
  }
  async scan(options = {}) {
    if (this.active) throw new Error('已有扫描正在进行');
    const roots = this.directories;
    const active = this.active = {cancelled:false, progress:null, unavailable:[]};
    const seen = new Set(), failures = [];
    let parsed = 0, reused = 0, scanned = 0, lastUpdate = 0;
    try {
      for (const root of roots) await this.walk(root,seen,0,options.maxDepth ?? 6,active);
      const total = seen.size;
      for (const file of seen) {
        if (active.cancelled) break;
        try {
          const stat = await fs.stat(file);
          const previous = this.songs.get(file);
          if (previous && previous.mtimeMs === stat.mtimeMs && previous.size === stat.size && !previous.album?.picUrl?.startsWith('data:')) reused++;
          else {
            const song = await this.parse(file,stat,options.cover !== false);
            this.songs.set(file,song);
            media.registerFile(file);
            parsed++;
          }
        } catch (error) {
          failures.push({path:file,error:error.message});
        }
        scanned++;
        if (scanned === total || Date.now() - lastUpdate >= 90) {
          lastUpdate = Date.now();
          this.emit({current:scanned,total,parsed,reused,failed:failures.length,cancelled:active.cancelled});
        }
      }
      if (!active.cancelled) {
        for (const existing of this.songs.keys()) {
          if (seen.has(existing) || this.inRoots(existing,active.unavailable)) continue;
          this.songs.delete(existing);
          media.unregisterFile(existing);
        }
      }
      await this.save();
      return {...this.state(),scanning:false,progress:null,scanned,total,parsed,reused,failed:failures.length,
        failures,unavailable:active.unavailable,cancelled:active.cancelled};
    } finally { this.active = null; }
  }
  cancel() { if (!this.active) return false; this.active.cancelled = true; this.emit({ ...(this.active.progress ?? { current: 0, total: 0, parsed: 0, reused: 0, failed: 0 }), cancelled: true }); return true; }
  async walk(directory, files, depth, maxDepth, active) {
    if (active.cancelled || depth > maxDepth) return;
    let entries; try { entries = await fs.readdir(directory, { withFileTypes: true }); } catch { active.unavailable.push(directory); return; }
    for (const entry of entries) {
      if (active.cancelled) return;
      const full = path.join(directory, entry.name);
      if (entry.isDirectory()) { if (!SKIPPED.has(entry.name.toLowerCase()) && depth < maxDepth) await this.walk(full, files, depth + 1, maxDepth, active); }
      else if (entry.isFile() && EXTENSIONS.has(path.extname(entry.name).toLowerCase())) files.add(full);
    }
  }
  async parse(filePath, stat, withCover) {
    const data = await mm.parseFile(filePath, { duration: true, skipCovers: !withCover });
    const common = data.common; const backup = fallback(filePath); const cover = mm.selectCover(common.picture);
    const song = { id: filePath, source: 'local', localPath: filePath, name: common.title || backup.name, artistText: common.artist || common.artists?.join(' / ') || backup.artistText, artists: [{ name: common.artist || common.artists?.join(' / ') || backup.artistText }], album: { name: common.album || '', picUrl: cover && withCover ? await media.cacheArt(this.userData, cover).catch(() => '') : '' }, duration: Math.round((data.format.duration || 0) * 1000), mtimeMs: stat.mtimeMs, size: stat.size };
    return song;
  }
  async save() { await fs.mkdir(this.userData, { recursive: true }); await atomicWrite(this.file, { version: 1, directories: this.directories, songs: Array.from(this.songs.values()) }); }
}
module.exports = { LocalLibrary, atomicWrite, fallback, EXTENSIONS, SKIPPED };
