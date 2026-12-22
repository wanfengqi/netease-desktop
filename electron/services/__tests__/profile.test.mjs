import { test, expect, afterEach, beforeEach } from 'vitest';
import { createRequire } from 'node:module';
import fs from 'node:fs';
import path from 'node:path';
import os from 'node:os';
const config = createRequire(import.meta.url)('../../storage/config.cjs');
let dir;
let old;
const a = { source: 'netease', id: 4, name: 'A' };
const b = { source: 'migu', id: 4, name: 'B' };
const vault = { isEncryptionAvailable: () => true, encryptString: v => Buffer.from(v), decryptString: b => b.toString() };
const write = (name,value) => fs.writeFileSync(path.join(old,name), JSON.stringify(value));
beforeEach(()=>{
  dir=fs.mkdtempSync(path.join(os.tmpdir(),'tide-profile-'));
  old=path.join(dir,'old');
  fs.mkdirSync(old);
  config.init(dir,old,vault);
});
afterEach(()=>fs.rmSync(dir,{recursive:true,force:true}));
test('最新的旧版队列与新版歌单合并一次，保留两端收藏，登录信息不以明文写回',()=>{
  write('next-config.json',{version:2,queue:[a],favorites:[a],extra:{playlists:'[]',queueKey:'netease:4'}});
  write('config.json',{queue:[a,b],queueIndex:1,favorites:[b,a],cookie:'fixture-cookie',volume:0.4});
  fs.utimesSync(path.join(old,'next-config.json'),new Date(1),new Date(1));
  expect(config.load()).toMatchObject({queue:[a,b],favorites:[b,a],volume:0.4,extra:{playlists:'[]',queueKey:'migu:4'}});
  config.save({volume:0.3});
  expect(fs.readFileSync(config.nextPath(),'utf8')).not.toContain('fixture-cookie');
  expect(JSON.parse(fs.readFileSync(path.join(old,'config.json'),'utf8')).volume).toBe(0.4);
  write('config.json',{favorites:[]});
  config.init(dir,old,vault);
  expect(config.load()).toMatchObject({cookie:'fixture-cookie',volume:0.3,favorites:[b,a]});
  config.save({cookie:''});
  config.init(dir,old,vault);
  expect(config.load().cookie).toBe('');
});
test('若 2.0 使用时间更晚，按它的跨源曲目标识恢复',()=>{
  write('config.json',{queue:[a],favorites:[a]});
  fs.utimesSync(path.join(old,'config.json'),new Date(1),new Date(1));
  write('next-config.json',{version:2,queue:[b,a],favorites:[b],extra:{queueKey:'migu:4'}});
  expect(config.load()).toMatchObject({queue:[b,a],favorites:[b,a],extra:{queueKey:'migu:4'}});
});
test('保存失败时保留磁盘数据和内存快照，意外截断时可从备份恢复',()=>{
  config.save({favorites:[a]});
  config.save({volume:0.35});
  fs.writeFileSync(config.nextPath(),'{');
  config.init(dir,old,vault);
  expect(config.load().favorites).toEqual([a]);
});

test('旧版原始收藏的歌手字段被规范化，缺失专辑的记录可安全显示',()=>{
  write('config.json',{favorites:[{id:1,name:'A',artists:[{name:'one'},{name:'two'}]}]});
  expect(config.load().favorites[0]).toMatchObject({source:'netease',artistText:'one / two',album:{name:'',picUrl:''}});
});
test('写入失败不会覆盖上一份可用配置',()=>{
  config.save({volume:0.45});
  const original = fs.readFileSync(config.nextPath(),'utf8');
  fs.mkdirSync(config.nextPath()+'.tmp');
  expect(()=>config.save({volume:0.9})).toThrow();
  expect(config.load().volume).toBe(0.45);
  expect(fs.readFileSync(config.nextPath(),'utf8')).toBe(original);
});

test('导入原版自定义色，但不执行旧样式或保留无效色值',()=>{
  write('config.json',{queue:[a]});
  write('themes.json',{current:'custom-123456',custom:{
    'custom-123456':{name:'海风',vars:{'--accent':'#123456','--bg':'url(external)'}},
    'custom-bad':{name:'错误',vars:{'--accent':'foo'}},
  }});
  const data=config.load();
  expect(data.extra.themeColors).toEqual([{name:'海风',color:'#123456'}]);
  expect(data.extra.settings.theme).toBe('custom-123456');
});
