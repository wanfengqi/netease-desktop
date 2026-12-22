package cn.wanfeng.music;

import java.io.*;
import java.util.*;
import org.json.*;

public final class AndroidTest {
    private static int checks;
    private static void check(boolean ok,String name) {
        if(!ok) throw new AssertionError(name);
        checks++;
    }
    private static void denied(Song song,JSONObject response,String expected) throws Exception {
        try {Catalog.authorized(song,response);throw new AssertionError("unexpected download "+expected);}
        catch(Catalog.Denied reason){check(reason.getMessage().contains(expected),expected);}
    }
    private static void credentials() {
        check(Account.cookies(Arrays.asList("MUSIC_U=test/abc==; Domain=music.163.com; HttpOnly",
            "other=ignored","__csrf=test%23; Path=/")).equals("MUSIC_U=test/abc==; __csrf=test%23"),"session allowlist");
        for(String fake:new String[]{"__csrf=abc","MUSIC_U=","MUSIC_U=deleted","MUSIC_U=null","MUSIC_U=demo\r\nX: foo","MUSIC_U=space here"})
            check(Account.cookies(Collections.singletonList(fake)).isEmpty(),"bad cookie");
        check(Account.NET_LABELS.length==Account.NET_LEVELS.length && Account.MIGU_LABELS.length==Account.MIGU_LEVELS.length,"quality labels");
    }
    private static void transfers(Song ne,Song mg,Song local) throws Exception {
        JSONObject row=new JSONObject().put("id",ne.id).put("size",42).put("url","http://m801.music.126.net/test.mp3");
        JSONObject response=new JSONObject().put("code",200).put("data",row);
        Catalog.Download neFile=Catalog.authorized(ne,response);
        check(neFile.size==42 && neFile.url.equals("https://m801.music.126.net/test.mp3"),"allowed URL and length");
        denied(local,response,"不支持");
        for(String flag:new String[]{"freeTrialInfo","isTrial","isAudition","auditionsLength"}){
            row.put(flag,1);denied(ne,response,"试听");row.remove(flag);
        }
        row.put("id","1");denied(ne,response,"编号");
        row.put("id","97").put("url","https://example.invalid/");denied(ne,response,"未授权");
        row.put("url","https://m801.music.126.net/test.mp3").put("code",404);denied(ne,response,"不支持");
        denied(ne,response.put("code",301),"登录");
        denied(mg,response.put("code",200010),"会员");
        row=new JSONObject().put("url","https://freetyst.nf.migu.cn/test.mp3").put("contentId",mg.id).put("encryptionType",0);
        response.put("code",0).put("data",row);
        check(Catalog.authorized(mg,response).url.equals(row.getString("url")),"allowed public Migu file");
        row.put("encryptionType",1);denied(mg,response,"官方客户端");
        row.put("encryptionType","unknown");denied(mg,response,"官方客户端");
        row.put("encryptionType",0).put("needEncrypt",true);denied(mg,response,"官方客户端");
        row.put("needEncrypt",false);
        check(Catalog.authorized(mg,response).url.startsWith("https://"),"unencrypted download");
        check(DownloadFile.name("../梦\\歌:1").equals("__梦_歌_1"),"filename sanitization");
        check(DownloadFile.name("  ").equals("未命名歌曲"),"empty title");
        check(DownloadFile.extension("audio/mpeg").equals(".mp3") && DownloadFile.extension("audio/x-flac").equals(".flac"),"file formats");
        try {DownloadFile.extension("text/html");throw new AssertionError("not audio");}catch(Catalog.Denied expected){checks++;}
        check(DownloadFile.complete(180000,179000) && !DownloadFile.complete(180000,30000) && !DownloadFile.complete(0,0),"reject preview");
        Downloads.Item item=new Downloads.Item(mg,"content://test/tree/folder","PQ");
        check(Downloads.Item.read(item.data()).state==Downloads.FAILED,"restart after interruption");
        item.state=Downloads.RUNNING;item.bytes=42;item.total=84;
        check(item.label().startsWith("50%") && item.busy(),"progress");
        byte[] payload={0,1,2,3,4};
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        check(DownloadFile.copy(new ByteArrayInputStream(payload),out,item,5,null,null)==5 &&
                Arrays.equals(payload,out.toByteArray()),"copied exactly");
        for(long required:new long[]{4,6,DownloadFile.MAX+1}){
            try{DownloadFile.copy(new ByteArrayInputStream(payload),null,item,required,null,null);throw new AssertionError("bad file size");}
            catch(Catalog.Denied expected){checks++;}
        }
        item.cancel=true;
        try{DownloadFile.copy(new ByteArrayInputStream(payload),null,item,5,null,null);throw new AssertionError("cancelled task");}
        catch(InterruptedIOException expected){checks++;}
        item.cancel=false;item.state=Downloads.DONE;item.hash="local-hash";item.uri="content://test/tree/folder/document/1";
        Downloads.Item restored=Downloads.Item.read(item.data());
        check(restored.state==Downloads.DONE && !restored.busy() && restored.uri.equals(item.uri) &&
                restored.hash.equals(item.hash) && restored.bytes==42 && restored.song.key().equals(mg.key()),"offline record roundtrip");
    }
    private static void offline(Song song) throws Exception {
        File temp=new File("/data/local/tmp","wanfeng-cache-test-"+UUID.randomUUID());
        if(!temp.mkdir())throw new IOException("no temporary directory");
        android.content.Context context=new android.content.ContextWrapper(null){
            @Override public File getCacheDir(){return temp;}
        };
        File art=Offline.cover(context,song.cover),lyric=Offline.lyrics(context,song);
        try{
            Offline.save(art,new byte[1024*1024+1]);
            check(!art.exists(),"optional cache size cap");
            byte[] image={3,4,5,6};
            Offline.save(art,image);
            check(Arrays.equals(image,Offline.image(context,song.cover,320,1024)),"local artwork");
            Offline.save(lyric,new JSONArray().put("[00:01.00]甲").put("[00:01.00]乙").toString().getBytes("UTF-8"));
            check(Catalog.lyrics(context,song).lines.get(0).equals("甲\n乙"),"offline lyrics");
            Offline.remove(context,song,true);
            check(!lyric.exists() && art.isFile(),"keep shared album art");
            Offline.remove(context,song,false);
            check(!art.exists(),"last copy removed");
        } finally {art.delete();lyric.delete();temp.delete();}
    }
    private static void discover() throws Exception {
        JSONObject artist=new JSONObject().put("id",8).put("name","歌手").put("picUrl","https://p1.music.126.net/art.jpg");
        JSONObject album=new JSONObject().put("id",9).put("name","专辑").put("picUrl","https://p1.music.126.net/a.jpg");
        JSONObject row=new JSONObject().put("id",55).put("name","山风").put("dt",160000)
                .put("ar",new JSONArray().put(artist)).put("al",album);
        Catalog.Page page=Catalog.tracks(new JSONArray().put(row).put(row).put(JSONObject.NULL),false);
        check(page.songs.size()==1,"online row deduplication");
        Song music=page.songs.get(0);
        check(music.artistId.equals("8") && music.albumId.equals("9") && music.duration==160000,"credits and length");
        check(Song.read(music.json(true),true).albumId.equals("9") && !music.json(false).has("artistId"),"internal fields only");
        check(Channels.credit(music,Catalog.Kind.ARTIST).cover.endsWith("/art.jpg"),"artist link");
        check(Channels.fromSongs(Arrays.asList(music,music),Catalog.Kind.ALBUM).size()==1,"unique album links");
        JSONObject mg=new JSONObject().put("songItem",new JSONObject().put("contentId","600930000009290654")
                .put("singer","甲|乙").put("singerId","8|9").put("duration",168).put("albumId","4"));
        Song second=Catalog.tracks(new JSONArray().put(mg),true).songs.get(0);
        check(second.artist.equals("甲 / 乙") && second.duration==168000 && second.artistId.equals("8"),"Migu converted fields");
        JSONObject track=new JSONObject().put("first","曲目").put("second","歌手");
        JSONObject rank=new JSONObject().put("id",55).put("tracks",new JSONArray().put(track).put(track).put(track).put(track));
        List<Catalog.Card> charts=Catalog.cards(new JSONArray().put(rank),false,Catalog.Kind.RANK);
        check(charts.get(0).preview.size()==3,"three chart previews");
        Channels.append(charts,new ArrayList<>(charts));check(charts.size()==1,"unique pages");
        for(String category:new String[]{"夜晚","学习","运动","治愈","旅行","睡前"})
            check(Arrays.asList(Channels.GENRES).contains(category),"scene "+category);
        check(Channels.GENRES.length==29 && Channels.AREAS.length==5 && Channels.MG_AREAS.length==4,"channel tabs");
    }
    public static void main(String[] args) throws Exception {
        Song ne=new Song(Song.NE,"97","风","乐队","专辑","https://p1.music.126.net/1.jpg",182641,"","");
        Song mg=new Song(Song.MG,"600907000007519272","夜","甲 / 乙","","",237111,"6005660BMLT","https://d.musicapp.migu.cn/data/lyric");
        Song local=new Song(Song.LOCAL,"content://music/49","本地","歌手","本地专辑","content://music/49",129000,"","content://music/49lrc");
        JSONObject data=Song.exportList("混合",Arrays.asList(ne,mg,local));
        check(data.getString("kind").equals("netease-desktop/playlist"),"desktop schema");
        check(data.getInt("count")==2,"only online tracks");
        check(!data.toString().contains("content://"),"no local path in transferable list");
        check(!data.toString().contains("lyric"),"no private lyric path");
        JSONArray songs=data.getJSONArray("songs");
        songs.put(ne.json(true)).put(local.json(true)).put(JSONObject.NULL).put(new JSONObject());
        songs.put(new JSONObject().put("key","migu:97").put("name","同编号不同源"));
        songs.put(new JSONObject().put("source","unknown").put("id","1"));
        songs.put(new JSONObject().put("source","netease").put("id","../bad"));
        List<Song> list=Song.importList(data);
        check(list.size()==3,"deduplication and cross-source identity");
        check(list.get(0).key().equals(ne.key()) && list.get(0).duration==ne.duration,"track order and duration");
        check(list.get(1).id.equals(mg.id) && list.get(1).copyright.equals(mg.copyright),"18-digit IDs");
        check(list.get(2).key().equals("migu:97"),"missing source and id");
        check(Song.read(local.json(true),false)==null,"refuse third-party device URIs");
        check(Song.read(local.json(true),true).lyric.equals(local.lyric),"persist LRC from trusted storage");
        data.put("version",2);
        try {Song.importList(data);throw new AssertionError("unknown version");}catch(JSONException expected){checks++;}
        data.put("version",1).put("kind","other");
        try {Song.importList(data);throw new AssertionError("wrong format");}catch(JSONException expected){checks++;}
        check(Catalog.trusted("http://p2.music.126.net/1.jpg").equals("https://p2.music.126.net/1.jpg"),"HTTPS conversion");
        check(Catalog.trusted("/data/oss/s.webp").equals("https://d.musicapp.migu.cn/data/oss/s.webp"),"Migu image");
        for(String url:new String[]{"file:///sdcard/music","content://media/0","https://localhost/a","https://p1.music.126.net.invalid/",
                "https://p1.music.126.net@localhost/","https://p1.music.126.net:8080/","https://wrong.test\\@p1.music.126.net/a"})
            check(Catalog.trusted(url).isEmpty(),"reject "+url);
        check(Catalog.read(new ByteArrayInputStream(new byte[13]),13).length==13,"boundary accepted");
        try { Catalog.read(new ByteArrayInputStream(new byte[14]),13);throw new AssertionError("large file");}
        catch(IOException expected){checks++;}
        credentials();transfers(ne,mg,local);discover();offline(ne);
        System.out.println("AndroidTest: "+checks+" checks passed");
    }
}
