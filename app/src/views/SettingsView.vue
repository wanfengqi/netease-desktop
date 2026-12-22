<script setup lang="ts">
import {computed,onBeforeUnmount,onMounted,ref,watch} from 'vue';
import Icon from '../components/Icon.vue';
import {PLAY_MODES} from '../core/playmode';
import {EQ_FREQUENCIES,EQ_PRESETS} from '../core/settings';
import {BUILTIN_THEMES,coverTone,hexToHsl} from '../core/themes';
import {useAccountStore} from '../stores/account';
import {useConfigStore} from '../stores/config';
import {usePlayerStore} from '../stores/player';
import {useSettingsStore} from '../stores/settings';
import {useDownloadsStore} from '../stores/downloads';
import {useToastStore} from '../stores/toast';
import type {AppVersions,ShortcutStatus} from '../types/api';

const config=useConfigStore(),player=usePlayerStore(),settings=useSettingsStore();
const toast=useToastStore(),account=useAccountStore(),downloads=useDownloadsStore();
const tabs=['常规','播放与音质','均衡器','快捷键','存储与版本'];
const tab=ref(0);
const tint=ref('#337a91');
async function fromCover(){
  const url=player.song?.album.picUrl;
  if(!url) return;
  try{
    const image=new Image();
    image.crossOrigin='anonymous';
    image.referrerPolicy='no-referrer';
    await new Promise<void>((resolve,reject)=>{
      image.onload=()=>resolve();
      image.onerror=reject;
      image.src=url;
    });
    if(player.song?.album.picUrl!==url) return;
    const sample=document.createElement('canvas');
    sample.width=sample.height=16;
    const ctx=sample.getContext('2d');
    if(!ctx) throw Error();
    ctx.drawImage(image,0,0,16,16);
    const color=coverTone(ctx.getImageData(0,0,16,16).data);
    if(!color) throw Error();
    tint.value=color;
    settings.saveColor(color);
    toast.push('已应用当前封面的配色');
  }catch{toast.push('无法读取这张封面，请手动选择颜色','warn')}
}
const statusText={idle:'',loading:'正在生成二维码…',waiting:'请用网易云音乐 App 扫码',confirming:'请在手机上确认登录',expired:'二维码已过期，请刷新',error:'暂时无法获取扫码状态，请重试'};
const versions=ref<AppVersions>();
const storage=ref<Awaited<ReturnType<typeof window.api.app.storage>>>();
const shortcut=ref(settings.settings.shortcuts.desktopLyric.replace('CommandOrControl','Ctrl'));
const status=ref<ShortcutStatus>();
const tray=ref('读取中'),net=ref('读取中'),mg=ref('读取中');
const media=computed(()=>Object.values(status.value?.media??{}).filter(s=>s.ok).length);
const neQuality=[['standard','标准'],['higher','较高'],['exhigh','极高'],['lossless','无损']];
const mgQuality=[['PQ','普通'],['HQ','高清'],['SQ','无损']];
const keys=[['播放或暂停','空格'],['上一首 / 下一首','Ctrl + ← / →'],['快退 / 快进 5 秒','← / →'],['调整音量','Ctrl + ↑ / ↓'],['搜索','Ctrl + K 或 Ctrl + F'],['返回上一页','Alt + ←'],['收起队列或返回','Esc']];
const bytes=computed(()=>downloads.records.reduce((sum,r)=>sum+(r.size||0),0));
function size(n:number){
  return n>=1073741824?(n/1073741824).toFixed(2)+' GB':(n/1048576).toFixed(1)+' MB';
}
function changeMode(event:Event){
  const value=(event.target as HTMLSelectElement).value as typeof player.mode;
  player.player?.setMode(value);
  config.setPlayMode(value);
}
async function saveShortcut(){
  const result=await window.api.system.setLyricShortcut(shortcut.value);
  if(result.ok) {
    settings.setLyricShortcut(result.accelerator || shortcut.value);
    toast.push('桌面歌词快捷键已生效');
  }else toast.push(result.error,'warn');
  status.value=await window.api.system.shortcutStatus();
}
async function getInfo(){
  void downloads.init();
  const api=window.api;
  void api.app.versions().then(v=>versions.value=v).catch(()=>{});
  void api.app.storage().then(v=>storage.value=v).catch(()=>toast.push('暂时无法读取存储信息','warn'));
  void api.system.trayStatus().then(s=>tray.value=s.ok?'已启用':'不可用').catch(()=>tray.value='不可用');
  void api.netease.status?.().then(s=>net.value=s.ready?'就绪':'按需加载').catch(()=>net.value='暂时不可用');
  void api.migu.status?.().then(s=>mg.value=s.loaded?'就绪':s.loadError?'暂时不可用':'按需加载').catch(()=>mg.value='暂时不可用');
}
function closeQr(){
  account.stopPolling();
  account.qrStatus='idle';
  account.qrImage='';
}
watch(tab,section=>{
  if(section!==0) closeQr();
  if(section===4) void getInfo();
});
watch(()=>settings.equalizer,value=>player.updateEqualizer(value),{deep:true});
onBeforeUnmount(closeQr);
onMounted(async()=>{
  void account.refresh();
  status.value=await window.api.system.shortcutStatus();
});
</script>
<template>
  <div class="settings-view">
    <h1>设置</h1>
    <nav aria-label="设置分类">
      <button v-for="(item,i) in tabs" :key="item" :aria-pressed="tab===i" @click="tab=i">{{item}}</button>
    </nav>
    <div class="scroller" :key="tab">
      <div class="pane" v-if="tab===0">
        <div class="account-card">
          <div class="avatar"><Icon name="artist" :size="25"/></div>
          <div class="identity">
            <strong>{{account.profile.nickname||'网易云音乐'}}</strong>
            <p v-if="account.profile.loggedIn">已登录 · ID {{account.profile.userId}}</p>
            <p v-else-if="account.loading">正在验证登录状态…</p>
            <p v-else-if="account.error">暂时无法验证，已保留登录信息。</p>
            <p v-else-if="account.hasCookie">登录状态已失效，可以重新扫码。</p>
            <p v-else>登录后可以收听每日推荐，音质和播放权限随账号生效。</p>
          </div>
          <button v-if="account.hasCookie && !account.profile.loggedIn && !account.loading" class="action" @click="account.refresh">重新验证</button>
          <button v-if="account.profile.loggedIn" class="action" data-testid="logout" @click="account.logout">退出登录</button>
          <button v-else class="primary-action" data-testid="refresh-qr" :disabled="account.qrStatus==='loading'||account.loading" @click="account.createQr">
            {{account.qrImage?'刷新二维码':'扫码登录'}}
          </button>
        </div>
        <div v-if="account.qrStatus!=='idle'" class="qr" role="status">
          <img v-if="account.qrImage && account.qrStatus!=='expired'" :src="account.qrImage" alt="网易云登录二维码" width="160" height="160"/>
          <div><strong>{{statusText[account.qrStatus]}}</strong><p><button class="action" @click="closeQr">取消</button></p></div>
        </div>
        <h2>外观</h2>
        <div class="themes">
          <button v-for="theme in BUILTIN_THEMES" :key="theme.id" class="theme" :data-theme-id="theme.id" :aria-pressed="settings.settings.theme===theme.id"
            @click="settings.setTheme(theme.id)">
            <div class="sample" :style="theme.vars">
              <div class="sample-side"><div/><div/><div/></div>
              <div class="sample-main"><div class="sample-track"><Icon name="wave" :size="19"/></div><div class="sample-lines"/></div>
              <span><Icon name="play" :size="11"/></span>
            </div>
            <div class="theme-name">{{theme.name}}<Icon v-if="settings.settings.theme===theme.id" name="check" :size="16"/></div>
          </button>
        </div>
        <h2>自定义配色</h2>
        <div class="controls tint">
          <input type="color" aria-label="主题色" :value="hexToHsl(tint)?tint:'#337a91'" @input="tint=($event.target as HTMLInputElement).value"/>
          <input type="text" v-model.trim="tint" aria-label="十六进制颜色" placeholder="#337a91" maxlength="7"/>
          <button class="action" :disabled="!hexToHsl(tint)" @click="settings.saveColor(tint)">保存并应用</button>
          <button class="action" :disabled="!player.song?.album.picUrl" @click="fromCover"><Icon name="palette" :size="16"/>从当前封面取色</button>
        </div>
        <div class="saved">
          <div v-for="item in settings.colors" :key="item.color" class="tone" :class="{selected:settings.settings.theme==='custom-'+item.color.slice(1)}">
            <button :title="item.name+' · '+item.color" @click="settings.saveColor(item.color)">
              <i :style="{background:item.color}"/><span class="s3-truncate">{{item.name}}</span>
            </button>
            <button class="icon-btn" title="移除此配色" @click="settings.removeColor(item.color)"><Icon name="close" :size="12"/></button>
          </div>
        </div>
      </div>
      <div v-else-if="tab===1" class="pane">
        <h2>在线音质</h2>
        <label class="row">默认音源<select :value="config.source" @change="config.setSource(($event.target as HTMLSelectElement).value as 'netease'|'migu')"><option value="netease">网易云</option><option value="migu">咪咕</option></select></label>
        <label class="row">网易云音质<select data-testid="ne-quality" :value="settings.settings.quality.netease" @change="settings.setQuality('netease',($event.target as HTMLSelectElement).value)"><option v-for="[q,n] in neQuality" :key="q" :value="q">{{n}}</option></select></label>
        <label class="row">咪咕音质<select data-testid="mg-quality" :value="settings.settings.quality.migu" @change="settings.setQuality('migu',($event.target as HTMLSelectElement).value)"><option v-for="[q,n] in mgQuality" :key="q" :value="q">{{n}} · {{q}}</option></select></label>
        <p>下一次在线播放或下载时生效。可用音质取决于歌曲和账号权限。</p>
        <h2>播放</h2>
        <label class="row">播放模式<select :value="player.mode" @change="changeMode"><option v-for="m in PLAY_MODES" :key="m.id" :value="m.id">{{m.label}}</option></select></label>
        <div class="row">音量
          <div class="controls">
            <button class="icon-btn" :title="player.muted?'取消静音':'静音'" @click="player.toggleMute"><Icon :name="player.muted?'mute':'volume'"/></button>
            <input type="range" min="0" max="100" aria-label="音量" :value="Math.round(player.volume*100)" @input="player.setVolume(($event.target as HTMLInputElement).valueAsNumber/100)"/>
            {{ Math.round(player.volume*100) }}%
          </div>
        </div>
        <label class="row">窗口最小化时继续播放<input type="checkbox" :checked="settings.settings.backgroundPlayback" @change="settings.setBackgroundPlayback(($event.target as HTMLInputElement).checked)"/></label>
      </div>
      <div v-else-if="tab===2" class="pane">
        <label class="row"><strong>启用 10 段均衡器</strong><input type="checkbox" data-testid="eq-enabled" :checked="settings.equalizer.enabled" @change="settings.setEqualizer({enabled:($event.target as HTMLInputElement).checked})"/></label>
        <p>{{player.equalizerState.error || (player.equalizerState.active?'当前音轨正在使用均衡器。':'启用后从下一首支持的网易云在线歌曲开始处理。咪咕和本地音乐保持原声。')}}</p>
        <div class="presets">
          <button class="action" v-for="p in EQ_PRESETS" :key="p.id" :aria-pressed="settings.equalizer.preset===p.id" @click="settings.setPreset(p.id)">{{p.name}}</button>
          <button class="action" @click="settings.resetEqualizer"><Icon name="refresh" :size="14"/>重置</button>
        </div>
        <div class="bands">
          <label v-for="(f,i) in EQ_FREQUENCIES" :key="f">
            <span>{{settings.equalizer.bands[i]}} dB</span>
            <input type="range" min="-12" max="12" step="1" :aria-label="f+' Hz'" :value="settings.equalizer.bands[i]" @input="settings.setBand(i,($event.target as HTMLInputElement).valueAsNumber)">
            <span>{{f>=1000?f/1000+'k':f}}</span>
          </label>
        </div>
      </div>
      <div v-else-if="tab===3" class="pane">
        <h2>全局快捷键</h2>
        <label class="row">桌面歌词开关或解锁
          <span class="controls"><input type="text" v-model="shortcut" placeholder="Ctrl+Alt+L" @keydown.enter="saveShortcut"><button class="primary-action" data-testid="save-shortcut" @click.prevent="saveShortcut">应用</button></span>
        </label>
        <p>{{status?.desktopLyric.ok?'已生效 · '+status.desktopLyric.accelerator:status?.desktopLyric.error || '正在检查快捷键…'}}</p>
        <div class="row">系统媒体键<span>{{media===3?'播放、上一首和下一首均可用':'已启用 '+media+' / 3，其他按键可能被占用'}}</span></div>
        <h2>窗口快捷键</h2>
        <div v-for="[label,value] in keys" :key="label" class="row">{{label}}<kbd>{{value}}</kbd></div>
      </div>
      <div v-else class="pane">
        <h2>存储</h2>
        <div class="row">下载目录<div class="controls"><span class="s3-truncate" :title="downloads.directory">{{downloads.directory||'尚未设置'}}</span><button class="action" @click="downloads.chooseDirectory">更改</button></div></div>
        <div class="row">已下载音乐<span>{{downloads.completed.length}} 首 · {{size(bytes)}}</span></div>
        <div class="row">已索引的本地音乐<span>{{storage?storage.count+' 首 · '+size(storage.localBytes):'—'}}</span></div>
        <div class="row">网络缓存<span>{{storage?size(storage.cacheBytes):'—'}}</span></div>
        <p>本地歌曲直接从原目录播放，加入曲库不会复制音频文件。</p>
        <h2 class="product"><img src="/icon.png" width="30" height="30" alt="">晚风音乐 {{versions?.app}}</h2>
        <div class="row">运行环境<span>{{versions?.electron ? 'Electron '+versions.electron+' · Chromium ' : 'WebView2 '}}{{versions?.chrome}} · Node.js {{versions?.node}}</span></div>
        <div class="row">音源状态<span>网易云 {{net}} · 咪咕 {{mg}}</span></div>
        <div class="row">系统托盘<span>{{tray}}</span></div>
        <div class="row">配置状态<span>{{config.saving?'正在保存':config.error?'保存异常':config.config?.migratedFrom?'已导入旧版数据':'使用独立配置'}}</span></div>
      </div>
    </div>
  </div>
