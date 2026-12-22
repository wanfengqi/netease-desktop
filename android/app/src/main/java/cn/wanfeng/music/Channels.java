package cn.wanfeng.music;

import android.net.Uri;
import java.util.*;
import org.json.*;
import static cn.wanfeng.music.Catalog.*;
import static cn.wanfeng.music.Song.str;

final class Channels {
    static final String[] GENRES={"精选","华语","流行","轻音乐","民谣","摇滚","电子","古风","说唱","爵士","古典","欧美","日语","韩语","粤语","钢琴","影视原声","游戏","ACG","怀旧","夜晚","治愈","运动","学习","工作","旅行","驾车","放松","睡前"};
    static final String[] AREAS={"全部","华语","欧美","日语","韩语"};
    static final String[] MG_AREAS={"全部","华语","欧美","日韩"};
    static final String[] ARTISTS={"热门","华语男歌手","华语女歌手","华语组合","欧美男歌手","欧美女歌手","日本歌手","韩国歌手"};
    static final String[] MG_HOT={"热歌","新歌","流行","国风","飙升"};
    static final int PAGE=24;

    static List<Song> releases(boolean mg,int area) throws Exception {
        if(!mg) {
            int id=new int[]{0,7,96,8,16}[area];
            return tracks(api(NET+"v1/discovery/new/songs?areaId="+id).getJSONArray("data"),false).songs;
        }
        int id=new int[]{15279290,15279201,15279270,15279250}[area];
        JSONObject obj=api(MIG+"MIGUM3.0/v1.0/template/new-music-list-data?templateVersion=1&columnId="+id+"&start=1&count=50");
        JSONArray items=obj.getJSONObject("data").getJSONArray("contentItemList").getJSONObject(0).getJSONArray("itemList");
        return tracks(items,true).songs;
    }
    static Page curated(long before) throws Exception {
        JSONObject response=api(NET+"playlist/highquality/list?cat="+Uri.encode("全部")+"&total=true&limit="+PAGE+"&lasttime="+before);
        Page p=new Page();p.lists.addAll(cards(response.getJSONArray("playlists"),false,Kind.LIST));
        p.nextTime=response.optLong("lasttime");
        p.more=response.optBoolean("more") && p.nextTime>0 && p.nextTime!=before;
        return p;
    }
    static Page collection(Kind kind,boolean mg,int tab,int page) throws Exception {
        if(mg && kind==Kind.LIST) {
            if(tab!=0) return Catalog.search(GENRES[tab],true,Kind.LIST,page);
            Page p=new Page();p.lists.addAll(recommend(true));
            JSONArray extra=api(MIG+"pc/bmw/playlist-square/recommend-playlist/v1.0?templateVersion=2")
                    .getJSONObject("data").getJSONArray("playLists");
            append(p.lists,cards(extra,true,Kind.LIST));
            return p;
        }
        if(mg) {
            String rank=new String[]{"83048887","27553319","83049014","83176390","83049116"}[tab];
            List<Song> songs=detail(new Card(rank,"","","",true,Kind.RANK),1).songs;
            Page p=new Page();
            p.lists.addAll(fromSongs(songs,kind));
            return p;
        }
        String limit="&limit="+PAGE+"&offset="+(page-1)*PAGE;
        String url,field;
        if(kind==Kind.LIST){
            url="playlist/list?order=hot&cat="+Uri.encode(tab==0?"全部":GENRES[tab])+limit;field="playlists";
        } else if(kind==Kind.ALBUM) {
            url="album/new?area="+new String[]{"ALL","ZH","EA","JP","KR"}[tab]+limit;field="albums";
        } else {
            int area=new int[]{0,7,7,7,96,96,8,16}[tab],type=new int[]{0,1,2,3,1,2,-1,-1}[tab];
            url=(tab==0?"artist/top?total=true":"v1/artist/list?initial=-1&area="+area+"&type="+type)+limit;
            field="artists";
        }
        JSONObject response=api(NET+url);
        Page p=new Page();p.lists.addAll(cards(response.getJSONArray(field),false,kind));
        p.more=response.optBoolean("more",response.optInt("total")>page*PAGE);
        return p;
    }
    static List<Card> fromSongs(List<Song> songs,Kind kind) {
        Map<String,Card> unique=new LinkedHashMap<>();
        for(Song s:songs){
            Card c=credit(s,kind);
            if(c!=null && !c.name.isEmpty() && !unique.containsKey(c.id))unique.put(c.id,c);
        }
        return new ArrayList<>(unique.values());
    }
    static Card credit(Song s,Kind kind) {
        boolean artist=kind==Kind.ARTIST;
        String id=artist?s.artistId:s.albumId;
        if(id.isEmpty())return null;
        return new Card(id,artist?s.artist.split(" / ",2)[0]:s.album,artist?s.artistCover:s.cover,
                artist?"":s.artist,Song.MG.equals(s.source),kind);
    }
    static void append(List<Card> list,List<Card> more) {
        Set<String> ids=new HashSet<>();
        for(Card c:list)ids.add(c.id);
        for(Card c:more)if(ids.add(c.id))list.add(c);
    }
    static List<Card> artistAlbums(Card artist) throws Exception {
        if(artist.migu) return cards(api(MIG+"bmw/singer/album/v1.0?singerId="+artist.id+"&pageNo=1")
                .getJSONObject("data").getJSONArray("contents"),true,Kind.ALBUM);
        return cards(api(NET+"artist/albums/"+artist.id+"?offset=0&limit=15").getJSONArray("hotAlbums"),false,Kind.ALBUM);
    }
    static List<Card> cloud(Account account) throws Exception {
        String id=account.userId;
        if(!id.matches("[0-9]+")) throw new JSONException("账号未验证");
        JSONObject response=account.get("user/playlist?uid="+id+"&limit=100&offset=0");
        if(!id.equals(account.userId))throw new JSONException("账号已切换");
        return cards(response.getJSONArray("playlist"),false,Kind.LIST);
    }
    static List<Song> similar(Song seed) throws Exception {
        boolean mg=Song.MG.equals(seed.source);
        JSONArray rows=mg?api(MIG+"bmw/recommend-song/similar/v1.0?contentId="+seed.id)
                .getJSONObject("data").optJSONArray("contents"):
                api(NET+"v1/discovery/simiSong?songid="+seed.id+"&limit=30&offset=0").optJSONArray("songs");
        List<Song> items=rows==null?new ArrayList<>():tracks(rows,mg).songs;
        items.removeIf(s->s.key().equals(seed.key()));
        return items;
    }
    static JSONObject comments(Song song,int offset,String cursor) throws Exception {
        if(Song.MG.equals(song.source))
            return api("https://u.musicapp.migu.cn/MIGUM3.0/user/comment/stack/v1.0?resourceId="+song.id+
                "&resourceType=2&pageSize=20&hotCommentStart=0&platformType=1&queryType=1&commentId="+Uri.encode(cursor)).getJSONObject("data");
        return api(NET+"v1/resource/comments/R_SO_4_"+song.id+"?rid="+song.id+"&limit=20&offset="+offset);
    }
    static List<String> suggest(String query,boolean mg) throws Exception {
        String term=Uri.encode(query);
        Set<String> suggestions=new LinkedHashSet<>();
        if(mg) {
            JSONArray items=api(MIG+"bmw/search/suggest/v1.0?text="+term).getJSONObject("data").getJSONArray("items");
            for(int i=0;i<items.length();i++)suggestions.add(str(items.optJSONObject(i),"text"));
        } else {
            JSONObject result=api(NET+"search/suggest/web?s="+term).getJSONObject("result");
            for(String field:new String[]{"artists","songs","albums","playlists"}) {
                JSONArray rows=result.optJSONArray(field);
                if(rows!=null)for(int i=0;i<rows.length();i++) suggestions.add(str(rows.optJSONObject(i),"name"));
            }
        }
        suggestions.remove("");
        return new ArrayList<>(suggestions);
    }
}
