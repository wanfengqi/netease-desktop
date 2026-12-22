/** 队列和回退栈一起维护，插入、删除、拖动都不能改变历史指向的歌。 */
import { key, type Song, type SongKey } from '../data/normalize';

/** 跳转历史栈上限（旧版硬编码 50） */
export const HISTORY_LIMIT = 50;

/** 无当前曲目 / 无可用索引 */
export const NO_INDEX = -1;

export interface QueueState {
  readonly items: readonly Song[];
  /** 当前索引，-1 = 还没播 / 已清空 */
  readonly index: number;
  /** 跳转历史栈，栈顶在末尾 */
  readonly history: readonly number[];
}

export interface RemoveResult {
  state: QueueState;
  /** 被删的是不是当前正在播的那首 */
  removedCurrent: boolean;
  /** 删完后建议播放的索引；-1 = 不需要触发播放（旧版只在删当前曲时续播） */
  playIndex: number;
}

export interface PopHistoryResult {
  state: QueueState;
  /** 弹出一个仍有效的索引；-1 = 历史栈里没有可用项，调用方应改走 pickPrevIndex */
  index: number;
}

export function createQueue(items: readonly Song[] = [], index = NO_INDEX): QueueState {
  return { items: [...items], index, history: [] };
}

/** 整表替换（对应旧 setQueue：换队列必须清历史，否则上一首会跳到别的列表） */
export function setQueue(list: readonly Song[], index = NO_INDEX): QueueState {
  return { items: [...list], index, history: [] };
}

export function clearQueue(): QueueState {
  return { items: [], index: NO_INDEX, history: [] };
}

export function current(state: QueueState): Song | null {
  return state.items[state.index] ?? null;
}

export function currentKey(state: QueueState): SongKey {
  return key(current(state));
}

export function isPlayableIndex(state: QueueState, i: number): boolean {
  return Number.isInteger(i) && i >= 0 && i < state.items.length;
}

/** 追加到队尾（旧 addToQueue：不动 index） */
export function addToQueue(state: QueueState, song: Song): QueueState {
  if (!song) return state;
  return { ...state, items: [...state.items, song] };
}

export function playNext(state: QueueState, song: Song): QueueState {
  if (!song) return state;
  const at = state.index + 1;
  const items = [...state.items];
  items.splice(at, 0, song);
  return { items, index: Math.max(0, state.index), history: state.history.map(i => i >= at ? i + 1 : i) };
}

export function moveAt(state: QueueState, from: number, to: number): QueueState {
  if (!isPlayableIndex(state, from) || !isPlayableIndex(state, to) || from === to) return state;
  const items = [...state.items];
  items.splice(to, 0, ...items.splice(from, 1));
  function remap(i: number) {
    if (i === from) return to;
    if (from < i && i <= to) return i - 1;
    if (to <= i && i < from) return i + 1;
    return i;
  }
  return { items, index: remap(state.index), history: state.history.map(remap) };
}

export function removeAt(state: QueueState, i: number): RemoveResult {
  if (!isPlayableIndex(state, i)) {
    return { state, removedCurrent: false, playIndex: NO_INDEX };
  }
  const removedCurrent = i === state.index;
  const items = [...state.items];
  items.splice(i, 1);

  const history = state.history.filter(n => n !== i).map(n => n > i ? n - 1 : n);
  const index = removedCurrent ? Math.min(i, items.length - 1) : state.index - Number(i < state.index);
  return { state: { items, index, history }, removedCurrent, playIndex: removedCurrent ? index : NO_INDEX };
}

/**
 * 把 index 挪到 i，并（按需）把旧索引压入历史栈。
 *
 * @param keepHistory true = 这是"上一首"回退动作本身，不再入栈
 */
export function visit(state: QueueState, i: number, opts: { keepHistory?: boolean } = {}): QueueState {
  if (!isPlayableIndex(state, i)) return state;

  let history = state.history;
  const from = state.index;
  // 旧版还额外要求 state.queue[state.index] 存在，否则不压栈（脏索引不污染历史）
  if (!opts.keepHistory && from >= 0 && from !== i && state.items[from] !== undefined) {
    history = [...history, from];
    if (history.length > HISTORY_LIMIT) history = history.slice(history.length - HISTORY_LIMIT);
  }
  return { items: state.items, index: i, history };
}

/**
 * 从历史栈里弹出一个**仍然有效**的索引。
 * 过期项（对应曲目已被删除）直接丢弃 —— 旧版 prev() 的 while 循环就是这个作用。
 */
export function popHistory(state: QueueState): PopHistoryResult {
  let history = [...state.history];
  let index = NO_INDEX;
  while (history.length > 0) {
    const top = history.pop() as number;
    if (isPlayableIndex(state, top)) {
      index = top;
      break;
    }
  }
  return { state: { ...state, history }, index };
}
