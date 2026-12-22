<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue';
import Icon from '../components/Icon.vue';
import Cover from '../components/Cover.vue';
import RecommendCard from '../components/RecommendCard.vue';
import RecordSleeve from '../components/RecordSleeve.vue';
import SongRow from '../components/SongRow.vue';
import { useHomeStore } from '../stores/home';
import { useNavigationStore } from '../stores/navigation';
import { usePlayerStore } from '../stores/player';
import { useFavoritesStore } from '../stores/favorites';

const home = useHomeStore();
const nav = useNavigationStore();
const player = usePlayerStore();
const favorites = useFavoritesStore();
const rail = ref<HTMLElement>();
const hasQueue = computed(() => player.queueSongs.length > 0);
const picks = computed(() => home.daily.items.length ? home.daily.items : home.newSongs.items.length ? home.newSongs.items : home.recent);
const focus = computed(() => player.song ?? player.queueSongs[0] ?? picks.value[0]);
const liked = computed(() => favorites.has(focus.value));
const heading = computed(() => {
  if (hasQueue.value) return player.playing ? '正在播放' : '继续收听';
  if (home.daily.items.length) return '每日推荐';
  return home.newSongs.items.length ? '新歌速递' : '最近播放';
});
const busy = computed(() => !focus.value && ['idle','loading'].includes(home.newSongs.status));
const sections = computed(() => [
  {name:'每日推荐', songs:home.daily.items},
  {name:'新歌速递', songs:home.newSongs.items},
  {name:'最近播放', songs:home.recent},
].filter(s => s.songs.length));

function play() {
  if (hasQueue.value) void player.toggle();
  else if (picks.value.length) void player.playList(picks.value);
}
function slide(direction:number) {
  const el = rail.value;
  if (!el) return;
  const end = el.scrollWidth - el.clientWidth;
  const next = direction > 0 && el.scrollLeft >= end - 1 ? 0
    : direction < 0 && el.scrollLeft <= 1 ? end : el.scrollLeft + direction * el.clientWidth;
  el.scrollTo({left:next});
}
onMounted(() => home.loadHome());
watch(() => home.sourceOf, () => home.loadHome());
</script>
<template>
  <div class="home">
    <section class="feature" :aria-busy="busy">
      <Cover v-if="focus?.album.picUrl" class="wash" :src="focus.album.picUrl" :size="0"/>
      <div v-if="focus" class="intro">
        <div class="eyebrow"><Icon name="wave" :size="17"/>{{ heading }}</div>
        <h1 class="s3-truncate" :title="focus.name">{{ focus.name }}</h1>
        <p class="s3-truncate">{{ focus.artistText || '未知歌手' }}<span v-if="focus.album.name && focus.album.name!==focus.name"> · {{ focus.album.name }}</span></p>
        <div class="buttons">
          <button class="listen" @click="play">
            <Icon :name="player.playing || player.loading ? 'pause':'play'" :size="17"/>
            {{ player.loading ? '取消加载' : player.playing ? '暂停' : hasQueue ? '继续播放' : '立即播放' }}
          </button>
          <button class="like" :aria-pressed="liked" :title="liked?'取消喜欢':'我喜欢'" @click="favorites.toggle(focus)">
            <Icon :name="liked?'heartFilled':'heart'" :size="19"/>
          </button>
        </div>
      </div>
      <div v-else-if="busy" class="intro loading"><div/><div/><div/></div>
      <div v-else class="intro">
        <div class="eyebrow"><Icon name="wave" :size="17"/> 晚风音乐</div>
        <h1>听点什么？</h1>
        <p>在线推荐暂时不可用，仍可播放本地音乐。</p>
        <div class="buttons">
          <button class="listen" @click="nav.goNav('local')"><Icon name="local"/>本地音乐</button>
          <button class="like" title="重试" @click="home.loadHome()"><Icon name="refresh"/></button>
        </div>
      </div>
      <button class="art" :disabled="!focus" :title="hasQueue ? '查看歌词' : '播放'" @click="hasQueue ? nav.openPlayer() : play()">
        <RecordSleeve :src="focus?.album.picUrl" :playing="player.playing"/>
      </button>
    </section>
    <section>
      <div class="section-head">
        <h2>推荐歌单</h2>
        <template v-if="home.recommend.items.length > 4">
          <button class="icon-btn" title="上一组" @click="slide(-1)"><Icon name="back" :size="16"/></button>
          <button class="icon-btn" title="下一组" @click="slide(1)"><Icon name="forward" :size="16"/></button>
        </template>
      </div>
      <div ref="rail" class="rail" v-if="home.recommend.items.length">
        <RecommendCard v-for="pl in home.recommend.items" :key="pl.source+':'+pl.id" :cover="pl.cover" :title="pl.name"
          :badge="pl.playCount ? '▷ ' + pl.playCount : ''" @open="nav.openPlaylist(pl)"/>
      </div>
      <div v-else-if="home.recommend.status==='loading'" class="rail loading">
        <div v-for="n in 6" :key="n" class="s3-skeleton"/>
      </div>
      <div v-else class="notice">暂时没有可用的歌单<button class="action" @click="home.loadRecommend(true)">重新加载</button></div>
    </section>
    <section v-for="s in sections" :key="s.name">
      <div class="section-head">
        <h2>{{ s.name }}</h2>
        <button class="action" @click="player.playList(s.songs)"><Icon name="play" :size="13"/>播放全部</button>
      </div>
      <div class="tracks">
        <SongRow v-for="(song,i) in s.songs" :key="song.source+':'+song.id" :song="song" :index="i"
          :show-album="false" :playing="player.playing" :active-key="player.songKey" @play="player.playList(s.songs, $event)"/>
      </div>
    </section>
    <div v-if="home.newSongs.status==='error' && focus" class="notice">暂时无法获取新歌<button class="action" @click="home.loadNewSongs(true)">重新加载</button></div>
  </div>
