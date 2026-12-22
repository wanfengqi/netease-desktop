<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import type { Song } from '../data/normalize';
const props=defineProps<{songs:readonly Song[]}>();
const rows=ref<HTMLElement>();
const height=56, buffer=6;
const start=ref(0),count=ref(28);
let parent:HTMLElement|null=null, observer:ResizeObserver|undefined;
function measure() {
  if (!rows.value||!parent||props.songs.length<=80) return;
  const top=parent.getBoundingClientRect().top-rows.value.getBoundingClientRect().top;
  count.value=Math.ceil(parent.clientHeight/height)+buffer*2;
  start.value=Math.min(Math.max(0,props.songs.length-count.value),Math.max(0,Math.floor(top/height)-buffer));
}
const first=computed(()=>props.songs.length<=80?0:start.value);
const visible=computed(()=>props.songs.length<=80?props.songs:props.songs.slice(first.value,first.value+count.value));
function locate(index:number) {
  if(!parent||!rows.value||index<0) return;
  const top=rows.value.getBoundingClientRect().top-parent.getBoundingClientRect().top+parent.scrollTop;
  parent.scrollTop=Math.max(0,top+index*height-(parent.clientHeight-height)/2);
  measure();
}
onMounted(()=>{
  parent=rows.value?.parentElement??null;
  while(parent && !/(auto|scroll)/.test(getComputedStyle(parent).overflowY)) parent=parent.parentElement;
  if(parent){
    parent.addEventListener('scroll',measure,{passive:true});
    observer=new ResizeObserver(measure);
    observer.observe(parent);
    measure();
  }
});
watch(()=>props.songs.length,measure,{flush:'post'});
onBeforeUnmount(()=>{parent?.removeEventListener('scroll',measure);observer?.disconnect();});
defineExpose({locate});
</script>
<template>
  <div ref="rows" class="rows" :style="{height:songs.length*height+'px',paddingTop:first*height+'px'}">
    <slot v-for="(song,offset) in visible" :key="song.source+':'+song.id+'@'+(first+offset)" :song="song" :index="first+offset"/>
  </div>
</template>
<style scoped>.rows {flex:none;min-width:0}</style>
