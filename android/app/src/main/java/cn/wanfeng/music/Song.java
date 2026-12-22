package cn.wanfeng.music;

import org.json.*;
import java.util.*;

final class Song {
    static final String NE="netease", MG="migu", LOCAL="local", KIND="netease-desktop/playlist";
    final String source, id, name, artist, album, cover, copyright, lyric;
    final int duration;
    String artistId="",albumId="",artistCover="";

    Song(String source, String id, String name, String artist, String album, String cover,
         int duration, String copyright, String lyric) {
        this.source=source;
        this.id=id;
        this.name=name.isEmpty()?"未命名歌曲":name;
        this.artist=artist.isEmpty()?"未知歌手":artist;
        this.album=album;
        this.cover=cover;
        this.duration=Math.max(0,duration);
        this.copyright=copyright;
        this.lyric=lyric;
    }

    Song credits(String singer,String record,String photo) {
        artistId=singer.matches("[0-9]{1,24}")?singer:"";
        albumId=record.matches("[0-9]{1,24}")?record:"";
        artistCover=Catalog.trusted(photo);
        return this;
    }
    String key() { return source+":"+id; }
    String label() { return source.equals(NE)?"网易云":source.equals(MG)?"咪咕":"本地"; }
    boolean local() { return LOCAL.equals(source); }

    static String str(JSONObject o,String... keys) {
        if (o!=null) for (String k:keys) {
            if (o.isNull(k)) continue;
            String s=o.optString(k).trim();
            if (!s.isEmpty() && !s.equals("null")) return s;
        }
        return "";
    }

    JSONObject json(boolean internal) throws JSONException {
        JSONObject j=new JSONObject().put("key",key()).put("source",source).put("id",id)
                .put("name",name).put("artistText",artist).put("album",album)
                .put("duration",duration).put("picUrl",cover);
        if (source.equals(MG)) j.put("contentId",id).put("copyrightId",copyright).put("resourceType","2");
        if (internal) j.put("lyric",lyric).put("artistId",artistId).put("albumId",albumId).put("artistCover",artistCover);
        return j;
    }

    static Song read(JSONObject j,boolean internal) {
        if (j==null) return null;
        String src=str(j,"source"),id=str(j,"contentId","id"),key=str(j,"key");
        if (key.contains(":")) {
            if (src.isEmpty()) src=key.substring(0,key.indexOf(':'));
            if (id.isEmpty()) id=key.substring(key.indexOf(':')+1);
        }
        if (LOCAL.equals(src)) {
            if (!internal || !id.startsWith("content://")) return null;
        } else if ((!MG.equals(src)&&!NE.equals(src)) || !id.matches("[0-9]{1,24}")) return null;
        String name=str(j,"name"),artist=str(j,"artistText"),album=str(j,"album"),pic=str(j,"picUrl");
        String cr=str(j,"copyrightId");
        if (name.length()>512 || artist.length()>1024 || album.length()>512 || pic.length()>4096 ||
                !cr.matches("[A-Za-z0-9_-]{0,60}")) return null;
        Song song=new Song(src,id,name,artist,album,internal?pic:Catalog.trusted(pic),
                j.optInt("duration"),cr,internal?str(j,"lyric"):"");
        if(internal) song.credits(str(j,"artistId"),str(j,"albumId"),str(j,"artistCover"));
        return song;
    }

    static JSONObject exportList(String title,List<Song> songs) throws JSONException {
        JSONArray arr=new JSONArray();
        for (Song s:songs) if (!s.local()) arr.put(s.json(false));
        return new JSONObject().put("kind",KIND).put("version",1).put("name",title)
                .put("description","").put("cover","").put("exportedAt",System.currentTimeMillis())
                .put("count",arr.length()).put("songs",arr);
    }

    static List<Song> importList(JSONObject data) throws JSONException {
        if (!KIND.equals(data.optString("kind")) || data.optInt("version")!=1)
            throw new JSONException("请选用晚风音乐导出的 JSON 歌单");
        JSONArray arr=data.getJSONArray("songs");
        Map<String,Song> songs=new LinkedHashMap<>();
        for (int i=0;i<arr.length();i++) {
            Song s=read(arr.optJSONObject(i),false);
            if (s!=null) songs.put(s.key(),s);
        }
        return new ArrayList<>(songs.values());
    }
}
