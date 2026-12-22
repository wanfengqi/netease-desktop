/**
 * 音源路由（S3）—— 渲染层唯一的"按 source 分派"入口。
 *
 * 为什么要有这一层：S2 的 repository 已经把两个音源的差异吸收干净了，但**方法名与返回形状
 * 仍然不同**（网易云有 playlistDetail/albumDetail/artistDetail，咪咕只有 *_Songs / *_Albums）。
 * 页面不该知道这些差异，所以收敛到这里；页面只写 loadPlaylistTracks(playlist)。
 *
 * 铁律：音源差异只允许出现在这一层 + repository 的 picker 里。
 */
import { key, type Album, type Artist, type Playlist, type Song, type SongSource } from './normalize';
import type { Paged, PlayUrl } from './repository/types';
import { migu, netease } from './repository/index';
import { useConfigStore } from '../stores/config';
import { mergeSettings } from '../core/settings';

export interface SongUrlResult {
  url: string | null;
  /** url 为空时给人看的原因（"无版权 / 需要 VIP"这类） */
  reason?: string;
  level: string;
  /** 试听片段（毫秒），0 表示完整 */
  auditionMs: number;
}

function reasonOf(play: PlayUrl): string | undefined {
  if (play.url) return undefined;
  if (play.reason) return play.reason;
  return '无可用播放地址（可能无版权或需要 VIP）';
}

/**
 * 取某首歌的播放地址。**这是播放协调层唯一的取址入口**。
 * 注意：网易云的 url=null 是正常业务返回（无版权），不是异常，不抛错。
 */
export async function resolveSongUrl(song: Song): Promise<SongUrlResult> {
  const url = await window.api.local.mediaUrl(song.localPath ?? '', key(song));
  if (url) return {url,level:song.source === 'local' ? 'local' : 'offline',auditionMs:0};
  if (song.source === 'local') return {url:null,reason:'文件已移动或目录未连接，请重新扫描',level:'local',auditionMs:0};
  return resolveOnlineUrl(song);
}

export async function resolveOnlineUrl(song: Song): Promise<SongUrlResult> {
  if (song.source === 'local') return { url:null,reason:'已是本地文件',level:'local',auditionMs:0 };
  const quality = mergeSettings(useConfigStore().config?.extra?.settings).quality;
  if (song.source === 'migu') {
    const play = await migu.songUrl(song, quality.migu);
    return { url: play.url, reason: reasonOf(play), level: play.level, auditionMs: play.auditionMs };
  }
  const play = await netease.songUrl(song.id, quality.netease);
  return { url: play.url, reason: reasonOf(play), level: play.level, auditionMs: play.auditionMs };
}

export async function searchSongs(source: SongSource, keywords: string, page = 1): Promise<Paged<Song>> {
  const options = {limit:30,page};
  return source === 'migu' ? migu.searchSongs(keywords,options) : netease.searchSongs(keywords,options);
}

export async function searchPlaylists(source: SongSource, keywords: string, page = 1): Promise<Paged<Playlist>> {
  if (source === 'migu') return migu.searchPlaylists(keywords,{page});
  return await netease.search(keywords, { type: 1000,page }) as Paged<Playlist>;
}

export async function searchArtists(source: SongSource, keywords: string, page = 1): Promise<Paged<Artist>> {
  if (source === 'migu') return migu.searchArtists(keywords,{page});
  return await netease.search(keywords, { type: 100,page }) as Paged<Artist>;
}

export async function searchAlbums(source: SongSource, keywords: string, page = 1): Promise<Paged<Album>> {
  if (source === 'migu') return migu.searchAlbums(keywords,{page});
  return await netease.search(keywords, { type: 10,page }) as Paged<Album>;
}

/** 歌单曲目。咪咕没有"歌单详情"接口，只有 getPlaylistSong；头部信息用搜索项自带的。 */
export async function loadPlaylistTracks(playlist: Playlist, page=1): Promise<Paged<Song>> {
  if (!playlist.id) return {items:[],hasMore:false};
  if (playlist.source === 'migu') {
    const id = String(playlist.id);
    if (id.startsWith('rank:')) return {items:await migu.rankSongs(id.slice(5)),hasMore:false};
    return migu.playlistSongs(id,{page});
  }
  const detail = await netease.playlistDetail(playlist.id);
  return {items:detail.tracks,hasMore:false};
}

export async function loadAlbumTracks(album: Album, page=1): Promise<Paged<Song>> {
  if (!album.id) return {items:[],hasMore:false};
  if (album.source === 'migu') return migu.albumSongs(String(album.id),{page});
  const detail = await netease.albumDetail(album.id);
  return {items:detail.songs,hasMore:false};
}

export interface ArtistLoad {
  artist: Artist;
  songs: Song[];
  albums: Album[];
}

/** 歌手主页：简介 + 热门歌曲 + 专辑 */
export async function loadArtist(artist: Artist): Promise<ArtistLoad> {
  if (artist.id === undefined || artist.id === null || artist.id === '') {
    return { artist, songs: [], albums: [] };
  }
  if (artist.source === 'migu') {
    const [songs, albums] = await Promise.all([
      migu.singerSongs(String(artist.id)).catch(() => [] as Song[]),
      migu.singerAlbums(String(artist.id)).catch(() => ({ items: [] as Album[], hasMore: false })),
    ]);
    return { artist, songs, albums: albums.items };
  }
  const [detail, albums] = await Promise.all([
    netease.artistDetail(artist.id),
    netease.artistAlbums(artist.id).catch(() => ({ items: [] as Album[], hasMore: false })),
  ]);
  return { artist: detail.artist, songs: detail.hotSongs, albums: albums.items };
}

/** 搜索热词（首页/搜索页空态用） */
export async function hotWords(source: SongSource): Promise<string[]> {
  const words = source === 'migu' ? await migu.searchHot() : await netease.searchHot();
  return words.map((w) => w.word).filter(Boolean);
}
