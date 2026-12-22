package cn.wanfeng.music;

import android.content.Context;
import android.net.Uri;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;
import static cn.wanfeng.music.Song.*;

final class Catalog {
    static final String NET="https://music.163.com/api/";
    static final String MIG="https://app.c.nf.migu.cn/";
    private static final String MGU="https://app.u.nf.migu.cn/";
    static final String AGENT="Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/130.0.0.0 Mobile Safari/537.36";

    enum Kind {
        SONG("单曲","song",1), LIST("歌单","music-list",1000),
        ARTIST("歌手","singer",100), ALBUM("专辑","album",10),
        DEVICE("本地","",0), RANK("排行榜","",0);
        final String label,path;
        final int code;
        Kind(String label,String path,int code) {this.label=label;this.path=path;this.code=code;}
    }
    static final class Card {
        final String id, name, cover, info;
        final List<String> preview=new ArrayList<>();
        final boolean migu;
        final Kind kind;
        Card(String id, String name, String cover, String info, boolean migu, Kind kind) {
            this.id=id; this.name=name; this.cover=trusted(cover); this.info=info;
            this.migu=migu; this.kind=kind;
        }
    }

    static final class Page {
        final List<Song> songs=new ArrayList<>();
        final List<Card> lists=new ArrayList<>();
        boolean more,needsAccount;
        long nextTime;
        String description="";
    }

    static final class Stream {
        final String url;
        final boolean trial;
        Stream(String url,boolean trial) throws IOException {
            this.url=trusted(url);
            if (this.url.isEmpty()) throw new IOException("音源暂未提供播放地址");
            this.trial=trial;
        }
    }

    static String trusted(String raw) {
        if (raw.startsWith("/data/")) raw="https://d.musicapp.migu.cn"+raw;
        if (raw.startsWith("//")) raw="https:"+raw;
        if (raw.startsWith("http://")) raw="https://"+raw.substring(7);
        if (!raw.startsWith("https://") || raw.indexOf('\\')!=-1 || raw.length()>8192) return "";
        try {
            URI u=new URI(raw);
            String host=u.getHost();
            if (host!=null && u.getUserInfo()==null && u.getPort()==-1 &&
                    (host.endsWith(".music.126.net") || host.endsWith(".migu.cn") ||
                     host.equals("music.163.com") || host.endsWith(".music.163.com"))) return raw;
        } catch (URISyntaxException ignored) {}
        return "";
    }

    static byte[] read(InputStream in,int limit) throws IOException {
        if (in==null) throw new IOException("文件无法打开");
        try(InputStream stream=in; ByteArrayOutputStream out=new ByteArrayOutputStream()) {
            byte[] buf=new byte[16384];
            int n;
            while ((n=stream.read(buf))!=-1) {
                if (out.size()+n>limit) throw new IOException("文件过大");
                out.write(buf,0,n);
            }
            return out.toByteArray();
        }
    }

    static HttpURLConnection connection(URL url) throws IOException {
        HttpURLConnection conn=(HttpURLConnection)url.openConnection();
        conn.setInstanceFollowRedirects(false);
        conn.setRequestProperty("User-Agent",AGENT);
        boolean mg=url.getHost().endsWith(".migu.cn");
        conn.setRequestProperty("Referer",mg?"https://y.migu.cn/":"https://music.163.com/");
        if (url.getHost().equals("app.c.nf.migu.cn")) {
            boolean download=url.getPath().startsWith("/MIGUM2.0/strategy/download-url/");
            conn.setRequestProperty("Channel",download?"0146931":"014X031");
            if(download) conn.setRequestProperty("version","7.41.13");
        }
        conn.setConnectTimeout(8000);conn.setReadTimeout(15000);
        return conn;
    }
    static HttpURLConnection open(String address,boolean download) throws IOException {
        for (int redirects=0;redirects<4;redirects++) {
            address=trusted(address);
            if (address.isEmpty()) throw new IOException("地址无效");
            URL url=new URL(address);
            HttpURLConnection conn=connection(url);
            if(download) conn.setRequestProperty("Accept-Encoding","identity");
            try {
                int status=conn.getResponseCode();
                if(status==200) return conn;
                if(status<300 || status>=400 || conn.getHeaderField("Location")==null) throw new IOException("音源响应异常 "+status);
                address=new URL(url,conn.getHeaderField("Location")).toString();
            } catch(IOException e) {conn.disconnect();throw e;}
            conn.disconnect();
        }
        throw new IOException("地址跳转过多");
    }
    static byte[] get(String address,int limit) throws IOException {
        HttpURLConnection conn=open(address,false);
        try {return read(conn.getInputStream(),limit);}
        finally {conn.disconnect();}
    }

