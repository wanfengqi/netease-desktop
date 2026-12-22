<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import Icon from './Icon.vue';
import type { Song } from '../data/normalize';
import {
  exportPlaylist,
  importPlaylistJSON,
  summarizeImport,
  type ImportIssue,
  type ImportedPlaylist,
} from '../core/playlistIO';

const props = withDefaults(
  defineProps<{
    open: boolean;
    /** 导出模式：传入歌单内容；导入模式忽略 */
    mode: 'export' | 'import';
    playlistName?: string;
    playlistDescription?: string;
    playlistCover?: string;
    songs?: readonly Song[];
  }>(),
  {
    playlistName: '',
    playlistDescription: '',
    playlistCover: '',
    songs: () => [],
  },
);

const emit = defineEmits<{
  (e: 'close'): void;
  (e: 'imported', playlist: ImportedPlaylist): void;
}>();

const text = ref('');
const issues = ref<ImportIssue[]>([]);
const notice = ref('');
const pending = ref<ImportedPlaylist | null>(null);
const modal = ref<HTMLDialogElement>();
const file = ref<HTMLInputElement>();
const includeLocal = ref(false);
const saving = ref(false);
const localCount = computed(() => props.songs.filter(s => s.source === 'local').length);
const exported = computed(() => exportPlaylist({
  name: props.playlistName,
  description: props.playlistDescription,
  cover: props.playlistCover,
  songs: props.songs,
  includeLocal: includeLocal.value,
}));
const textSummary = computed(() => {
  if (props.mode === 'import') return '选择歌单文件或粘贴 JSON，确认后导入。';
  const {file,skipped} = exported.value;
  return '将导出 ' + file.count + ' 首' + (skipped ? '，跳过 ' + skipped + ' 首' : '') + '。只保存歌曲信息，不含音频。';
});
const emptyExport = computed(() => props.songs.length > 0 && !exported.value.file.count);
watch(modal, el => el?.showModal());
watch(() => props.open, () => {
  includeLocal.value = false;
  text.value = '';
  issues.value = [];
  notice.value = '';
  pending.value = null;
}, {immediate:true});
watch([text,includeLocal], () => {
  issues.value = [];
  notice.value = '';
  pending.value = null;
}, {flush:'sync'});

async function loadFile(event:Event) {
  const input = event.currentTarget as HTMLInputElement;
  const selected = input.files?.[0];
  if (!selected) return;
  input.value = '';
  text.value = '';
  if (selected.size > 16 * 1024 * 1024) {
    notice.value = '文件超过 16 MB，请拆分为较小的歌单';
    return;
  }
  try {
    text.value = await selected.text();
    notice.value = '已读取 ' + selected.name;
  } catch {
    notice.value = '无法读取歌单，请检查文件是否可用';
  }
}

async function copyToClipboard(): Promise<void> {
  try {
    const json=exported.value.json;
    await navigator.clipboard.writeText(json);
    notice.value = '已复制到剪贴板（' + String(json.length) + ' 字符）';
  } catch {
    text.value = exported.value.json;
    notice.value = '复制失败，请手动全选文本框内容复制';
  }
}

async function pasteFromClipboard(): Promise<void> {
  try {
    const value = await navigator.clipboard.readText();
    if (!value) {
      notice.value = '剪贴板是空的';
      return;
    }
    text.value = value;
    notice.value = '已从剪贴板读取 ' + String(value.length) + ' 字符';
  } catch (err) {
    notice.value = '读取剪贴板失败（' + (err instanceof Error ? err.message : String(err)) + '）：请手动粘贴到文本框';
  }
}

function parse(): void {
  const result = importPlaylistJSON(text.value);
  issues.value = result.issues;
  notice.value = summarizeImport(result);
  if (!result.ok) {
    pending.value = null;
    return;
  }
  const warnings = result.issues.filter((i) => i.level === 'warning');
  if (warnings.length === 0) {
    // 干净数据：直接导入
    emit('imported', result.playlist);
    return;
  }
  // 有残缺：留在面板里让用户先看清提示
  pending.value = result.playlist;
}

