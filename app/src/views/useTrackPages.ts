import {ref,shallowRef,watch} from 'vue';
import {key,type Song} from '../data/normalize';
import type {Paged} from '../data/repository/types';

export function useTrackPages<T>(current:()=>T, fetchPage:(source:T,page:number)=>Promise<Paged<Song>>) {
  const songs=shallowRef<Song[]>([]);
  const loading=ref(false),error=ref('');
  let page=1,version=0;
  const seen=new Set<string>();
  async function load() {
    if(loading.value) return;
    const mine=version;
    loading.value=true;
    error.value='';
    try {
      for(;;page++) {
        const result=await fetchPage(current(),page);
        if (mine!==version) return;
        const next=result.items.filter(song=>{
          const id=key(song);
          if(!id || seen.has(id)) return false;
          seen.add(id);
          return true;
        });
        if (!next.length) return;
        songs.value=songs.value.concat(next);
        if(!result.hasMore) return;
      }
    } catch (reason) {
      if(mine===version) error.value=reason instanceof Error ? reason.message : '曲目加载失败，请重试';
    } finally {
      if(mine===version) loading.value=false;
    }
  }
  watch(current,(_value,_old,onCleanup)=>{
    onCleanup(()=>{version++});
    seen.clear();
    page=1;
    songs.value=[];
    loading.value=false;
    void load();
  },{immediate:true});
  return {songs,loading,error,load};
}
