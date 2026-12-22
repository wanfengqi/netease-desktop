<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import SongMenu from './components/SongMenu.vue';
import AppSidebar from './components/AppSidebar.vue';
import Playbar from './components/Playbar.vue';
import QueuePanel from './components/QueuePanel.vue';
import TitleBar from './components/TitleBar.vue';
import ToastHost from './components/ToastHost.vue';
import AlbumView from './views/AlbumView.vue';
import ArtistView from './views/ArtistView.vue';
import DiscoverView from './views/DiscoverView.vue';
import HomeView from './views/HomeView.vue';
import DownloadsView from './views/DownloadsView.vue';
import LibraryView from './views/LibraryView.vue';
import LocalView from './views/LocalView.vue';
import PlayerView from './views/PlayerView.vue';
import PlaylistView from './views/PlaylistView.vue';
import SearchView from './views/SearchView.vue';
import SettingsView from './views/SettingsView.vue';
import { useConfigStore } from './stores/config';
import { useDownloadsStore } from './stores/downloads';
import { useLocalStore } from './stores/local';
import { useHistoryStore } from './stores/history';
import { startDesktopLyricBridge } from './stores/lyrics';
import { useNavigationStore } from './stores/navigation';
import { usePlayerStore } from './stores/player';
import { usePlaylistsStore } from './stores/playlists';

const config = useConfigStore();
const nav = useNavigationStore();
const player = usePlayerStore();
const playlists = usePlaylistsStore();
const history = useHistoryStore();

const audioRef = ref<HTMLAudioElement | null>(null);
const queueOpen = ref(false);
const booted = ref(false);

const route = computed(() => nav.current);
const title=ref<InstanceType<typeof TitleBar>>();
let disconnect: (()=>void) | undefined;

watch(route,()=>queueOpen.value=false);
function onBeforeUnload() {
  player.persistQueue();
  if (!config.saveOnExit()) console.warn('未能保存播放进度');
}
function keys(e:KeyboardEvent) {
  if (e.isComposing || e.defaultPrevented || document.querySelector('.mask,.ctx,[role=dialog]')) return;
  const target=e.target;
  if (!(target instanceof HTMLElement)) return;
  if (e.ctrlKey && ['k','f'].includes(e.key.toLowerCase())) {
    e.preventDefault();
    queueOpen.value=false;
    title.value?.focusSearch();
    return;
  }
  if (target.matches('input,textarea,select,[contenteditable]')) return;
  if (e.key==='Escape') {
    if (queueOpen.value) queueOpen.value=false;
    else if (!document.querySelector('.comments-panel')) nav.back();
    return;
  }
  if (e.altKey && e.key==='ArrowLeft') { e.preventDefault();nav.back();return; }
  if (e.altKey || e.shiftKey || e.metaKey) return;
  if (e.code==='Space' && !e.ctrlKey) {
    if (target.matches('button:focus-visible,[role=button]:focus-visible')) return;
    if (!e.repeat) void player.toggle();
  } else if (e.key==='ArrowLeft'||e.key==='ArrowRight') {
    const sign=e.key==='ArrowLeft' ? -1 : 1;
    if (e.ctrlKey) { if (!e.repeat) void (sign < 0 ? player.prev() : player.next()); }
    else player.player?.seek(player.currentTime+sign*5);
  } else if (e.ctrlKey && (e.key==='ArrowUp'||e.key==='ArrowDown')) {
    player.setVolume(player.volume+(e.key==='ArrowUp'?0.05:-0.05));
  } else return;
  e.preventDefault();
}

onMounted(async () => {
  await config.load();
  playlists.hydrate();
  history.startTracking();
  if(audioRef.value) player.attach(audioRef.value);
  booted.value=true;
  disconnect=startDesktopLyricBridge();
  window.addEventListener('beforeunload',onBeforeUnload);
  window.addEventListener('keydown',keys);
});
onBeforeUnmount(()=>{
  window.removeEventListener('beforeunload',onBeforeUnload);
  window.removeEventListener('keydown',keys);
  onBeforeUnload();
  disconnect?.();
  useDownloadsStore().dispose();
  useLocalStore().dispose();
  player.dispose();
  config.dispose();
});
</script>
<template>
  <audio ref="audioRef" preload="auto" hidden />
  <template v-if="booted">
    <TitleBar ref="title" />
    <div class="shell">
      <AppSidebar v-show="route.name!=='player'" />
      <main class="content">
      <SearchView v-if="route.name === 'search'" />
      <PlayerView v-else-if="route.name === 'player'" />
      <DiscoverView v-else-if="route.name === 'discover'" />
      <PlaylistView v-else-if="route.name === 'playlist'" :playlist="route.playlist" />
      <AlbumView v-else-if="route.name === 'album'" :album="route.album" />
      <ArtistView v-else-if="route.name === 'artist'" :artist="route.artist" />
      <HomeView v-else-if="route.name === 'home'" />
      <LibraryView v-else-if="route.name === 'library'" />
      <LocalView v-else-if="route.name === 'local'" />
      <DownloadsView v-else-if="route.name === 'downloads'" />
      <SettingsView v-else />

      </main>
    </div>
    <Playbar :queue-open="queueOpen" @open-queue="queueOpen=!queueOpen"/>
    <div class="stage" :class="{open:queueOpen}" @click.self="queueOpen=false">
      <QueuePanel :open="queueOpen" @close="queueOpen=false"/>
    </div>
    <SongMenu/>
  </template>
  <ToastHost/>
</template>
<style scoped>
.shell,.content {flex:1;min-height:0;min-width:0;display:flex;overflow:hidden}
.content {flex-direction:column;position:relative}
.stage {position:fixed;inset:var(--titlebar-h) 0 var(--playbar-h);pointer-events:none;z-index:29;transition:background .15s}
.stage.open {pointer-events:auto;background:#0003}
</style>
