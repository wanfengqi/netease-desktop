package cn.wanfeng.music;

import android.content.*;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.provider.DocumentsContract;
import java.io.*;
import java.util.*;
import org.json.*;

final class Downloads {
    static final int QUEUED=0, RUNNING=1, DONE=2, FAILED=3, CANCELLED=4;
    static final class Item {
        final Song song;
        final String folder,level;
        int state;
        String uri="",file="",hash="",error="";
        long bytes,total;
        volatile boolean cancel;
        Item(Song song,String folder,String level){this.song=song;this.folder=folder;this.level=level;}
        boolean busy(){return state==QUEUED || state==RUNNING;}
        String label() {
            switch(state) {
                case QUEUED:return "排队中";
                case RUNNING:
                    if(cancel) return "正在取消…";
                    if(bytes==0) return "正在获取下载权限…";
                    if(total>0 && bytes==total)return "正在保存歌曲、封面和歌词…";
                    return (total>0?Math.min(99,bytes*100/total)+"%  ·  ":"")+size(bytes);
                case DONE:return size(bytes);
                case CANCELLED:return "已取消";
                default:return error;
            }
        }
        JSONObject data() throws JSONException {
            return new JSONObject().put("song",song.json(true)).put("folder",folder).put("level",level)
                    .put("state",state).put("file",file).put("uri",uri).put("bytes",bytes).put("sha256",hash).put("error",error);
        }
        static Item read(JSONObject o) throws JSONException {
            Song s=Song.read(o.getJSONObject("song"),true);
            if(s==null || s.local()) throw new JSONException("错误的下载记录");
            Item i=new Item(s,o.getString("folder"),o.getString("level"));
            i.state=o.getInt("state");i.file=o.optString("file");i.uri=o.optString("uri");
            i.bytes=o.optLong("bytes");i.hash=o.optString("sha256");i.error=o.optString("error");
            if(i.busy()) {i.state=FAILED;i.error="上次下载中断，请重试";}
            return i;
        }
    }
    final LinkedHashMap<String,Item> items=new LinkedHashMap<>();
    private final Context context;
    private final Library db;
    Runnable listener;
    Downloads(Context context,Library db) {
        this.context=context;this.db=db;
        File[] partial=context.getCacheDir().listFiles((dir,name)->name.startsWith("wanfeng-") && name.endsWith(".part"));
        if(partial!=null)for(File f:partial)f.delete();
        try(Cursor c=db.getReadableDatabase().rawQuery("SELECT payload FROM downloads ORDER BY rowid",null)) {
            while(c.moveToNext()) try {
                Item i=Item.read(new JSONObject(c.getString(0)));
                items.put(i.song.key(),i);
            } catch(JSONException ignored){}
        }
    }
    static String size(long bytes){return String.format(Locale.ROOT,"%.1f MB",bytes/1048576d);}
    String folder(){return db.prefs.getString("musicFolder","");}
    String folderName(){
        if(folder().isEmpty()) return "选择下载目录";
        return DocumentsContract.getTreeDocumentId(Uri.parse(folder())).replaceFirst("^primary:","内部存储 / ").replace(':','/');
    }
    void choose(Uri uri) {
        if(!"content".equals(uri.getScheme()) || !DocumentsContract.isTreeUri(uri)) throw new IllegalArgumentException();
        int flags=Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
        context.getContentResolver().takePersistableUriPermission(uri,flags);
        db.prefs.edit().putString("musicFolder",uri.toString()).apply();
        changed();
    }
    void changed(){if(listener!=null)listener.run();}
    void persist(Item i){
        try {
            db.getWritableDatabase().execSQL("INSERT OR REPLACE INTO downloads VALUES(?,?)",
                new Object[]{i.song.key(),i.data().toString()});
        } catch(JSONException e){throw new IllegalArgumentException(e);}
    }
    int enqueue(List<Song> songs) {
        String folder=folder();
        if(folder.isEmpty())return 0;
        int added=0;
        SQLiteDatabase sql=db.getWritableDatabase();
        sql.beginTransaction();
        try {
            for(Song s:songs){
                Item old=items.get(s.key());
                if(s.local() || (old!=null && (old.busy() || old.state==DONE)))continue;
                Item i=new Item(s,folder,db.account.quality(s));
                persist(i);items.remove(s.key());items.put(s.key(),i);added++;
            }
            sql.setTransactionSuccessful();
        } finally {sql.endTransaction();}
        if(added>0) {
            try {context.startForegroundService(new Intent(context,DownloadService.class));}
            catch(IllegalStateException|SecurityException e){interrupt("无法启动后台下载，请在应用内重试");}
            changed();
        }
        return added;
    }
    Item next() {
        for(Item i:items.values()) if(i.state==QUEUED)return i;
        return null;
    }
    List<Song> completed(){
        List<Song> songs=new ArrayList<>();
        for(Item i:items.values()) if(i.state==DONE)songs.add(i.song);
        return songs;
    }
    String offline(Song s) {
        Item i=items.get(s.key());
        return i!=null && i.state==DONE && i.uri.startsWith("content://")?i.uri:"";
    }
    void missing(Song s,String uri) {
        Item i=items.get(s.key());
        if(i!=null && i.state==DONE && i.uri.equals(uri)){
            i.state=FAILED;i.error="文件不可用，请检查目录权限或重新下载";persist(i);changed();
        }
    }
    void interrupt(String reason) {
        for(Item i:items.values()) if(i.busy()) {
            i.cancel=true;i.state=FAILED;i.error=reason;persist(i);
        }
        changed();
    }
    void cancel(Item i) {cancel(Collections.singletonList(i));}
    void cancelAll() {cancel(items.values());}
    private void cancel(Collection<Item> targets) {
        for(Item i:targets)if(i.busy()){
            i.cancel=true;
            if(i.state==QUEUED) {i.state=CANCELLED;persist(i);}
        }
        changed();
    }
    void clearStopped() {
        SQLiteDatabase sql=db.getWritableDatabase();
        sql.beginTransaction();
        try{
            for(Item i:items.values())if(i.state==FAILED || i.state==CANCELLED)
                sql.delete("downloads","k=?",new String[]{i.song.key()});
            sql.setTransactionSuccessful();
        } finally {sql.endTransaction();}
        items.values().removeIf(i->i.state==FAILED || i.state==CANCELLED);
        changed();
    }
    void remove(Item i) {
        if(i.busy() || items.get(i.song.key())!=i)return;
        db.getWritableDatabase().delete("downloads","k=?",new String[]{i.song.key()});
        items.remove(i.song.key());
        if(i.state==DONE)Offline.remove(context,i.song,items.values().stream().anyMatch(other->
                other.state==DONE && other.song.cover.equals(i.song.cover)));
        changed();
    }
}
