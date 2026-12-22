import type { MiguBridge } from '../data/repository/migu';
import type { NeteaseBridge } from '../data/repository/netease';
import type { NextConfig } from '../data/config';
import type { DownloadItem, DownloadsState, DownloadRecord, LocalState, ScanProgress, ScanResult } from './offline';

export interface AppVersions {
  electron: string;
  chrome: string;
  node: string;
  app: string;
}

export type SystemCommand = 'toggle' | 'next' | 'prev' | 'lyric' | 'background' | 'foreground';
export interface ShortcutResult { ok: boolean; accelerator?: string; error: string }
export interface ShortcutStatus { media: Record<string, ShortcutResult>; desktopLyric: ShortcutResult }
export interface WindowApi {
  lyric: {
    toggle: () => Promise<boolean>;
    close: () => Promise<boolean>;
    isOpen: () => Promise<boolean>;
  };
  system: {
    shortcutStatus: () => Promise<ShortcutStatus>;
    setLyricShortcut: (value: string) => Promise<ShortcutResult>;
    trayStatus: () => Promise<{ ok: boolean; error?: string; menuItems: string[] }>;
    onCommand: (handler: (command: SystemCommand) => void) => () => void;
  };
  app: {
    versions: () => Promise<AppVersions>;
    storage: () => Promise<{cacheBytes:number;count:number;localBytes:number}>;
  };
  win: {
    minimize: () => Promise<void>;
    toggleMaximize: () => Promise<boolean>;
    close: () => Promise<void>;
    isMaximized: () => Promise<boolean>;
    /** S4 迷你模式：进入 / 退出 / 查询。退出必须可调，否则主窗按钮只能进不能出 */
    enterMini?: () => Promise<boolean>;
    exitMini?: () => Promise<boolean>;
    isMini?: () => Promise<boolean>;
    onMiniExit?: (handler: () => void) => () => void;
  };
  /** 网易云：主进程代理（子进程 + 白名单） */
  netease: NeteaseBridge;
  /** 咪咕：主进程 SDK 白名单 */
  migu: MiguBridge;
  dialog: {
    chooseDirectory: (title?: string) => Promise<string | null>;
    savePlaylist: (json: string) => Promise<{ok: boolean; canceled?: boolean; error?: string}>;
  };
  local: {
    state: () => Promise<LocalState>;
    addDirectory: (directory: string) => Promise<LocalState>;
    removeDirectory: (directory: string) => Promise<LocalState>;
    scan: (options?: { cover?: boolean; maxDepth?: number }) => Promise<ScanResult>;
    cancel: () => Promise<boolean>;
    mediaUrl: (localPath: string, key?: string) => Promise<string | null>;
    lyrics: (localPath: string) => Promise<string>;
    onProgress: (handler: (progress: ScanProgress) => void) => () => void;
  };
  downloads: {
    list: () => Promise<DownloadsState>;
    setDirectory: (directory: string) => Promise<DownloadsState>;
    start: (items: DownloadItem[]) => Promise<DownloadsState>;
    cancel: (id: string) => Promise<boolean>;
    retry: (id: string, url: string) => Promise<DownloadsState>;
    remove: (id: string, deleteFile: boolean) => Promise<DownloadsState>;
    onProgress: (handler: (payload: { ok: boolean; record: DownloadRecord }) => void) => () => void;
  };
  /** 配置：晚风音乐独立配置（首次启动导入旧版本） */
  config: {
    load: () => Promise<NextConfig>;
    save: (patch: Partial<NextConfig>) => Promise<Pick<NextConfig,'updatedAt'>>;
    saveOnExit: (patch: Partial<NextConfig>) => boolean;
    migrateStatus: () => Promise<MigrateStatus>;
  };
}

export interface MigrateStatus {
  status: 'already-migrated' | 'pending-migration' | 'no-legacy';
  file: string;
  keys: string[];
}

declare global {
  interface Window {
    api: WindowApi;
  }
}
