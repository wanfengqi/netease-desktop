<script setup lang="ts">
/**
 * 推荐卡片（S5）：方形封面 + 标题 + 副标题，整块可点。
 *
 * 与旧 HomeView 里内联的 grid-card 的差别：
 *  - 封面尺寸自适应容器（不写死 132），横滑列表与网格都能用；
 *  - 右上角可挂一个角标（榜单用"更新频率"，歌单用播放量）；
 *  - 卡片本身是 <button>，键盘可聚焦，不需要额外 tabindex。
 */
import Icon from './Icon.vue';
import Cover from './Cover.vue';

withDefaults(
  defineProps<{
    title: string;
    subtitle?: string;
    cover?: string;
    /** 右上角小角标 */
    badge?: string;
    /** 圆形封面（歌手/电台用） */
    round?: boolean;
    fallbackIcon?: 'music' | 'album' | 'artist';
  }>(),
  { subtitle: '', cover: '', badge: '', round: false, fallbackIcon: 'album' },
);

const emit = defineEmits<{ (e: 'open'): void }>();
</script>

<template>
  <button type="button" class="rec-card" :title="title" @click="emit('open')">
    <div class="rc-cover-wrap" :class="{ round }">
      <Cover :src="cover" :size="0" :radius="round ? 999 : 11" :fallback-icon="fallbackIcon" />
      <span v-if="badge" class="rc-badge">{{ badge }}</span>
      <span class="open" aria-hidden="true"><Icon name="forward" :size="18"/></span>
    </div>
    <div class="rc-title">{{ title }}</div>
    <div v-if="subtitle" class="rc-sub s3-truncate">{{ subtitle }}</div>
  </button>
</template>

<style scoped>
.rec-card{display:flex;flex-direction:column;padding:0;border:0;background:none;text-align:left;color:inherit;min-width:0}
.rc-cover-wrap{position:relative;width:100%;aspect-ratio:1;border-radius:11px;overflow:hidden;box-shadow:inset 0 0 0 1px #ffffff12}
.rc-cover-wrap.round{border-radius:50%}
.rc-cover-wrap :deep(img){transition:transform .3s ease}
.rec-card:hover :deep(img){transform:scale(1.04)}
.rc-badge{position:absolute;inset:0 0 auto;padding:8px 10px 22px;background:linear-gradient(#0006,transparent);color:white;text-shadow:0 1px 4px #0006;font-size:12px;text-align:right;font-variant-numeric:tabular-nums}
.open{position:absolute;bottom:10px;right:10px;display:grid;place-items:center;width:30px;height:30px;background:#fffe;color:#272729;border-radius:50%;opacity:0;transform:translateY(4px);transition:.2s}
.rec-card:is(:hover,:focus-visible) .open{opacity:1;transform:none}
.rc-title{display:-webkit-box;-webkit-box-orient:vertical;-webkit-line-clamp:2;overflow:hidden;overflow-wrap:anywhere;font-size:14px;color:var(--text-strong);line-height:1.5;margin-top:9px}
.rec-card:hover .rc-title{color:var(--accent)}
.rc-sub{font-size:12px;color:var(--text-muted);max-width:100%;margin-top:3px}
</style>
