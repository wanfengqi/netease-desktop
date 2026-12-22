<script setup lang="ts">
import {computed,ref} from 'vue';
import Cover from './Cover.vue';
import Icon, {type IconName} from './Icon.vue';
import {playModeInfo} from '../core/playmode';
import {formatTime,usePlayerStore} from '../stores/player';
import {useNavigationStore} from '../stores/navigation';
import {useFavoritesStore} from '../stores/favorites';
import {useToastStore} from '../stores/toast';
import {toggleDesktopLyric,toggleMiniWindow,useLyricsStore} from '../stores/lyrics';

defineProps<{queueOpen:boolean}>();
defineEmits<{(e:'open-queue'):void}>();
const player=usePlayerStore();
const nav=useNavigationStore();
const favorites=useFavoritesStore();
const toast=useToastStore();
const lyrics=useLyricsStore();
const miniBusy=ref(false);
const mode=computed(()=>playModeInfo(player.mode));
const count=computed(()=>player.queueSongs.length);
const liked=computed(()=>favorites.has(player.song));
const playLabel=computed(()=>player.loading?'取消加载':player.playing?'暂停':player.lastError?'重试':'播放');
const percent=computed(()=>Math.round((player.muted ? 0 : player.volume)*100));
const pending=ref<number|null>(null);
const ratio=computed(()=>pending.value ?? player.progress);
const elapsed=computed(()=>ratio.value>0 ? formatTime(ratio.value*player.duration):'0:00');
const loaded=computed(()=>player.duration>0?Math.min(100,player.buffered/player.duration*100):0);
function seek(event:Event) {
  player.seekRatio((event.target as HTMLInputElement).valueAsNumber);
  pending.value=null;
}
function cycle() {
  player.cycleMode();
  toast.push(mode.value.label);
}
async function mini(){
  if(miniBusy.value) return;
  miniBusy.value=true;
  try {
    if(!await toggleMiniWindow()) toast.push('未能切换迷你模式','warn');
  }finally{miniBusy.value=false}
}
</script>
<template>
  <footer class="playbar">
    <div class="left">
      <button class="current" :title="player.song ? nav.current.name==='player'?'收起播放页':'查看歌词和专辑封面' : '搜索音乐'"
        @click="player.song ? nav.openPlayer() : nav.goNav('search')">
        <div class="art">
          <Cover :src="player.song?.album.picUrl" :size="0" :radius="8"/>
          <span v-if="player.song" class="expand"><Icon :name="nav.current.name==='player'?'chevronDown':'expand'" :size="19"/></span>
        </div>
        <div class="labels">
          <div class="song"><span class="s3-truncate">{{ player.song?.name || '尚未播放' }}</span>
            <small v-if="player.auditionSecs > 0">试听 {{ player.auditionSecs }}s</small>
          </div>
          <div class="artist s3-truncate" :class="{failed:player.lastError}">{{ player.loading ? '正在加载…' : player.lastError ? '暂时无法播放，点击重试' : player.song?.artistText || (player.song ? '未知歌手' : '搜索歌曲或选择本地音乐') }}</div>
        </div>
      </button>
      <button v-if="player.song" class="icon-btn" :class="{on:liked}" :title="liked?'取消喜欢':'我喜欢'" :aria-pressed="liked" @click="favorites.toggle(player.song)">
        <Icon :name="liked?'heartFilled':'heart'" :size="18"/>
      </button>
    </div>
    <div class="center">
      <div class="transport">
        <button class="icon-btn" :class="{on:player.mode!=='list'}" :title="mode.label+' · 切换播放模式'" @click="cycle"><Icon :name="mode.icon as IconName" :size="18"/></button>
        <button class="icon-btn skip" title="上一首 · Ctrl + ←" :disabled="!count" @click="player.prev()"><Icon name="prev" :size="21"/></button>
        <button class="main" :class="{loading:player.loading}" :aria-label="playLabel" :title="playLabel+' · 空格'" :disabled="!count" @click="player.toggle">
          <Icon :name="player.loading || player.playing ? 'pause' : player.lastError ? 'refresh':'play'" :size="21"/>
        </button>
        <button class="icon-btn skip" title="下一首 · Ctrl + →" :disabled="!count" @click="player.next()"><Icon name="next" :size="21"/></button>
        <button class="icon-btn lyric" :class="{on:lyrics.desktopOpen}" :title="lyrics.desktopOpen?'关闭桌面歌词':'打开桌面歌词'" :aria-pressed="lyrics.desktopOpen" @click="toggleDesktopLyric">词</button>
      </div>
      <div class="progress">
        <span>{{ elapsed }}</span>
        <input type="range" class="timeline" aria-label="播放进度" :aria-valuetext="elapsed+' / '+player.durationLabel" min="0" max="1" step=".001"
          :style="{'--fill':ratio*100+'%', '--buffer':loaded+'%'}" :disabled="!player.duration" :value="ratio"
          @input="pending=($event.target as HTMLInputElement).valueAsNumber" @change="seek" @pointercancel="pending=null" @blur="pending=null"/>
        <span>{{ player.duration>0 ? player.durationLabel:'0:00' }}</span>
      </div>
    </div>
    <div class="right">
      <button class="icon-btn" :title="player.muted?'取消静音':'静音'" @click="player.toggleMute"><Icon :name="percent?'volume':'mute'" :size="19"/></button>
      <input type="range" class="volume" min="0" max="100" step="1" aria-label="音量" :title="percent+'%'" :value="percent" :style="{'--fill':percent+'%'}"
        @input="player.setVolume(($event.target as HTMLInputElement).valueAsNumber/100)"/>
      <button class="icon-btn" title="迷你模式" :disabled="miniBusy" @click="mini"><Icon name="mini" :size="19"/></button>
      <button class="icon-btn queue" title="播放队列" :aria-expanded="queueOpen" :class="{on:queueOpen}" @click="$emit('open-queue')">
        <Icon name="queue" :size="20"/><span v-if="count">{{ count }}</span>
      </button>
    </div>
  </footer>