    static JSONObject api(String url) throws IOException,JSONException {
        return new JSONObject(new String(get(url,16*1024*1024),StandardCharsets.UTF_8));
    }

    private static Song track(JSONObject row,boolean mg) throws JSONException {
        JSONObject j=row.optJSONObject("song");
        if (j==null && mg) j=row.optJSONObject("songItem");
        if (j==null && mg && row.optString("songData").startsWith("{")) j=new JSONObject(row.getString("songData"));
        if (j==null) j=row;
        String id=mg?str(j,"contentId","songId","resId"):str(j,"id");
        if (!id.matches("[0-9]{1,24}")) return null;
        JSONArray singers=j.optJSONArray(mg?"singerList":"artists");
        if (singers==null) singers=j.optJSONArray("ar");
        StringJoiner names=new StringJoiner(" / ");
        if (singers!=null) for(int i=0;i<singers.length();i++) {
            String n=str(singers.optJSONObject(i),"name","singerName");
            if (!n.isEmpty()) names.add(n);
        }
        JSONObject album=j.optJSONObject("al");
        if (album==null) album=j.optJSONObject("album");
        String art=mg?str(j,"img3","img2","img1","img"):str(album,"picUrl","blurPicUrl");
        if (art.isEmpty()) art=str(row,"picUrl","img");
        JSONArray covers=j.optJSONArray("albumImgs");
        if (art.isEmpty() && covers!=null) art=str(covers.optJSONObject(1),"img");
        JSONObject lead=singers==null?null:singers.optJSONObject(0);
        String artist=names.length()==0?str(j,"singer").replace("|"," / "):names.toString();
        if(artist.isEmpty())artist=str(row,"txt2","singer");
        return new Song(mg?MG:NE,id,str(j,"songName","name","txt"),artist,
                mg?str(j,"album"):str(album,"name"),trusted(art),
                mg?j.optInt("duration")*1000:j.optInt("dt",j.optInt("duration")),
                str(j,"copyrightId"),trusted(str(j,"lrcUrl")))
                .credits(lead==null?str(j,"singerId").split("\\|",2)[0]:str(lead,"id","singerId"),
                    mg?str(j,"albumId"):str(album,"id"),str(lead,"img","picUrl","img1v1Url"));
    }

    static Page tracks(JSONArray arr,boolean mg) throws JSONException {
        Page page=new Page();
        if (arr==null) throw new JSONException("缺少歌曲");
        Set<String> seen=new HashSet<>();
        for (int i=0;i<arr.length();i++) {
            JSONObject j=arr.optJSONObject(i);
            if (j==null) continue;
            Song s=track(j,mg);
            if (s!=null && seen.add(s.key())) page.songs.add(s);
        }
        return page;
    }

