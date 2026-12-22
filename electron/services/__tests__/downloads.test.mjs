import { vi } from 'vitest';
vi.mock('electron', () => ({ protocol: { handle: vi.fn(), registerSchemesAsPrivileged: vi.fn() }, net: { fetch: vi.fn() } }));
import { describe, it, expect, beforeEach, afterEach } from 'vitest';
import { createRequire } from 'node:module';
const require = createRequire(import.meta.url);
const fs = require('node:fs/promises'); const os = require('node:os'); const path = require('node:path'); const http = require('node:http'); const { Downloads, safeName } = require('../downloads.cjs');
const payload = Buffer.from('RIFF-small-valid-fixture-data'); let root; let server; let base; let downloads; let events;
beforeEach(async () => { root = await fs.mkdtemp(path.join(os.tmpdir(), 's7-download-')); downloads = new Downloads(); downloads.init(path.join(root, 'userdata')); await downloads.load(); await downloads.setDirectory(path.join(root, 'music')).catch(async () => { await fs.mkdir(path.join(root, 'music')); await downloads.setDirectory(path.join(root, 'music')); }); events = []; downloads.onProgress((x) => events.push(x.record)); server = http.createServer((req, res) => { if(req.url==='/login'){res.writeHead(200,{'Content-Type':'text/html'});res.end('login');return;} if(req.url==='/redirect'){res.writeHead(302,{Location:'/ok'});res.end();return;} if (req.url === '/missing') { res.writeHead(404); res.end('no'); return; } if (req.url === '/empty') { res.writeHead(200, { 'Content-Length': 0 }); res.end(); return; } if (req.url === '/truncated') { res.writeHead(200, { 'Content-Length': payload.length + 30 }); res.write(payload); setTimeout(() => res.destroy(), 10); return; } if (req.url === '/slow') { res.writeHead(200, { 'Content-Length': payload.length + 2000 }); res.write(payload); return; } res.writeHead(200, { 'Content-Length': payload.length }); res.end(payload); }); await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve)); base = 'http://127.0.0.1:' + server.address().port; });
afterEach(async () => { for (const controller of downloads.controllers.values()) controller.abort(); await downloads.idle(); await new Promise((resolve) => server.close(resolve)); await fs.rm(root, { recursive: true, force: true }); });
function song(name = 'Offline Test', id = '1') { return { id, source: 'netease', name, artistText: 'Fixture Artist', artists: [{ name: 'Fixture Artist' }], album: { name: 'Fixture' }, duration: 500 }; }
describe('download service local HTTP integration', () => {
  it('downloads atomically, reports progress and persists no URL', async () => { const result = downloads.start([{ song: song(), url: base + '/ok' }]); await downloads.idle(); const record = downloads.records.get('netease:1'); expect(record.status).toBe('completed'); expect(record.size).toBe(payload.length); expect(record.sha256).toHaveLength(64); expect(events.some((x) => x.status === 'downloading' && x.received > 0)).toBe(true); const files = await fs.readdir(path.join(root, 'music')); expect(files).toHaveLength(1); expect(await fs.readFile(record.localPath)).toEqual(payload); const saved = await fs.readFile(downloads.file, 'utf8'); expect(saved).not.toContain(base); expect(saved).not.toContain('urlForRun'); expect(result.added).toHaveLength(1); });
  it('fails 404 and truncation without final files or part files', async () => { downloads.start([{ song: song('missing', '404'), url: base + '/missing' }, { song: song('truncated', 'cut'), url: base + '/truncated' }, { song: song('empty', 'empty'), url: base + '/empty' }]); await downloads.idle(); expect(downloads.records.get('netease:404').status).toBe('failed'); expect(downloads.records.get('netease:404').error).toBe('HTTP 404'); expect(downloads.records.get('netease:cut').status).toBe('failed'); expect(downloads.records.get('netease:empty').status).toBe('failed'); expect(await fs.readdir(path.join(root, 'music'))).toEqual([]); });
  it('cancels an active transfer and leaves no success or temporary file', async () => { downloads.start([{ song: song('cancel'), url: base + '/slow' }]); await new Promise((resolve) => { const off = downloads.onProgress((x) => { if (x.record.id === 'netease:1' && x.record.received > 0) { off(); resolve(); } }); }); expect(downloads.cancel('netease:1')).toBe(true); await downloads.idle(); expect(downloads.records.get('netease:1').status).toBe('cancelled'); expect(await fs.readdir(path.join(root, 'music'))).toEqual([]); });
  it('retries a failed download and removes record and completed file', async () => { downloads.start([{ song: song(), url: base + '/missing' }]); await downloads.idle(); downloads.retry('netease:1', base + '/ok'); await downloads.idle(); expect(downloads.records.get('netease:1').status).toBe('completed'); const target = downloads.records.get('netease:1').localPath; await downloads.remove('netease:1', true); expect(downloads.records.size).toBe(0); await expect(fs.stat(target)).rejects.toMatchObject({ code: 'ENOENT' }); });
  it('sanitizes path traversal and reserved filename characters', async () => { const evil = song('../../..\\evil:*?'); const target = downloads.targetFor(evil); expect(path.dirname(target)).toBe(path.resolve(downloads.directory)); expect(path.basename(target)).not.toContain('..'); expect(safeName('..')).toBe('未命名'); });
});

