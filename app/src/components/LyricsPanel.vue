<script setup lang="ts">
/**
 * 歌词滚动区（S4）。
 *
 * 三条硬约束：
 *  1. **只读歌词**：不取歌词、不算当前行 —— 下标由父组件用 core/lyrics.ts 的二分算好传进来。
 *     这样偏移改了只重算一次，滚动区不需要知道偏移的存在。
 *  2. **上下渐隐**用 mask-image，不用盖两块渐变色矩形 —— 后者会和背景图打架。
 *  3. **空态必须有内容**：无歌词时显示明确文案（含音源名），不是空白区域。
 *
 * 点击某行 → 跳到该行（emit seek），目标时间由父组件按偏移折算。
 */
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue';
import Icon from './Icon.vue';

const props = withDefaults(
  defineProps<{
    /** 歌词行（原始时间轴，只用于显示） */
    lines: readonly { time: number; text: string }[];
    /** 当前高亮行下标；-1 表示还没到第一句 */
    activeIndex: number;
    translations?: readonly string[];
    /** 无时间轴但有纯文本时显示的内容 */
    plainText?: string;
    loading?: boolean;
    /** 歌词来源（"网易云" / "咪咕"），只用于空态文案 */
    sourceLabel?: string;
    /** 加载失败的原因 */
    error?: string;
  }>(),
  { plainText: '', loading: false, sourceLabel: '网易云', error: '' },
);

const emit = defineEmits<{
  (e: 'seek', index: number): void;
}>();

const scrollerRef = ref<HTMLDivElement | null>(null);
const hasLines = computed(() => props.lines.length > 0);
const hasPlain = computed(() => !hasLines.value && props.plainText.trim() !== '');

let followTimer: ReturnType<typeof setTimeout> | undefined;
let sizeObserver: ResizeObserver | undefined;
function center(smooth=false) {
  const scroll = scrollerRef.value;
  if (!scroll || followTimer) return;
  const node = scroll.querySelector<HTMLElement>('[data-line="'+props.activeIndex+'"]');
  const top = node ? node.offsetTop - (scroll.clientHeight - node.offsetHeight) / 2 : 0;
  const animate = smooth && !matchMedia('(prefers-reduced-motion: reduce)').matches;
  scroll.scrollTo({top,behavior:animate?'smooth':'instant'});
}
function browse() {
  clearTimeout(followTimer);
  followTimer = setTimeout(() => {followTimer=undefined;center(true)}, 3000);
}
function jump(index:number) {
  clearTimeout(followTimer);
  followTimer=undefined;
  emit('seek',index);
  void nextTick(()=>center(true));
}
watch(scrollerRef, el=>{
  sizeObserver?.disconnect();
  if(!el) return;
  sizeObserver=new ResizeObserver(()=>center());
  sizeObserver.observe(el);
});
watch(() => props.activeIndex, () => center(true), {flush:'post'});
watch([() => props.lines, () => props.translations], () => {
  clearTimeout(followTimer);
  followTimer=undefined;
  center();
}, {flush:'post'});
onBeforeUnmount(()=>{sizeObserver?.disconnect();clearTimeout(followTimer)});
</script>

