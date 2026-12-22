import {describe,expect,it} from 'vitest';
import {mergeSettings,normalizeEqualizer} from '../settings';
import {coverTone,applyTheme,themeVars,hexToHsl,buildThemeFromColor,BUILTIN_THEMES} from '../themes';
describe('settings merge',()=>{it('fills defaults and rejects unsupported quality',()=>{const s=mergeSettings({quality:{netease:'sky',migu:'SQ'},theme:'sakura'});expect(s.quality).toEqual({netease:'exhigh',migu:'SQ'});expect(s.theme).toBe('sakura');expect(s.backgroundPlayback).toBe(true);});});
describe('themes',()=>{it('maps six legacy palettes to all shell variables',()=>{expect(BUILTIN_THEMES).toHaveLength(6);expect(themeVars('aurora')['--accent']).toBe('#2ee6c5');expect(themeVars('sakura')['--app-bg']).toBe('#fff5f8');});it('migrates color conversion and generation',()=>{expect(hexToHsl('#ff0000')).toEqual({h:0,s:100,l:50});expect(hexToHsl('bad')).toBeNull();expect(buildThemeFromColor('#c62f2f')?.['--accent']).toBe('#c62f2f');});});
describe('equalizer migration',()=>{it('unifies legacy on/gains in place',()=>{expect(normalizeEqualizer({on:true,preset:'bass',gains:[1,2]})).toEqual({enabled:true,preset:'bass',bands:[1,1,1,1,1,2,2,2,2,2]});});it('clamps ten bands and removes dual schema',()=>{const e=normalizeEqualizer({enabled:true,bands:Array(10).fill(99),on:false,gains:[1]});expect(e.bands).toEqual(Array(10).fill(12));expect(e).not.toHaveProperty('on');expect(e).not.toHaveProperty('gains');});});

it('extracts a saturated cover tone, handles neutral covers and applies saved tints',()=>{
 const data=Uint8ClampedArray.from([0,0,0,255,255,255,255,255,20,108,175,255,20,108,175,255]);
 expect(coverTone(data)).toBe('#146caf');
 expect(coverTone(new Uint8ClampedArray(4))).toBeNull();
 const root={style:{setProperty(){}},dataset:{}} as unknown as HTMLElement;
 expect(applyTheme('custom-146caf',root).vars['--accent']).toBe('#146caf');
 expect(applyTheme('custom-raw',root).id).toBe('dark');
});