</template>
<style scoped>
.home{flex:1;overflow:auto;overflow-x:hidden;padding:10px var(--gutter) 36px}
.feature{height:clamp(195px,min(29vh,24vw),298px);isolation:isolate;display:flex;align-items:center;justify-content:space-between;
  overflow:hidden;position:relative;border-radius:17px;color:white;background:linear-gradient(120deg,#363b4e,#423644 70%,#71483d);padding:0 8% 0 4.2%}
.feature .wash{position:absolute;filter:blur(45px) saturate(1.45);transform:scale(1.3);inset:0;z-index:-2;opacity:.87}
.feature::before{content:"";position:absolute;inset:0;background:linear-gradient(100deg,#0c0d14bb 0%,#10111977 52%,#14131a0d 100%);z-index:-1;box-shadow:inset 0 0 0 1px #fff1;border-radius:inherit}
.intro{min-width:0;flex:1;padding-right:5%;position:relative}
.eyebrow,.buttons,.listen,.like,.section-head,.notice{display:flex;align-items:center}
.eyebrow{gap:8px;font-weight:500;font-size:13px;letter-spacing:.08em;color:#fffd}
h1{font-size:clamp(28px,2.9vw,46px);line-height:1.26;margin:clamp(10px,1.8vh,22px) 0 6px;color:inherit;letter-spacing:.02em}
p{font-size:clamp(14px,1.2vw,18px);margin:0;color:#fffd}
.buttons{gap:12px;margin-top:clamp(17px,3.5vh,38px)}
.listen,.like{height:37px;border-radius:20px;justify-content:center;transition:transform .18s}
.listen{border:none;background:white;gap:7px;font-weight:600;color:#242429;padding:0 21px}
.like{width:37px;color:white;background:#ffffff15;border:1px solid #ffffff55}
.like[aria-pressed=true]{color:#ff6c80;background:#15101b55}
.listen:hover,.like:hover{transform:scale(1.05)}
.art{height:76%;position:relative;aspect-ratio:1.53;flex:none;background:none;padding:0;border:none;display:flex;transition:transform .25s}
.art:hover:not(:disabled){transform:translateY(-3px)}
.art:has(.record:only-child){aspect-ratio:1.3}
.intro.loading div{height:15px;background:#ffffff15;border-radius:6px;width:35%;margin:16px 0}
.intro.loading div:nth-child(2){height:36px;width:75%}
.section-head{margin:clamp(18px,3.2vh,36px) 0 14px;gap:8px;min-height:29px}
h2{margin:0 auto 0 0;font-size:21px}
.section-head .icon-btn{height:27px;width:27px;border:1px solid var(--app-border)}
.section-head .action{height:28px;font-size:12px;padding:0 12px}
.rail{--cols:5;--gap:clamp(13px,1.55vw,28px);display:grid;grid-auto-flow:column;grid-auto-columns:calc((100% + var(--gap))/var(--cols) - var(--gap));gap:var(--gap);overflow:auto hidden;scroll-snap-type:x mandatory;scrollbar-width:none;scroll-behavior:smooth}
.rail :deep(.rec-card){scroll-snap-align:start}
.rail .s3-skeleton{aspect-ratio:1}
.tracks{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:3px 3%;margin:0 -10px}
.notice{padding:24px;justify-content:center;gap:13px;color:var(--text-muted)}
@media(min-width:1520px){.rail{--cols:6}}
@media(min-width:2000px){.rail{--cols:8}.tracks{grid-template-columns:repeat(3,minmax(0,1fr))}}
@media(max-width:1040px){.rail{--cols:4}.feature{padding-right:6%}.art{height:70%}}
@media(max-width:970px){.tracks{grid-template-columns:minmax(0,1fr)}}
</style>
