<script setup lang="ts">
/**
 * 右键菜单（S3）：歌曲行的"下一首播放 / 加入队列 / 从队列移除"。
 *
 * 定位策略：先按点击点放，超出视口就向另一侧翻 —— 右键在窗口右边缘时不翻会飞出屏幕。
 */
import { computed, onBeforeUnmount, onMounted, ref } from 'vue';

export interface MenuItem {
  id: string;
  label: string;
  disabled?: boolean;
  danger?: boolean;
}

const props = defineProps<{
  x: number;
  y: number;
  items: readonly MenuItem[];
}>();

const emit = defineEmits<{
  (e: 'select', id: string): void;
  (e: 'close'): void;
}>();

const root = ref<HTMLElement>();
const style = computed(() => {
  const height = Math.min(window.innerHeight - 16,props.items.length*36+12);
  return {
    left:Math.max(8,Math.min(props.x,window.innerWidth-208))+'px',
    top:Math.max(8,Math.min(props.y,window.innerHeight-height-8))+'px',
  };
});

function onGlobalDown(): void {
  emit('close');
}

function onKey(event: KeyboardEvent): void {
  if (event.key === 'Escape') {event.stopImmediatePropagation();emit('close');}
  if (event.key==='ArrowUp'||event.key==='ArrowDown') {
    event.preventDefault();
    const buttons=Array.from(root.value?.querySelectorAll('button') ?? []);
    const current=buttons.indexOf(document.activeElement as HTMLButtonElement);
    buttons[(current+(event.key==='ArrowDown'?1:-1)+buttons.length)%buttons.length]?.focus();
  }
}

onMounted(() => {
  window.addEventListener('mousedown', onGlobalDown);
  root.value?.querySelector('button')?.focus({preventScroll:true});
  window.addEventListener('blur', onGlobalDown);
  window.addEventListener('keydown', onKey);
});

onBeforeUnmount(() => {
  window.removeEventListener('mousedown', onGlobalDown);
  window.removeEventListener('blur', onGlobalDown);
  window.removeEventListener('keydown', onKey);
});
</script>

<template>
  <div ref="root" class="ctx" role="menu" :style="style" @mousedown.stop @contextmenu.prevent>
    <button
      v-for="item in items"
      :key="item.id"
      type="button"
      class="ctx-item" role="menuitem" :title="item.label"
      :class="{ 'is-danger': item.danger }"
      :disabled="item.disabled"
      @click="emit('select', item.id)"
    >
      {{ item.label }}
    </button>
  </div>
</template>

<style scoped>
.ctx {
  position: fixed;
  width:200px;max-height:calc(100vh - 16px);overflow:auto;
  padding: 4px;
  border-radius: 8px;
  background: var(--panel-bg);
  border: 1px solid var(--app-border);
  box-shadow: var(--shadow-pop);
  z-index: 90;
  display: flex;
  flex-direction: column;
}

.ctx-item {
  border: 0;
  background: transparent;
  text-align: left;
  padding: 8px 10px;
  border-radius: 5px;
  font-size: 13px; height:36px;flex:none;white-space:nowrap;text-overflow:ellipsis;overflow:hidden;
  color: var(--text);
  cursor: pointer;
}

.ctx-item:hover:not(:disabled) {
  background: var(--item-hover);
  color: var(--text-strong);
}

.ctx-item:disabled {
  opacity: 0.4;
  cursor: default;
}

.ctx-item.is-danger:hover {
  color: var(--accent);
}
</style>
