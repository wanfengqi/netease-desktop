<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { storeToRefs } from 'pinia';
import Cover from '../components/Cover.vue';
import ConfirmDialog from '../components/ConfirmDialog.vue';
import HistoryList from '../components/HistoryList.vue';
import Icon from '../components/Icon.vue';
import PlaylistIOPanel from '../components/PlaylistIOPanel.vue';
import PlaylistTrackList from '../components/PlaylistTrackList.vue';
import PlaylistEditView from './PlaylistEditView.vue';
import PromptDialog from '../components/PromptDialog.vue';
import SongList from '../components/SongList.vue';
import type { Song } from '../data/normalize';
import type { ImportedPlaylist } from '../core/playlistIO';
import { useConfigStore } from '../stores/config';
import { useFavoritesStore } from '../stores/favorites';
import { useHistoryStore, type HistoryEntry } from '../stores/history';
import { usePlaylistsStore, toRemotePlaylist, type CollectedPlaylist, type LocalPlaylist } from '../stores/playlists';
import { usePlayerStore } from '../stores/player';
import { useToastStore } from '../stores/toast';
import { useNavigationStore } from '../stores/navigation';

const config = useConfigStore();
const favorites = useFavoritesStore();
const history = useHistoryStore();
const playlists = usePlaylistsStore();
const player = usePlayerStore();
const toast = useToastStore();
const nav = useNavigationStore();

const {section,playlistId:openPlaylistId} = storeToRefs(nav);
const openPlaylist = computed<LocalPlaylist | null>(() =>
  openPlaylistId.value ? playlists.byId(openPlaylistId.value) : null,
);
/** 非空时整个内容区换成 PlaylistEditView（nav.ts 归协调者，这里用页内切换） */
const editingId = ref('');
watch([section, openPlaylistId], () => {
  if (section.value !== 'created' || editingId.value !== openPlaylistId.value) editingId.value = '';
});


// ---------------------------------------------------------------- 弹窗状态
const promptOpen = ref(false);
const promptMode = ref<'create' | 'edit'>('create');
const confirmOpen = ref(false);
const confirmText = ref('');
const pendingDeleteId = ref('');
const ioOpen = ref(false);
const ioMode = ref<'export' | 'import'>('export');

const favoriteSongs = computed<readonly Song[]>(() => favorites.songs);
const recentSongs = computed<readonly Song[]>(() => config.recent);
const historyGroups = computed(() => history.groups);

const currentList = computed<readonly Song[]>(() => {
  if (section.value === 'favorites') return favoriteSongs.value;
  if (section.value === 'recent') return recentSongs.value;
  return [];
});

const emptyText = computed(() => {
  if (section.value === 'favorites') return '点击歌曲旁的爱心，就能在这里找到它';
  return '还没有播放记录';
});

// ---------------------------------------------------------------- 播放
async function play(index: number): Promise<void> {
  await player.playList(currentList.value, index);
}

async function playHistory(entry: HistoryEntry): Promise<void> {
  await player.playList([entry.song], 0);
}

async function playLocal(playlist: LocalPlaylist, index = 0): Promise<void> {
  if (playlist.songs.length === 0) return;
  await player.playList(playlist.songs, index);
}

// ---------------------------------------------------------------- 收藏动作
function toggleFavorite(song: Song): void {
  const on = favorites.toggle(song);
  toast.push(on ? '已收藏《' + song.name + '》' : '已取消收藏《' + song.name + '》');
}

function favoriteFromHistory(entry: HistoryEntry): void {
  toggleFavorite(entry.song);
}

// ---------------------------------------------------------------- 歌单动作
function openCreate(): void {
  promptMode.value = 'create';
  promptOpen.value = true;
}

function openEdit(playlist: LocalPlaylist): void {
  openPlaylistId.value = playlist.id;
  editingId.value = playlist.id;
  section.value = 'created';
}

function onSubmitPrompt(payload: { name: string; description: string; cover: string }): void {
  const created = playlists.create(payload);
  openPlaylistId.value = created.id;
  section.value = 'created';
  promptOpen.value = false;
  toast.push('已创建歌单《' + created.name + '》');
}

/** 删除必须二次确认：先开确认框，确认后才真删 */
function askDelete(playlist: LocalPlaylist): void {
  pendingDeleteId.value = playlist.id;
  confirmText.value = playlist.name;
  confirmOpen.value = true;
}

