import {computed,watch} from 'vue';
import {defineStore} from 'pinia';
import {useConfigStore} from './config';
import {mergeSettings,normalizeEqualizer,EQ_PRESETS,type AppSettings} from '../core/settings';
import {applyTheme,hexToHsl} from '../core/themes';
export const useSettingsStore=defineStore('settings',()=>{
 const config=useConfigStore();
 const settings=computed(()=>mergeSettings(config.config?.extra?.settings));
 const equalizer=computed(()=>normalizeEqualizer(config.config?.equalizer));
 function save(patch:Partial<AppSettings>):void {
  const next={...settings.value,...patch};
  config.update({extra:{...config.config?.extra,settings:next}});
 }
 function setQuality(source:'netease'|'migu',value:string):void {save({quality:{...settings.value.quality,[source]:value}});}
 function setTheme(id:string):void {save({theme:id});}
 const colors=computed<{color:string;name:string}[]>(()=>{
  const saved=config.config?.extra?.themeColors;
  return Array.isArray(saved)?saved.filter(t=>t && typeof t.color==='string' && hexToHsl(t.color)):[];
 });
 function saveColor(hex:string){
  if(!hexToHsl(hex)) return;
  const color=hex.toLowerCase();
  if(!colors.value.some(t=>t.color===color)) config.update({extra:{...config.config?.extra,themeColors:[...colors.value,{color,name:color.toUpperCase()}]}});
  setTheme('custom-'+color.slice(1));
 }
 function removeColor(color:string){
  if(settings.value.theme==='custom-'+color.slice(1)) setTheme('dark');
  config.update({extra:{...config.config?.extra,themeColors:colors.value.filter(t=>t.color!==color)}});
 }
 function setBackgroundPlayback(value:boolean):void {save({backgroundPlayback:value});}
 function setLyricShortcut(value:string):void {save({shortcuts:{desktopLyric:value}});}
 function setEqualizer(patch:Partial<ReturnType<typeof normalizeEqualizer>>):void {
  config.update({equalizer:normalizeEqualizer({...equalizer.value,...patch})});
 }
 function setBand(index:number,gain:number):void {const bands=[...equalizer.value.bands];bands[index]=gain;setEqualizer({bands,preset:'custom',enabled:true});}
 function setPreset(id:string):void {const p=EQ_PRESETS.find(x=>x.id===id);if(p)setEqualizer({bands:[...p.bands],preset:id});}
 function resetEqualizer():void {setPreset('flat');}
 watch(()=>settings.value.theme,id=>applyTheme(id),{immediate:true});
 return {settings,equalizer,colors,saveColor,removeColor,save,setQuality,setTheme,setBackgroundPlayback,setLyricShortcut,setEqualizer,setBand,setPreset,resetEqualizer};
});
