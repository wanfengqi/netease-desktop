<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import {usePlayerStore} from '../stores/player';
import ContextMenu from './ContextMenu.vue';
import Icon from './Icon.vue';
import { useNavigationStore } from '../stores/navigation';
import { useAccountStore } from '../stores/account';
import { useSearchStore } from '../stores/search';
import { useConfigStore } from '../stores/config';
import { netease } from '../data/repository';

const nav = useNavigationStore(), search = useSearchStore(), config=useConfigStore(), account=useAccountStore();
const player=usePlayerStore();
const sleepMenu=ref<{x:number;y:number}>();
const times=computed(()=>[
  ...[15,30,60].map(n=>({id:String(n),label:n+' 分钟后暂停'})),
  {id:'0',label:'关闭睡眠定时',disabled:!player.sleepMinutes},
]);
function openTimer(event:MouseEvent){
  const rect=(event.currentTarget as HTMLElement).getBoundingClientRect();
  sleepMenu.value={x:rect.right-190,y:rect.bottom+5};
}
const win = window.api.win;
const maximized=ref(false);
const field=ref<HTMLInputElement>();
const suggestions=ref<string[]>([]);
const focused=ref(false), selected=ref(-1);
const choices=computed(()=>search.keyword.trim() ? suggestions.value : search.history.slice(0,6));
const sources=[{key:'netease',name:'网易云'},{key:'migu',name:'咪咕'}] as const;
let timer:ReturnType<typeof setTimeout> | undefined;
let request=0;
function dismiss(){
  clearTimeout(timer);
  request++;
  selected.value=-1;
  suggestions.value=[];
  focused.value=false;
}
function suggest(){
  dismiss();
  focused.value=true;
  const word=search.keyword.trim(), token=request;
  if (!word || config.source!=='netease') return;
  timer=setTimeout(async()=>{
    const list=await netease.suggestKeywords(word).catch(()=>[]);
    if (token===request) suggestions.value=list.slice(0,7);
  },230);
}
function submit(word=search.keyword) {
  if (!word.trim()) return;
  field.value?.blur();
  dismiss();
  nav.goNav('search');
  void search.submit(word);
}
function keys(event:KeyboardEvent) {
  if (event.isComposing) return;
  if (event.key==='Escape') {event.stopPropagation();field.value?.blur();}
  if (event.key==='Enter') submit(choices.value[selected.value]);
  const n=choices.value.length;
  if (!n || !['ArrowUp','ArrowDown'].includes(event.key)) return;
  event.preventDefault();
  selected.value=event.key==='ArrowDown' ? (selected.value+1)%n : (selected.value<=0 ? n-1 : selected.value-1);
}
function focusSearch() { field.value?.focus();field.value?.select(); }
function goBack() { if (nav.canGoBack) nav.back(); else nav.goNav('home'); }
function clear() {search.clear(); focusSearch();suggest();}
function refreshMax() {void win.isMaximized().then(value=>maximized.value=value);}
watch(()=>config.source,dismiss);
onMounted(()=>{refreshMax();window.addEventListener('resize',refreshMax);});
onBeforeUnmount(()=>{dismiss();window.removeEventListener('resize',refreshMax);});
defineExpose({focusSearch});
</script>

<template>
  <header class="titlebar">
    <div class="brand"><img src="/icon.png" width="32" height="32" alt=""><b>晚风音乐</b></div>
    <div class="tb-tools">
      <button v-if="nav.current.name!=='home'" class="icon-btn back-btn" title="返回" @click="goBack"><Icon name="back" :size="19"/></button>
      <div class="search-box" role="search">
        <Icon name="search" :size="18"/>
        <input ref="field" v-model="search.keyword" class="sv-input" type="text" autocomplete="off" spellcheck="false"
          aria-label="搜索音乐" placeholder="搜索歌曲、歌手、专辑或歌单" @focus="focused=true" @input="suggest" @blur="dismiss" @keydown="keys">
        <button v-if="search.keyword" class="icon-btn clear" title="清空搜索" @click="clear"><Icon name="close" /></button>
        <kbd v-else @click="focusSearch">Ctrl K</kbd>
        <div v-if="focused && choices.length" class="suggest" @mousedown.prevent>
          <div v-if="!search.keyword.trim()" class="history">最近搜索</div>
          <button v-for="(word,i) in choices" :key="word" :class="{chosen:i===selected}" @mouseenter="selected=i" @click="submit(word)">
            <Icon :name="search.keyword.trim()?'search':'clock'" :size="15"/><span class="s3-truncate">{{word}}</span>
          </button>
        </div>
      </div>
      <div class="sources" role="group" aria-label="切换音源">
        <button v-for="s in sources" :key="s.key" :aria-pressed="s.key===config.source" @click="config.setSource(s.key)">{{s.name}}</button>
      </div>
      <button class="icon-btn timer" :class="{on:player.sleepMinutes}" :aria-expanded="!!sleepMenu" :title="player.sleepMinutes?'约 '+player.sleepMinutes+' 分钟后暂停':'睡眠定时'" @click="openTimer">
        <Icon name="timer" :size="18"/><small v-if="player.sleepMinutes">{{player.sleepMinutes}}</small>
      </button>
      <ContextMenu v-if="sleepMenu" :x="sleepMenu.x" :y="sleepMenu.y" :items="times" @select="player.setSleep(Number($event));sleepMenu=undefined" @close="sleepMenu=undefined"/>
      <button class="account" title="账号与设置" @click="nav.goNav('settings')">
        <span><Icon name="artist" :size="17"/></span>
        <b class="s3-truncate">{{account.profile.nickname || (account.hasCookie ? '我的账号' : '登录')}}</b>
      </button>
    </div>
    <div class="window-buttons">
      <button title="最小化" @click="win.minimize()"><Icon name="minus" :size="18"/></button>
      <button :title="maximized?'还原':'最大化'" @click="win.toggleMaximize()"><Icon name="square" :size="17"/></button>
      <button class="close" title="关闭" @click="win.close()"><Icon name="close" :size="18"/></button>
    </div>
  </header>