/** 用户看过提示后的二次确认 */
async function confirmPending() {
  const target = pending.value;
  if (!target) return;
  if (target.songs.some(s=>s.source==='local')) {
    try {
      const state=await window.api.local.state();
      if (pending.value!==target || !props.open) return;
      if (!state.ok) throw Error();
      const library=new Map(state.songs.map(song=>[song.id,song]));
      target.songs=target.songs.map(s=>s.source==='local' ? library.get(s.id) ?? s : s);
    } catch {
      notice.value='无法读取本地曲库，请稍后重试';
      return;
    }
  }
  pending.value = null;
  emit('imported', target);
}

async function download() {
  saving.value = true;
  notice.value = '';
  try {
    const result = await window.api.dialog.savePlaylist(exported.value.json);
    if (!result.ok) throw Error(result.error || '无法写入文件');
    if (!result.canceled) notice.value = '已保存歌单文件';
  } catch (err) {
    notice.value = '保存失败，请检查路径和权限。' + (err instanceof Error ? err.message : '');
  } finally {
    saving.value = false;
  }
}
</script>

<template>
  <dialog v-if="open" ref="modal" class="mask" aria-labelledby="io-title" @cancel.prevent="emit('close')" @click.self="emit('close')">
    <div class="panel" data-testid="io-panel">
      <header class="io-head">
        <h3 class="io-title" id="io-title">{{ mode === 'export' ? '导出歌单 · ' + playlistName : '导入歌单' }}</h3>
        <button type="button" class="io-close" title="关闭" @click="emit('close')">
          <Icon name="close" :size="14" />
        </button>
      </header>

      <p class="io-hint">{{ textSummary }}</p>

      <label v-if="mode==='export' && localCount" class="local">
        <input type="checkbox" v-model="includeLocal">
        备份 {{ localCount }} 首本地歌曲的完整路径，仅建议在本机使用
      </label>
      <div class="io-actions">
        <button v-if="mode==='export'" type="button" class="io-btn io-btn-accent" :disabled="emptyExport||saving" @click="download">另存为 .json</button>
        <template v-else>
          <input ref="file" hidden type="file" accept=".json,application/json" @change="loadFile"/>
          <button class="io-btn" @click="file?.click()">选择文件</button>
        </template>
        <button
          v-if="mode === 'export'"
          type="button"
          class="io-btn"
          :disabled="emptyExport"
          data-testid="io-copy"
          @click="copyToClipboard"
        >
          复制到剪贴板
        </button>
        <button
          v-if="mode === 'import'"
          type="button"
          class="io-btn"
          data-testid="io-paste"
          @click="pasteFromClipboard"
        >
          从剪贴板粘贴
        </button>
        <button
          v-if="mode === 'import' && !pending"
          type="button"
          class="io-btn io-btn-accent"
          data-testid="io-parse"
          @click="parse"
        >
          解析并导入
        </button>
        <button
          v-if="mode === 'import' && pending"
          type="button"
          class="io-btn io-btn-accent"
          data-testid="io-confirm"
          @click="confirmPending"
        >
          确认导入 {{ pending.songs.length }} 首
        </button>
      </div>

      <textarea
        v-if="mode==='import'||text"
        aria-label="歌单 JSON"
        v-model="text"
        class="io-text"
        data-testid="io-text"
        spellcheck="false"
        :readonly="mode === 'export'"
        placeholder="{ &quot;kind&quot;: &quot;netease-desktop/playlist&quot;, ... }"
      />

      <p v-if="notice" role="status" class="io-notice" data-testid="io-notice">{{ notice }}</p>

      <ul v-if="issues.length > 0" class="io-issues" data-testid="io-issues">
        <li
          v-for="(issue, i) in issues"
          :key="i"
          class="io-issue"
          :class="issue.level === 'error' ? 'is-error' : 'is-warn'"
        >
          <span class="io-badge">{{ issue.level === 'error' ? '错误' : '提示' }}</span>
          <span class="io-issue-text">{{ issue.message }}</span>
        </li>
      </ul>
    </div>
  </dialog>
