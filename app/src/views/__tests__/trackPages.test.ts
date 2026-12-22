import {effectScope,ref,nextTick} from 'vue';
import {it,expect,vi} from 'vitest';
import type {Song} from '../../data/normalize';
import {useTrackPages} from '../useTrackPages';
const result=(ids:number[],hasMore=true)=>({items:ids.map(id=>({id,source:'migu'}) as Song),hasMore});

it('先显示第一页，保留上次成功的数据从断点重试，重复页不会死循环',async()=>{
  const get=vi.fn().mockResolvedValueOnce(result([1,2])).mockRejectedValueOnce(Error('掉线'))
    .mockResolvedValueOnce(result([2,3])).mockResolvedValueOnce(result([2,3]));
  const scope=effectScope();
  const tracks=scope.run(()=>useTrackPages(()=>'list',get))!;
  await vi.waitFor(()=>expect(tracks.error.value).toBeTruthy());
  expect(tracks.songs.value.map(s=>s.id)).toEqual([1,2]);
  await tracks.load();
  expect(tracks.songs.value.map(s=>s.id)).toEqual([1,2,3]);
  expect(get.mock.calls.map(args=>args[1])).toEqual([1,2,2,3]);
  expect(tracks.loading.value).toBe(false);
  scope.stop();
});

it('切换歌单后不串歌，离开页面就不再请求后续页',async()=>{
  const list=ref('旧');
  let finish!:(res:unknown)=>void;
  const get=vi.fn().mockImplementationOnce(()=>new Promise(r=>{finish=r})).mockResolvedValueOnce(result([5],false));
  const scope=effectScope();
  const tracks=scope.run(()=>useTrackPages(()=>list.value,get))!;
  list.value='新';
  await nextTick();
  finish(result([6]));
  await nextTick();
  expect(tracks.songs.value.map(s=>s.id)).toEqual([5]);
  get.mockImplementationOnce(()=>new Promise(r=>{finish=r}));
  list.value='另一个';
  await nextTick();
  scope.stop();
  finish(result([7]));
  await nextTick();
  expect(get).toHaveBeenCalledTimes(3);
});