package cn.wanfeng.music;

import android.content.*;
import android.database.Cursor;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.provider.OpenableColumns;
import java.util.*;

final class LocalFiles {
    final Map<String,Song> tracks=new LinkedHashMap<>();
    int skipped;
    private final Context context;
    private final ContentResolver resolver;
    LocalFiles(Context context) {
        this.context=context;
        resolver=context.getContentResolver();
    }

    void read(Uri uri,boolean tree) {
        if (!ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())) { skipped++; return; }
        try {
            resolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if (tree) {
                scan(uri);
            } else {
                String title=uri.getLastPathSegment();
                try(Cursor c=resolver.query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)) {
                    if (c!=null && c.moveToFirst()) title=c.getString(0);
                }
                add(uri,title==null?"本地歌曲":title,null);
            }
        } catch (RuntimeException e) { skipped++; }
    }

    private void scan(Uri tree) {
        Set<String> visited=new HashSet<>();
        Deque<String> todo=new ArrayDeque<>();
        todo.add(DocumentsContract.getTreeDocumentId(tree));
        while (!todo.isEmpty()) {
            String dir=todo.removeFirst();
            if (!visited.add(dir)) continue;
            Map<String,Uri> songs=new LinkedHashMap<>(),lyrics=new HashMap<>();
            Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,dir);
            try(Cursor c=resolver.query(children,new String[]{Document.COLUMN_DOCUMENT_ID,
                    Document.COLUMN_MIME_TYPE,Document.COLUMN_DISPLAY_NAME},null,null,null)) {
                if (c==null) {skipped++; continue;}
                while(c.moveToNext()) {
                    String id=c.getString(0),type=c.getString(1),name=c.getString(2);
                    if (name==null || id==null || name.startsWith(".")) continue;
                    if (Document.MIME_TYPE_DIR.equals(type)) { todo.add(id); continue; }
                    Uri file=DocumentsContract.buildDocumentUriUsingTree(tree,id);
                    if (name.toLowerCase(Locale.ROOT).endsWith(".lrc")) lyrics.put(stem(name),file);
                    else if ((type!=null && type.startsWith("audio/")) ||
                            name.matches("(?i).+\\.(mp3|wav|ogg|flac|m4a|aac|opus)")) songs.put(name,file);
                }
            } catch (RuntimeException e) { skipped++; }
            for (Map.Entry<String,Uri> entry:songs.entrySet())
                add(entry.getValue(),entry.getKey(),lyrics.get(stem(entry.getKey())));
        }
    }
    private static String stem(String name) {
        int dot=name.lastIndexOf('.');
        return dot>0?name.substring(0,dot):name;
    }
    private static String field(MediaMetadataRetriever r,int key,String fallback) {
        String value=r.extractMetadata(key);
        return value==null || value.trim().isEmpty()?fallback:value.trim();
    }
    private void add(Uri uri,String name,Uri lrc) {
        MediaMetadataRetriever r=new MediaMetadataRetriever();
        try {
            r.setDataSource(context,uri);
            int duration=Integer.parseInt(field(r,MediaMetadataRetriever.METADATA_KEY_DURATION,"0"));
            if (duration<=0 || !"yes".equals(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO))) {
                skipped++; return;
            }
            Song song=new Song(Song.LOCAL,uri.toString(),
                    field(r,MediaMetadataRetriever.METADATA_KEY_TITLE,stem(name)),
                    field(r,MediaMetadataRetriever.METADATA_KEY_ARTIST,"本地音乐"),
                    field(r,MediaMetadataRetriever.METADATA_KEY_ALBUM,""),uri.toString(),
                    duration,"",lrc==null?"":lrc.toString());
            tracks.put(song.key(),song);
        } catch (RuntimeException e) {skipped++;}
        finally {try {r.release();} catch (Exception ignored) {}}
    }
}