    static List<Card> cards(JSONArray arr,boolean mg,Kind kind) throws JSONException {
        List<Card> result=new ArrayList<>();
        for(int i=0;i<arr.length();i++) {
            JSONObject j=arr.getJSONObject(i);
            if (j.has("musicList")) j=j.getJSONObject("musicList");
            if (mg && kind==Kind.ARTIST) j=j.optJSONObject("singer");
            if (mg && kind==Kind.ALBUM && j.optJSONObject("album")!=null) j=j.optJSONObject("album");
            if (j==null) continue;
            String id=kind==Kind.ALBUM?str(j,"albumId","id","resId"):str(j,"rankId","resId","musicListId","singerId","id");
            if (!id.matches("[0-9]{1,24}")) continue;
            String pic=str(j,"coverImgUrl","picUrl","img","imageUrl","img1v1Url");
            if (pic.isEmpty()) pic=str(j.optJSONObject("imgItem"),"img");
            JSONArray imgs=j.optJSONArray(kind==Kind.ARTIST?"imgs":"imgItems");
            if (pic.isEmpty() && imgs!=null) pic=str(imgs.optJSONObject(0),"img");
            int count=j.optInt("trackCount",j.optInt("musicNum",j.optInt("songNum",j.optInt("musicSize"))));
            String label=kind==Kind.RANK?str(j,"updateFrequency"):(count>0?count+" 首":"");
            if (kind==Kind.ALBUM) label=mg?str(j,"singer","txt2").replace("|"," / "):str(j.optJSONObject("artist"),"name");
            if(kind==Kind.LIST) {
                long plays=j.optLong("playCount");
                if(plays>=10000)label=plays/10000+"万次播放";
                else if(label.isEmpty())label=str(j,"txt2");
            }
            Card card=new Card(id,str(j,"name","txt","rankName","title","singer"),pic,label,mg,kind);
            if(kind==Kind.RANK && j.optJSONArray("tracks")!=null) {
                JSONArray tracks=j.optJSONArray("tracks");
                for(int k=0;k<Math.min(3,tracks.length());k++) {
                    JSONObject t=tracks.optJSONObject(k);
                    String title=str(t,"first");
                    if(!title.isEmpty())card.preview.add(title+"  ·  "+str(t,"second"));
                }
            }
            result.add(card);
        }
        return result;
    }

    static List<Card> recommend(boolean mg) throws Exception {
        return mg?cards(api(MIG+"bmw/index-show/recommend-playlist/v3.0").getJSONObject("data").getJSONArray("playLists"),true,Kind.LIST):
            cards(api(NET+"personalized/playlist?limit=12").getJSONArray("result"),false,Kind.LIST);
    }

    static List<Song> daily(Account account) throws Exception {
        JSONObject data=account.get("v3/discovery/recommend/songs?timestamp="+System.currentTimeMillis());
        return tracks(data.getJSONObject("data").getJSONArray("dailySongs"),false).songs;
    }

    static List<Song> fresh(boolean mg) throws Exception {
        if (mg) return detail(new Card("83048887","全网热歌榜","","",true,Kind.RANK),1).songs;
        return tracks(api(NET+"personalized/newsong?limit=20&type=recommend").getJSONArray("result"),false).songs;
    }

    static List<Card> ranks(boolean mg) throws Exception {
        if (!mg) return cards(api(NET+"toplist/detail").getJSONArray("list"),false,Kind.RANK);
        List<Card> out=new ArrayList<>();
        JSONArray groups=api(MIG+"pc/bmw/rank/rank-index/v1.0").getJSONObject("data").getJSONArray("contents");
        for(int i=0;i<groups.length();i++) out.addAll(cards(groups.getJSONObject(i).getJSONArray("contents"),true,Kind.RANK));
        return out;
    }

