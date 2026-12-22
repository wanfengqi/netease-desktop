const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const {randomBytes} = require('node:crypto');
const {spawn} = require('node:child_process');
const {createInterface} = require('node:readline');
const {once} = require('node:events');
const {isBuiltin} = require('node:module');
const output = path.resolve(__dirname,'../release/3.1/Windows-x64');

test('精简版的文件、运行库和大小', () => {
  const files = fs.readdirSync(output,{recursive:true}).filter(p=>fs.statSync(path.join(output,p)).isFile());
  const bytes=files.reduce((n,p)=>n+fs.statSync(path.join(output,p)).size,0);
  for (const file of ['晚风音乐.exe','service.cjs','WebView2Loader.dll','bridge.js','ui/index.html','ui/mini.html','ui/lyric.html']) {
    assert.ok(fs.existsSync(path.join(output,file)),file);
  }
  assert.ok(bytes<3*1024*1024,bytes+' bytes');
  assert.ok(files.every(f=>!/(node_modules|\.asar|chrome|node\.exe|tide-config|user\.key|\.log$|\.map$)/i.test(f)));
  const service = fs.readFileSync(path.join(output,'service.cjs'),'utf8');
  for (const [,name] of service.matchAll(/require\([\x22\x27\x60]([^\x22\x27\x60]+)[\x22\x27\x60]\)/g)) {
    assert.ok(isBuiltin(name),'external dependency: '+name);
  }
  assert.ok(fs.readFileSync(path.join(output,'晚风音乐.exe')).includes(fs.readFileSync(path.join(output,'ui/icon.png'))));
});

test('独立运行服务，验证迁移、持久化、空参数扫描和接口权限',{timeout:20000},async t=>{
  const root=fs.mkdtempSync(path.join(os.tmpdir(),'wanfeng-'));
  const old=path.join(root,'旧版'),dir=path.join(root,'配置'),music=path.join(root,'测试 音乐');
  const service=path.join(root,'service.cjs');
  const key=randomBytes(32).toString('base64');
  const config=path.join(dir,'tide-config.json');
  let child, lines, serial=0;
  t.after(async()=>{
    if (child && child.exitCode===null) { child.kill(); await once(child,'exit'); }
    fs.rmSync(root,{recursive:true});
  });
  fs.mkdirSync(old); fs.mkdirSync(music);
  fs.copyFileSync(path.join(output,'service.cjs'),service);
  const prev=JSON.stringify({cookie:'do-not-import',encryptedCookie:'previous',volume:0.42,extra:{resumeTime:32},
    favorites:[{source:'netease',id:2,name:'测试'}],queue:[]});
  fs.writeFileSync(path.join(old,'tide-config.json'),prev);
  fs.writeFileSync(path.join(old,'next-local-library.json'),JSON.stringify({directories:[music],songs:[]}));
  const wav=Buffer.alloc(8044);
  wav.write('RIFF');wav.writeUInt32LE(8036,4);wav.write('WAVEfmt ',8);wav.writeUInt32LE(16,16);
  wav.writeUInt16LE(1,20);wav.writeUInt16LE(1,22);wav.writeUInt32LE(8000,24);wav.writeUInt32LE(8000,28);
  wav.writeUInt16LE(1,32);wav.writeUInt16LE(8,34);wav.write('data',36);wav.writeUInt32LE(8000,40);
  const file=path.join(music,'曲目.wav');fs.writeFileSync(file,wav);
  const send=(tag,data)=>child.stdin.write(tag+JSON.stringify(data)+'\n');
  async function receive(filter) {
    for (;;) {
      const {value,done}=await lines.next();
      assert.ok(!done,'music service exited');
      const msg=JSON.parse(value.replace(/^!/,''));
      if (filter(msg)) return msg;
    }
  }
  async function start(){
    child=spawn(process.execPath,[service,dir,'3.1.0'],{windowsHide:true,cwd:root,env:{...process.env,NODE_PATH:''}});
    child.stderr.resume();
    lines=createInterface({input:child.stdout})[Symbol.asyncIterator]();
    send('+',{previous:old,key});
    assert.equal((await receive(x=>x.op)).op,'ready');
  }
  async function request(channel,...args) {
    const id=++serial;
    send('?',{id,channel,args});
    const result=await receive(x=>x.id===id);
    assert.ok(!result.error,result.error);
    return result.value;
  }
  async function end(){
    send('-',{maximized:false});
    await receive(x=>x.op==='closed');
    const exit=once(child,'exit');
    child.stdin.end();
    assert.equal((await exit)[0],0);
  }
  await start();
  const state=await request('config:load');
  assert.deepEqual([state.volume,state.favorites.length,state.extra.resumeTime,state.cookie],[.42,1,32,'']);
  assert.equal((await request('netease:request',{path:'/not-allowed'})).status,400);
  assert.equal((await request('migu:call',{method:'__proto__'})).ok,false);
  const qr=await request('netease:request',{path:'/login/qr/create',params:{key:'fixture',qrimg:true}});
  assert.match(qr.body.data.qrimg,/^data:image\/png/);
  const scan=await request('local:scan',null);
  assert.equal(scan.parsed,1);
  assert.equal((await request('local:scan',null)).reused,1);
  assert.equal(await request('local:media-url',config,'bad'),null);
  assert.match(await request('local:media-url',file,''),/^local-media:\/\/audio\/[0-9a-f]{32}$/);
  await request('config:save',{volume:.62,cookie:'fixture-only'});
  await end();
  for(const name of [config,config+'.bak'])assert.doesNotMatch(fs.readFileSync(name,'utf8'),/fixture-only|do-not-import|previous/);
  await start();
  const saved=await request('config:load');
  assert.equal(saved.volume,.62); assert.equal(saved.cookie,'fixture-only');
  await end();
  assert.equal(fs.readFileSync(path.join(old,'tide-config.json'),'utf8'),prev);
});