<template>
  <div class="lyrics-panel" :class="{ 'is-empty': !hasLines && !hasPlain && !loading }">
    <!-- 加载态 -->
    <div v-if="loading" class="ly-state">
      <span class="ly-dot" />
      <span>正在加载歌词…</span>
    </div>

    <!-- 纯文本歌词（无时间轴） -->
    <div v-else-if="hasPlain" class="ly-plain">
      <div class="ly-plain-hint">该歌词未带时间轴，仅能显示全文</div>
      <p v-for="(row, i) in plainText.split('\n')" :key="i">{{ row }}</p>
    </div>

    <!-- 有时间轴的歌词 -->
    <div v-else-if="hasLines" ref="scrollerRef" class="ly-scroller" @wheel.passive="browse" @touchmove.passive="browse">
      <div class="ly-list">
        <div class="ly-pad" />
        <button
          v-for="(line, i) in lines"
          :key="i"
          type="button"
          class="ly-line"
          :class="{ 'is-active': i === activeIndex, 'is-near': Math.abs(i - activeIndex) === 1 }"
          :data-line="i"
          @click="jump(i)" :aria-current="i===activeIndex?'true':undefined"
        >
          {{ line.text }}<small v-if="translations?.[i]">{{ translations[i] }}</small>
        </button>
        <div class="ly-pad" />
      </div>
    </div>

    <!-- 空态：明确说明为什么没有歌词 -->
    <div v-else class="ly-state ly-empty">
      <div class="ly-empty-icon">
        <Icon name="music" :size="26" />
      </div>
      <div class="ly-empty-title">暂无歌词</div>
      <div class="ly-empty-sub">
        <template v-if="error">{{ sourceLabel }} 歌词暂时无法加载</template>
        <template v-else-if="sourceLabel === '本地'">在音频旁放入同名的 .lrc 歌词文件即可同步显示</template>
        <template v-else>{{ sourceLabel }} 暂无这首歌的歌词</template>
      </div>
    </div>
  </div>
</template>

<style scoped>
.lyrics-panel {
  position: relative;
  flex: 1;
  min-height: 0;
  overflow: hidden;
  display: flex;
  flex-direction: column;
}

.ly-scroller {
  position:relative;flex:1;min-height:0;overflow-y:auto;overflow-x:hidden;
  mask-image:linear-gradient(transparent,#000 14%,#000 86%,transparent);
  scrollbar-width:none;overflow-anchor:none;
}
.ly-list {height:100%;padding:0 4px}
.ly-pad{height:calc(50% - 22px)}
.ly-line {
  display:block;width:100%;text-align:inherit;border:0;background:none;padding:10px 12px;border-radius:8px;
  font-size:clamp(17px,min(1.7vw,2.7vh),28px);font-weight:500;line-height:1.42;color:var(--text);opacity:.62;
  transition:color .2s,opacity .2s,transform .24s;transform-origin:var(--ly-origin,left center);overflow-wrap:anywhere;
}
.ly-line small{display:block;font-size:.76em;margin-top:4px;opacity:.84;font-weight:400}
.ly-line:hover{background:var(--item-hover);opacity:1}
.ly-line.is-near{opacity:.83}
.ly-line.is-active{color:var(--text-strong);opacity:1;font-weight:700;transform:scale(1.045);width:95.5%}
.ly-state {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  color: var(--text-muted);
  font-size: 12px;
  padding: 20px;
  text-align: center;
}

.ly-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--accent);
  animation: ly-pulse 1.1s ease-in-out infinite;
}

@keyframes ly-pulse {
  0%,
  100% {
    opacity: 0.35;
    transform: scale(0.8);
  }
  50% {
    opacity: 1;
    transform: scale(1.1);
  }
}

.ly-empty-icon {
  width: 54px;
  height: 54px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--panel-hover);
  color: var(--text-muted);
  margin-bottom: 2px;
}

.ly-empty-title {
  font-size: 14px;
  color: var(--text-strong);
  font-weight: 600;
}

.ly-empty-sub {
  max-width: 320px;
  line-height: 1.6;
}

.ly-plain {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: 12px 6px;
  color: var(--text);
  font-size: 14px;
  line-height: 1.9;
  mask-image: linear-gradient(to bottom, transparent 0, #000 8%, #000 92%, transparent 100%);
  -webkit-mask-image: linear-gradient(to bottom, transparent 0, #000 8%, #000 92%, transparent 100%);
}

.ly-plain p {
  margin: 0 0 6px;
}

.ly-plain-hint {
  margin-bottom: 10px;
  font-size: 11px;
  color: var(--text-muted);
}
</style>