    static Page detail(Card card,int page) throws Exception {return detail(card,page,null);}
    static Page detail(Card card,int page,Account account) throws Exception {
        if (!card.migu) {
            if (card.kind==Kind.ARTIST) {
                JSONObject result=api(NET+"artist/"+card.id);
                Page p=tracks(result.getJSONArray("hotSongs"),false);
                p.description=str(result.optJSONObject("artist"),"briefDesc");
                return p;
            }
            if (card.kind==Kind.ALBUM) {
                JSONObject album=account==null?api(NET+"album/"+card.id):account.get("album/"+card.id);
                if (album.optInt("code")==-462 || album.optInt("code")==301) {
                    Page blocked=new Page();blocked.needsAccount=true;return blocked;
                }
                JSONObject info=album.getJSONObject("album");
                Page p=tracks(info.getJSONArray("songs"),false);p.description=str(info,"description");return p;
            }
            String path="playlist/detail?id="+card.id;
            JSONObject info=(account==null?api(NET+path):account.get(path)).getJSONObject("result");
            Page p=tracks(info.getJSONArray("tracks"),false);
            p.description=str(info,"description");return p;
        }
        if (card.kind==Kind.ARTIST) {
            JSONObject data=api(MIG+"bmw/singer/song/v1.0?pageNo="+page+"&singerId="+card.id+"&type=1").getJSONObject("data");
            Page p=tracks(data.getJSONArray("contents").getJSONObject(0).getJSONArray("contents"),true);
            p.more=!p.songs.isEmpty() && !str(data.optJSONObject("header"),"nextPageUrl").isEmpty();
            return p;
        }
        boolean rank=card.kind==Kind.RANK,album=card.kind==Kind.ALBUM;
        String url=rank?"bmw/rank/rank-info/v1.0?rankId="+card.id:
                album?"MIGUM3.0/resource/album/song/v2.0?albumId="+card.id:
                "MIGUM3.0/resource/playlist/song/v2.0?pageSize=50&playlistId="+card.id;
        JSONObject d=api(MIG+url+"&pageNo="+page).getJSONObject("data");
        Page p=tracks(d.getJSONArray(rank?"contents":"songList"),true);
        p.description=str(d,"desc","description","intro");
        p.more=rank?d.optBoolean("hasNextPage"):album?d.optBoolean("hasNext"):d.optInt("totalCount")>50*page;
        return p;
    }

    static List<String> hot(boolean mg) throws Exception {
        JSONArray arr=mg?api(MGU+"bmw/hot-search/search-rank-list/v1.0").getJSONArray("data").getJSONObject(0).getJSONArray("searchRankList"):
                api(NET+"search/hot?type=1111").getJSONObject("result").getJSONArray("hots");
        List<String> words=new ArrayList<>();
        for(int i=0;i<Math.min(12,arr.length());i++) {
            String word=str(arr.optJSONObject(i),"first","word");
            if (!word.isEmpty()) words.add(word);
        }
        return words;
    }

    static Page search(String term,boolean mg,Kind kind,int page) throws Exception {
        String q=Uri.encode(term);
        String unit=kind==Kind.LIST?"playlist":kind==Kind.ARTIST?"artist":kind==Kind.ALBUM?"album":"song";
        JSONObject obj;
        if (mg) {
            String version=kind==Kind.ARTIST?"v2.0":"v1.0";
            obj=api(MIG+"bmw/search/"+kind.path+"/"+version+"?pageNo="+page+"&text="+q+"&typeOrder=0").getJSONObject("data");
        } else obj=api(NET+(kind==Kind.LIST?"search/get/web":"cloudsearch/pc")+"?s="+q+"&type="+kind.code+"&limit=30&offset="+(30*(page-1))).getJSONObject("result");
        JSONArray a=obj.optJSONArray(mg?"items":unit+"s");
        if (a==null) return new Page();
        Page p=kind==Kind.SONG?tracks(a,mg):new Page();
        if (kind!=Kind.SONG) p.lists.addAll(cards(a,mg,kind));
        p.more=mg?obj.optBoolean("hasNext"):obj.optInt(unit+"Count")>30*page;
        return p;
    }

    private static JSONObject miguInfo(String id) throws Exception {
        return api(MGU+"MIGUM2.0/v1.0/content/resourceinfo.do?resourceId="+id+"&resourceType=2")
                .getJSONArray("resource").getJSONObject(0);
    }

