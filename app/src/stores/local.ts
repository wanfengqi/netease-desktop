import {defineStore} from 'pinia';
import {ref,shallowRef} from 'vue';
import type {Song} from '../data/normalize';
import type {LocalState,ScanProgress} from '../types/offline';

export const useLocalStore=defineStore('local',()=>{
  const directories=ref<string[]>([]),songs=shallowRef<Song[]>([]);
  const scanning=ref(false),progress=ref<ScanProgress|null>(null);
  const error=ref(''),lastResult=ref('');
  let unsubscribe:(()=>void)|undefined;
  function apply(state:LocalState) {
    if(!state.ok) throw Error(state.error || '读取本地曲库失败');
    directories.value=state.directories;
    songs.value=state.songs;
    progress.value=state.progress;
    scanning.value=state.scanning;
  }
  function fail(reason:unknown){error.value=reason instanceof Error?reason.message:String(reason)}
  async function init(){
    if(unsubscribe) return;
    try{
      apply(await window.api.local.state());
      unsubscribe=window.api.local.onProgress(value=>{progress.value=value;scanning.value=true});
    }catch(reason){fail(reason)}
  }
  async function addDirectory(){
    try{
      const choice=await window.api.dialog.chooseDirectory('添加本地音乐目录');
      if(!choice) return;
      apply(await window.api.local.addDirectory(choice));
      await scan();
    }catch(reason){fail(reason)}
  }
  async function removeDirectory(directory:string){
    try{
      apply(await window.api.local.removeDirectory(directory));
      lastResult.value='';
      error.value='';
    }catch(reason){fail(reason)}
  }
  async function scan(){
    if(scanning.value) return;
    error.value='';
    scanning.value=true;
    try{
      const result=await window.api.local.scan();
      apply(result);
      lastResult.value=result.cancelled?'已取消扫描':'扫描完成 · 更新 '+result.parsed+' 首，跳过未改动的 '+result.reused+' 首'+(result.failed?'，无法读取 '+result.failed+' 首':'');
      if(result.unavailable.length) error.value='暂时无法访问 '+result.unavailable.length+' 个目录，已保留原记录。';
    }catch(reason){fail(reason)}
    finally{scanning.value=false;progress.value=null}
  }
  async function cancel(){try{await window.api.local.cancel()}catch(reason){fail(reason)}}
  function dispose(){unsubscribe?.();unsubscribe=undefined}
  return {directories,songs,scanning,progress,error,lastResult,init,addDirectory,removeDirectory,scan,cancel,dispose};
});
