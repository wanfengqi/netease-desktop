<script setup lang="ts">
import {ref} from 'vue';
import type {Song} from '../data/normalize';
import Icon from './Icon.vue';
import TrackRows from './TrackRows.vue';
import SongRow from './SongRow.vue';

const props=defineProps<{songs:readonly Song[];activeKey?:string;playing?:boolean;emptyText?:string}>();
const emit=defineEmits<{
  (e:'play',index:number):void;
  (e:'move',payload:{from:number;to:number}):void;
  (e:'remove',payload:{index:number;song:Song}):void;
}>();
const drag=ref(-1),over=ref(-1);
function reset(){drag.value=over.value=-1}
function move(from:number,to:number){
  if(from>=0 && to>=0 && to<props.songs.length && from!==to) emit('move',{from,to});
  reset();
}
</script>
<template>
  <p v-if="!songs.length" class="empty">{{emptyText || '这个歌单还没有歌'}}</p>
  <TrackRows v-else :songs="songs" v-slot="{song,index}">
    <div class="tl-row" :class="{over:index===over && drag>=0 && drag!==index}"
      @dragover.prevent="over=index" @drop.prevent="move(drag,index)">
      <button class="icon-btn grab" draggable="true" title="拖动排序 · Alt + ↑ ↓"
        @dragstart="drag=index" @dragend="reset"
        @keydown.alt.up.prevent="move(index,index-1)" @keydown.alt.down.prevent="move(index,index+1)"><Icon name="grip"/></button>
      <SongRow :song="song" :index="index" :active-key="activeKey" :playing="playing" @play="emit('play',index)"/>
      <button class="icon-btn remove" title="从歌单移除" data-testid="track-remove" @click="emit('remove',{index,song})"><Icon name="close" :size="15"/></button>
    </div>
  </TrackRows>
</template>
<style scoped>
.empty{padding:44px 0;text-align:center;color:var(--text-muted)}
.tl-row{display:flex;align-items:center;min-width:0}
.tl-row.over{box-shadow:inset 0 2px var(--accent)}
.tl-row :deep(.row){flex:1;min-width:0;padding:6px 8px}
.grab{cursor:grab;width:24px;color:var(--text-muted)}
.remove:hover{color:var(--accent)}
</style>
