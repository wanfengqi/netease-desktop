<script setup lang="ts">
/**
 * 内联 SVG 图标表（S3）。
 *
 * 约束第 6 条禁止 emoji；图标字体又会引入外部资源与字体闪烁。
 * 这里把手绘图元（线/圆/多边形）直接写在 TS 里，由模板渲染成 SVG：
 * 形状可读、可改、缩放不糊，颜色走 currentColor 天然跟随主题变量。
 */
import { computed } from 'vue';

export type IconName =
  | 'play'
  | 'pause'
  | 'prev'
  | 'next'
  | 'volume'
  | 'mute'
  | 'repeat'
  | 'repeatOne'
  | 'shuffle'
  | 'order'
  | 'queue'
  | 'search'
  | 'home'
  | 'discover'
  | 'library'
  | 'local'
  | 'downloads'
  | 'settings'
  | 'back'
  | 'minus'
  | 'square'
  | 'close'
  | 'music'
  | 'album'
  | 'artist'
  | 'more'
  | 'heart'
  | 'heartFilled'
  | 'clock' | 'timer' | 'plus' | 'forward' | 'wave' | 'mini' | 'lyrics' | 'comment'
  | 'chevronDown' | 'refresh' | 'check' | 'grip' | 'expand' | 'listAdd' | 'palette';

type Prim =
  | { t: 'path'; d: string }
  | { t: 'circle'; cx: number; cy: number; r: number }
  | { t: 'rect'; x: number; y: number; w: number; h: number; rx?: number }
  | { t: 'polygon'; points: string }
  /** 实心路径：形状同 path，但按填充渲染（收藏这类需要空心/实心两态的图标） */
  | { t: 'fillpath'; d: string };

const props = withDefaults(defineProps<{ name: IconName; size?: number }>(), { size: 16 });

/** 心形：同一形状服务空心（描边）与实心（填充）两态，收藏前后只有填充差，不跳形 */
const HEART_D =
  'M12 21.35l-1.45-1.32C5.4 15.36 2 12.28 2 8.5 2 5.42 4.42 3 7.5 3c1.74 0 3.41.81 4.5 2.09C13.09 3.81 14.76 3 16.5 3 19.58 3 22 5.42 22 8.5c0 3.78-3.4 6.86-8.55 11.54L12 21.35z';

