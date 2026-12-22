export interface ThemeDefinition { id:string; name:string; dark:boolean; vars:Record<string,string> }
const palettes = {
 default:{name:'经典红',dark:false,bg:'#ffffff',panel:'#f6f6f8',hover:'#eaecef',text:'#454750',strong:'#16171b',muted:'#6b6e78',accent:'#ce3245'},
 dark:{name:'黑胶夜色',dark:true,bg:'#121317',panel:'#1a1b20',hover:'#27292f',text:'#c7c9d1',strong:'#f6f6f7',muted:'#9598a5',accent:'#ff596a'},
 sakura:{name:'樱花粉',dark:false,bg:'#fff5f8',panel:'#ffffff',hover:'#ffe9f0',text:'#634255',strong:'#3d2b33',muted:'#845c6d',accent:'#c5306a'},
 aurora:{name:'极光青',dark:true,bg:'#0e1a1f',panel:'#14242b',hover:'#1b3038',text:'#8bb8b3',strong:'#dff5f2',muted:'#80a9a5',accent:'#2ee6c5'},
 paper:{name:'素纸米',dark:false,bg:'#f5f2ea',panel:'#fdfbf6',hover:'#ebe6da',text:'#726c60',strong:'#33302a',muted:'#776c56',accent:'#7d6036'},
 glass:{name:'玻璃蓝',dark:false,bg:'#eef4fb',panel:'#ffffff',hover:'#dde9f7',text:'#5a7186',strong:'#1a2b3d',muted:'#566e87',accent:'#195fb9'},
} as const;
export function themeVars(id:string): Record<string,string> {
 const p=palettes[id as keyof typeof palettes]??palettes.dark;
 const light=!p.dark;
 return {'--app-bg':p.bg,'--sidebar-bg':p.panel,'--panel-bg':p.panel,'--panel-hover':p.hover,
 '--app-border':light?'rgba(20,30,40,.12)':'rgba(255,255,255,.08)','--text':p.text,'--text-strong':p.strong,'--text-muted':p.muted,
 '--accent':p.accent,'--accent-dim':p.accent+'29','--text-on-accent':id==='aurora'?'#082720':'#ffffff','--track-bg':light?'rgba(20,30,40,.12)':'rgba(255,255,255,.1)',
 '--track-buffer':light?'rgba(20,30,40,.2)':'rgba(255,255,255,.16)','--scrollbar-thumb':light?'rgba(20,30,40,.18)':'rgba(255,255,255,.12)',
 '--scrollbar-thumb-hover':p.accent,'--item-hover':light?'rgba(20,30,40,.05)':'rgba(255,255,255,.05)','--item-active':p.accent+'1b',
 '--shadow-pop':light?'0 12px 32px rgba(20,30,40,.18)':'0 12px 32px rgba(0,0,0,.55)','--disc-bg-core':p.hover,'--disc-bg-mid':p.panel,
 '--disc-bg-edge':p.bg,'--disc-groove':p.accent+'22','--disc-hole':p.bg,'--shadow-disc':light?'0 24px 60px rgba(20,30,40,.2)':'0 24px 60px rgba(0,0,0,.6)',
 '--overlay-veil':light?'rgba(255,255,255,.5)':'rgba(20,21,26,.5)','--radius':'10px'};
}
export const BUILTIN_THEMES:ThemeDefinition[]=Object.entries(palettes).map(([id,p])=>({id,name:p.name,dark:p.dark,vars:themeVars(id)}));
export function applyTheme(id:string,root:HTMLElement=document.documentElement):ThemeDefinition {
 const hex=id.startsWith('custom-')?'#'+id.slice(7):'';
 const custom=buildThemeFromColor(hex);
 const theme=custom?{id,name:hex,vars:custom,dark:useDarkBackground(hex)}:
    BUILTIN_THEMES.find(t=>t.id===id)??BUILTIN_THEMES[1];
 for(const [key,value] of Object.entries(theme.vars)) root.style.setProperty(key,value);
 root.dataset.theme=theme.id; root.style.colorScheme=theme.dark?'dark':'light';
 return theme;
}
export interface Hsl {h:number;s:number;l:number}
export function hexToHsl(hex:string):Hsl|null {
 const m=/^#([0-9a-f]{6})$/i.exec(hex); if(!m)return null;
 const rgb=[0,2,4].map(i=>parseInt(m[1].slice(i,i+2),16)/255),max=Math.max(...rgb),min=Math.min(...rgb),l=(max+min)/2;
 let h=0,s=0;if(max!==min){const d=max-min;s=l>.5?d/(2-max-min):d/(max+min);const [r,g,b]=rgb;
 h=(max===r?(g-b)/d+(g<b?6:0):max===g?(b-r)/d+2:(r-g)/d+4)*60;}
 return {h:Math.round(h),s:Math.round(s*100),l:Math.round(l*100)};
}
export function coverTone(pixels:Uint8ClampedArray):string|null {
  let best=-Infinity,color='';
  for(let i=0;i<pixels.length;i+=4){
    if(pixels[i+3]<128) continue;
    const [r,g,b]=[pixels[i],pixels[i+1],pixels[i+2]];
    const hi=Math.max(r,g,b),lo=Math.min(r,g,b);
    const score=hi-lo-Math.abs((hi+lo)/2-128)*.7;
    if(score>best) {
      best=score;
      color='#'+[r,g,b].map(v=>v.toString(16).padStart(2,'0')).join('');
    }
  }
  return color || null;
}
function useDarkBackground(hex:string){
 const [r,g,b]=[0,2,4].map(i=>parseInt(hex.slice(i+1,i+3),16)/255).map(c=>c<=.04045?c/12.92:((c+.055)/1.055)**2.4);
 return (.2126*r+.7152*g+.0722*b)>.19;
}
export function buildThemeFromColor(hex:string):Record<string,string>|null {
 const hsl=hexToHsl(hex);
 if(!hsl)return null;
 const dark=useDarkBackground(hex);
 const tint=(value:number)=>hslToHex(hsl.h,Math.min(hsl.s,22),value);
 const panel=tint(dark?14:99);
 return {...themeVars(dark?'dark':'default'),'--app-bg':tint(dark?9:96),'--panel-bg':panel,'--sidebar-bg':panel,
   '--panel-hover':tint(dark?20:91),'--text-on-accent':dark?'#191a1e':'#ffffff',
   '--accent':hex,'--item-active':hex+'20','--accent-dim':hex+'29','--scrollbar-thumb-hover':hex};
}
function hslToHex(h:number,s:number,l:number):string {s/=100;l/=100;const k=(n:number)=>(n+h/30)%12,a=s*Math.min(l,1-l),f=(n:number)=>l-a*Math.max(-1,Math.min(k(n)-3,9-k(n),1));return '#'+[f(0),f(8),f(4)].map(v=>Math.round(v*255).toString(16).padStart(2,'0')).join('');}
