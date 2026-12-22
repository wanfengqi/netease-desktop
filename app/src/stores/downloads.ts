import {computed,ref} from 'vue';
import {defineStore} from 'pinia';
import {toPlainData} from '../core/player';
import {resolveOnlineUrl} from '../data/source';
import {key,type Song} from '../data/normalize';
import type {DownloadItem,DownloadRecord,DownloadsState} from '../types/offline';
import {useToastStore} from './toast';

export const useDownloadsStore = defineStore('downloads',()=>{
  const directory=ref(''),records=ref<DownloadRecord[]>([]);
  const loading=ref(false),error=ref('');
  const toast=useToastStore();
  const completed=computed(()=>records.value.filter(r=>r.status==='completed').map(r=>r.song));
  let unsubscribe:(()=>void)|undefined;
  function fail(reason:unknown){
    error.value=reason instanceof Error ? reason.message : String(reason);
    toast.push(error.value,'warn');
  }
  function apply(state:DownloadsState) {
    if(!state.ok) throw Error(state.error || '下载记录读取失败');
    directory.value=state.directory;
    records.value=state.records;
  }
  async function init(){
    if (unsubscribe) return;
    try{
      apply(await window.api.downloads.list());
      unsubscribe ||= window.api.downloads.onProgress(({record})=>{
        const index=records.value.findIndex(item=>item.id===record.id);
        if(index<0) records.value.push(record);
        else records.value[index]=record;
        if(record.status==='failed') toast.push(record.song.name+' 下载失败，打开下载管理可重试','warn');
      });
    }catch(reason){fail(reason)}
  }
  async function chooseDirectory(){
    try{
      const path=await window.api.dialog.chooseDirectory('选择下载目录');
      if(!path) return;
      apply(await window.api.downloads.setDirectory(path));
      error.value='';
    }catch(reason){fail(reason)}
  }
  async function start(songs:readonly Song[]){
    if(loading.value) return toast.push('正在准备下载，请稍候');
    loading.value=true;
    error.value='';
    try{
      await init();
      const seen=new Set(records.value.filter(r=>!['failed','cancelled'].includes(r.status)).map(r=>r.id));
      const todo=songs.filter(song=>{
        const id=key(song);
        if(!id || song.source==='local' || seen.has(id)) return false;
        seen.add(id);
        return true;
      });
      if(!todo.length){toast.push('所选歌曲已在本地或下载列表中');return}
      if(!directory.value) await chooseDirectory();
      if(!directory.value) return;
      let added=0;
      const skipped:string[]=[];
      for(let i=0;i<todo.length;i+=4){
        const batch=todo.slice(i,i+4);
        const resolved=await Promise.allSettled(batch.map(resolveOnlineUrl));
        const items:DownloadItem[]=[];
        resolved.forEach((result,index)=>{
          const song=batch[index];
          const data=result.status==='fulfilled'?result.value:null;
          if(data?.url && /^https?:/i.test(data.url) && !data.auditionMs) items.push({song:toPlainData(song),url:data.url});
          else skipped.push(song.name+' · '+(data?.auditionMs?'仅提供试听':data?.reason||'暂无可用音源'));
        });
        if(items.length){
          const state=await window.api.downloads.start(items);
          apply(state);
          added+=state.added?.length ?? items.length;
        }
      }
      if(added) toast.push(added+' 首已加入下载列表');
      if(skipped.length) fail(skipped.length===1 ? skipped[0] : skipped.length+' 首未下载，包括 '+skipped[0]);
    }catch(reason){fail(reason)}
    finally{loading.value=false}
  }
  async function cancel(id:string){
    try{if(!await window.api.downloads.cancel(id)) apply(await window.api.downloads.list())}
    catch(reason){fail(reason)}
  }
  async function remove(id:string,deleteFile:boolean){
    try{apply(await window.api.downloads.remove(id,deleteFile));error.value=''}
    catch(reason){fail(reason)}
  }
  function dispose(){ unsubscribe?.();unsubscribe=undefined }
  return {directory,records,loading,error,completed,init,chooseDirectory,start,cancel,remove,dispose};
});
