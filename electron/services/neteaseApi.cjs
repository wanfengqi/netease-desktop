'use strict';
const { isMainThread, Worker, parentPort, MessageChannel } = require('node:worker_threads');

// 直接调用随包的 SDK。隔离同步模块加载，不启动 HTTP 服务，也不在 URL 里传登录信息。
const routes = new Set([
  '/cloudsearch', '/playlist/detail', '/album', '/artists', '/artist/album', '/lyric',
  '/song/url/v1', '/song/url', '/comment/music', '/login/status', '/logout',
  '/login/qr/key', '/login/qr/create', '/login/qr/check', '/personalized', '/toplist',
  '/recommend/songs', '/search/hot', '/search/suggest', '/simi/song',
  '/personalized/newsong', '/search/hot/detail',
]);
const fields = new Set(['id', 'keywords', 'type', 'limit', 'offset', 'level', 'br', 'key', 'qrimg', 'before']);
let worker;
let ready = false;
if (!isMainThread) {
  const sdk = require('NeteaseCloudMusicApi');
  parentPort.on('message', async ({ method, data, port }) => {
    try {
      const result = await sdk[method](data);
      port.postMessage({ status: result.status || 200, body: result.body });
    } catch (err) {
      port.postMessage({ status: Number(err?.status) || 0, body: err?.body || { error: '音源请求失败，请稍后重试' } });
    } finally {
      port.close();
    }
  });
  parentPort.postMessage('ready');
}
function start() {
  if (worker) return worker;
  const child = worker = new Worker(__filename.replace(/app\.asar([\\/])/, 'app.asar.unpacked$1'), { stdout:true, stderr:true });
  // 第三方 SDK 可能打印带账号的调试信息。
  child.stdout.resume();
  child.stderr.resume();
  child.once('message', () => { if (worker === child) ready = true; });
  child.once('error', (err) => console.warn('[netease] 加载失败',err.message));
  child.once('exit', () => { if (child === worker) { worker = null; ready = false; } });
  return child;
}
async function request({ path, params, cookie }) {
  if (!routes.has(path)) return { ok:false, status:400, body:{ error:'不支持的请求' }, ms:0 };
  const data = { cookie: typeof cookie === 'string' ? cookie : '' };
  for (const [k,v] of Object.entries(params || {})) {
    if (fields.has(k) && ['string','number','boolean'].includes(typeof v)) data[k] = v;
  }
  const started = Date.now();
  const { port1, port2 } = new MessageChannel();
  return new Promise(resolve => {
    const timer = setTimeout(() => finish({status:0,body:{error:'连接音源超时'}}), 10000);
    function finish({status,body}) {
      clearTimeout(timer);
      port1.removeAllListeners();
      port1.close();
      resolve({ok:status>=200 && status<300,status,body,ms:Date.now()-started});
    }
    port1.once('message', finish);
    port1.once('close', () => finish({status:0,body:{error:'音源服务已关闭'}}));
    try { start().postMessage({method:path.slice(1).replaceAll('/','_'), data, port:port2}, [port2]); }
    catch { port2.close(); finish({status:0, body:{error:'音源服务启动失败'}}); }
  });
}
function stop() {
  if (worker) void worker.terminate();
  worker = null;
  ready = false;
}
module.exports = { routes, request, status: () => ({ready}), stop };
