'use strict';
const { dialog, shell, session } = require('electron');
const { LocalLibrary, atomicWrite } = require('../services/localLibrary.cjs');
const { Downloads } = require('../services/downloads.cjs');
const media = require('../services/localMedia.cjs');
const library = new LocalLibrary();
const downloads = new Downloads(file => shell.trashItem(file));
async function ok(run) { try { return await run(); } catch(error) { return {ok:false,error:error.message || String(error)}; } }
async function registerAll(getWindow) {
  library.init(require('electron').app.getPath('userData'));
  downloads.init(require('electron').app.getPath('userData'));
  const { ipcMain } = require('electron');
  await Promise.all([library.load(), downloads.load()]);
  library.onProgress((progress) => getWindow()?.webContents.send('local:progress', progress));
  downloads.onProgress((payload) => getWindow()?.webContents.send('downloads:progress', payload));
  ipcMain.handle('dialog:chooseDir', async (_event, options) => { const result = await dialog.showOpenDialog(getWindow(), { properties: ['openDirectory', 'createDirectory'], title: options?.title || '选择目录' }); return result.canceled ? null : result.filePaths[0] || null; });
  ipcMain.handle('dialog:savePlaylist', (_event, json) => ok(async () => {
    if (typeof json !== 'string' || Buffer.byteLength(json)>16*1024*1024) throw Error('歌单过大，请精简封面或分批保存');
    const data = JSON.parse(json);
    if (data?.kind !== 'netease-desktop/playlist' || !Array.isArray(data.songs)) throw Error('无效的歌单文件');
    const name = String(data.name || '').replace(/[\\/:*?"<>|\x00-\x1f]/g,'_').trim().slice(0,80);
    const {canceled, filePath} = await dialog.showSaveDialog(getWindow(), {
      title:'另存歌单', defaultPath:(name || '歌单')+'.json', filters:[{name:'歌单文件',extensions:['json']}],
    });
    if (canceled || !filePath) return {ok:true,canceled:true};
    if (!filePath.toLowerCase().endsWith('.json')) throw Error('请保存为 .json 文件');
    await atomicWrite(filePath,data);
    return {ok:true,canceled:false};
  }));
  ipcMain.handle('app:storage',async()=>({
    cacheBytes:await session.defaultSession.getCacheSize(),
    count:library.songs.size,
    localBytes:Array.from(library.songs.values()).reduce((n,song)=>n+(song.size||0),0),
  }));
  ipcMain.handle('local:state', () => library.state());
  ipcMain.handle('local:add-directory', (_event, directory) => ok(() => library.addDirectory(directory)));
  ipcMain.handle('local:remove-directory', (_event, directory) => ok(() => library.removeDirectory(directory)));
  ipcMain.handle('local:scan', (_event, options) => ok(() => library.scan(options ?? {})));
  ipcMain.handle('local:cancel', () => library.cancel());
  ipcMain.handle('local:lyrics', (_event,filePath) => library.lyrics(filePath));
  ipcMain.handle('local:media-url', (_event, filePath, key) => {
    if (library.songs.has(filePath)) return media.mediaUrl(filePath);
    const record = downloads.records.get(key);
    if (record?.status === 'completed') return media.mediaUrl(record.localPath);
    return null;
  });
  ipcMain.handle('downloads:list', () => downloads.list());
  ipcMain.handle('downloads:set-directory', (_event, directory) => ok(() => downloads.setDirectory(directory)));
  ipcMain.handle('downloads:start', (_event, items) => ok(() => downloads.start(items)));
  ipcMain.handle('downloads:cancel', (_event, id) => downloads.cancel(id));
  ipcMain.handle('downloads:retry', (_event, id, url) => ok(() => downloads.retry(id, url)));
  ipcMain.handle('downloads:remove', (_event, id, deleteFile) => ok(() => downloads.remove(id, Boolean(deleteFile))));
  return { local: library, downloads };
}
module.exports = { registerAll, library, downloads };