function onConfirmDelete(): void {
  const id = pendingDeleteId.value;
  confirmOpen.value = false;
  pendingDeleteId.value = '';
  if (!id) return;
  const target = playlists.byId(id);
  playlists.remove(id);
  if (openPlaylistId.value === id) openPlaylistId.value = '';
  toast.push('已删除歌单《' + (target?.name ?? '') + '》');
}

function onMove(payload: { from: number; to: number }): void {
  if (!openPlaylist.value) return;
  playlists.move(openPlaylist.value.id, payload.from, payload.to);
}

function onRemoveTrack(payload: { index: number; song: Song }): void {
  if (!openPlaylist.value) return;
  playlists.removeAt(openPlaylist.value.id, payload.index);
  toast.push('已从歌单移除《' + payload.song.name + '》');
}

// ---------------------------------------------------------------- 导入导出
function openIO(mode: 'export' | 'import'): void {
  ioMode.value = mode;
  ioOpen.value = true;
}

function onImported(playlist: ImportedPlaylist): void {
  const created = playlists.importAsPlaylist(
    { name: playlist.name, description: playlist.description, cover: playlist.cover },
    playlist.songs,
  );
  openPlaylistId.value = created.id;
  section.value = 'created';
  ioOpen.value = false;
  toast.push('已导入歌单《' + created.name + '》：' + String(created.songs.length) + ' 首');
}

function exportCurrent(): void {
  if (!openPlaylist.value) return;
  openIO('export');
}

// ---------------------------------------------------------------- 收藏的线上歌单
function openRemote(item: CollectedPlaylist): void {
  nav.openPlaylist(toRemotePlaylist(item));
}

function clearHistory(): void {
  history.clear();
  toast.push('已清空播放历史');
}

function openLocal(playlist: LocalPlaylist): void {
  openPlaylistId.value = playlist.id;
  section.value = 'created';
}

const clearingHistory=ref(false);
</script>

