import { test, expect, vi } from 'vitest';
import { createRequire } from 'node:module';
import { mkdtemp, readFile, rm, readdir } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import path from 'node:path';

test('另存歌单使用用户选择的 JSON 文件，取消或无效数据均不写盘', async () => {
  const require = createRequire(import.meta.url);
  const dir = await mkdtemp(path.join(tmpdir(),'tide-save-'));
  const electron = require.resolve('electron');
  const cached = require.cache[electron];
  const showSaveDialog = vi.fn();
  const handlers = {};
  try {
    require.cache[electron] = {loaded:true,exports:{
      app:{getPath:()=>dir},
      ipcMain:{handle:(name,fn)=>{handlers[name]=fn}},
      dialog:{showSaveDialog},
    }};
    await require('../../ipc/s7.cjs').registerAll(()=>undefined);
    const save = handlers['dialog:savePlaylist'];
    const filePath = path.join(dir,'导出.json');
    const json = JSON.stringify({kind:'netease-desktop/playlist',name:'示例/歌单',songs:[]});
    expect((await save(null,'{}')).ok).toBe(false);
    expect(showSaveDialog).not.toHaveBeenCalled();
    showSaveDialog.mockResolvedValueOnce({canceled:true}).mockResolvedValueOnce({filePath:filePath+'.txt'}).mockResolvedValueOnce({filePath});
    expect(await save(null,json)).toEqual({ok:true,canceled:true});
    expect(showSaveDialog.mock.calls[0][1].defaultPath).toBe('示例_歌单.json');
    expect((await save(null,json)).ok).toBe(false);
    expect(await readdir(dir)).toEqual([]);
    expect(await save(null,json)).toEqual({ok:true,canceled:false});
    expect(JSON.parse(await readFile(filePath,'utf8'))).toEqual(JSON.parse(json));
  } finally {
    if (cached) require.cache[electron] = cached;
    else delete require.cache[electron];
    await rm(dir,{recursive:true,force:true});
  }
});