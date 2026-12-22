'use strict';
const {createReadStream,createWriteStream,existsSync,constants}=require('node:fs');
const fs=require('node:fs/promises');
const path=require('node:path');
const http=require('node:http');
const https=require('node:https');
const crypto=require('node:crypto');
const {pipeline}=require('node:stream/promises');
const media=require('./localMedia.cjs');

function safeName(value) {
  const name=String(value || '').replace(/[<>:"/\\|?*\x00-\x1f]/g,'_').replace(/\.{2,}/g,'_').slice(0,96).replace(/[. ]+$/g,'').trim();
  return !name || /^_+$/.test(name) ? '未命名' : name;
}
function safeExtension(value) {
  const ext=String(value || '').toLowerCase().replace(/^\.?/,'.');
  return /^\.(mp3|flac|m4a|mp4|aac|ogg|opus|webm|wav|wma|ape)$/.test(ext) ? ext : '.audio';
}
function parseUrl(url) {
  const value=new URL(url);
  if (!['http:','https:'].includes(value.protocol) || value.username || value.password) throw new Error('只允许 HTTP(S) 下载地址');
  return value;
}
async function publish(temp,target) {
  // 保留同名文件，包括从排队到写完这段时间内由其他程序创建的文件。
  try { await fs.link(temp,target); }
  catch (error) {
    if (!['EPERM','ENOSYS','ENOTSUP','EXDEV','EINVAL'].includes(error.code)) throw error;
    await fs.copyFile(temp,target,constants.COPYFILE_EXCL);
  }
}
class Downloads {
  constructor(deleteFile=fs.unlink) {
    this.records=new Map();
    this.controllers=new Map();
    this.listeners=new Set();
    this.running=0;
    this.pending=[];
    this.directory='';
    this.deleteFile=deleteFile;
    this.saving=Promise.resolve();
  }
  init(userData) {this.userData=userData;this.file=path.join(userData,'next-downloads.json')}
  async load() {
    let saved;
    try { saved=JSON.parse(await fs.readFile(this.file,'utf8')); }
    catch (error) {
      if (error.code!=='ENOENT') console.warn('[downloads] 记录读取失败');
      return this.list();
    }
    this.directory=typeof saved?.directory==='string' ? saved.directory : '';
    for(const row of Array.isArray(saved?.records)?saved.records:[]) {
      if(!row || typeof row.id!=='string'|| !row.song || typeof row.localPath!=='string' || !path.isAbsolute(row.localPath)) continue;
      const record={...row};
      delete record.urlForRun;
      if (record.status==='completed') media.registerFile(record.localPath);
      else if(record.status!=='cancelled' && record.status!=='failed') {
        Object.assign(record,{status:'failed',error:'上次下载中断，请重试',received:0,progress:0});
      }
      this.records.set(record.id,record);
    }
    return this.list();
  }
  list(){return {ok:true,directory:this.directory,records:[...this.records.values()]}}
  onProgress(fn){this.listeners.add(fn);return ()=>this.listeners.delete(fn)}
  notify(record) {
    record.updatedAt=Date.now();
    for(const fn of this.listeners) fn({ok:true,record:{...record}});
  }
  async setDirectory(directory) {
    if(!directory || !path.isAbsolute(directory)) throw Error('请选择下载目录');
    const resolved=path.resolve(directory);
    if(!(await fs.stat(resolved)).isDirectory()) throw Error('下载路径不是目录');
    this.directory=resolved;
    await this.save();
    return this.list();
  }
  targetFor(song,directory=this.directory,url='') {
    if(!directory) throw Error('请先选择下载目录');
    const ext=safeExtension(song.format || path.extname(new URL(url,'http://download.invalid').pathname));
    return path.join(path.resolve(directory),safeName(song.artistText)+' - '+safeName(song.name)+ext);
  }
  start(items,directory=this.directory) {
    if(!Array.isArray(items) || !items.length) throw Error('没有可下载的歌曲');
    for(const item of items) {
      if(!item?.song?.id || !['netease','migu'].includes(item.song.source) || typeof item.url!=='string') throw Error('下载参数不完整');
      parseUrl(item.url);
    }
    const added=[];
    const used=new Set([...this.records.values()].filter(r=>['queued','downloading','completed'].includes(r.status)).map(r=>r.localPath.toLowerCase()));
    for(const {song,url} of items) {
      const id=song.source+':'+song.id;
      const old=this.records.get(id);
      if(old && ['queued','downloading','completed'].includes(old.status)) continue;
      const base=this.targetFor(song,directory,url);
      const {dir,name,ext}=path.parse(base);
      let target=base;
      for(let i=2;used.has(target.toLowerCase()) || existsSync(target);i++) target=path.join(dir,name+' ('+i+')'+ext);
      used.add(target.toLowerCase());
      const record={id,song:{...song,localPath:target},status:'queued',progress:0,received:0,total:0,localPath:target,size:0,sha256:'',error:'',createdAt:old?.createdAt||Date.now(),updatedAt:Date.now()};
      this.records.set(id,record);
      this.pending.push({record,url});
      added.push(record);
      this.notify(record);
    }
    this.persist();
    this.pump();
    return {...this.list(),added};
  }
  retry(id,url) {
    const record=this.records.get(id);
    if(!record) throw Error('下载记录不存在');
    return this.start([{song:record.song,url}]);
  }
  pump() {
    while(this.running<2 && this.pending.length) {
      const {record,url}=this.pending.shift();
      if(this.records.get(record.id)!==record || record.status!=='queued') continue;
      this.running++;
      void this.download(record,url).finally(()=>{this.running--;this.pump()});
    }
  }
  async request(url,signal,remaining=5) {
    const parsed=parseUrl(url);
    const client=parsed.protocol==='https:'?https:http;
    const response=await new Promise((resolve,reject)=>{
      const req=client.get(parsed,{signal,headers:{'User-Agent':'netease-desktop/3.0'}},resolve);
      req.setTimeout(20000,()=>req.destroy(Error('下载连接超时')));
      req.once('error',reject);
    });
    if([301,302,303,307,308].includes(response.statusCode) && response.headers.location) {
      response.resume();
      if(!remaining) throw Error('下载地址重定向次数过多');
      return this.request(new URL(response.headers.location,parsed),signal,remaining-1);
    }
    return response;
  }
  async download(record,url) {
    const controller=new AbortController();
    this.controllers.set(record.id,controller);
    record.status='downloading';
    this.notify(record);
    const temp=record.localPath+'.part-'+crypto.randomBytes(8).toString('hex');
    let response;
    try {
      await fs.mkdir(path.dirname(record.localPath),{recursive:true});
      response=await this.request(url,controller.signal);
      if(response.statusCode!==200) throw Error('HTTP '+response.statusCode);
      if(/^(text\/|application\/(json|xml|xhtml))/i.test(response.headers['content-type'] || '')) throw Error('返回内容不是音频');
      const length=Number(response.headers['content-length']);
      record.total=Number.isFinite(length)&&length>0?length:0;
      const hash=crypto.createHash('sha256');
      let last=0;
      response.on('data',chunk=>{
        hash.update(chunk);
        record.received+=chunk.length;
        record.progress=record.total ? Math.min(1,record.received/record.total) : 0;
        if(Date.now()-last>=175){this.notify(record);last=Date.now()}
      });
      await pipeline(response,createWriteStream(temp,{flags:'wx',flush:true}),{signal:controller.signal});
      if(!record.received) throw Error('下载内容为空');
      if(record.total && record.received!==record.total) throw Error('下载不完整');
      controller.signal.throwIfAborted();
      this.controllers.delete(record.id);
      await publish(temp,record.localPath);
      Object.assign(record,{status:'completed',progress:1,size:record.received,sha256:hash.digest('hex')});
      media.registerFile(record.localPath);
    } catch(error) {
      const cancelled=controller.signal.aborted;
      record.status=cancelled?'cancelled':'failed';
      record.error=cancelled?'已取消':error.code==='EEXIST'?'出现同名文件，请重试':String(error.message).replace(/https?:\/\/\S+/gi,'[下载地址]');
    } finally {
      response?.destroy();
      this.controllers.delete(record.id);
      await fs.unlink(temp).catch(()=>{});
      this.notify(record);
      await this.persist();
    }
  }
  cancel(id) {
    const record=this.records.get(id);
    if(!record) return false;
    if(record.status==='queued') {
      record.status='cancelled';record.error='已取消';
      this.pending=this.pending.filter(item=>item.record!==record);
      this.notify(record);this.persist();
      return true;
    }
    const controller=this.controllers.get(id);
    if(!controller) return false;
    controller.abort();
    return true;
  }
  async remove(id,deleteFile) {
    const record=this.records.get(id);
    if(!record) throw Error('下载记录不存在');
    if(['queued','downloading'].includes(record.status)) throw Error('请先取消下载');
    if(deleteFile) {
      if(record.status!=='completed' || !record.sha256) throw Error('无法确认文件来源，仅可移除记录');
      const stat=await fs.lstat(record.localPath).catch(error=>{if(error.code!=='ENOENT')throw error});
      if(stat) {
        if(!stat.isFile() || stat.size!==record.size) throw Error('文件已变更，仅可移除记录');
        const hash=crypto.createHash('sha256');
        for await(const chunk of createReadStream(record.localPath)) hash.update(chunk);
        if(hash.digest('hex')!==record.sha256) throw Error('文件已变更，仅可移除记录');
        await this.deleteFile(record.localPath);
      }
    }
    media.unregisterFile(record.localPath);
    this.records.delete(id);
    await this.save();
    return this.list();
  }
  async idle() {
    while(this.running || this.pending.length) await new Promise(resolve=>setTimeout(resolve,10));
    await this.saving;
  }
  persist() {
    return this.save().catch(()=>console.warn('[downloads] 下载记录保存失败'));
  }
  save() {
    const next=this.saving.then(async()=>{
      await fs.mkdir(this.userData,{recursive:true});
      const temp=this.file+'.'+process.pid+'.tmp';
      await fs.writeFile(temp,JSON.stringify({version:1,directory:this.directory,records:[...this.records.values()]}),'utf8');
      await fs.rename(temp,this.file);
    });
    this.saving=next.catch(()=>{});
    return next;
  }
}
module.exports={Downloads,safeName,safeExtension};
