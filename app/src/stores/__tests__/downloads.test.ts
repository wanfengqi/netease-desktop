import {createPinia,setActivePinia} from 'pinia';
import {isProxy,reactive} from 'vue';
import {afterEach,beforeEach,expect,it,vi} from 'vitest';
import type {Song} from '../../data/normalize';
import {useDownloadsStore} from '../downloads';
const resolve=vi.hoisted(()=>vi.fn());
vi.mock('../../data/source',()=>({resolveOnlineUrl:resolve}));
vi.mock('../toast',()=>({useToastStore:()=>({push:vi.fn()})}));
const empty={ok:true,directory:'',records:[]};
const state={...empty,directory:'D:/Music'};
const chooseDirectory=vi.fn(),off=vi.fn();
const downloads={
  list:vi.fn(async()=>empty), setDirectory:vi.fn(async()=>state),
  start:vi.fn().mockResolvedValue(state), onProgress:vi.fn(()=>off),
};
const song=(id:number):Song=>({source:'netease',id,name:'测试'+id,artistText:'',artists:[],album:{name:'',picUrl:''},duration:1});
beforeEach(()=>{
  setActivePinia(createPinia());
  vi.clearAllMocks();
  vi.stubGlobal('window',{api:{downloads,dialog:{chooseDirectory}}});
});
afterEach(()=>vi.unstubAllGlobals());

it('按音源去重，跳过本地、试听、不可用曲目，发给主进程的对象可以结构化克隆',async()=>{
  chooseDirectory.mockResolvedValueOnce(state.directory);
  resolve.mockResolvedValueOnce({url:'https://example.com/audio',auditionMs:0})
    .mockResolvedValueOnce({url:'https://example.com/preview',auditionMs:30000})
    .mockRejectedValueOnce(Error('离线'));
  const store=useDownloadsStore();
  await store.start([reactive(song(1)),song(1),song(2),song(3),{...song(1),source:'local'}]);
  expect(resolve).toHaveBeenCalledTimes(3);
  expect(downloads.setDirectory).toHaveBeenCalledWith(state.directory);
  const items=downloads.start.mock.calls[0][0];
  expect(isProxy(items[0].song)).toBe(false);
  expect(structuredClone(items)).toEqual([{song:song(1),url:'https://example.com/audio'}]);
  expect(store.error).toContain('2 首未下载');
  expect(store.loading).toBe(false);
  await store.init();
  expect(downloads.onProgress).toHaveBeenCalledTimes(1);
  store.dispose();
  expect(off).toHaveBeenCalledTimes(1);
});

it('取消选择目录时不解析播放链接、不加入任务',async()=>{
  chooseDirectory.mockResolvedValueOnce(null);
  await useDownloadsStore().start([song(1)]);
  expect(resolve).not.toHaveBeenCalled();
  expect(downloads.start).not.toHaveBeenCalled();
});