</template>

<style scoped>
.titlebar,.brand,.tb-tools,.search-box,.sources,.account,.window-buttons,.window-buttons button,.account span,.suggest button {display:flex;align-items:center}
.titlebar {height:var(--titlebar-h);flex:none;-webkit-app-region:drag;position:relative;z-index:30}
.brand {width:var(--sidebar-w);height:100%;padding-left:24px;gap:11px;background:var(--sidebar-bg);border-right:1px solid var(--app-border);color:var(--text-strong);font-size:19px;letter-spacing:.05em;flex-shrink:0}
.brand img {flex:none;border-radius:20%}
.tb-tools {flex:1;min-width:0;padding:0 18px 0 var(--gutter);gap:16px;}
button,.search-box,.sources,.window-buttons {-webkit-app-region:no-drag}
.back-btn {margin:0 -11px 0 -8px}
.search-box {position:relative;gap:9px;width:clamp(256px,30vw,420px);height:36px;border:1px solid var(--app-border);background:var(--item-hover);color:var(--text-muted);border-radius:20px;padding:0 12px 0 15px;}
.search-box:focus-within {border-color:color-mix(in srgb,var(--accent) 65%, transparent);background:var(--panel-bg)}
.search-box input {flex:1;min-width:0;background:none;border:0;outline:0;color:var(--text-strong);font-size:13px;padding:0}
.search-box input::placeholder{color:var(--text-muted)}
.clear {width:23px;height:23px;margin-right:-5px}
kbd {font:11px 'Segoe UI',sans-serif;padding:1px 6px 2px;border:1px solid var(--app-border);border-radius:5px;white-space:nowrap;cursor:text}
.suggest {position:absolute;inset:calc(100% + 9px) 0 auto;padding:7px;border:1px solid var(--app-border);border-radius:13px;background:var(--panel-bg);box-shadow:var(--shadow-pop)}
.suggest button {gap:10px;border:0;background:none;width:100%;height:36px;padding:0 10px;border-radius:7px;color:var(--text);font-size:13px}
.suggest .chosen {background:var(--item-hover);color:var(--text-strong)}
.history{padding:6px 10px;font-size:12px}
.sources {border-radius:18px;background:var(--item-hover);padding:3px}
.sources button {height:27px;border-radius:14px;color:var(--text-muted);font-size:12px;padding:0 13px;border:none;background:none;white-space:nowrap}
.sources button[aria-pressed=true] {background:var(--panel-hover);color:var(--text-strong);font-weight:600;box-shadow:0 1px 3px #0001}
.timer{margin-left:auto;position:relative}
.timer small{position:absolute;top:0;right:-3px;font-size:10px;background:var(--panel-bg);border-radius:8px;min-width:15px}
.account {min-width:0;max-width:150px;gap:8px;font-size:13px;padding:0;border:none;background:none}
.account b {font-weight:400}
.account:hover,.sources button:hover{color:var(--accent)}
.account span {background:var(--panel-hover);justify-content:center;width:29px;height:29px;border-radius:50%;flex-shrink:0}
.window-buttons {padding:0 9px 0 12px;position:relative}
.window-buttons:before {content:'';height:18px;border-left:1px solid var(--app-border);position:absolute;left:0}
.window-buttons button {width:36px;height:34px;justify-content:center;border:0;border-radius:7px;background:none}
.window-buttons button:hover {color:var(--text-strong);background:var(--panel-hover)}
.window-buttons .close:hover{background:#dd3547;color:white}
@media(max-width:990px){.tb-tools{gap:10px;padding-right:12px}.sources button{padding:0 10px}.brand{padding-left:17px;font-size:17px}.account b,kbd{display:none}}
</style>
