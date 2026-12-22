<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue';
import RecommendCard from '../components/RecommendCard.vue';
import SongList from '../components/SongList.vue';
import Icon from '../components/Icon.vue';
import { useHomeStore } from '../stores/home';
import { useSearchStore } from '../stores/search';
import { useNavigationStore } from '../stores/navigation';
import { usePlayerStore } from '../stores/player';
import { useConfigStore } from '../stores/config';
const search=useSearchStore(),home=useHomeStore(),nav=useNavigationStore(),player=usePlayerStore(),config=useConfigStore();
const tabs=[['songs','歌曲'],['artists','歌手'],['albums','专辑'],['playlists','歌单']] as const;
const empty=computed(()=>!search[search.tab].length);
const body=ref<HTMLElement>();
watch(()=>[search.tab,search.submitted,config.source],()=>{body.value?.scrollTo(0,0);});
watch(()=>config.source,()=>void home.loadHot());
onMounted(()=>void home.loadHot());
</script>
<template>
  <div class="search-view">
    <template v-if="!search.submitted">
      <section v-if="search.history.length">
        <header><h2>最近搜索</h2><button class="action" @click="config.setSearchHistory([])">清空</button></header>
        <div class="history">
          <button v-for="word in search.history" :key="word" class="action" @click="search.submit(word)">{{word}}</button>
        </div>
      </section>
      <section>
        <header><h2>热门搜索</h2><button title="刷新热搜" class="icon-btn" @click="home.loadHot(true)"><Icon name="refresh"/></button></header>
        <div class="hot">
          <button v-for="(item,i) in home.hot.items" :key="item.word+i" @click="search.submit(item.word)">
            <em>{{String(i+1).padStart(2,'0')}}</em><span class="s3-truncate">{{item.word}}</span><Icon name="search"/>
          </button>
        </div>
        <p v-if="!home.hot.items.length">{{ home.hot.status==='loading'?'正在加载…':'按 Ctrl K 搜索音乐' }}</p>
      </section>
    </template>
    <template v-else>
      <header><h2 class="s3-truncate">{{search.submitted}}</h2>
        <button v-if="search.tab==='songs' && search.songs.length" class="primary-action" @click="player.playList(search.songs)"><Icon name="play"/>播放全部</button>
      </header>
      <div class="tabs" role="tablist">
        <button v-for="[key,name] in tabs" :key="key" role="tab" class="sv-tab" :aria-selected="key===search.tab" @click="search.tab=key">{{name}}</button>
        <span>{{config.source==='migu'?'咪咕音乐':'网易云音乐'}}</span>
      </div>
      <div ref="body" class="sv-body">
        <p v-if="search.error" class="failed">{{search.error}} <button class="action" @click="search.load(!empty)">重试</button></p>
        <SongList v-if="search.tab==='songs' && (!search.error || !empty)" :songs="search.songs" :active-key="player.songKey" :playing="player.playing"
          :loading="search.loading&&empty" empty-text="未找到歌曲，试试其他关键词或音源" @play="player.playList(search.songs,$event)"/>
        <p v-else-if="empty && !search.error">{{search.loading?'正在搜索…':'未找到结果，试试其他关键词或音源'}}</p>
        <div v-else-if="search.tab==='artists'" class="grid">
          <RecommendCard v-for="ar in search.artists" :key="ar.id" :title="ar.name" :cover="ar.avatar" round fallback-icon="artist" @open="nav.openArtist(ar)"/>
        </div>
        <div v-else-if="search.tab==='playlists'" class="grid">
          <RecommendCard v-for="pl in search.playlists" :key="pl.id" :title="pl.name" :subtitle="pl.creator" :cover="pl.cover" @open="nav.openPlaylist(pl)"/>
        </div>
        <div v-else-if="search.tab==='albums'" class="grid">
          <RecommendCard v-for="al in search.albums" :key="al.id" :title="al.name" :subtitle="al.date" :cover="al.cover" @open="nav.openAlbum(al)"/>
        </div>
        <button v-if="search.more&&!search.error" class="action next-page" :disabled="search.loading" @click="search.load(true)">{{search.loading?'正在加载…':'加载更多'}}</button>
      </div>
    </template>
  </div>
</template>
<style scoped>
.search-view {flex:1;min-height:0;display:flex;flex-direction:column;padding:13px var(--gutter) 0;overflow:auto}
header,.tabs,.history,.hot button {display:flex;align-items:center}
header{justify-content:space-between;gap:20px;margin:0 0 20px}
h2{font-size:23px;line-height:34px;margin:0}
section{margin-bottom:30px}
.history{gap:10px;flex-wrap:wrap}
.history .action{background:var(--item-hover);border:0;max-width:100%;overflow:hidden}
.history .action:hover{color:var(--accent)}
.hot {display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:5px 20px;grid-auto-flow:column;grid-template-rows:repeat(5,46px)}
.hot button {gap:15px;text-align:left;padding:0 13px;background:none;border:0;border-radius:8px;color:var(--text-strong);min-width:0}
.hot button:hover {background:var(--item-hover)}
.hot em {font:600 16px 'Segoe UI';color:var(--text-muted)}
.hot button:nth-child(-n+3) em{color:var(--accent)}
.hot .icon{margin-left:auto;color:var(--text-muted)}
.tabs {flex:none;gap:30px;border-bottom:1px solid var(--app-border);margin-bottom:14px}
.sv-tab {background:none;border:0;padding:0 3px 12px;border-bottom:3px solid transparent;color:var(--text)}
.sv-tab[aria-selected=true]{border-color:var(--accent);color:var(--text-strong);font-weight:600}
.tabs span {margin-left:auto;color:var(--text-muted);font-size:12px;padding-bottom:11px}
.sv-body {overflow:auto;min-height:0;flex:1;padding-bottom:25px}
.grid {display:grid;gap:24px 18px;grid-template-columns:repeat(auto-fill,minmax(138px,1fr));padding:5px 3px}
p{padding:30px;color:var(--text-muted);text-align:center}.next-page{display:flex;margin:20px auto 0}
</style>