</template>
<style scoped>
.settings-view{display:flex;flex:1;min-height:0;flex-direction:column}
h1{font-size:26px;margin:14px var(--gutter) 16px}
nav{display:flex;gap:28px;margin:0 var(--gutter);border-bottom:1px solid var(--app-border)}
nav button{height:40px;padding:0 2px;background:none;border:none;border-bottom:3px solid transparent}
nav button[aria-pressed=true]{border-color:var(--accent);font-weight:600;color:var(--text-strong)}
.scroller{overflow:auto;flex:1;padding:22px var(--gutter) 40px}
.pane{max-width:1100px;margin-inline:auto}
h2{font-size:18px;margin:28px 0 14px}
h2:first-child{margin-top:0}
.product{display:flex;align-items:center;gap:10px}
.product img{border-radius:20%}
strong{font-size:16px;color:var(--text-strong)}
.account-card,.row,.controls,.presets,.theme-name,.qr{display:flex;align-items:center;gap:12px}
.account-card,.qr{background:var(--panel-bg);padding:21px;border-radius:14px}
.qr{margin-top:10px;gap:25px}
.avatar{background:var(--accent-dim);color:var(--accent);width:48px;height:48px;border-radius:50%;display:grid;place-items:center;flex:none}
.identity{margin-right:auto}
p{margin:7px 0 0;color:var(--text-muted);line-height:1.7;font-size:13px}
.row{justify-content:space-between;min-height:55px;border-bottom:1px solid var(--app-border);color:var(--text-strong)}
.saved,.tone,.tone button{display:flex;align-items:center;gap:8px}
.saved{margin-top:14px;flex-wrap:wrap}
.tone{border:1px solid var(--app-border);border-radius:20px;padding:2px 5px 2px 8px}
.tone.selected{border-color:var(--accent)}
.tone button{border:0;background:none;font-size:13px}
.tone span{max-width:180px}
.tone .icon-btn{width:24px;height:24px}
.tone i{width:16px;height:16px;border-radius:50%;border:1px solid var(--app-border)}
.controls.tint{max-width:100%;flex-wrap:wrap}
.tint input[type=color]{cursor:pointer;width:42px;height:32px;background:none;border:none;padding:0}
.tint input[type=text]{width:100px;min-width:80px}
.row span{color:var(--text);font-size:13px}
.controls{max-width:75%}
input[type=text],select,kbd{min-width:138px;border:1px solid var(--app-border);border-radius:8px;background:var(--panel-bg);color:var(--text-strong);padding:7px 14px;font:inherit;font-size:13px}
kbd{text-align:center;min-width:auto}
input[type=checkbox]{width:18px;height:18px;cursor:pointer}
.themes{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:18px}
.theme{padding:0;border:0;background:none}
.theme-name{justify-content:center;margin-top:9px;font-size:13px}
.sample{height:clamp(88px,13vh,154px);border-radius:12px;display:flex;align-items:center;gap:8%;overflow:hidden;background:var(--app-bg);outline:1px solid var(--app-border);position:relative}
.theme:is(:hover,[aria-pressed=true]){color:var(--accent)}
.theme[aria-pressed=true] .sample{box-shadow:0 0 0 2px var(--accent)}
.sample-side{width:23%;background:var(--panel-bg);align-self:stretch;padding:11% 4% 0}
.sample-side div{background:var(--app-border);height:5px;border-radius:4px;margin-bottom:9px}
.sample-side div:nth-child(2){background:var(--accent)}
.sample-main{display:flex;gap:10%;align-items:center;width:61%;margin-bottom:6%}
.sample-track{width:30%;aspect-ratio:1;display:grid;place-items:center;background:var(--accent-dim);color:var(--accent);border-radius:6px}
.sample-lines{width:50%;border-radius:5px;height:5px;background:var(--text-strong);box-shadow:0 12px 0 var(--app-border)}
.sample>span{position:absolute;bottom:10%;left:48%;width:17px;height:17px;border-radius:50%;display:grid;place-items:center;background:var(--accent);color:var(--text-on-accent)}
.presets{margin:24px 0;flex-wrap:wrap}
.presets button[aria-pressed=true]{color:var(--accent);background:var(--accent-dim);border-color:transparent}
.bands{display:grid;grid-template-columns:repeat(10,1fr);gap:4px;padding:20px 12px;background:var(--panel-bg);border-radius:16px}
.bands label{display:flex;align-items:center;flex-direction:column;gap:12px;font-size:12px;font-variant-numeric:tabular-nums}
.bands input{writing-mode:vertical-lr;direction:rtl;width:22px;height:clamp(110px,22vh,215px)}
</style>
