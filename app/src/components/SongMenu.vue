<script lang="ts">
import {ref,shallowRef,computed} from 'vue';
import type {Song} from '../data/normalize';
const menu=shallowRef<{song:Song;x:number;y:number}|null>(null);
const picking=ref(false);
export function openSongMenu(song:Song,e:MouseEvent){
  const box=(e.currentTarget as HTMLElement).getBoundingClientRect();
  picking.value=false;
  menu.value={song,x:e.clientX || box.left+10,y:e.clientY || box.bottom};
}
</script>
<script setup lang="ts">
import {usePlayerStore} from '../stores/player';
import {usePlaylistsStore} from '../stores/playlists';
import {useFavoritesStore} from '../stores/favorites';
import {useDownloadsStore} from '../stores/downloads';
import {useToastStore} from '../stores/toast';
import ContextMenu from './ContextMenu.vue';
import PromptDialog from './PromptDialog.vue';

const player=usePlayerStore(),lists=usePlaylistsStore(),favorites=useFavoritesStore(),downloads=useDownloadsStore(),toast=useToastStore();
const adding=shallowRef<Song|null>(null);
const items=computed(()=>{
  const song=menu.value?.song;
  if (!song) return [];
  if (picking.value) return [
    {id:'back',label:'返回'},
    {id:'create',label:'新建歌单并添加'},
    ...lists.local.map(l=>({id:l.id,label:l.name})),
  ];
  return [
    {id:'next',label:'下一首播放'},
    {id:'queue',label:'加入播放队列'},
    {id:'fav',label:favorites.has(song)?'取消喜欢':'我喜欢'},
    {id:'playlist',label:'添加到歌单…'},
    ...(song.source==='local'?[]:[{id:'download',label:'下载歌曲'}]),
    {id:'copy',label:'复制歌名和歌手'},
  ];
});
function add(id:string,song:Song){
  const added=lists.addSongsTo(id,[song]);
  toast.push(added?'已添加到「'+lists.byId(id)?.name+'」':'歌单中已有这首歌');
}
function create(draft:{name:string;description:string;cover:string}){
  if (adding.value) add(lists.create(draft).id,adding.value);
  adding.value=null;
}
async function select(id:string) {
  const song=menu.value?.song;
  if (!song) return;
  if(id==='playlist'||id==='back'){picking.value=id==='playlist';return;}
  menu.value=null;
  if (id==='next') player.insertNext(song);
  else if (id==='queue') player.addToQueue(song);
  else if (id==='fav') toast.push(favorites.toggle(song)?'已添加到我喜欢的':'已取消喜欢');
  else if (id==='create') adding.value=song;
  else if (id==='download') await downloads.start([song]);
  else if (id==='copy'){
    try {await navigator.clipboard.writeText(song.name+' - '+song.artistText);toast.push('已复制');}
    catch {toast.push('复制失败','warn');}
  } else add(id,song);
}
</script>
<template>
  <ContextMenu v-if="menu" :key="String(picking)" :items="items" :x="menu.x" :y="menu.y" @close="menu=null" @select="select"/>
  <PromptDialog :open="!!adding" title="新建歌单" confirm-text="创建并添加" @submit="create" @cancel="adding=null"/>
</template>