</template>
<style scoped>
.playbar{height:var(--playbar-h);flex:none;border-top:1px solid var(--app-border);background:var(--panel-bg);padding:0 clamp(16px,2vw,36px);display:grid;align-items:center;grid-template-columns:minmax(0,1fr) minmax(300px,41%) minmax(0,1fr);gap:18px;z-index:30}
.left,.current,.transport,.progress,.right,.song{display:flex;align-items:center}
.left,.current,.labels,.song{min-width:0}
.left{gap:6px}
.current{gap:13px;text-align:left;padding:0;border:0;background:none}
.art{position:relative;width:clamp(44px,6.6vh,55px);aspect-ratio:1;flex:none;overflow:hidden;border-radius:8px}
.art :deep(.cover-fallback svg){width:21px}
.expand{position:absolute;inset:0;place-items:center;display:grid;background:#0006;color:white;opacity:0;transition:opacity .14s}
.current:hover .expand{opacity:1}
.song{gap:6px;color:var(--text-strong);font-size:15px;font-weight:600}
.artist{color:var(--text-muted);font-size:12px;margin-top:5px}
.failed,small{color:var(--accent)}
small{font-size:10px;border:1px solid currentColor;border-radius:4px;padding:0 4px;white-space:nowrap}
.transport{justify-content:center;gap:clamp(10px,1.35vw,24px)}
.skip{color:var(--text-strong)}
.main{width:40px;height:40px;border:none;border-radius:50%;color:var(--text-on-accent);background:var(--accent);display:grid;place-items:center;transition:transform .13s}
.main:hover:not(:disabled){transform:scale(1.07)}
.main:disabled{opacity:.55}
.main.loading{animation:s3-shimmer 1s infinite}
.lyric{font-weight:600;font-size:16px}
.progress{gap:10px;margin-top:4px;font:12px 'Segoe UI',sans-serif;color:var(--text-muted);font-variant-numeric:tabular-nums}
.progress span{min-width:33px}
.progress span:first-child{text-align:right}
input{margin:0;appearance:none;min-width:0;background:transparent;height:17px;cursor:pointer}
.timeline{flex:1}
input::-webkit-slider-runnable-track{height:4px;border-radius:3px;background:linear-gradient(to right,var(--accent) var(--fill),var(--track-buffer) var(--fill),var(--track-buffer) var(--buffer,0%),var(--track-bg) var(--buffer,0%))}
input::-webkit-slider-thumb{appearance:none;width:11px;height:11px;margin-top:-3.5px;background:var(--accent);border-radius:50%;opacity:0}
input:is(:hover,:focus-visible,:active):not(:disabled)::-webkit-slider-thumb{opacity:1}
input:disabled{cursor:default}
.right{justify-content:flex-end;gap:5px}
.volume{width:clamp(52px,6vw,97px);margin-right:10px}
.volume:not(:hover)::-webkit-slider-runnable-track{background:linear-gradient(to right,var(--text) var(--fill),var(--track-bg) var(--fill))}
.queue{width:auto;gap:5px;padding:0 8px;border-radius:17px;font-size:12px}
@media(max-width:1030px){.playbar{gap:7px}.right{gap:0}.volume{margin-right:4px}.current{gap:8px}.left{gap:0}}
@media(max-height:650px){.main{width:36px;height:36px}.progress{margin-top:2px}}
</style>
