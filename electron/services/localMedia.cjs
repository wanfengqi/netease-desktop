'use strict';
const crypto = require('node:crypto');
const fs = require('node:fs/promises');
const {createReadStream} = require('node:fs');
const {Readable} = require('node:stream');
const path = require('node:path');
const files = new Map();
const tokens = new Map();

function registerPrivileges() {
  require('electron').protocol.registerSchemesAsPrivileged([{scheme:'local-media', privileges:{standard:true,secure:true,corsEnabled:true,supportFetchAPI:true,stream:true}}]);
}
function registerFile(filePath) {
  if (tokens.has(filePath)) return tokens.get(filePath);
  const token = crypto.randomBytes(16).toString('hex');
  files.set(token, filePath);
  tokens.set(filePath, token);
  return token;
}
function unregisterFile(filePath) {
  files.delete(tokens.get(filePath));
  tokens.delete(filePath);
}
async function mediaUrl(filePath) {
  if (!filePath) return null;
  const stat = await fs.stat(filePath).catch(() => null);
  return stat?.isFile() ? 'local-media://audio/' + registerFile(filePath) : null;
}
async function cacheArt(dir, cover) {
  if (!cover?.data || cover.data.length > 16*1024*1024) return '';
  const name = crypto.createHash('sha256').update(cover.data).digest('hex') + '.jpg';
  const folder = path.join(dir, 'covers');
  const file = path.join(folder,name);
  const url = 'local-media://cover/' + name;
  if (await fs.stat(file).catch(()=>null)) return url;
  const image = require('electron').nativeImage.createFromBuffer(Buffer.from(cover.data));
  if (image.isEmpty()) return '';
  await fs.mkdir(folder,{recursive:true});
  const {width,height} = image.getSize();
  const thumb = Math.max(width,height) <= 600 ? image : image.resize(width>height ? {width:600} : {height:600});
  await fs.writeFile(file, thumb.toJPEG(85));
  return url;
}
const audioTypes = {
  '.mp3':'audio/mpeg','.mp4':'audio/mp4','.m4a':'audio/mp4','.wav':'audio/wav','.flac':'audio/flac',
  '.aac':'audio/aac','.ogg':'audio/ogg','.opus':'audio/ogg','.webm':'audio/webm','.wma':'audio/x-ms-wma','.ape':'audio/ape',
};
// Chromium 根据 206 和 Content-Range 判断可定位范围。直接转发 file: 请求会得到 0 秒的可定位区间。
async function audioResponse(file,range,signal) {
  const info=await fs.stat(file).catch(()=>null);
  if (!info?.isFile()) return new Response(null,{status:404});
  const {size}=info;
  const headers={'Accept-Ranges':'bytes','Content-Type':audioTypes[path.extname(file).toLowerCase()] || 'application/octet-stream','Cache-Control':'no-store'};
  let start=0,end=size-1;
  if (range) {
    const parts=/^bytes=(\d*)-(\d*)$/i.exec(range);
    if(parts?.[1]){
      start=Number(parts[1]);
      if(parts[2]) end=Math.min(end,Number(parts[2]));
    } else if(parts?.[2]) start=Math.max(0,size-Number(parts[2]));
    else start=size;
    if(start>end || start>=size){
      return new Response(null,{status:416,headers:{...headers,'Content-Range':'bytes */'+size,'Content-Length':'0'}});
    }
    headers['Content-Range']='bytes '+start+'-'+end+'/'+size;
  }
  headers['Content-Length']=String(end-start+1);
  const body=size?Readable.toWeb(createReadStream(file,{start,end,signal}), {strategy:{highWaterMark:4}}):null;
  return new Response(body,{status:range?206:200,headers});
}
function handleRequests(dir) {
  require('electron').protocol.handle('local-media', request => {
    const url = new URL(request.url);
    const token = url.pathname.slice(1);
    let file = url.hostname === 'audio' ? files.get(token) : null;
    if (url.hostname === 'cover' && /^[a-f0-9]{64}\.jpg$/.test(token)) file = path.join(dir,'covers',token);
    if (!file) return new Response('Not registered', {status:403});
    if (url.hostname==='audio') return audioResponse(file,request.headers.get('range'),request.signal);
    return fs.readFile(file).then(data=>new Response(data,{headers:{
      'Content-Type':'image/jpeg','Access-Control-Allow-Origin':'*','Cache-Control':'public, max-age=86400, immutable',
    }}),()=>new Response(null,{status:404}));
  });
}
module.exports = { registerPrivileges, registerFile, unregisterFile, mediaUrl, handleRequests, cacheArt, audioResponse };