</template>

<style scoped>
.local{display:flex;align-items:center;gap:7px;margin:0 0 16px;font-size:13px}
.local input{accent-color:var(--accent)}
.mask::backdrop{background:transparent}
.mask {
  max-height:none;max-width:none;height:100vh;width:100vw;
  color:inherit;margin:0;padding:0;border:0;
  position: fixed;
  inset: 0;
  background: rgba(0, 0, 0, 0.55);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 115;
}

.panel {
  width: 620px;
  max-width: calc(100vw - 48px);
  max-height: calc(100vh - 48px);
  overflow-y:auto;
  display: flex;
  flex-direction: column;
  padding: 23px 24px 17px;
  border-radius: var(--radius);
  background: var(--panel-bg);
  border: 1px solid var(--app-border);
  box-shadow: var(--shadow-pop);
}

.io-head {
  display: flex;
  align-items: center;
  gap: 8px;
}

.io-title {
  margin: 0;
  flex: 1;
  min-width: 0;
  font-size: 14px;
  font-weight: 600;
  color: var(--text-strong);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.io-close {
  width: 24px;
  height: 24px;
  flex: 0 0 auto;
  border: 0;
  border-radius: 50%;
  background: transparent;
  color: var(--text-muted);
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
}

.io-close:hover {
  background: var(--item-hover);
  color: var(--text-strong);
}

.io-hint {
  margin: 8px 0 10px;
  font-size: 13px;
  color: var(--text-muted);
}

.io-actions {
  display: flex;
  gap: 8px;
  margin-bottom: 10px;
}

.io-btn {
  height: 32px;
  padding: 0 14px;
  border: 0;
  border-radius: 14px;
  background: var(--panel-hover);
  color: var(--text);
  font-size: 12px;
  font-family: inherit;
  cursor: pointer;
}

.io-btn:disabled{opacity:.45;cursor:default}
.io-btn:hover {
  background: var(--item-hover);
  color: var(--text-strong);
}

.io-btn-accent {
  background: var(--accent);
  color: var(--text-on-accent);
}

.io-btn-accent:hover {
  background: var(--accent);
  filter: brightness(1.08);
}

.io-text {
  flex: 1;
  min-height: 135px;
  padding: 10px;
  border-radius: 8px;
  border: 1px solid var(--app-border);
  background: var(--app-bg);
  color: var(--text);
  font-family: Consolas, 'Courier New', monospace;
  font-size: 13px;
  line-height: 1.6;
  resize: vertical;
  outline: none;
  user-select: text;
}

.io-text:focus {
  border-color: var(--accent);
}

.io-notice {
  margin: 10px 0 0;
  font-size: 13px;
  color: var(--text-muted);
}

.io-issues {
  margin: 8px 0 0;
  padding: 0;
  list-style: none;
  max-height: 150px;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  gap: 5px;
}

.io-issue {
  display: flex;
  gap: 7px;
  align-items: flex-start;
  font-size: 13px;
  line-height: 1.6;
}

.io-issue-text {
  flex: 1;
  min-width: 0;
  word-break: break-word;
}

.io-badge {
  flex: 0 0 auto;
  padding: 1px 5px;
  border-radius: 3px;
  font-size: 10px;
}

.io-issue.is-error .io-badge {
  background: var(--accent);
  color: var(--text-on-accent);
}

.io-issue.is-error .io-issue-text {
  color: var(--text-strong);
}

.io-issue.is-warn .io-badge {
  background: var(--panel-hover);
  color: var(--text-muted);
}

.io-issue.is-warn .io-issue-text {
  color: var(--text-muted);
}
</style>