describe('file ownership and cancellation',()=>{
  it('preserves existing files, including a late collision, and does not expose temporary URLs',async()=>{
    const url=base+'/ok.mp3?secret=ephemeral';
    const target=downloads.targetFor(song(),downloads.directory,url);
    await fs.writeFile(target,'original');
    const started=downloads.start([{song:song(),url}]);
    expect(JSON.stringify([started,downloads.list(),events])).not.toContain('ephemeral');
    await downloads.idle();
    expect(await fs.readFile(target,'utf8')).toBe('original');
    const record=downloads.records.get('netease:1');
    expect(record.status).toBe('completed');
    expect(record.localPath).not.toBe(target);
    expect(downloads.start([{song:song(),url}]).added).toHaveLength(0);
    const second=downloads.start([{song:song('late','late'),url}]);
    const late=second.added[0].localPath;
    await fs.writeFile(late,'appeared later');
    await downloads.idle();
    expect(await fs.readFile(late,'utf8')).toBe('appeared later');
  });
  it('does not delete a replacement or a file at the path of an interrupted transfer',async()=>{
    downloads.start([{song:song(),url:base+'/ok'},{song:song('bad',2),url:base+'/missing'}]);
    await downloads.idle();
    const done=downloads.records.get('netease:1'),failed=downloads.records.get('netease:2');
    for(const row of [done,failed]){
      await fs.writeFile(row.localPath,'personal file');
      await expect(downloads.remove(row.id,true)).rejects.toThrow();
      expect(await fs.readFile(row.localPath,'utf8')).toBe('personal file');
      await downloads.remove(row.id,false);
    }
  });
  it('can cancel immediately and retry a queued record without reviving stale work',async()=>{
    const items=[1,2,3].map(id=>({song:song('same',id),url:base+'/slow'}));
    downloads.start(items);
    expect(downloads.cancel('netease:3')).toBe(true);
    downloads.retry('netease:3',base+'/ok');
    expect(downloads.cancel('netease:1')).toBe(true);
    expect(downloads.cancel('netease:2')).toBe(true);
    await downloads.idle();
    expect(downloads.records.get('netease:3').status).toBe('completed');
    expect(await fs.readdir(downloads.directory)).toHaveLength(1);
  });
  it('follows relative redirects, rejects HTML and refuses executable extensions',async()=>{
    downloads.start([{song:song('redirect'),url:base+'/redirect'},{song:song('page',2),url:base+'/login'}]);
    await downloads.idle();
    expect(downloads.records.get('netease:1').status).toBe('completed');
    expect(downloads.records.get('netease:2').status).toBe('failed');
    expect(downloads.targetFor({...song(),format:'.exe'})).not.toMatch(/\.exe$/i);
  });
});
