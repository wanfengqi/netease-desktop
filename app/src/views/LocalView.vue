<script setup lang="ts">
import {computed,onMounted,ref} from 'vue';
import Icon from '../components/Icon.vue';
import SongList from '../components/SongList.vue';
import ConfirmDialog from '../components/ConfirmDialog.vue';
import {useLocalStore} from '../stores/local';
import {usePlayerStore} from '../stores/player';

const local=useLocalStore(),player=usePlayerStore();
const query=ref(''),sort=ref('default'),remove=ref('');
const opened=ref(false);
const collator=new Intl.Collator('zh-CN',{numeric:true,sensitivity:'base'});
const list=computed(()=>{
  const term=query.value.trim().toLowerCase();
  const found=term?local.songs.filter(s=>(s.name+' '+s.artistText+' '+s.album.name).toLowerCase().includes(term)):local.songs;
  if(sort.value==='default') return found;
  return [...found].sort((a,b)=>sort.value==='duration'?a.duration-b.duration:
    collator.compare(sort.value==='artist'?a.artistText:a.name,sort.value==='artist'?b.artistText:b.name));
});
onMounted(()=>local.init());
</script>
<template>
  <div class="local-view">
    <header>
      <h1>本地音乐 <small>{{ local.songs.length }} 首</small></h1>
      <button v-if="local.directories.length" class="action" :disabled="local.scanning" @click="opened=!opened">管理目录 · {{local.directories.length}}</button>
      <button class="primary-action" :disabled="local.scanning" @click="local.addDirectory"><Icon name="plus" :size="16"/>添加目录</button>
    </header>
    <div v-if="opened && local.directories.length" class="dirs">
      <div v-for="dir in local.directories" :key="dir" class="directory">
        <Icon name="local"/><span class="s3-truncate" :title="dir">{{ dir }}</span>
        <button class="icon-btn" title="移除目录" :disabled="local.scanning" @click="remove=dir"><Icon name="close" :size="14"/></button>
      </div>
    </div>
    <div class="status" role="status" v-if="local.scanning || local.error || local.lastResult">
      <template v-if="local.scanning">
        <progress :value="local.progress?.current" :max="local.progress?.total || 1"/>
        {{local.progress?'正在扫描 '+local.progress.current+' / '+local.progress.total:'正在查找音乐文件…'}}
      </template>
      <template v-else><span class="error">{{local.error}}</span> {{local.lastResult}}</template>
    </div>
    <div v-if="!local.directories.length && !local.songs.length" class="empty">
      <Icon name="local" :size="48"/><h2>把电脑里的歌放在一起听</h2>
      <p>添加包含 MP3、FLAC、WAV 或 M4A 的文件夹。<br/>封面会从歌曲里读取，歌词使用同目录的同名 .lrc 文件。</p>
    </div>
    <template v-else>
      <div class="tools">
        <button class="primary-action" :disabled="!list.length" @click="player.playList(list)"><Icon name="play" :size="14"/>播放全部</button>
        <button class="action" @click="local.scanning ? local.cancel() : local.scan()"><Icon :name="local.scanning?'close':'refresh'" :size="14"/>{{ local.scanning?'取消扫描':'重新扫描' }}</button>
        <select aria-label="本地歌曲排序" v-model="sort">
          <option value="default">默认排序</option><option value="name">按歌名</option><option value="artist">按歌手</option><option value="duration">按时长</option>
        </select>
        <label class="filter"><Icon name="search" :size="16"/><input type="search" v-model="query" placeholder="搜索本地音乐" aria-label="搜索本地音乐"/></label>
      </div>
      <SongList :songs="list" :active-key="player.songKey" :playing="player.playing" :empty-text="query?'没有匹配的本地歌曲':'当前目录中没有可播放的音乐'" @play="player.playList(list,$event)"/>
    </template>
    <ConfirmDialog :open="!!remove" title="从曲库移除目录？" :message="remove+' 下的歌曲将从本地曲库中移除，电脑中的文件会保留。'"
      confirm-text="移除" danger @confirm="local.removeDirectory(remove);remove=''" @cancel="remove=''"/>
  </div>
</template>
<style scoped>
.local-view{padding:14px var(--gutter) 30px;flex:1;min-height:0;overflow:auto}
header,.tools,.directory,.filter,.status{display:flex;align-items:center;gap:10px}
h1{font-size:26px;margin:0 auto 0 0}
h1 small{font-size:13px;color:var(--text-muted);font-weight:400}
header{margin-bottom:20px}
.dirs{padding:9px 14px;background:var(--panel-bg);border-radius:10px;margin-bottom:12px}
.directory span{flex:1;font-size:13px}
.status{color:var(--text-muted);margin:10px 0 16px;font-size:13px;flex-wrap:wrap}
.status progress{height:6px;min-width:80px}
.error{color:var(--accent)}
.empty{max-width:450px;margin:clamp(35px,14vh,180px) auto 0;text-align:center;color:var(--text-muted);line-height:1.9}
.empty h2{font-size:19px;margin:15px 0 8px}
.empty p{margin:0}
.tools{margin:18px 0 20px;flex-wrap:wrap}
select,.filter{height:34px;padding:0 13px;background:var(--panel-bg);color:var(--text);border-radius:17px;border:1px solid var(--app-border);font-size:13px}
.filter{margin-left:auto;width:clamp(158px,18vw,290px)}
.filter:focus-within{border-color:var(--accent)}
.filter input{min-width:0;width:100%;color:var(--text-strong);border:0;background:none;outline:0}
</style>
