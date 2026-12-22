package cn.wanfeng.music;

import android.content.Context;
import android.util.Base64;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import org.json.*;

final class Offline {
    static File cover(Context c,String url) {
        try {
            byte[] id=MessageDigest.getInstance("SHA-256").digest(url.getBytes(StandardCharsets.UTF_8));
            return new File(c.getCacheDir(),"art-"+Base64.encodeToString(id,Base64.NO_WRAP|Base64.URL_SAFE));
        }catch(NoSuchAlgorithmException e){throw new AssertionError(e);}
    }
    static File lyrics(Context c,Song song) {
        return new File(c.getCacheDir(),"lyrics-"+song.source+"-"+song.id);
    }
    static void save(File file,byte[] data) throws IOException {
        if(data.length==0 || data.length>1024*1024)return;
        File tmp=File.createTempFile("wanfeng-",".part",file.getParentFile());
        try{
            Files.write(tmp.toPath(),data);
            Files.move(tmp.toPath(),file.toPath(),StandardCopyOption.ATOMIC_MOVE);
        } finally {tmp.delete();}
    }
    static byte[] image(Context c,String url,int width,int limit) throws IOException {
        File file=cover(c,url);
        if(file.isFile()){
            try {return Catalog.read(new FileInputStream(file),limit);}catch(IOException ignored){}
        }
        if(url.contains(".music.126.net/") && !url.contains("?"))url+="?param="+width+"y"+width;
        return Catalog.get(url,limit);
    }
    static JSONArray words(Context c,Song song) throws Exception {
        if(c!=null){
            File file=lyrics(c,song);
            if(file.isFile()){
                try{return new JSONArray(new String(Catalog.read(new FileInputStream(file),1024*1024),StandardCharsets.UTF_8));}
                catch(IOException|JSONException ignored){}
            }
        }
        return Catalog.onlineWords(song);
    }
    static void cache(Context c,Song song) {
        // The optional artwork and lyrics must never block saving a valid audio file on failure.
        try{
            File file=cover(c,song.cover);
            if(!song.cover.isEmpty() && !file.isFile())save(file,image(c,song.cover,480,1024*1024));
        }catch(IOException ignored){}
        try{
            File file=lyrics(c,song);
            if(!file.isFile()){
                JSONArray data=Catalog.onlineWords(song);
                if(!data.optString(0).isEmpty())save(file,data.toString().getBytes(StandardCharsets.UTF_8));
            }
        }catch(Exception ignored){}
    }
    static void remove(Context c,Song song,boolean sharedCover) {
        lyrics(c,song).delete();
        if(!sharedCover && !song.cover.isEmpty())cover(c,song.cover).delete();
    }
}
