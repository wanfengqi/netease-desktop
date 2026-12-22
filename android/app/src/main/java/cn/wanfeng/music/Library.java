package cn.wanfeng.music;

import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;
import org.json.*;
import java.util.*;

final class Library extends SQLiteOpenHelper {
    static final String LIKES="likes", LOCAL="local", RECENT="recent", QUEUE="queue";
    private static Library instance;
    static synchronized Library get(Context context) {
        if (instance==null) instance=new Library(context.getApplicationContext());
        return instance;
    }
    final SharedPreferences prefs;
    final Account account;
    final Downloads downloads;
    private Library(Context context) {
        super(context,"wanfeng.db",null,2);
        prefs=context.getSharedPreferences("music",Context.MODE_PRIVATE);
        account=new Account(context);
        setWriteAheadLoggingEnabled(true);
        downloads=new Downloads(context,this);
    }
    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE lists (id TEXT PRIMARY KEY,name TEXT NOT NULL)");
        db.execSQL("CREATE TABLE songs (list TEXT,k TEXT,payload TEXT, UNIQUE(list,k))");
        db.execSQL("CREATE INDEX by_list ON songs(list)");
        createDownloads(db);
    }
    private void createDownloads(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE downloads (k TEXT PRIMARY KEY,payload TEXT NOT NULL)");
    }
    @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int version) {
        if(oldVersion<2) createDownloads(db);
    }

    Map<String,String> lists() {
        Map<String,String> out=new LinkedHashMap<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT id,name FROM lists ORDER BY rowid DESC",null)) {
            while(c.moveToNext()) out.put(c.getString(0),c.getString(1));
        }
        return out;
    }
    String create(String title,List<Song> songs) {
        String id=UUID.randomUUID().toString();
        SQLiteDatabase db=getWritableDatabase();
        db.beginTransaction();
        try {
            db.execSQL("INSERT INTO lists VALUES(?,?)",new Object[]{id,title});
            insert(db,id,songs);
            db.setTransactionSuccessful();
        } finally {db.endTransaction();}
        return id;
    }
    void rename(String id,String name) {
        getWritableDatabase().execSQL("UPDATE lists SET name=? WHERE id=?",new Object[]{name,id});
    }
    void delete(String id) {
        SQLiteDatabase db=getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete("lists","id=?",new String[]{id});
            db.delete("songs","list=?",new String[]{id});
            db.setTransactionSuccessful();
        } finally {db.endTransaction();}
    }
    List<Song> songs(String list) {
        List<Song> out=new ArrayList<>();
        String order=RECENT.equals(list)||LIKES.equals(list)?"DESC":"ASC";
        try(Cursor c=getReadableDatabase().rawQuery("SELECT payload FROM songs WHERE list=? ORDER BY rowid "+order,new String[]{list})) {
            while(c.moveToNext()) {
                try {
                    Song s=Song.read(new JSONObject(c.getString(0)),true);
                    if (s!=null) out.add(s);
                } catch (JSONException ignored) {}
            }
        }
        return out;
    }
    int count(String id) {
        return (int)android.database.DatabaseUtils.longForQuery(getReadableDatabase(),
            "SELECT COUNT(*) FROM songs WHERE list=?",new String[]{id});
    }
    boolean has(String list,Song s) {
        return android.database.DatabaseUtils.longForQuery(getReadableDatabase(),
            "SELECT COUNT(*) FROM songs WHERE list=? AND k=?",new String[]{list,s.key()})!=0;
    }
    void remove(String list,Song song) {
        getWritableDatabase().delete("songs","list=? AND k=?",new String[]{list,song.key()});
    }
    private void insert(SQLiteDatabase db,String list,List<Song> songs) {
        try(SQLiteStatement stmt=db.compileStatement("INSERT OR REPLACE INTO songs VALUES(?,?,?)")) {
            stmt.bindString(1,list);
            for (Song s:songs) {
                stmt.bindString(2,s.key());
                stmt.bindString(3,s.json(true).toString());
                stmt.executeInsert();
            }
        } catch (JSONException e) {throw new IllegalArgumentException(e);}
    }
    void save(String list,List<Song> songs,boolean replace) {
        SQLiteDatabase db=getWritableDatabase();
        db.beginTransaction();
        try {
            if (replace) db.delete("songs","list=?",new String[]{list});
            insert(db,list,songs);
            if (RECENT.equals(list)) db.execSQL("DELETE FROM songs WHERE list='recent' AND rowid NOT IN (SELECT rowid FROM songs WHERE list='recent' ORDER BY rowid DESC LIMIT 300)");
            db.setTransactionSuccessful();
        } finally {db.endTransaction();}
    }
    void add(String list,Song song) {save(list,Collections.singletonList(song),false);}
}
