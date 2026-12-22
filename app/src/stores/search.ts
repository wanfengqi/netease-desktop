import { defineStore } from 'pinia';
import { computed, ref, watch } from 'vue';
import { searchSongs, searchPlaylists, searchArtists, searchAlbums } from '../data/source';
import type { Paged } from '../data/repository/types';
import type { SongSource } from '../data/normalize';
import { useConfigStore } from './config';

export type SearchTab = 'songs' | 'playlists' | 'artists' | 'albums';

function results<T extends {id?:number|string}>(fetch:(source:SongSource,word:string,page:number)=>Promise<Paged<T>>) {
  // 每一栏独立翻页，清空、换词、换音源后拒收晚到的回包。
  const items = ref<T[]>([]);
  const loading = ref(false), error = ref(''), more = ref(false);
  let page=0, seq=0;
  function reset() {
    seq++;
    items.value=[];
    loading.value=false;
    error.value='';
    more.value=false;
    page=0;
  }
  async function load(source:SongSource, word:string, append=false) {
    if (!word || loading.value || (append ? !more.value : page>0)) return;
    const mine=++seq;
    loading.value=true;
    error.value='';
    try {
      const response=await fetch(source,word,page+1);
      if (mine!==seq) return;
      const known=new Set(items.value.map(x=>String(x.id)));
      const extra=response.items.filter(x=>{
        if (x.id==null || known.has(String(x.id))) return false;
        known.add(String(x.id));
        return true;
      });
      items.value=[...items.value,...extra] as T[];
      more.value=response.hasMore && extra.length>0;
      page++;
    } catch {
      if (mine===seq) error.value='暂时连不上音乐服务，请重试或切换音源。';
    } finally {
      if(mine===seq) loading.value=false;
    }
  }
  return {items,loading,error,more,load,reset};
}

export const useSearchStore=defineStore('search',()=>{
  const config=useConfigStore();
  const keyword=ref(''), submitted=ref('');
  const tab=ref<SearchTab>('songs');
  const history=computed(()=>config.searchHistory);
  const buckets={
    songs:results(searchSongs), playlists:results(searchPlaylists),
    artists:results(searchArtists), albums:results(searchAlbums),
  };
  const current=computed(()=>buckets[tab.value]);
  const loading=computed(()=>current.value.loading.value);
  const error=computed(()=>current.value.error.value);
  const more=computed(()=>current.value.more.value);
  function clear(){
    for(const bucket of Object.values(buckets)) bucket.reset();
    keyword.value=submitted.value='';
    tab.value='songs';
  }
  function load(append=false){
    return current.value.load(config.source,submitted.value,append);
  }
  async function submit(word:string){
    const text=word.trim();
    if (!text) return clear();
    clear();
    keyword.value=submitted.value=text;
    config.pushSearchHistory(text);
    await load();
  }
  watch(tab,()=>void load());
  watch(()=>config.source,()=>{
    for(const bucket of Object.values(buckets)) bucket.reset();
    if(submitted.value) void load();
  });
  return {keyword,submitted,history,tab,loading,error,more,submit,clear,load,
    songs:buckets.songs.items,playlists:buckets.playlists.items,
    artists:buckets.artists.items,albums:buckets.albums.items};
});