const ICONS: Record<IconName, Prim[]> = {
  play: [{t:'fillpath',d:'M6 4.8c0-1.22 1.3-1.94 2.34-1.3l12 7.22a1.5 1.5 0 0 1 0 2.56l-12 7.22A1.52 1.52 0 0 1 6 19.2z'}],
  clock:[{t:'circle',cx:12,cy:12,r:9},{t:'path',d:'M12 7v5l3.5 2'}],
  timer:[{t:'path',d:'M20.8 14.3A9.1 9.1 0 0 1 9.7 3.2a9.1 9.1 0 1 0 11.1 11.1Z M16 3v5m-2.5-2.5h5M20 9v2m-1-1h2'}],
  plus:[{t:'path',d:'M5 12h14M12 5v14'}],
  forward:[{t:'path',d:'M9 5l7 7-7 7'}],
  chevronDown:[{t:'path',d:'M5 9l7 7 7-7'}],
  wave:[{t:'path',d:'M3 10v4m4.5-9v14M12 8v8M16.5 3v18M21 9v6'}],
  lyrics:[{t:'rect',x:3,y:4,w:18,h:16,rx:3},{t:'path',d:'M7 10h10M7 14h7'}],
  mini:[{t:'rect',x:2.5,y:4.5,w:19,h:15,rx:2.7},{t:'rect',x:11,y:11,w:7,h:5,rx:1}],
  comment:[{t:'path',d:'M4 18a8.6 8.6 0 0 1-1.5-5C2.5 7.3 6.7 3.7 12 3.7s9.5 3.6 9.5 8.5c0 5-4.2 8.5-9.5 8.5a10 10 0 0 1-4.3-.9L3 21zM8 12h.1m3.9 0h.1m3.9 0h.1'}],
  refresh:[{t:'path',d:'M3.5 11A8.6 8.6 0 0 1 19 7.1l1.5 1.8m0-5.4v5.4h-5.4m5.4 4.1A8.6 8.6 0 0 1 5 17l-1.5-1.9m0 5.4v-5.4h5.4'}],
  check:[{t:'path',d:'M4.5 12.5l5 5 10-11'}],
  grip:[{t:'path',d:'M9 6h.1M15 6h.1M9 12h.1M15 12h.1M9 18h.1M15 18h.1'}],
  listAdd:[{t:'path',d:'M3 6h17M3 12h9M3 18h8M18 12v9m-4.5-4.5h9'}],
  expand:[{t:'path',d:'M4 10V4h6m4 0h6v6m0 4v6h-6m-4 0H4v-6'}],
  palette:[{t:'path',d:'M12 3c5 0 9.5 3.5 9.5 8s-2.5 5.4-5.4 5.4c-3 0-3.2 1-2.6 2.5.5 1.2-.3 2.3-1.8 2.3A9.1 9.1 0 0 1 12 3Z M7 12h.1M9 8h.1M14 7h.1M17.3 10.5h.1'}],
  pause: [{ t:'fillpath',d:'M5.5 5Q5.5 4 6.5 4h2.6q1 0 1 1v14q0 1-1 1H6.5q-1 0-1-1zM14 5q0-1 1-1h2.6q1 0 1 1v14q0 1-1 1H15q-1 0-1-1z' }],
  prev: [{t:'fillpath',d:'M4 5.5Q4 4 5.5 4T7 5.5v6L18 4.3c1-.65 2-.12 2 1v13.4c0 1.12-1 1.65-2 1L7 12.5v6Q7 20 5.5 20T4 18.5z'}],
  next: [{t:'fillpath',d:'M20 5.5Q20 4 18.5 4T17 5.5v6L6 4.3c-1-.65-2-.12-2 1v13.4c0 1.12 1 1.65 2 1l11-7.2v6q0 1.5 1.5 1.5t1.5-1.5z'}],
  volume: [
    { t: 'polygon', points: '4,9.5 8,9.5 12,5.5 12,18.5 8,14.5 4,14.5' },
    { t: 'path', d: 'M15.5 9.2a4 4 0 0 1 0 5.6' },
    { t: 'path', d: 'M18 6.7a7.5 7.5 0 0 1 0 10.6' },
  ],
  mute: [
    { t: 'polygon', points: '4,9.5 8,9.5 12,5.5 12,18.5 8,14.5 4,14.5' },
    { t: 'path', d: 'M16 9.5l5 5M21 9.5l-5 5' },
  ],
  repeat: [
    { t: 'path', d: 'M4 9.5A4.5 4.5 0 0 1 8.5 5H20' },
    { t: 'polygon', points: '17,2.4 20.6,5 17,7.6' },
    { t: 'path', d: 'M20 14.5A4.5 4.5 0 0 1 15.5 19H4' },
    { t: 'polygon', points: '7,16.4 3.4,19 7,21.6' },
  ],
  repeatOne: [
    { t: 'path', d: 'M4 9.5A4.5 4.5 0 0 1 8.5 5H20' },
    { t: 'polygon', points: '17,2.4 20.6,5 17,7.6' },
    { t: 'path', d: 'M20 14.5A4.5 4.5 0 0 1 15.5 19H4' },
    { t: 'polygon', points: '7,16.4 3.4,19 7,21.6' },
    { t: 'path', d: 'M10.8 10.4l2.1-1.2v6' },
  ],
  shuffle: [
    { t: 'path', d: 'M3 6.5h3.6l10 11h4.4' },
    { t: 'polygon', points: '18.4,3.9 21.6,6.5 18.4,9.1' },
    { t: 'path', d: 'M3 17.5h3.6l3-3.3' },
    { t: 'path', d: 'M13.2 8.6l3.4-3.8h3.4' },
  ],
  order: [
    { t: 'path', d: 'M4 7h11' },
    { t: 'path', d: 'M4 12h11' },
    { t: 'path', d: 'M4 17h7' },
    { t: 'path', d: 'M18 20v-9' },
    { t: 'polygon', points: '15.4,12.6 18,10 20.6,12.6' },
  ],
  queue: [
    { t: 'path', d: 'M4 7h10' },
    { t: 'path', d: 'M4 12h10' },
    { t: 'path', d: 'M4 17h7' },
    { t: 'polygon', points: '15.5,9 21,12 15.5,15' },
  ],
  search: [
    { t: 'circle', cx: 10.5, cy: 10.5, r: 6.5 },
    { t: 'path', d: 'M15.4 15.4L21 21' },
  ],
  home: [{ t: 'path', d: 'M3.5 10.8L12 3.5l8.5 7.3V20a1 1 0 0 1-1 1h-15a1 1 0 0 1-1-1z' }],
  discover: [{t:'path',d:'M4 18v-6m5.3 6V5m5.4 13V9M20 18V3M3 21h18'}],
  library: [
    { t: 'path', d: 'M5 4.5v15' },
    { t: 'path', d: 'M10.5 4.5v15' },
    { t: 'path', d: 'M16 5.5l4 15' },
  ],
  local: [
    { t: 'path', d: 'M3 6h7l2 2h9v11H3z' },
    { t: 'path', d: 'M9 15.5v-5l6-1.3v5.1' },
    { t: 'circle', cx: 7.5, cy: 15.8, r: 1.8 },
    { t: 'circle', cx: 13.5, cy: 14.6, r: 1.8 },
  ],
  downloads: [
    { t: 'path', d: 'M12 3v12m-5-5 5 5 5-5M4 17v3h16v-3' },
  ],
  settings: [
    {t:'circle',cx:12,cy:12,r:3.3},
    {t:'path',d:'M10 3l-1 2.3-2 .9-2.4-.1-1.9 3.4L4 11v2l-1.3 1.6 1.9 3.3 2.4-.1 2 .9 1 2.3h4l1-2.3 2-.9 2.4.1 1.9-3.3L20 13v-2l1.3-1.5-1.9-3.4-2.4.1-2-.9L14 3z'},
  ],
  back: [{ t: 'path', d: 'M14.8 5.2L8 12l6.8 6.8' }],
  minus: [{ t: 'path', d: 'M5 12h14' }],
  square: [{ t: 'rect', x: 5.8, y: 5.8, w: 12.4, h: 12.4, rx: 1.4 }],
  close: [{ t: 'path', d: 'M6.2 6.2l11.6 11.6M17.8 6.2L6.2 17.8' }],
  music: [
    { t: 'circle', cx: 7, cy: 17.2, r: 2.8 },
    { t: 'circle', cx: 17.6, cy: 15.2, r: 2.8 },
    { t: 'path', d: 'M9.8 17.2V6.4l10.6-2.1v10.9' },
  ],
  album: [
    { t: 'circle', cx: 12, cy: 12, r: 8.6 },
    { t: 'circle', cx: 12, cy: 12, r: 2.6 },
  ],
  artist: [
    { t: 'circle', cx: 12, cy: 8.2, r: 3.9 },
    { t: 'path', d: 'M4.6 20.2c0-3.6 3.3-6.2 7.4-6.2s7.4 2.6 7.4 6.2' },
  ],
  heart: [{ t: 'path', d: HEART_D }],
  heartFilled: [{ t: 'fillpath', d: HEART_D }],
  more: [
    { t: 'circle', cx: 5.6, cy: 12, r: 1.5 },
    { t: 'circle', cx: 12, cy: 12, r: 1.5 },
    { t: 'circle', cx: 18.4, cy: 12, r: 1.5 },
  ],
};

const prims = computed(() => ICONS[props.name]);
</script>

<template>
  <svg
    class="icon"
    :width="size"
    :height="size"
    viewBox="0 0 24 24"
    fill="none"
    stroke="currentColor"
    stroke-width="1.8"
    stroke-linecap="round"
    stroke-linejoin="round"
    aria-hidden="true"
    focusable="false"
  >
    <template v-for="(p, i) in prims" :key="i">
      <path v-if="p.t === 'path'" :d="p.d" />
      <circle v-else-if="p.t === 'circle'" :cx="p.cx" :cy="p.cy" :r="p.r" />
      <rect
        v-else-if="p.t === 'rect'"
        :x="p.x"
        :y="p.y"
        :width="p.w"
        :height="p.h"
        :rx="p.rx ?? 0"
      />
      <polygon v-else-if="p.t === 'polygon'" :points="p.points" fill="currentColor" stroke="none" />
      <path v-else :d="p.d" fill="currentColor" stroke="none" />
    </template>
  </svg>
</template>

<style scoped>
.icon {
  display: block;
  flex: 0 0 auto;
  pointer-events: none;
}
</style>
