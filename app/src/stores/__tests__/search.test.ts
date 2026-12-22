import {createPinia,setActivePinia} from 'pinia';
import {nextTick,reactive} from 'vue';
import {beforeEach,expect,it,vi} from 'vitest';
import {useSearchStore} from '../search';

const api=vi.hoisted(()=>({
  searchSongs:vi.fn(),searchArtists:vi.fn(),searchAlbums:vi.fn(),searchPlaylists:vi.fn(),
}));
const config=reactive({source:'netease',searchHistory:[],pushSearchHistory:vi.fn()});
vi.mock('../../data/source',()=>api);
vi.mock('../config',()=>({useConfigStore:()=>config}));
const page=(ids:number[],hasMore=false)=>({items:ids.map(id=>({id})),hasMore});
beforeEach(()=>{
  setActivePinia(createPinia());
  for (const fn of Object.values(api)) fn.mockReset().mockResolvedValue(page([1]));
});

it('只请求当前页签，并去掉本页和跨页重复的曲目',async()=>{
  api.searchSongs.mockResolvedValueOnce(page([1,1,2],true)).mockResolvedValueOnce(page([2,3,3]));
  const store=useSearchStore();
  await store.submit('  测试  ');
  expect(store.songs.map(s=>s.id)).toEqual([1,2]);
  expect(api.searchArtists).not.toHaveBeenCalled();
  await store.load(true);
  expect(api.searchSongs).toHaveBeenLastCalledWith('netease','测试',2);
  expect(store.songs.map(s=>s.id)).toEqual([1,2,3]);
  for (const tab of ['artists','albums','playlists','songs'] as const) {
    store.tab=tab;
    await nextTick();
    expect(store[tab].length).toBeGreaterThan(0);
  }
  expect(api.searchSongs).toHaveBeenCalledTimes(2);
});

it('切换音源后旧请求不能覆盖新结果，清空时晚到的错误也不再显示',async()=>{
  const store=useSearchStore();
  let resolve!:(value:unknown)=>void;
  api.searchSongs.mockImplementationOnce(()=>new Promise(r=>{resolve=r}));
  const old=store.submit('乐队');
  config.source='migu';
  await nextTick();
  resolve(page([9]));
  await old;
  expect(api.searchSongs).toHaveBeenLastCalledWith('migu','乐队',1);
  expect(store.songs.map(s=>s.id)).toEqual([1]);
  api.searchSongs.mockRejectedValueOnce(Error('离线'));
  const pending=store.submit('专辑');
  store.clear();
  await pending;
  expect([store.error,store.loading,store.songs]).toEqual(['',false,[]]);
});
