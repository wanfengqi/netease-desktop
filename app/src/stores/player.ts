/**
 * 播放 store（S3）—— core/player.ts 的响应式投影 + 持久化接线。
 *
 * 三条职责边界：
 *  1. **UI 绝不碰 <audio>**：一切播放控制经由这里转给 Player 协调层。
 *  2. Player 是队列与模式的**唯一所有者**；queue store 只是它的镜像视图，
 *     避免两套 index 各自漂移（那正是旧版最难查的一类 bug）。
 *  3. 落盘统一走 config store 的防抖通道（旧 2.5），且只存 key 不存索引（旧 2.6）。
 */
import { defineStore } from 'pinia';
import { computed, ref, shallowRef } from 'vue';
import { AudioEngine } from '../core/audio';
import { Player, type PersistedPlayerState, type PlayerSnapshot } from '../core/player';
import type { PlayMode } from '../core/playmode';
import type { Song } from '../data/normalize';
import { resolveSongUrl } from '../data/source';
import { useConfigStore } from './config';
import { useToastStore } from './toast';
import { Equalizer, type EqualizerSnapshot } from '../core/equalizer';
import { bindMediaSession, updateMediaMetadata, updatePositionState } from '../core/mediaSession';
import { mergeSettings } from '../core/settings';

export const usePlayerStore = defineStore('player', () => {
  const config = useConfigStore();
  const toast = useToastStore();

  const ready = ref(false);
  const song = ref<Song | null>(null);
  const songKey = ref('');
  const mode = ref<PlayMode>('list');
  const playing = ref(false);
  const loading = ref(false);
  const currentTime = ref(0);
  const duration = ref(0);
  const buffered = ref(0);
  const volume = ref(0.8);
  const muted = ref(false);
  const lastError = ref<PlayerSnapshot['lastError']>(null);
  /** >0 = 当前播的是试听片段（秒），UI 要明确标出来，不能让用户以为歌坏了 */
  const auditionSecs = ref(0);
  const equalizerState = ref<EqualizerSnapshot>({ enabled: false, ready: false, active: false, broken: false, error: '', retryCount: 0, gains: [] });

  const queueSongs = shallowRef<readonly Song[]>([]);
  const queueIndex = ref(-1);
  const history = shallowRef<readonly number[]>([]);

  /** Player 不需要深层响应式（内部全是普通字段），shallowRef 避免无谓代理开销 */
  const player = shallowRef<Player | null>(null);
  let engine: AudioEngine | null = null;
  let unsubscribe: (() => void) | null = null;
  let equalizer: Equalizer | null = null;
  let offMedia: (() => void) | null = null;
  let offShortcuts: (() => void) | null = null;
  let lastPositionPush = 0;
  let resumeOnVisible = false;
  const sleepMinutes = ref(0);
  let sleepTimer:ReturnType<typeof setTimeout>|undefined;
  function setSleep(minutes:number):void {
    clearTimeout(sleepTimer);
    sleepMinutes.value=minutes;
    if(!minutes) return;
    const until=Date.now()+minutes*60000;
    function check(){
      const left=until-Date.now();
      sleepMinutes.value=Math.max(0,Math.ceil(left/60000));
      if(left>0) sleepTimer=setTimeout(check,Math.min(60000,left));
      else{
        resumeOnVisible=false;
        player.value?.pause();
        toast.push('定时结束，已暂停播放');
      }
    }
    check();
  }
  const progress = computed(() => (duration.value > 0 ? currentTime.value / duration.value : 0));
  const percentLabel = computed(() => currentTime.value > 0 ? formatTime(currentTime.value) : '0:00');
  const durationLabel = computed(() => formatTime(duration.value));
  const canPlay = computed(() => song.value !== null);

  function apply(s: PlayerSnapshot): void {
    const replaced = queueSongs.value !== s.queue.items;
    const changed = songKey.value !== s.songKey;
    const paused = playing.value && !s.playing && !s.loading;
    if (changed) updateMediaMetadata(s.song);
    song.value = s.song;
    songKey.value = s.songKey;
    mode.value = s.mode;
    playing.value = s.playing;
    loading.value = s.loading;
    currentTime.value = s.currentTime;
    duration.value = s.duration;
    buffered.value = s.buffered;
    volume.value = s.volume;
    muted.value = s.muted;
    lastError.value = s.lastError;
    auditionSecs.value = s.auditionSecs;
    queueSongs.value = s.queue.items;
    queueIndex.value = s.queue.index;
    history.value = s.queue.history;
    if (s.playing && Date.now() - lastPositionPush > 1000) {
      updatePositionState(s.duration, s.currentTime);
      lastPositionPush = Date.now();
    }
    if (ready.value && (replaced || changed || paused)) persistQueue(replaced);
  }

  /** 把播放器里真正在用的 <audio> 元素注入引擎（全应用只此一处） */
  function attach(audio: HTMLAudioElement): void {
    if (player.value) return;
    const AudioContextCtor = (window as unknown as { AudioContext?: typeof AudioContext }).AudioContext;
    const filtered = new Audio();
    equalizer = new Equalizer(filtered, () => {
      if (!AudioContextCtor) throw new Error('当前环境不支持 Web Audio');
      return new AudioContextCtor();
    });
    equalizer.configure(config.config?.equalizer);
    engine = new AudioEngine({
      element: audio,
      initialVolume: config.volume,
      output: (song, url) => {
        equalizer?.prepare(url.startsWith('local-media:') ? null : song);
        if (equalizer) equalizerState.value = equalizer.snapshot;
        return equalizer?.snapshot.active ? filtered : audio;
      },
      crossOriginPolicy: () => engine?.element === filtered ? 'anonymous' : null,
    });
    const instance = new Player({
      engine,
      fetchUrl: resolveSongUrl,
      mode: config.playMode,
      onToast: (message) => toast.push(message, 'warn'),
      resolveTimeoutMs: 12000,
    });
    player.value = instance;
    unsubscribe = instance.subscribe(apply);
    engine.subscribe('error', () => {
      if (!player.value || !engine) return;
      if (engine.element === filtered && equalizer?.handleMediaError(engine.snapshot.errorCode, song.value)) {
        toast.push('当前音源暂不支持均衡器，已切回原始播放', 'warn');
        equalizerState.value = equalizer.snapshot;
        const index = player.value.snapshot.queue.index;
        if (index >= 0) void player.value.playAt(index, { keepHistory: true });
      }
    });
    engine.subscribe('play', () => equalizer?.resetRetries());

    instance.setVolume(config.volume);
    instance.setMuted(config.muted);
    restoreFromConfig(instance);
    apply(instance.snapshot);
    equalizerState.value = equalizer.snapshot;
    offMedia = bindMediaSession({
      play: () => { if (!playing.value && !loading.value) void toggle(); }, pause: () => player.value?.pause(),
      next: () => { void next(); }, prev: () => { void prev(); }, seek: (seconds) => player.value?.seek(seconds),
    });
    offShortcuts = window.api?.system?.onCommand((command) => {
      if (command === 'background') {
        if ((playing.value || loading.value) && !mergeSettings(config.config?.extra?.settings).backgroundPlayback) {
          resumeOnVisible = true;
          instance.pause();
        }
        return;
      }
      if (command === 'foreground') {
        if (resumeOnVisible) void instance.resume();
        resumeOnVisible = false;
        return;
      }
      if (command !== 'lyric') resumeOnVisible = false;
      if (command === 'toggle') void toggle();
      else if (command === 'next') void next();
      else if (command === 'prev') void prev();
      else if (command === 'lyric') void window.api.lyric.toggle();
    }) ?? null;
    ready.value = true;

  }

  function restoreFromConfig(instance: Player): void {
    const songs = config.storedQueue;
    if (songs.length === 0) return;
    const state: PersistedPlayerState = {
      songs,
      currentKey: config.storedQueueKey,
      position: Number(config.config?.extra?.resumeTime) || 0,
      mode: config.playMode,
      volume: config.volume,
      muted: config.muted,
    };
    // 定位不到就只恢复列表、不预设当前曲 —— 绝不硬套旧索引（旧 2.6）
    instance.restore(state);
  }

  // ------------------------------------------------------------ 队列动作

  async function playAt(index: number): Promise<void> {
    await player.value?.playAt(index);
  }

  /** 播放"这批歌"里的第 index 首（搜索结果 / 歌单详情点击） */
  async function playList(list: readonly Song[], index = 0): Promise<void> {
    await player.value?.playList(list, index);
  }

  async function toggle(): Promise<void> {
    const instance = player.value;
    if (!instance) return;
    if (!song.value && queueSongs.value.length > 0) {
      await playAt(queueIndex.value >= 0 ? queueIndex.value : 0);
      return;
    }
    await instance.toggle();
  }

  async function next(auto = false): Promise<void> {
    await player.value?.next(auto);
  }

  async function prev(): Promise<void> {
    await player.value?.prev();
  }

  function updateEqualizer(value: unknown): void {
    equalizer?.configure(value);
    equalizerState.value = equalizer?.snapshot ?? equalizerState.value;
    if (equalizerState.value.error) toast.push(equalizerState.value.error, 'warn');
  }

  function seekRatio(ratio: number): void {
    player.value?.seekRatio(ratio);
  }

  function setVolume(value: number): void {
    player.value?.setVolume(value);
    config.setVolume(player.value?.snapshot.volume ?? value, player.value?.snapshot.muted ?? muted.value);
  }

  function toggleMute(): void {
    const instance = player.value;
    if (!instance) return;
    instance.setMuted(!instance.snapshot.muted);
    config.setVolume(instance.snapshot.volume, instance.snapshot.muted);
  }

  function cycleMode(): void {
    const next = player.value?.cycleMode();
    if (next) config.setPlayMode(next);
  }

  function addToQueue(target: Song): void {
    player.value?.addToQueue(target);
    toast.push('已加入播放队列');
  }

  function insertNext(target: Song): void {
    player.value?.insertNext(target);
    toast.push('已设为下一首播放');
  }

  async function removeAt(index: number): Promise<void> {
    await player.value?.removeAt(index);
  }

  function clearQueue(): void {
    player.value?.clearQueue();
  }

  function moveAt(from: number, to: number): void {
    player.value?.moveAt(from, to);
  }

  function persistQueue(replaced = false): void {
    if (!player.value || !ready.value) return;
    const s = player.value.snapshot;
    const position = s.currentTime >= 1 && s.duration - s.currentTime > 2 && !s.lastError ? s.currentTime : 0;
    config.saveQueue(replaced ? s.queue.items : null, s.songKey, position);
  }

  function dispose(): void {
    setSleep(0);
    resumeOnVisible = false;
    offMedia?.(); offShortcuts?.(); offMedia = null; offShortcuts = null;
    equalizer?.dispose(); equalizer = null;
    unsubscribe?.();
    unsubscribe = null;
    player.value?.dispose();
    player.value = null;
    engine = null;
    ready.value = false;
  }

  return {
    ready,
    song,
    songKey,
    mode,
    playing,
    loading,
    currentTime,
    duration,
    buffered,
    volume,
    muted,
    lastError,
    auditionSecs,
    equalizerState,
    updateEqualizer,
    setSleep,
    sleepMinutes,
    queueSongs,
    queueIndex,
    history,
    progress,
    percentLabel,
    durationLabel,
    canPlay,
    player,
    attach,
    playAt,
    playList,
    toggle,
    next,
    prev,
    seekRatio,
    setVolume,
    toggleMute,
    cycleMode,
    addToQueue,
    insertNext,
    removeAt,
    moveAt,
    clearQueue,
    persistQueue,
    dispose,
  };
});

/** 秒 → m:ss；无效时长返回 '--:--' */
export function formatTime(seconds: number): string {
  if (!Number.isFinite(seconds) || seconds <= 0) return '--:--';
  const total = Math.floor(seconds);
  const m = Math.floor(total / 60);
  const s = total % 60;
  return m + ':' + String(s).padStart(2, '0');
}

/** 毫秒 → m:ss（歌曲自带 duration 用） */
export function formatDuration(ms: number): string {
  return formatTime(ms / 1000);
}
