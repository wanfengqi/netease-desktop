package cn.wanfeng.music;

import android.app.*;
import android.content.*;
import android.os.*;
import java.io.*;
import java.util.concurrent.*;

public final class DownloadService extends Service {
    static final String OPEN="cn.wanfeng.music.DOWNLOADS";
    private static final String CHANNEL="downloads";
    private static final int NOTIFICATION=28;
    private Library db;
    private Downloads jobs;
    private Downloads.Item running;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private NotificationManager manager;
    private PendingIntent open;
    private int last;
    @Override public IBinder onBind(Intent i){return null;}
    @Override public void onCreate(){
        super.onCreate();
        db=Library.get(this);jobs=db.downloads;
        manager=getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL,"歌曲下载",NotificationManager.IMPORTANCE_LOW));
        open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class).setAction(OPEN)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP),PendingIntent.FLAG_IMMUTABLE);
    }
    private Notification notification(Downloads.Item i){
        Notification.Builder b=new Notification.Builder(this,CHANNEL)
            .setSmallIcon(R.drawable.note).setContentTitle(i==null?"正在准备下载":i.song.name)
            .setContentText(i==null?"晚风音乐":i.label()).setContentIntent(open)
            .setOnlyAlertOnce(true).setShowWhen(false).setOngoing(true).setCategory(Notification.CATEGORY_PROGRESS);
        if(i!=null)b.setProgress(100,i.total>0?(int)(100*i.bytes/i.total):0,i.total<=0);
        return b.build();
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        last=startId;
        if(running==null) {
            startForeground(NOTIFICATION,notification(null));
            next();
        }
        return START_NOT_STICKY;
    }
    private void next(){
        running=jobs.next();
        Downloads.Item i=running;
        if(i==null) {
            stopForeground(STOP_FOREGROUND_REMOVE);stopSelfResult(last);return;
        }
        i.state=Downloads.RUNNING;jobs.persist(i);publish(i);
        worker.execute(()->{
            try {
                DownloadFile.Saved saved=DownloadFile.download(this,db.account,i,(bytes,total)->main.post(()->{
                    if(running!=i)return;
                    i.bytes=bytes;i.total=total;publish(i);
                }));
                main.post(()->finish(i,saved,""));
            } catch(Exception e){
                String reason=e instanceof Catalog.Denied?e.getMessage():
                    e instanceof SecurityException||e instanceof FileNotFoundException?"目录无法访问，请重新选择":
                    e instanceof java.net.UnknownHostException||e instanceof java.net.SocketTimeoutException?"网络不可用或连接超时":
                    "下载失败，请检查网络和可用空间";
                main.post(()->finish(i,null,reason));
            }
        });
    }
    private void publish(Downloads.Item i){
        jobs.changed();manager.notify(NOTIFICATION,notification(i));
    }
    private void finish(Downloads.Item i,DownloadFile.Saved saved,String error){
        if(running!=i)return;
        if(saved!=null) {
            i.state=Downloads.DONE;i.uri=saved.uri;i.file=saved.name;i.hash=saved.hash;i.bytes=saved.bytes;
        } else {
            i.state=i.cancel?Downloads.CANCELLED:Downloads.FAILED;
            i.error=error;i.bytes=0;
        }
        jobs.persist(i);jobs.changed();next();
    }
    @Override public void onTimeout(int startId,int type){
        jobs.interrupt("后台下载已超时，请重试");running=null;stopSelf();
    }
    @Override public void onDestroy(){
        if(running!=null) jobs.interrupt("下载已中断，请重试");
        running=null;worker.shutdownNow();main.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
