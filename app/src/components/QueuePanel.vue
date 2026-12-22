<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import Icon from './Icon.vue';
import Cover from './Cover.vue';
import TrackRows from './TrackRows.vue';
import ConfirmDialog from './ConfirmDialog.vue';
import {openSongMenu} from './SongMenu.vue';
import {usePlayerStore,formatDuration} from '../stores/player';

const props=defineProps<{open:boolean}>();
defineEmits<{(e:'close'):void}>();
const player=usePlayerStore();
const songs=computed(()=>player.queueSongs);
const clearOpen=ref(false);
const rows=ref<InstanceType<typeof TrackRows>>();
const drag=ref(-1),over=ref(-1);
function locate() { rows.value?.locate(player.queueIndex); }
function reset() {drag.value=-1;over.value=-1}
function move(from:number,to:number) {
  if(from>=0 && to>=0 && from!==to && to<songs.value.length) player.moveAt(from,to);
  reset();
}
watch(()=>props.open,open=>{
  if(open) locate();
  else {clearOpen.value=false;reset()}
},{flush:'post'});
</script>
<template>
  <transition name="drawer">
    <aside v-if="open" class="queue-panel" aria-label="播放队列">
      <header>
        <h2>播放队列 <small>{{ songs.length }} 首</small></h2>
        <button class="icon-btn" title="收起队列" @click="$emit('close')"><Icon name="close"/></button>
      </header>
      <div class="tools" v-if="songs.length">
        <button :disabled="player.queueIndex<0" @click="locate"><Icon name="wave" :size="14"/>定位当前</button>
        <button @click="clearOpen=true">清空队列</button>
      </div>
      <div class="tracks">
        <p v-if="!songs.length">播放歌曲后，队列会显示在这里</p>
        <TrackRows v-else ref="rows" :songs="songs" v-slot="{song,index}">
          <div class="entry" :class="{active:index===player.queueIndex,over:over===index && drag!==index}" draggable="true"
            @dragstart="drag=index" @dragover.prevent="over=index" @drop.prevent="move(drag,index)" @dragend="reset"
            @contextmenu.prevent="openSongMenu(song,$event)">
            <span class="grip" title="拖动排序"><Icon name="grip"/></span>
            <button class="pick" title="播放或暂停 · Alt + ↑ ↓ 排序" @click="index===player.queueIndex ? player.toggle() : player.playAt(index)"
              @keydown.alt.up.prevent="move(index,index-1)" @keydown.alt.down.prevent="move(index,index+1)">
              <Cover :src="song.album.picUrl" :size="37"/>
              <div class="meta">
                <div class="s3-truncate">{{ song.name }}</div>
                <small class="s3-truncate">{{ song.artistText || '未知歌手' }}</small>
              </div>
              <Icon v-if="index===player.queueIndex && player.playing" name="wave" :size="16"/>
              <small v-else>{{ formatDuration(song.duration) }}</small>
            </button>
            <button class="icon-btn" :aria-label="'从队列移除 '+song.name" title="从队列移除" @click="player.removeAt(index)"><Icon name="close" :size="14"/></button>
          </div>
        </TrackRows>
      </div>
      <ConfirmDialog :open="clearOpen" title="清空播放队列？" message="将停止播放，收藏和本地文件会保留。" confirm-text="清空" danger
        @cancel="clearOpen=false" @confirm="clearOpen=false;player.clearQueue()"/>
    </aside>
  </transition>
</template>
<style scoped>
.queue-panel{position:absolute;inset:0 0 0 auto;width:clamp(362px,34vw,470px);display:flex;flex-direction:column;border-radius:16px 0 0 0;box-shadow:var(--shadow-pop);background:var(--panel-bg);padding:20px 12px 10px;pointer-events:auto}
header,.tools,.pick,.entry,.tools button{display:flex;align-items:center}
header,.tools{justify-content:space-between;padding:0 9px}
h2{margin:0;font-size:20px}
small{color:var(--text-muted);font-weight:400;display:block;font-size:12px;flex-shrink:0}
h2 small{display:inline;margin-left:5px}
.tools{margin:10px 0;border-bottom:1px solid var(--app-border);padding-bottom:10px}
.tools button,.pick{border:0;background:none;padding:0}
.tools button{font-size:13px;gap:6px}
.tools button:hover{color:var(--accent)}
.tracks{overflow-y:auto;flex:1}
p{text-align:center;color:var(--text-muted);margin-top:60px}
.entry{height:56px;gap:4px;padding:0 4px;border-radius:9px;cursor:grab}
.entry:hover{background:var(--item-hover)}
.entry.active{background:var(--item-active)}
.entry.over{box-shadow:inset 0 2px var(--accent)}
.grip{color:var(--text-muted)}
.pick{flex:1;min-width:0;color:var(--text-strong);gap:10px;height:100%;text-align:left}
.pick :deep(img){pointer-events:none}
.active .pick{color:var(--accent)}
.meta{flex:1;min-width:0}
.meta small{margin-top:3px}
.drawer-enter-active,.drawer-leave-active{transition:transform .2s ease,opacity .18s}
.drawer-enter-from,.drawer-leave-to{transform:translateX(100%);opacity:0}
.drawer-leave-active{pointer-events:none}
</style>
