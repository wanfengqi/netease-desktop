<script setup lang="ts">
import {computed,onMounted,ref} from 'vue';
import {useDownloadsStore} from '../stores/downloads';
import {usePlayerStore} from '../stores/player';
import {key} from '../data/normalize';
import type {DownloadRecord} from '../types/offline';
import DownloadActions from '../components/DownloadActions.vue';
import Cover from '../components/Cover.vue';
import Icon from '../components/Icon.vue';
import ConfirmDialog from '../components/ConfirmDialog.vue';

const downloads=useDownloadsStore(),player=usePlayerStore();
const deleting=ref<DownloadRecord>();
const available=computed(()=>player.queueSongs.filter(song=>song.source!=='local'));
const total=computed(()=>downloads.records.reduce((n,r)=>n+r.size,0));
const status={completed:'已下载',failed:'下载失败',queued:'等待中',downloading:'下载中',cancelled:'已取消'};
function play(record:DownloadRecord) {
  if(player.songKey===record.id) return player.toggle();
  const index=downloads.completed.findIndex(song=>key(song)===record.id);
  if(index>=0) return player.playList(downloads.completed,index);
}
function confirmDelete(){
  if(deleting.value) void downloads.remove(deleting.value.id,true);
  deleting.value=undefined;
}
onMounted(()=>downloads.init());
</script>
<template>
  <div class="offline">
    <header>
      <div>
        <h1>下载管理</h1>
        <p>{{ downloads.completed.length }} 首已下载 · {{ (total/1048576).toFixed(1) }} MB</p>
      </div>
      <button v-if="downloads.completed.length" class="primary-action" @click="player.playList(downloads.completed)"><Icon name="play" :size="14"/>播放全部</button>
      <DownloadActions :songs="available" label="下载播放队列"/>
    </header>
    <div class="directory">
      <Icon name="local"/>
      <span class="s3-truncate" :title="downloads.directory">{{ downloads.directory || '选择保存音乐的文件夹' }}</span>
      <button class="action" @click="downloads.chooseDirectory">{{ downloads.directory?'更改目录':'选择目录' }}</button>
    </div>
    <p class="error" v-if="downloads.error">{{ downloads.error }}</p>
    <div v-if="!downloads.records.length" class="empty">
      <Icon name="downloads" :size="40"/>
      <h2>还没有下载记录</h2>
      <p>在歌曲的更多菜单中选择下载，或在这里下载播放队列。仅提供试听的曲目会跳过。</p>
    </div>
    <article v-for="record in downloads.records" :key="record.id" :data-status="record.status" :data-download-id="record.id">
      <Cover :src="record.song.album.picUrl" :size="44"/>
      <div class="info">
        <div class="name s3-truncate" :title="record.song.name">{{ record.song.name }}</div>
        <p class="s3-truncate" :title="record.error">{{ record.song.artistText }} · {{ status[record.status] }}
          <template v-if="record.status==='completed'"> · {{ (record.size/1048576).toFixed(1) }} MB</template>
          <template v-else-if="record.status==='failed'"> · {{ record.error }}</template>
          <template v-else-if="record.status==='downloading'"> · {{ record.total? Math.floor(record.progress*100)+'%' : (record.received/1048576).toFixed(1)+' MB' }}</template>
        </p>
        <progress v-if="record.status==='downloading'" :value="record.total ? record.progress : undefined" max="1" aria-label="下载进度"/>
      </div>
      <button v-if="['downloading','queued'].includes(record.status)" class="action" @click="downloads.cancel(record.id)">取消</button>
      <template v-else>
        <button v-if="record.status==='completed'" class="action" @click="play(record)">{{ player.songKey===record.id && player.playing ? '暂停':'播放' }}</button>
        <button v-else class="action" :disabled="downloads.loading" @click="downloads.start([record.song])">重试</button>
        <button class="action" title="保留文件，仅移除记录" @click="downloads.remove(record.id,false)">移除记录</button>
        <button v-if="record.status==='completed'" class="action danger" @click="deleting=record">删除文件</button>
      </template>
    </article>
    <ConfirmDialog :open="!!deleting" title="将文件移到回收站？" :message="'将移除《'+deleting?.song.name+'》的下载记录，并把对应文件移到回收站。'"
      danger confirm-text="移到回收站" @cancel="deleting=undefined" @confirm="confirmDelete"/>
  </div>
</template>
<style scoped>
.offline{flex:1;min-height:0;overflow:auto;padding:14px var(--gutter) 30px}
header,.directory,article{display:flex;gap:12px;align-items:center}
header>div{margin-right:auto}
h1,h2,p{margin:0}
h1{font-size:26px}
h2{font-size:17px;margin-top:10px}
p{font-size:13px;color:var(--text-muted);margin-top:5px}
.directory{margin:22px 0 16px;padding:14px 18px;background:var(--panel-bg);border-radius:12px}
.directory span,.info{flex:1;min-width:0}
.error,.danger:hover{color:var(--accent)}
.empty{text-align:center;max-width:430px;margin:clamp(34px,12vh,140px) auto;color:var(--text-muted);line-height:1.9}
article{border-bottom:1px solid var(--app-border);padding:14px 5px}
.name{font-size:15px;color:var(--text-strong)}
article .action{height:30px;font-size:12px;padding:0 12px}
progress{display:block;width:95%;height:5px;margin-top:7px}
</style>
