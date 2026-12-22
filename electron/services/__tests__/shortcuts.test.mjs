import {describe,expect,it,vi} from 'vitest';
import {createRequire} from 'node:module';
const require=createRequire(import.meta.url);const {parseAccelerator,createShortcuts}=require('../../shortcuts.cjs');
describe('global shortcuts',()=>{it('parses supported accelerators',()=>{expect(parseAccelerator('Ctrl+Alt+L')).toEqual({ok:true,accelerator:'Ctrl+Alt+L'});expect(parseAccelerator('L').ok).toBe(false);expect(parseAccelerator('Ctrl+Bogus').ok).toBe(false);expect(parseAccelerator('').ok).toBe(false);});it('reports registration failures and unregisters all',()=>{const api={register:vi.fn(()=>false),unregister:vi.fn(),unregisterAll:vi.fn()};const s=createShortcuts({globalShortcut:api,send:vi.fn()});s.registerMedia();expect(s.getStatus().media.MediaPlayPause.ok).toBe(false);expect(s.setLyric('Ctrl+Alt+L').error).toContain('占用');s.dispose();expect(api.unregisterAll).toHaveBeenCalledOnce();});it('dispatches registered media commands',()=>{const callbacks={};const api={register:(key,cb)=>{callbacks[key]=cb;return true},unregister:vi.fn(),unregisterAll:vi.fn()};const send=vi.fn();createShortcuts({globalShortcut:api,send}).registerMedia();callbacks.MediaNextTrack();expect(send).toHaveBeenCalledWith('next');});});

it('keeps the previous shortcut when a new accelerator is unavailable',()=>{
 const api={register:vi.fn(k=>k!=='Ctrl+Alt+S'),unregister:vi.fn(),unregisterAll:vi.fn()};
 const service=createShortcuts({globalShortcut:api});
 expect(service.setLyric('Ctrl+Alt+L').ok).toBe(true);
 expect(service.setLyric('Ctrl+Alt+S').ok).toBe(false);
 expect(service.getStatus().desktopLyric.accelerator).toBe('Ctrl+Alt+L');
 expect(api.unregister).not.toHaveBeenCalled();
 expect(service.setLyric('Ctrl+Alt+P').ok).toBe(true);
 expect(api.unregister).toHaveBeenCalledWith('Ctrl+Alt+L');
 expect(parseAccelerator('Ctrl+Shift').ok).toBe(false);
});