<template>
  <div class="library">
    <section v-if="editingId" class="lb-content">
      <PlaylistEditView
        :playlist-id="editingId"
        @close="editingId = ''"
        @deleted="editingId = ''; openPlaylistId = ''"
      />
    </section>

    <section v-else class="lb-content">
      <!-- 歌单详情 -->
      <template v-if="openPlaylist">
        <header class="ply-head">
          <Cover :src="openPlaylist.cover || openPlaylist.songs[0]?.album.picUrl" :size="112" :radius="10" fallback-icon="album" />
          <div class="ply-meta">
            <div class="ply-kind"><Icon name="library" :size="12" /> 我创建的歌单</div>
            <h2 class="ply-title">{{ openPlaylist.name }}</h2>
            <p v-if="openPlaylist.description" class="ply-desc">{{ openPlaylist.description }}</p>
            <p class="ply-sub">{{ openPlaylist.songs.length }} 首</p>
            <div class="ply-actions">
              <button
                type="button"
                class="lb-primary"
                :disabled="openPlaylist.songs.length === 0"
                @click="playLocal(openPlaylist, 0)"
              >
                <Icon name="play" :size="13" />
                播放全部
              </button>
              <button type="button" class="lb-btn" data-testid="playlist-edit" @click="openEdit(openPlaylist)">
                编辑
              </button>
              <button type="button" class="lb-btn" data-testid="playlist-export" @click="exportCurrent">
                导出
              </button>
              <button
                type="button"
                class="lb-btn lb-btn-danger"
                data-testid="playlist-delete"
                @click="askDelete(openPlaylist)"
              >
                删除
              </button>
            </div>
          </div>
        </header>
        <div class="lb-body">
          <PlaylistTrackList
            :songs="openPlaylist.songs"
            :active-key="player.songKey"
            :playing="player.playing"
            empty-text="右键点击歌曲，选择「添加到歌单」"
            @play="playLocal(openPlaylist, $event)"
            @move="onMove"
            @remove="onRemoveTrack"
          />
        </div>
      </template>

      <!-- 歌单集合 -->
      <template v-else-if="section === 'created' || section === 'collected'">
        <header class="lb-head">
          <h2 class="lb-title">{{ section === 'created' ? '我创建的歌单' : '我收藏的歌单' }}</h2>
          <span class="lb-sub">{{ section === 'created' ? playlists.count : playlists.collectedCount }} 个</span>
          <button v-if="section==='created'" class="action lb-head-act" data-testid="library-import" @click="openIO('import')">导入歌单</button>
          <button v-if="section==='created'" class="primary-action" @click="openCreate"><Icon name="plus"/>新建歌单</button>
        </header>
        <div class="lb-body">
          <div
            v-if="(section === 'created' ? playlists.count : playlists.collectedCount) === 0"
            class="lb-empty"
          >
            <Icon name="library" :size="24" />
            <p>{{ section === 'created' ? '点击「新建歌单」收藏喜欢的音乐' : '还没有收藏线上歌单' }}</p>
          </div>

          <div v-else class="ply-grid">
            <template v-if="section === 'created'">
              <article
                v-for="item in playlists.local"
                :key="item.id"
                class="ply-card"
                data-testid="playlist-card"
                @click="openLocal(item)"
              >
                <Cover :src="item.cover || item.songs[0]?.album.picUrl" :size="112" :radius="8" fallback-icon="album" />
                <div class="ply-card-name s3-truncate">{{ item.name }}</div>
                <div class="ply-card-sub">{{ item.songs.length }} 首</div>
                <div class="ply-card-ops">
                  <button type="button" class="op" title="编辑" @click.stop="openEdit(item)">编辑</button>
                  <button type="button" class="op op-danger" title="删除" @click.stop="askDelete(item)">
                    删除
                  </button>
                </div>
              </article>
            </template>

            <template v-else>
              <article
                v-for="item in playlists.collected"
                :key="item.id"
                class="ply-card"
                data-testid="collected-card"
                @click="openRemote(item)"
              >
                <Cover :src="item.cover" :size="112" :radius="8" fallback-icon="album" />
                <div class="ply-card-name s3-truncate">{{ item.name }}</div>
                <div class="ply-card-sub">
                  {{ item.source === 'migu' ? '咪咕' : '网易云' }} · {{ item.count }} 首
                </div>
                <div class="ply-card-ops">
                  <button type="button" class="op op-danger" @click.stop="playlists.uncollect(item.id)">
                    取消收藏
                  </button>
                </div>
              </article>
            </template>
          </div>
        </div>
      </template>

      <!-- 播放历史 -->
      <template v-else-if="section === 'history'">
        <header class="lb-head">
          <h2 class="lb-title">播放历史</h2>
          <span class="lb-sub">{{ history.count }} 条</span>
          <button class="action lb-head-act" @click="nav.library('recent')">最近播放</button>
          <button
            v-if="history.count > 0"
            type="button"
            class="lb-btn lb-btn-danger"
            data-testid="history-clear"
            @click="clearingHistory=true"
          >
            清空历史
          </button>
        </header>
        <div class="lb-body">
          <HistoryList
            :groups="historyGroups"
            :active-key="player.songKey"
            :playing="player.playing"
            @play="playHistory"
            @remove="history.remove"
            @favorite="favoriteFromHistory"
          />
        </div>
      </template>

      <!-- 收藏 / 最近播放 -->
      <template v-else>
        <header class="lb-head">
          <h2 class="lb-title">{{ section === 'favorites' ? '我喜欢的音乐' : '最近播放' }}</h2>
          <span class="lb-sub">{{ currentList.length }} 首</span>
          <button v-if="section==='recent'" class="action lb-head-act" @click="nav.library('history')"><Icon name="clock"/>播放历史</button>
          <button class="primary-action" :class="{'lb-head-act':section==='favorites'}" :disabled="!currentList.length" @click="play(0)"><Icon name="play"/>播放全部</button>
        </header>
        <div class="lb-body">
          <SongList
            :songs="currentList"
            :active-key="player.songKey"
            :playing="player.playing"
            :empty-text="emptyText"
            @play="play"
          />
        </div>
      </template>
    </section>

    <!-- 弹窗 -->
    <ConfirmDialog :open="clearingHistory" title="清空播放历史" message="最近播放和历史记录都会清空。收藏与歌单将保留。" danger confirm-text="清空" @cancel="clearingHistory=false" @confirm="clearingHistory=false;clearHistory()"/>
    <PromptDialog
      :open="promptOpen"
      title="新建歌单"
      confirm-text="创建"
      @submit="onSubmitPrompt"
      @cancel="promptOpen = false"
    />

    <ConfirmDialog
      :open="confirmOpen"
      title="删除歌单"
      :message="'确定删除《' + confirmText + '》吗？歌单里的歌曲记录会一并删除，且无法恢复。'"
      confirm-text="删除"
      danger
      @confirm="onConfirmDelete"
      @cancel="confirmOpen = false; pendingDeleteId = ''"
    />

    <PlaylistIOPanel
      :open="ioOpen"
      :mode="ioMode"
      :playlist-name="openPlaylist?.name ?? '我的歌单'"
      :playlist-description="openPlaylist?.description ?? ''"
      :playlist-cover="openPlaylist?.cover ?? ''"
      :songs="openPlaylist?.songs ?? []"
      @close="ioOpen = false"
      @imported="onImported"
    />
  </div>
