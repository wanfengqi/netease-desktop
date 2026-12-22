package cn.wanfeng.music;

import android.content.Context;
import android.graphics.*;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.*;
import android.util.LruCache;
import android.widget.ImageView;
import java.lang.ref.WeakReference;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

final class Art {
    private static final ExecutorService pool=Executors.newFixedThreadPool(4);
    private static final Handler ui=new Handler(Looper.getMainLooper());
    private static final LruCache<String,Bitmap> cache=new LruCache<String,Bitmap>(14*1024*1024) {
        protected int sizeOf(String key,Bitmap bitmap) {return bitmap.getByteCount();}
    };
    private static final Map<String,List<Consumer<Bitmap>>> pending=new HashMap<>();
    private static final Set<String> noPicture=Collections.newSetFromMap(new android.util.ArrayMap<>());

    static void bind(ImageView image,String url,boolean large) {
        image.setTag(url);
        boolean fox=url.isEmpty()||url.startsWith("content://");
        image.setScaleType(fox?ImageView.ScaleType.CENTER_CROP:ImageView.ScaleType.CENTER_INSIDE);
        image.setImageResource(fox?R.drawable.fox:R.drawable.note);
        if(fox) image.clearColorFilter();else image.setColorFilter(0x77ffffff);
        WeakReference<ImageView> ref=new WeakReference<>(image);
        load(image.getContext().getApplicationContext(),url,large,b->{
            ImageView v=ref.get();
            if (v!=null && b!=null && url.equals(v.getTag())) {
                v.clearColorFilter();v.setScaleType(ImageView.ScaleType.CENTER_CROP);v.setImageBitmap(b);
            }
        });
    }

    static void load(Context context,String url,boolean large,Consumer<Bitmap> callback) {
        if (url.isEmpty() || noPicture.contains(url)) { callback.accept(null); return; }
        String key=(large?"L":"S")+url;
        Bitmap bitmap=cache.get(key);
        if (bitmap!=null) {callback.accept(bitmap);return;}
        if (pending.containsKey(key)) { pending.get(key).add(callback); return; }
        List<Consumer<Bitmap>> waiting=new ArrayList<>();
        waiting.add(callback);
        pending.put(key,waiting);
        pool.execute(()->{
            Bitmap result=decode(context,url,large?800:320);
            ui.post(()->{
                if (result!=null) cache.put(key,result);
                else if (url.startsWith("content://")) noPicture.add(url);
                pending.remove(key);
                for(Consumer<Bitmap> c:waiting) c.accept(result);
            });
        });
    }

    private static Bitmap decode(Context context,String url,int width) {
        try {
            byte[] bytes;
            if (url.startsWith("content://")) {
                MediaMetadataRetriever r=new MediaMetadataRetriever();
                try {r.setDataSource(context,Uri.parse(url)); bytes=r.getEmbeddedPicture();}
                finally {r.release();}
                if (bytes==null) return null;
            } else {
                bytes=Offline.image(context,url,width,8*1024*1024);
            }
            BitmapFactory.Options opt=new BitmapFactory.Options();
            opt.inJustDecodeBounds=true;
            BitmapFactory.decodeByteArray(bytes,0,bytes.length,opt);
            int size=Math.max(opt.outHeight,opt.outWidth);
            if (size<=0 || size>32768) return null;
            opt.inJustDecodeBounds=false;
            opt.inSampleSize=1;
            while (size/opt.inSampleSize>width*1.45) opt.inSampleSize*=2;
            return BitmapFactory.decodeByteArray(bytes,0,bytes.length,opt);
        } catch (Exception e) {return null;}
    }
}
