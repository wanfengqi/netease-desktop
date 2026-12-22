package cn.wanfeng.music;

import android.content.*;
import android.database.Cursor;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.SystemClock;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import android.util.Base64;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.Locale;

final class DownloadFile {
    static final long MAX=512L*1024*1024;
    interface Progress { void show(long bytes,long total); }
    static final class Saved {
        final String uri,name,hash;
        final long bytes;
        Saved(Uri uri,String name,String hash,long bytes){
            this.uri=uri.toString();this.name=name;this.hash=hash;this.bytes=bytes;
        }
    }
    static String name(String value) {
        String clean=value.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]","_").replaceAll("\\.{2,}","_").trim();
        if(clean.isEmpty())return "未命名歌曲";
        return clean.substring(0,clean.offsetByCodePoints(0,Math.min(28,clean.codePointCount(0,clean.length()))));
    }
    static String extension(String mime) throws IOException {
        switch(mime) {
            case "audio/mpeg":case "audio/mp3":return ".mp3";
            case "audio/flac":case "audio/x-flac":return ".flac";
            case "audio/mp4":case "audio/mp4a-latm":case "audio/x-m4a":return ".m4a";
            case "audio/aac":case "audio/aac-adts":return ".aac";
            case "audio/wav":case "audio/x-wav":return ".wav";
            case "audio/ogg":case "application/ogg":return ".ogg";
            default:throw new Catalog.Denied("音频格式不受支持");
        }
    }
    static boolean complete(int expected,int actual) {
        return actual>0 && (expected<=0 || actual>=expected-Math.min(8000,expected/10));
    }
    private static String inspect(File file,Song song) throws Exception {
        MediaMetadataRetriever r=new MediaMetadataRetriever();
        try {
            r.setDataSource(file.getPath());
            if(!"yes".equals(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)) ||
               "yes".equals(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)))
                throw new Catalog.Denied("下载内容不是音频");
            int duration=Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
            if(!complete(song.duration,duration)) throw new Catalog.Denied("音频时长不足，未保存试听或残缺文件");
            String mime=r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE);
            if(mime==null)throw new Catalog.Denied("无法识别文件格式");
            extension(mime);
            return mime;
        } catch(RuntimeException e){throw new Catalog.Denied("音频无法解码，未保存");}
        finally {r.release();}
    }
    private static void check(Downloads.Item i) throws InterruptedIOException {
        if(i.cancel || Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
    }
    static long copy(InputStream in,OutputStream out,Downloads.Item i,long expected,MessageDigest hash,Progress progress) throws IOException {
        if(expected>MAX)throw new Catalog.Denied("单曲超过 512 MB");
        byte[] buffer=new byte[65536];
        long bytes=0,last=0;
        check(i);
        for(int n;(n=in.read(buffer))!=-1;) {
            check(i);
            bytes+=n;
            if(bytes>MAX || (expected>0 && bytes>expected))throw new Catalog.Denied("文件大小与音源不符");
            if(out!=null)out.write(buffer,0,n);
            if(hash!=null)hash.update(buffer,0,n);
            if(progress!=null && SystemClock.elapsedRealtime()-last>=450) {
                last=SystemClock.elapsedRealtime();progress.show(bytes,expected);
            }
        }
        if(bytes<=0 || (expected>0 && expected!=bytes))throw new Catalog.Denied("文件不完整，请重试");
        return bytes;
    }
    private static String digest(MessageDigest d){return Base64.encodeToString(d.digest(),Base64.NO_WRAP);}
    private static boolean matches(ContentResolver cr,Uri uri,Downloads.Item i,long bytes,String hash) throws Exception {
        if(hash.isEmpty() || bytes<=0)return false;
        MessageDigest d=MessageDigest.getInstance("SHA-256");
        try(InputStream in=cr.openInputStream(uri)) {
            if(in==null)return false;
            copy(in,null,i,bytes,d,null);
        }
        return hash.equals(digest(d));
    }
    static void delete(Context c,Downloads.Item i) throws Exception {
        ContentResolver cr=c.getContentResolver();
        Uri uri=Uri.parse(i.uri),folder=Uri.parse(i.folder);
        if(i.state!=Downloads.DONE || !DocumentsContract.isDocumentUri(c,uri) || !DocumentsContract.isTreeUri(uri) ||
           !folder.getAuthority().equals(uri.getAuthority()) ||
           !DocumentsContract.getTreeDocumentId(folder).equals(DocumentsContract.getTreeDocumentId(uri)) ||
           !matches(cr,uri,i,i.bytes,i.hash)) throw new IOException("无法确认文件来源");
        if(!DocumentsContract.deleteDocument(cr,uri)) throw new IOException("文件未删除");
    }
    static Saved download(Context c,Account account,Downloads.Item i,Progress progress) throws Exception {
        Catalog.Download info=Catalog.download(i.song,account,i.level);
        check(i);
        File temp=File.createTempFile("wanfeng-",".part",c.getCacheDir());
        try {
            MessageDigest digest=MessageDigest.getInstance("SHA-256");
            long bytes;
            HttpURLConnection conn=Catalog.open(info.url,true);
            try {
                String type=conn.getContentType();
                if(type!=null && type.toLowerCase(Locale.ROOT).matches("(text/.*|.*(html|json|xml).*)"))
                    throw new Catalog.Denied("音源未返回音频");
                long length=conn.getContentLengthLong();
                if(info.size>0 && length>0 && info.size!=length) throw new Catalog.Denied("音源返回的大小不一致");
                try(InputStream in=conn.getInputStream();OutputStream out=new FileOutputStream(temp)) {
                    bytes=copy(in,out,i,length>0?length:info.size,digest,progress);
                }
            } finally {conn.disconnect();}
            check(i);
            String hash=digest(digest),mime=inspect(temp,i.song);
            progress.show(bytes,bytes);
            Offline.cache(c,i.song);check(i);
            String title=name(i.song.artist)+" - "+name(i.song.name)+extension(mime);
            ContentResolver cr=c.getContentResolver();
            Uri tree=Uri.parse(i.folder),parent=DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
            check(i);
            Uri uri=DocumentsContract.createDocument(cr,parent,mime,title);
            if(uri==null)throw new IOException("目录不可写");
            boolean saved=false;
            try {
                try(InputStream in=new FileInputStream(temp);OutputStream out=cr.openOutputStream(uri,"w")) {
                    if(out==null)throw new IOException("写入失败");
                    copy(in,out,i,bytes,null,null);
                }
                if(!matches(cr,uri,i,bytes,hash)) throw new Catalog.Denied("保存校验失败");
                try(Cursor row=cr.query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
                    if(row!=null && row.moveToFirst() && !row.isNull(0))title=row.getString(0);
                } catch(RuntimeException unavailable){/* Some document providers omit the display name. */}
                check(i);
                saved=true;
                return new Saved(uri,title,hash,bytes);
            } finally {
                if(!saved) try {DocumentsContract.deleteDocument(cr,uri);} catch(Exception ignored){}
            }
        } finally {temp.delete();}
    }
}