</template>

<style scoped>
.library {
  flex: 1;
  min-height: 0;
  display: flex;
  overflow: hidden;
}

.lb-content {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.lb-head {
  flex: 0 0 auto;
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 16px var(--gutter) 22px;
}

.lb-title {
  margin: 0;
  font-size: 24px;
  font-weight: 600;
  color: var(--text-strong);
}

.lb-sub {
  font-size: 11px;
  color: var(--text-muted);
}

.lb-head-act {
  margin-left: auto;
}

.lb-body {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: 0 var(--gutter) 20px;
}

.lb-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
  padding: 52px 20px;
  color: var(--text-muted);
  font-size: 12px;
}

.lb-empty p {
  margin: 0;
}

/* ---------------------------------------------------------- 歌单详情 */
.ply-head {
  flex: 0 0 auto;
  display: flex;
  gap: 16px;
  padding: 18px 24px 12px;
}

.ply-meta {
  min-width: 0;
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 6px;
}

.ply-kind {
  display: flex;
  align-items: center;
  gap: 5px;
  font-size: 11px;
  color: var(--text-muted);
}

.ply-title {
  margin: 0;
  font-size: 19px;
  font-weight: 600;
  color: var(--text-strong);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.ply-desc {
  margin: 0;
  font-size: 12px;
  color: var(--text-muted);
  line-height: 1.6;
  max-width: 560px;
  overflow: hidden;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}

.ply-sub {
  margin: 0;
  font-size: 11px;
  color: var(--text-muted);
}

.ply-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 4px;
}

/* ---------------------------------------------------------- 歌单卡片 */
.ply-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(132px, 1fr));
  gap: 16px;
}

.ply-card {
  display: flex;
  flex-direction: column;
  gap: 6px;
  cursor: pointer;
  padding: 8px;
  border-radius: 9px;
}

.ply-card:hover {
  background: var(--item-hover);
}

.ply-card-name {
  font-size: 12px;
  color: var(--text-strong);
}

.ply-card-sub {
  font-size: 10px;
  color: var(--text-muted);
}

.ply-card-ops {
  display: flex;
  gap: 4px;
  opacity: 0;
  transition: opacity 0.1s ease;
}

.ply-card:hover .ply-card-ops {
  opacity: 1;
}

.op {
  border: 0;
  background: transparent;
  color: var(--text-muted);
  font-size: 10px;
  font-family: inherit;
  padding: 2px 5px;
  border-radius: 4px;
  cursor: pointer;
}

.op:hover {
  background: var(--panel-hover);
  color: var(--text-strong);
}

.op-danger:hover {
  color: var(--accent);
}

/* ---------------------------------------------------------- 按钮 */
.lb-btn {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  height: 26px;
  padding: 0 12px;
  border: 0;
  border-radius: 13px;
  background: var(--panel-hover);
  color: var(--text);
  font-size: 11px;
  font-family: inherit;
  cursor: pointer;
}

.lb-btn:hover {
  background: var(--item-hover);
  color: var(--text-strong);
}

.lb-btn-danger:hover {
  color: var(--accent);
}

.lb-primary {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  height: 30px;
  padding: 0 16px;
  border: 0;
  border-radius: 15px;
  background: var(--accent);
  color: var(--text-on-accent);
  font-size: 12px;
  font-family: inherit;
  cursor: pointer;
}

.lb-primary:disabled {
  opacity: 0.45;
  cursor: default;
}

.lb-primary:not(:disabled):hover {
  filter: brightness(1.08);
}
</style>
