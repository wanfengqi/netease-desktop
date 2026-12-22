<script setup lang="ts">
import {computed,ref,watch} from 'vue';
import Cover from '../components/Cover.vue';
import Icon from '../components/Icon.vue';
import CommentsPanel from '../components/CommentsPanel.vue';
import DownloadActions from '../components/DownloadActions.vue';
import LyricsPanel from '../components/LyricsPanel.vue';
import RecordSleeve from '../components/RecordSleeve.vue';
import {openSongMenu} from '../components/SongMenu.vue';
import {usePlayerStore} from '../stores/player';
import {useLyricsStore} from '../stores/lyrics';
import {useNavigationStore} from '../stores/navigation';

const player=usePlayerStore();
const lyrics=useLyricsStore();
const nav=useNavigationStore();
const song=computed(()=>player.song);
const comments=ref(false);
const full=ref(false);
const translated=ref(true);
const adjust=ref(false);
const active=computed(()=>lyrics.indexAt(player.currentTime));
const canTranslate=computed(()=>lyrics.translations.some(Boolean));
function seek(index:number) {
  player.player?.seek(lyrics.seekTargetFor(index));
}
watch(()=>player.songKey,()=>{
  comments.value=false;
  adjust.value=false;
  if(!player.song) nav.back();
});
</script>
<template>
  <section v-if="song" class="now" :class="{full}">
    <Cover v-if="song.album.picUrl" class="atmosphere" :src="song.album.picUrl" :size="0"/>
    <div v-if="!full" class="album">
      <button class="art" title="展开歌词" @click="full=true" @contextmenu.prevent="openSongMenu(song,$event)">
        <Cover v-if="song.album.picUrl" :src="song.album.picUrl" :size="0" :radius="14" fallback-icon="album"/>
        <RecordSleeve v-else :playing="player.playing"/>
      </button>
      <h1 :title="song.name" class="s3-truncate">{{ song.name }}</h1>
      <p class="s3-truncate" :title="song.artistText+' · '+song.album.name">{{ song.artistText || '未知歌手' }}<span v-if="song.album.name && song.album.name!==song.name"> · {{ song.album.name }}</span></p>
      <div class="actions">
        <button v-if="song.source==='netease'" class="action" @click="comments=true"><Icon name="comment" :size="16"/>评论</button>
        <DownloadActions v-if="song.source!=='local'" :songs="[song]"/>
        <button class="icon-btn" title="更多操作" @click="openSongMenu(song,$event)"><Icon name="more" :size="18"/></button>
      </div>
    </div>
    <div class="words">
      <header>
        <div class="s3-truncate">
          <span v-if="full">{{ song.name }} · {{ song.artistText }}</span>
          <span v-else>歌词</span>
        </div>
        <button v-if="canTranslate" class="icon-btn translate" :class="{on:translated}" :aria-pressed="translated" title="歌词翻译" @click="translated=!translated">译</button>
        <button class="icon-btn" :title="full?'显示封面':'展开歌词'" @click="full=!full"><Icon :name="full?'album':'expand'" :size="18"/></button>
      </header>
      <LyricsPanel :lines="lyrics.lines" :active-index="active" :loading="lyrics.loading" :error="lyrics.error"
        :source-label="lyrics.sourceLabel" :plain-text="lyrics.plainText" :translations="translated?lyrics.translations:undefined" @seek="seek"/>
      <div v-if="lyrics.hasLyrics" class="offset">
        <button class="icon-btn" title="歌词提前 0.5 秒" @click="lyrics.nudgeOffset(-0.5)"><Icon name="minus" :size="15"/></button>
        <button class="offset-label" :aria-expanded="adjust" title="调整歌词时间" @click="adjust=!adjust">歌词时间 {{ lyrics.offsetLabel }}</button>
        <button class="icon-btn" title="歌词延后 0.5 秒" @click="lyrics.nudgeOffset(0.5)"><Icon name="plus" :size="15"/></button>
        <template v-if="adjust">
          <input aria-label="歌词时间调整" type="range" min="-10" max="10" step=".1" :value="lyrics.offset" @input="lyrics.setOffset(($event.target as HTMLInputElement).valueAsNumber)"/>
          <button class="offset-label" @click="lyrics.resetOffset">重置</button>
        </template>
      </div>
      <button v-else-if="lyrics.error" class="action retry" @click="lyrics.load(song)">重新加载歌词</button>
    </div>
    <CommentsPanel v-if="comments" :key="player.songKey" :song="song" @close="comments=false"/>
  </section>
  <button v-else class="action retry" @click="nav.back()">返回音乐库</button>
</template>
<style scoped>
.now{position:relative;isolation:isolate;flex:1;min-height:0;overflow:hidden;display:grid;grid-template-columns:46% minmax(0,1fr);gap:5%;padding:0 6%}
.atmosphere{z-index:-2;position:absolute;inset:0;filter:blur(72px) saturate(1.4);transform:scale(1.2);opacity:.45}
.now::before{content:"";position:absolute;inset:0;z-index:-1;background:linear-gradient(120deg,transparent 0%,color-mix(in srgb,var(--app-bg) 35%,transparent) 45%,var(--app-bg) 102%)}
.album,.words{display:flex;flex-direction:column;min-width:0;min-height:0}
.album{justify-content:center;align-items:center;text-align:center}
.art{display:block;aspect-ratio:1;width:clamp(190px,min(31vw,calc(100vh - 353px)),610px);border:0;padding:0;background:none;border-radius:14px;transition:transform .25s}
.art :deep(.cover){box-shadow:0 18px 54px #0004,0 3px 10px #0001}
.art:hover{transform:translateY(-3px)}
h1,p{max-width:100%;margin:0}
h1{font-size:clamp(22px,2vw,36px);line-height:1.35;margin-top:clamp(17px,3.8vh,46px)}
p{font-size:clamp(14px,1.2vw,20px);margin-top:6px}
.actions,header,.offset{display:flex;align-items:center;gap:8px}
.actions{margin-top:clamp(12px,2.4vh,30px)}
.actions .action,.actions :deep(.download-action){background:var(--item-hover);font-size:13px;height:32px;padding:0 14px;border-radius:18px}
.words{padding:clamp(15px,4vh,46px) 0 clamp(14px,3vh,40px);max-width:900px}
header{padding:0 0 0 16px;height:32px}
header div{margin-right:auto;font-weight:600;letter-spacing:.05em}
.translate{font-weight:bold}
.offset{font-size:12px;gap:4px;color:var(--text-muted);margin:6px 0 0 8px}
.offset .icon-btn{height:26px;width:26px;border:1px solid var(--app-border)}
.offset-label{color:var(--text);padding:4px 6px;border:0;background:none}
.offset-label:hover{color:var(--accent)}
.offset input{max-width:110px;min-width:44px;flex:1}
.retry{align-self:center}
.full{grid-template-columns:minmax(0,1fr);justify-items:center}
.full .words{text-align:center;width:min(850px,78%);--ly-origin:center}
.full .offset{justify-content:center}
.full :deep(.ly-line){margin-inline:auto}
.full :deep(.ly-line.is-active){transform:scale(1.09)}
@media(max-height:650px){.art{width:clamp(172px,calc(100vh - 306px),310px)}.album h1{margin-top:15px}.words{padding:12px 0}}
</style>
