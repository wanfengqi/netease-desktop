import {test,expect,vi} from 'vitest';
import {EventEmitter} from 'node:events';
import {createRequire} from 'node:module';
const registry=createRequire(import.meta.url)('../../windows/registry.cjs');

test('只有当前主窗或迷你窗会报告最小化，切换模式时隐藏主窗不触发暂停',()=>{
  const send=vi.fn();
  const main=Object.assign(new EventEmitter(),{isDestroyed:()=>false,webContents:{send}});
  const mini=Object.assign(new EventEmitter(),{isDestroyed:()=>false});
  registry.setMain(main);
  try {
    main.emit('minimize');
    main.emit('restore');
    registry.setMini(mini);
    main.emit('hide');
    mini.emit('minimize');
    mini.emit('restore');
    registry.setMini(null);
    mini.emit('hide');
    expect(send.mock.calls).toEqual(['background','foreground','background','foreground'].map(command=>['system:command',command]));
  } finally {
    registry.setMini(null);
    registry.setMain(null);
  }
});