    static boolean trial(JSONObject row) {
        return row!=null && (!row.isNull("freeTrialInfo") || row.optLong("auditionsLength")>0 ||
            row.optBoolean("isTrial") || row.optBoolean("isAudition") ||
            "1".equals(str(row,"isTrial")) || "1".equals(str(row,"isAudition")));
    }
    static Stream audio(Song song,Account account) throws Exception {
        String level=account.quality(song);
        if (song.source.equals(MG)) {
            String cr=song.copyright.isEmpty()?str(miguInfo(song.id),"copyrightId"):song.copyright;
            JSONObject j=api(MIG+"MIGUM3.0/strategy/pc/listen/v1.0?contentId="+song.id+"&copyrightId="+
                    Uri.encode(cr)+"&resourceType=2&toneFlag="+level).optJSONObject("data");
            return new Stream(str(j,"url"),trial(j));
        }
        JSONObject resp=account.get("song/enhance/player/url/v1?ids=%5B"+song.id+"%5D&level="+level+
                "&encodeType="+(level.equals("lossless")?"flac":"mp3"));
        JSONArray data=resp.optJSONArray("data");
        JSONObject songData=data==null?null:data.optJSONObject(0);
        return new Stream(str(songData,"url"),trial(songData));
    }

    static final class Denied extends IOException { Denied(String message){super(message);} }
    static final class Download {
        final String url;
        final long size;
        Download(String url,long size){this.url=url;this.size=size;}
    }
    static Download authorized(Song s,JSONObject response) throws Denied {
        boolean mg=MG.equals(s.source);
        JSONObject d=response.optJSONObject("data");
        int code=response.optInt("code",-1);
        if(!mg && (code==301 || code==302)) throw new Denied("请先登录网易云或重新验证账号");
        if(mg && code==200010) throw new Denied("咪咕会员专享，当前没有下载权限");
        if(s.local() || d==null || (mg?code!=0:code!=200 || d.optInt("code",200)!=200))
            throw new Denied("当前账号或所选音质不支持下载");
        if(trial(d)) throw new Denied("仅提供试听，已跳过下载");
        String encryption=str(d,"encryptionType"),required=str(d,"needEncrypt");
        if((!encryption.isEmpty() && !"0".equals(encryption)) ||
                (!required.isEmpty() && !"0".equals(required) && !"false".equalsIgnoreCase(required)))
            throw new Denied("此曲目需在音源官方客户端内保存");
        String id=str(d,mg?"contentId":"id");
        if(!id.isEmpty() && !id.equals(s.id)) throw new Denied("音源返回的曲目编号不匹配");
        String url=trusted(str(d,"url"));
        if(url.isEmpty()) throw new Denied("音源未授权此歌曲下载");
        return new Download(url,d.optLong("size"));
    }
    static Download download(Song song,Account account,String level) throws Exception {
        if(song.local()) throw new Denied("本地音乐无需下载");
        if(MG.equals(song.source)) {
            String id=str(miguInfo(song.id),"songId");
            if(!id.matches("[0-9]{1,24}")) throw new Denied("咪咕曲目不可用");
            return authorized(song,api(MIG+"MIGUM2.0/strategy/download-url/by-songid/v1.0?formatType="+level+"&songId="+id));
        }
        return authorized(song,account.get("song/enhance/download/url/v1?id="+song.id+"&level="+level+"&immerseType=c51"));
    }

    static Lyrics lyrics(Context context,Song song) throws Exception {
        if (song.local()) {
            if (song.lyric.isEmpty()) return new Lyrics("","");
            byte[] bytes=read(context.getContentResolver().openInputStream(Uri.parse(song.lyric)),512*1024);
            return new Lyrics(new String(bytes,StandardCharsets.UTF_8),"");
        }
        JSONArray data=Offline.words(context,song);
        return new Lyrics(data.optString(0),data.optString(1));
    }
    static JSONArray onlineWords(Song song) throws Exception {
        if (song.source.equals(MG)) {
            String link=song.lyric.isEmpty()?str(miguInfo(song.id),"lrcUrl"):song.lyric;
            if (link.isEmpty()) return new JSONArray();
            return new JSONArray().put(new String(get(link,512*1024),StandardCharsets.UTF_8)).put("");
        }
        JSONObject j=api(NET+"song/lyric?id="+song.id+"&lv=-1&tv=-1");
        return new JSONArray().put(str(j.optJSONObject("lrc"),"lyric")).put(str(j.optJSONObject("tlyric"),"lyric"));
    }
}
