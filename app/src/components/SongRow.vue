<script setup lang="ts">
import { openSongMenu } from './SongMenu.vue';
import { computed } from 'vue';
import { useFavoritesStore } from '../stores/favorites';
import { useToastStore } from '../stores/toast';
import type { Song } from '../data/normalize';
import { key } from '../data/normalize';
import Cover from './Cover.vue';
import Icon from './Icon.vue';
import { formatDuration,usePlayerStore } from '../stores/player';

const props = withDefaults(
  defineProps<{
    song: Song;
    index: number;
    /** 当前正在播的曲目 key（跨源唯一） */
    activeKey?: string;
    playing?: boolean;
    /** 是否显示专辑列 */
    showAlbum?: boolean;
  }>(),
  { activeKey: '', playing: false, showAlbum: true },
);

const emit = defineEmits<{
  (e: 'play', index: number): void;
}>();

const favorites = useFavoritesStore();
const player = usePlayerStore();
const toast = useToastStore();

const active = computed(() => props.activeKey !== '' && props.activeKey === key(props.song));
/** 收藏态直接读 store：SongList 服务四个页面，逐层透传会把同样的代码抄四遍 */
const favorited = computed(() => favorites.has(props.song));

function onFavorite(): void {
  const on = favorites.toggle(props.song);
  toast.push(on ? '已收藏《' + props.song.name + '》' : '已取消收藏《' + props.song.name + '》');
}
const durationText = computed(() => formatDuration(props.song.duration));
const vip = computed(() => Boolean(props.song.vip));

function play(){
  if (active.value) void player.toggle();
  else emit('play',props.index);
}
</script>

<template>
  <div
    class="row"
    :class="{ 'is-active': active }"
    role="button"
    tabindex="0"
    :aria-label="(active && playing ? '暂停 ' : '播放 ') + song.name"
    @click="play"
    @keydown.enter.self.prevent="play"
    @keydown.space.self.prevent="play"
    @contextmenu.prevent="openSongMenu(song,$event)"
  >
    <div class="row-index">
      <span class="row-num">{{ index + 1 }}</span>
      <span class="row-play">
        <Icon :name="active && playing ? 'pause' : 'play'" :size="14" />
      </span>
    </div>
    <Cover :src="song.album.picUrl" :size="39" :radius="6" />
    <div class="row-main">
      <div class="row-title s3-truncate">
        <span class="row-name">{{ song.name }}</span>
        <span v-if="vip" class="row-vip">VIP</span>
      </div>
      <div class="row-artist s3-truncate">{{ song.artistText || '未知歌手' }}</div>
    </div>
    <div v-if="showAlbum" class="row-album s3-truncate">{{ song.album.name || '—' }}</div>
    <div
      class="row-fav" data-testid="track-favorite"
      :class="{ 'is-on': favorited }"
      role="button"
      tabindex="0"
      :title="favorited ? '取消收藏' : '收藏'"
      @click.stop="onFavorite"
      @keydown.enter.stop="onFavorite"
      @keydown.space.stop.prevent="onFavorite"
    >
      <Icon :name="favorited ? 'heartFilled' : 'heart'" :size="14" />
    </div>
    <button class="icon-btn more" title="更多操作" @click.stop="openSongMenu(song,$event)"><Icon name="more" :size="17"/></button>
    <div class="row-duration">{{ durationText }}</div>
  </div>
</template>

<style scoped>
.row .more{width:26px;height:26px;opacity:0}
.row:hover .more,.row:focus-within .more{opacity:1}
.row {
  height:56px;
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 7px 12px;
  border-radius: 8px;
  cursor: pointer;
  transition: background 0.1s ease;
}

.row:hover {
  background: var(--item-hover);
}

.row.is-active {
  background: var(--item-active);
}

.row.is-active .row-name {
  color: var(--accent);
}

.row-index {
  position: relative;
  width: 24px;
  flex: 0 0 24px;
  text-align: center;
  color: var(--text-muted);
  font-size: 12px;
  font-variant-numeric: tabular-nums;
}

.row-num,
.row-play {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
}

.row-play {
  opacity: 0;
  color: var(--text-strong);
}

.row:hover .row-num {
  opacity: 0;
}

.row:hover .row-play {
  opacity: 1;
}

/* 正在播的那首：始终显示播放态图标，不看 hover */
.row.is-active .row-num {
  opacity: 0;
}

.row.is-active .row-play {
  opacity: 1;
  color: var(--accent);
}

/* 收藏键：hover 才出现，已收藏常驻高亮（准则⑦：别让某行的收藏键悄悄消失） */
.row-fav {
  display: flex;
  flex: 0 0 auto;
  width: 26px;
  height: 26px;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  color: var(--text-muted);
  opacity: 0;
  transition:
    opacity 0.1s ease,
    color 0.1s ease,
    background 0.1s ease;
}

.row:hover .row-fav,
.row:focus-within .row-fav {
  opacity: 1;
}

.row-fav.is-on {
  opacity: 1;
  color: var(--accent);
}

.row-fav:hover {
  background: var(--item-active);
  color: var(--accent);
}

.row-main {
  flex: 1 1 46%;
  min-width: 0;
}

.row-title {
  display: flex;
  align-items: center;
  gap: 6px;
  color: var(--text-strong);
  font-size: 14px;
}

.row-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.row-vip {
  flex: 0 0 auto;
  font-size: 9px;
  line-height: 1;
  padding: 2px 4px;
  border-radius: 3px;
  border: 1px solid var(--accent);
  color: var(--accent);
}

.row-artist {
  margin-top: 2px;
  font-size: 12px;
  color: var(--text-muted);
}

.row-album {
  flex: 0 1 30%;
  min-width: 0;
  font-size: 12px;
  color: var(--text-muted);
}

.row-duration {
  flex: 0 0 42px;
  text-align: right;
  font-size: 12px;
  color: var(--text-muted);
  font-variant-numeric: tabular-nums;
}
</style>
