import fs from 'node:fs';
import path from 'node:path';
import { createRequire } from 'node:module';
import assert from 'node:assert/strict';
import { rolldown } from 'rolldown';

const require = createRequire(import.meta.url);
const {routes} = require('../electron/services/neteaseApi.cjs');
const root = path.resolve(import.meta.dirname, '..');
const out = path.join(root,'release','3.1','Windows-x64');
const ui = path.join(out,'ui');
const read = file => fs.readFileSync(path.join(root,file),'utf8');
fs.mkdirSync(ui,{recursive:true});
const assets = path.join(ui, 'assets');
if (fs.existsSync(assets)) {
  for (const file of fs.readdirSync(assets)) {
    if (/^[a-zA-Z0-9_-]+-[a-zA-Z0-9_-]{8}\.(js|css)$/.test(file) && !fs.existsSync(path.join(root,'dist','assets',file))) fs.unlinkSync(path.join(assets,file));
  }
}
fs.cpSync(path.join(root,'dist'), ui, {recursive:true});
const preload = read('electron/preload.cjs');
const bridge = read('windows/bridge.js').replace('// INSERT_PRELOAD',preload.slice(preload.indexOf('const MIGU_METHODS')));
assert.ok(bridge.includes('contextBridge.exposeInMainWorld'));
fs.writeFileSync(path.join(out, 'bridge.js'),bridge);
const packages = new Set(['vue', 'pinia', '@vue/runtime-dom','@vue/runtime-core','@vue/reactivity','@vue/shared','@vue/devtools-api','qrcode']);

// Use the SDK's existing request functions. No web server, PAC script interpreter or unused routes.
const names = Array.from(routes, key => key.slice(1).replaceAll('/','_'));
const sdk = require.resolve('NeteaseCloudMusicApi');
const output = await rolldown({
  input:path.join(root, 'windows/service.cjs'), platform:'node', treeshake:true,
  plugins:[{
    name:'windows-services',
    resolveId(id) {
      if (id === 'electron') return path.join(root,'windows/host.cjs');
      if (id.endsWith('/localMedia.cjs')) return path.join(root,'windows/media.cjs');
      if (id === 'pac-proxy-agent') return '\0no-pac';
    },
    load(id) {
      if (id === '\0no-pac') return 'export class PacProxyAgent { constructor(){ throw Error("未启用 PAC 代理"); } }';
      if (path.normalize(id) !== sdk) return;
      const original = fs.readFileSync(sdk,'utf8').replaceAll('\r','');
      const api = original.slice(0,original.indexOf('let serverModule'));
      assert.ok(api.includes('require(filePath)') && api.includes('fs.readdirSync(modulePath)'));
      const modules = names.map(n => JSON.stringify(n+'.js')+':require("./module/'+n+'.js")').join(',');
      return api.replace('const moduleFiles = fs.readdirSync(modulePath).reverse()', 'const included={'+modules+'}; const moduleFiles=Object.keys(included)')
        .replace('require(filePath)','included[file]')+'\nmodule.exports=obj';
    },
    generateBundle(_,files) {
      for (const chunk of Object.values(files)) {
        if (chunk.type!=='chunk') continue;
        for (const id of Object.keys(chunk.modules)) {
          const match = id.replaceAll('\\','/').match(/.*\/node_modules\/((?:@[^/]+\/)?[^/]+)/);
          if (match) packages.add(match[1]);
        }
      }
    }
  }],
});
const bundle = await output.write({dir:out,format:'cjs',entryFileNames:'service.cjs',codeSplitting:false, minify:true});
await output.close();
assert.equal(bundle.output.length,1);
const service = read('release/3.1/Windows-x64/service.cjs');
assert(!service.includes('app.asar.unpacked/node_modules') && !service.includes('require("electron")'));
console.log('Windows service',Buffer.byteLength(service),'bytes,',names.length,'NetEase routes');

let notices = '';
for (const name of [...packages].sort()) {
  const folder = path.join(root,'node_modules',name);
  if (!fs.existsSync(path.join(folder,'package.json'))) continue;
  const pkg = JSON.parse(fs.readFileSync(path.join(folder,'package.json'),'utf8'));
  const file = fs.readdirSync(folder).find(f=>/^(licen[cs]e|copying)(\.(txt|md))?$/i.test(f));
  notices += '\n'+name+' '+pkg.version+' ('+pkg.license+')\n'+(file?fs.readFileSync(path.join(folder,file),'utf8'):'')+'\n';
}
fs.writeFileSync(path.join(out,'ThirdParty.txt'),notices);
