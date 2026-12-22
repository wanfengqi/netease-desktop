<script setup lang="ts">
import Icon from '../components/Icon.vue';
import Cover from '../components/Cover.vue';
import { computed } from 'vue';

const props = withDefaults(
  defineProps<{
    title?: string;
    artist?: string;
    cover?: string;
    playing?: boolean;
    progress?: number;
  }>(),
  { title: '未在播放', artist: '主窗口里点一首歌', cover: '', playing: false, progress: 0 },
);

const emit = defineEmits<{
  (e: 'toggle'): void;
  (e: 'prev'): void;
  (e: 'next'): void;
  (e: 'exit'): void;
}>();

const fillPercent = computed(() => {
  const raw = Number.isFinite(props.progress) ? props.progress : 0;
  return Math.min(100, Math.max(0, raw * 100));
});
</script>

<template>
  <section class="mini">
    <header>
      <img src="/icon.png" width="17" height="17" alt=""> 晚风音乐
      <button class="icon-btn" title="回到主窗口" @click="emit('exit')"><Icon name="expand" :size="14"/></button>
    </header>
    <div class="body">
      <button class="art" title="回到主窗口" @click="emit('exit')"><Cover :src="cover" :size="53" :radius="8"/></button>
      <div class="meta">
        <div class="title s3-truncate" :title="title">{{title}}</div>
        <div class="artist s3-truncate" :title="artist">{{artist}}</div>
      </div>
      <button class="icon-btn" title="上一首" @click="emit('prev')"><Icon name="prev" :size="16"/></button>
      <button class="icon-btn main" :title="playing?'暂停':'播放'" @click="emit('toggle')"><Icon :name="playing?'pause':'play'" :size="17"/></button>
      <button class="icon-btn" title="下一首" @click="emit('next')"><Icon name="next" :size="16"/></button>
    </div>
    <div class="track"><div :style="{width:fillPercent+'%'}"/></div>
  </section>
</template>
<style scoped>
.mini{height:100%;background:var(--panel-bg);border:1px solid var(--app-border);display:flex;flex-direction:column}
header,.body{display:flex;align-items:center}
header,.meta{-webkit-app-region:drag}
header{height:31px;font-size:12px;color:var(--text-muted);gap:7px;padding:0 5px 0 14px}
header img{border-radius:20%}
header button{-webkit-app-region:no-drag;margin-left:auto}
.body{padding:2px 10px 10px 14px;flex:1;gap:3px}
.art{padding:0;border:none;background:none;display:block;flex:none}
.meta{flex:1;min-width:0;margin:0 5px 0 8px}
.title{font-weight:600;font-size:15px;color:var(--text-strong)}
.artist{font-size:12px;margin-top:5px;color:var(--text-muted)}
.main,.main:hover:not(:disabled){color:var(--text-on-accent);background:var(--accent)}
.main:hover{filter:brightness(1.08)}
.track{height:3px;background:var(--track-bg)}
.track div{height:100%;background:var(--accent);transition:width .25s linear}
</style>
