import {it,expect,vi} from 'vitest';
import {createPinia,setActivePinia} from 'pinia';
import {usePlayerStore} from '../player';

it('changing a sleep timer supersedes the previous deadline and cancelling it leaves playback alone',()=>{
  vi.useFakeTimers();
  try{
    setActivePinia(createPinia());
    const player=usePlayerStore();
    const pause=vi.fn();
    player.player={pause} as unknown as NonNullable<typeof player.player>;
    player.setSleep(15);
    vi.advanceTimersByTime(14*60000);
    expect(player.sleepMinutes).toBe(1);
    player.setSleep(30);
    vi.advanceTimersByTime(2*60000);
    expect(pause).not.toHaveBeenCalled();
    player.setSleep(0);
    vi.advanceTimersByTime(31*60000);
    expect(pause).not.toHaveBeenCalled();
    player.setSleep(15);
    vi.advanceTimersByTime(15*60000);
    expect(pause).toHaveBeenCalledOnce();
    expect(player.sleepMinutes).toBe(0);
  }finally{vi.useRealTimers()}
});
