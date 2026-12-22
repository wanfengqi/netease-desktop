<script setup lang="ts">
import { ref } from 'vue';
import Icon from './Icon.vue';
import PromptDialog from './PromptDialog.vue';
import Cover from './Cover.vue';
import { useNavigationStore } from '../stores/navigation';
import { useFavoritesStore } from '../stores/favorites';
import { usePlaylistsStore } from '../stores/playlists';
import { useConfigStore } from '../stores/config';
const nav=useNavigationStore(),favorites=useFavoritesStore(),lists=usePlaylistsStore(),config=useConfigStore();
const creating=ref(false);
const explore=[['home','为你推荐'],['discover','排行榜'],['search','搜索音乐']] as const;
const collection=[['favorites','heart','我喜欢的'],['recent','clock','最近播放']] as const;
const library=[['local','本地音乐'],['downloads','下载管理']] as const;
const listLinks = [['created','library','创建的歌单'],['collected','album','收藏的歌单']] as const;
function active(section:string){
  return nav.activeNav==='library' && (nav.section===section || (section==='recent'&&nav.section==='history')) && !nav.playlistId;
}
function create(draft:{name:string; description:string;cover:string}){
  const item=lists.create(draft);
  creating.value=false;
  nav.library('created',item.id);
}
</script>

<template>
  <aside class="sidebar">
    <nav aria-label="音乐导航">
      <div class="group-title">发现音乐</div>
      <button v-for="[key,name] in explore" :key="key" :data-nav="key" class="nav-item"
        :class="{active:nav.activeNav===key}" @click="nav.goNav(key)">
        <Icon :name="key" :size="18"/>{{name}}
      </button>
      <div class="group-title">我的音乐</div>
      <button v-for="[key,icon,name] in collection" :key="key" :data-nav="key" class="nav-item" :class="{active:active(key)}" @click="nav.library(key)">
        <Icon :name="icon" :size="18"/>{{name}}<small>{{key==='favorites'?favorites.count:config.recent.length}}</small>
      </button>
      <button v-for="[key,name] in library" :key="key" :data-nav="key" class="nav-item" :class="{active:nav.activeNav===key}" @click="nav.goNav(key)">
        <Icon :name="key" :size="18"/>{{name}}
      </button>
      <div class="group-title">我的歌单<button class="icon-btn" title="新建歌单" data-testid="library-create" @click="creating=true"><Icon name="plus"/></button></div>
      <button v-for="[key,icon,name] in listLinks" :key="key" :data-nav="key" class="nav-item" :class="{active:active(key)}" @click="nav.library(key)">
        <Icon :name="icon" :size="18"/>{{name}}<small>{{key==='created'?lists.count:lists.collectedCount}}</small>
      </button>
      <button v-for="list in lists.local" :key="list.id" class="nav-item user-list" :title="list.name"
        :class="{active:nav.activeNav==='library'&&nav.playlistId===list.id}" @click="nav.library('created',list.id)">
        <Cover :src="list.cover || list.songs[0]?.album.picUrl" :size="25" :radius="5"/><span class="s3-truncate">{{list.name}}</span>
      </button>
    </nav>
    <div class="sidebar-bottom">
      <button data-nav="settings" class="nav-item" :class="{active:nav.activeNav==='settings'}" @click="nav.goNav('settings')">
        <Icon name="settings" :size="18"/>设置
      </button>
    </div>
    <PromptDialog :open="creating" title="新建歌单" confirm-text="创建" @submit="create" @cancel="creating=false"/>
  </aside>
</template>

<style scoped>
.sidebar {flex:0 0 var(--sidebar-w);min-width:0;border-right:1px solid var(--app-border);background:var(--sidebar-bg);display:flex;flex-direction:column}
nav {padding:0 13px 8px;overflow-y:auto;scrollbar-width:none;flex:1}
.group-title {padding:0 12px;font-size:12px;height:33px;display:flex;align-items:center;color:var(--text-muted);margin:17px 0 4px}
.group-title:first-child {margin-top:1px}
.group-title .icon-btn{margin-left:auto;margin-right:-5px;height:25px;width:25px;color:inherit}
.nav-item {display:flex;align-items:center;gap:12px;color:var(--text);height:40px;padding:0 13px;margin:2px 0;background:none;width:100%;border:0;border-radius:9px;text-align:left;font-size:14px;white-space:nowrap;transition:background .12s}
.nav-item small {margin-left:auto;color:var(--text-muted);font-size:12px;font-variant-numeric:tabular-nums}
.nav-item:hover {background:var(--item-hover);color:var(--text-strong)}
.nav-item.active {color:var(--accent);background:var(--item-active);font-weight:600}
.nav-item.active small {color:inherit}
.user-list {font-size:13px;padding-left:10px}
.sidebar-bottom {margin:0 13px;padding:9px 0 11px;border-top:1px solid var(--app-border)}
@media(max-width:1030px){nav{padding:0 9px 8px}.nav-item{padding:0 10px;font-size:13px;gap:9px}}
@media(max-height:720px){.nav-item{height:35px}.group-title{margin:8px 0 1px;height:28px}}
</style>
