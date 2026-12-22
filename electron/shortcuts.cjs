'use strict';
const registry=require('./windows/registry.cjs');
const VALID=/^(CommandOrControl|CmdOrCtrl|Control|Ctrl|Alt|Option|Shift|Super|Meta|Command|[A-Z0-9]|F([1-9]|1[0-9]|2[0-4])|Space|Tab|Backspace|Delete|Insert|Home|End|PageUp|PageDown|Up|Down|Left|Right|Enter|Return|Escape|Esc|Plus|Minus)$/;
const modifier=/^(CommandOrControl|CmdOrCtrl|Control|Ctrl|Alt|Option|Shift|Super|Meta|Command)$/;
function parseAccelerator(value) {
  if(typeof value!=='string'||!value.trim()) return {ok:false,error:'快捷键不能为空'};
  const parts=value.split('+').map(x=>x.trim());
  if(parts.some(x=>!x || !VALID.test(x))) return {ok:false,error:'包含不支持的按键'};
  const aliases=parts.map(x=>/^(CommandOrControl|CmdOrCtrl|Control)$/.test(x)?'Ctrl':x);
  if(new Set(aliases).size!==parts.length) return {ok:false,error:'按键重复'};
  if(parts.length<2 || modifier.test(parts.at(-1)) || !parts.slice(0,-1).every(x=>modifier.test(x))) {
    return {ok:false,error:'请使用修饰键加普通按键，例如 Ctrl+Alt+L'};
  }
  return {ok:true,accelerator:aliases.join('+')};
}
function createShortcuts(options={}) {
  const electron=options.globalShortcut??require('electron').globalShortcut;
  const send=options.send??(command=>registry.getMain()?.webContents.send('system:command',command));
  const status={media:{},desktopLyric:{ok:false,error:'未配置'}};
  function register(accelerator,command) {
    try{
      const ok=electron.register(accelerator,()=>send(command));
      return {ok,accelerator,error:ok?'':'快捷键可能被其他应用占用'};
    }catch(error){return {ok:false,accelerator,error:error.message}}
  }
  function registerMedia(){
    for(const [key,command] of [['MediaPlayPause','toggle'],['MediaNextTrack','next'],['MediaPreviousTrack','prev']]){
      status.media[key]=register(key,command);
    }
    return status;
  }
  function setLyric(value){
    const parsed=parseAccelerator(value);
    const old=status.desktopLyric;
    if(!parsed.ok) return parsed;
    if(old.ok && old.accelerator===parsed.accelerator) return old;
    const next=register(parsed.accelerator,'lyric');
    if(!next.ok && old.ok) return next;
    if(old.ok) electron.unregister(old.accelerator);
    status.desktopLyric=next;
    return next;
  }
  function getStatus(){return structuredClone(status)}
  function dispose(){electron.unregisterAll()}
  return {registerMedia,setLyric,getStatus,dispose};
}
function registerIpc(manager){const {ipcMain}=require('electron');ipcMain.handle('shortcuts:status',()=>manager.getStatus());ipcMain.handle('shortcuts:set-lyric',(_e,value)=>manager.setLyric(value));}
module.exports={parseAccelerator,createShortcuts,registerIpc};
