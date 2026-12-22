package cn.wanfeng.music;

import android.app.Service;
import android.content.*;
import android.graphics.Bitmap;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.widget.Toast;
import java.util.*;
import java.util.concurrent.*;

public final class PlayerService extends Service {
    final class LocalBinder extends Binder { PlayerService get(){return PlayerService.this;} }
    private final LocalBinder binder=new LocalBinder();
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService network=Executors.newFixedThreadPool(3);
    private final ExecutorService writes=Executors.newSingleThreadExecutor();
    private final AudioAttributes attributes=new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
    private AudioManager audio;
    private AudioFocusRequest focus;
    private MediaPlayer media;
    private Library db;
    private NowPlaying controls;
    private FloatingLyrics floating;
    private boolean playing,ready,resume;
    private volatile int token;
    private int saved;
    final List<Song> queue=new ArrayList<>();
    int index,mode,lyricShift;
    boolean foregroundUi;
    long stopAt;
    boolean loading,trial,offline;
    String failure="";
    Bitmap art;
    Lyrics lyrics;
    Runnable listener;

    @Override public IBinder onBind(Intent intent) {return binder;}
    @Override public void onCreate() {
        super.onCreate();
        db=Library.get(this);
        queue.addAll(db.songs(Library.QUEUE));
        index=Math.min(Math.max(0,queue.size()-1),db.prefs.getInt("index",0));
        saved=db.prefs.getInt("position",0);
        mode=db.prefs.getInt("mode",0);
        readShift();
        audio=getSystemService(AudioManager.class);
        focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(attributes).setOnAudioFocusChangeListener(this::focusChanged).build();
        controls=new NowPlaying(this);
        floating=new FloatingLyrics(this);
        IntentFilter filter=new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
        if (Build.VERSION.SDK_INT>=33) registerReceiver(noisy,filter,RECEIVER_NOT_EXPORTED);
        else registerReceiver(noisy,filter);
    }
    @Override public int onStartCommand(Intent intent,int flags,int id) {
        String cmd=intent==null?null:intent.getAction();
        if (NowPlaying.PREV.equals(cmd)) skip(-1);
        if (NowPlaying.NEXT.equals(cmd)) skip(1);
        if (NowPlaying.TOGGLE.equals(cmd)) toggle();
        if (NowPlaying.CLOSE.equals(cmd)) stop();
        return START_NOT_STICKY;
    }

    private final BroadcastReceiver noisy=new BroadcastReceiver() {
        @Override public void onReceive(Context c,Intent i) {if(active()) pause();}
    };
    private void focusChanged(int change) {
        if (change==AudioManager.AUDIOFOCUS_LOSS) pause();
        if (change==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT && playing) {
            resume=true;
            media.pause(); playing=false;
            savePosition(); update();
        }
        if (change==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK && ready) media.setVolume(.2f,.2f);
        if (change==AudioManager.AUDIOFOCUS_GAIN) {
            if (ready) media.setVolume(1f,1f);
            if (resume) play();
        }
    }

    Song current() {return queue.isEmpty()?null:queue.get(index);}
    boolean active() {return playing||loading;}
    int duration() {return ready?Math.max(0,media.getDuration()):current()==null?0:current().duration;}
    int position() {return ready?Math.max(0,media.getCurrentPosition()):saved;}
    void savePosition() {
        saved=position();
        db.prefs.edit().putInt("index",index).putInt("position",saved).apply();
    }
    private final Runnable checkpoint=new Runnable() {
        @Override public void run() {
            if (!playing) return;
            savePosition();
            main.postDelayed(this,10000);
        }
    };
    private void saveQueue() {
        List<Song> copy=new ArrayList<>(queue);
        writes.execute(()->db.save(Library.QUEUE,copy,true));
        savePosition();
    }

    void startList(List<Song> list,int at) {
        if (list.isEmpty()) return;
        if (queue!=list) {
            queue.clear(); queue.addAll(list);
        }
        index=at;
        load(0);
        saveQueue();
    }
    void playNext(Song song) {
        if (queue.isEmpty()) {startList(Collections.singletonList(song),0);return;}
        if (current().key().equals(song.key())) {message("这首歌正在播放列表中");return;}
        for(int i=0;i<queue.size();i++) if(queue.get(i).key().equals(song.key())) {
            queue.remove(i);
            if(i<index) index--;
            break;
        }
        queue.add(index+1,song);
        saveQueue(); changed(); message("已加入下一首");
    }
    void remove(int at) {
        if (queue.size()==1) {clear();return;}
        queue.remove(at);
        if (at==index) {
            if(index==queue.size()) index=0;
            if (active()) load(0);
            else {resetTrack(); saved=0; controls.hide();}
        } else if(at<index) index--;
        saveQueue(); changed();
    }
    void clear() {
        stop();
        queue.clear(); index=0; saved=0; art=null; lyrics=null; failure=""; trial=false;
        saveQueue(); changed();
    }
    void cycle() {
        mode=(mode+1)%3;
        db.prefs.edit().putInt("mode",mode).apply();
        message(modeName()); changed();
    }
    String modeName() {return new String[]{"列表循环","随机播放","单曲循环"}[mode];}
    void skip(int direction) {
        if (queue.isEmpty()) return;
        int n=queue.size();
        if (mode==1 && n>1) direction=ThreadLocalRandom.current().nextInt(1,n);
        index=(index+n+direction)%n;
        load(0);
    }
    void toggle() {if(active()) pause();else play();}
    void play() {
        if(current()==null || active()) return;
        if(!ready) {load(saved);return;}
        begin();
    }
    void pause() {
        resume=false;
        if (playing) {media.pause(); playing=false;}
        if (loading) {token++; releasePlayer();}
        if (ready) media.setVolume(1f,1f);
        audio.abandonAudioFocusRequest(focus);
        savePosition(); update();
    }
    void seek(int ms) {
        if (current()==null) return;
        saved=Math.max(0,Math.min(ms,duration()));
        if(ready) media.seekTo(saved,MediaPlayer.SEEK_CLOSEST);
        db.prefs.edit().putInt("position",saved).apply();
        if (ready) controls.show();
        changed();
    }

    private void releasePlayer() {
        main.removeCallbacks(checkpoint);
        if (media!=null) {media.release(); media=null;}
        ready=playing=loading=resume=false;
    }
    private void resetTrack() {
        token++; releasePlayer();
        art=null; lyrics=null; trial=offline=false; failure="";readShift();
    }
    private void load(int from) {
        resetTrack();
        saved=from; loading=true;
        Song s=current();
        int request=token;
        savePosition();
        update();
        Art.load(this,s.cover,false,bitmap->{
            if (request!=token) return;
            art=bitmap;
            if(active()) controls.show();
        });
        String file=db.downloads.offline(s);
        offline=!file.isEmpty();
        if (s.local() || offline) prepare(s,null,file);
        else network.execute(()->{
            if(request!=token) return;
            try {
                Catalog.Stream stream=Catalog.audio(s,db.account);
                main.post(()->{if(request==token) prepare(s,stream,"");});
            } catch (Exception e) {
                main.post(()->{if(request==token) fail(e instanceof java.net.UnknownHostException||
                        e instanceof java.net.SocketTimeoutException?"网络连接失败，请稍后重试":"音源暂未提供播放地址，可切换来源搜索");});
            }
        });
        network.execute(()->{
            if(request!=token) return;
            Lyrics result;
            try {result=Catalog.lyrics(this,s);} catch(Exception e){result=new Lyrics("","");}
            Lyrics lines=result;
            main.post(()->{if(request==token) {lyrics=lines;changed();}});
        });
    }
    private void mediaError(Song s,String file) {
        if(!file.isEmpty()){
            db.downloads.missing(s,file);
            message("下载文件不可用，尝试在线播放");
            load(saved);
        } else fail(s.local()?"本地文件不可用，请重新选择文件":"当前音频暂时无法播放，请重试或换源");
    }
    private void prepare(Song s,Catalog.Stream stream,String file) {
        MediaPlayer m=new MediaPlayer();
        media=m;
        try {
            m.setAudioAttributes(attributes);
            m.setWakeMode(this,PowerManager.PARTIAL_WAKE_LOCK);
            m.setOnPreparedListener(mp->{
                if (mp!=media) return;
                ready=true;
                int length=duration();
                trial=!s.local() && !offline && (trial || (s.duration>0 && length>0 && length<=65000 && s.duration-length>8000));
                if (saved>0 && saved<length-500) mp.seekTo(saved,MediaPlayer.SEEK_CLOSEST);
                saved=0;
                if (trial) message("当前音源仅提供试听");
                begin();
                if (playing) writes.execute(()->db.add(Library.RECENT,s));
            });
            m.setOnSeekCompleteListener(mp->{if(mp==media && ready) {savePosition();controls.show();changed();}});
            m.setOnCompletionListener(mp->{
                if (mp!=media) return;
                if ((mode==2 || queue.size()==1) && !trial) {
                    mp.seekTo(0); mp.start(); update();
                } else if(queue.size()==1) {pause();seek(0);}
                else skip(1);
            });
            m.setOnErrorListener((mp,what,extra)->{
                if (mp==media) mediaError(s,file);
                return true;
            });
            if (s.local() || !file.isEmpty()) m.setDataSource(this,Uri.parse(s.local()?s.id:file));
            else {
                trial=stream.trial;
                Map<String,String> headers=new HashMap<>();
                headers.put("User-Agent",Catalog.AGENT);
                headers.put("Referer",s.source.equals(Song.MG)?"https://y.migu.cn/":"https://music.163.com/");
                m.setDataSource(this,Uri.parse(stream.url),headers);
            }
            m.prepareAsync();
        } catch (Exception e) {mediaError(s,file);}
    }
    private void begin() {
        loading=true;
        update();
        if (audio.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            fail("暂时无法获得音频焦点"); return;
        }
        resume=false;
        media.setVolume(1f,1f);
        media.start();
        loading=false; playing=true;
        main.removeCallbacks(checkpoint);
        main.postDelayed(checkpoint,10000);
        update();
    }
    private void fail(String text) {
        releasePlayer(); failure=text;
        audio.abandonAudioFocusRequest(focus);
        update(); message(text);
    }
    void message(String value) {Toast.makeText(this,value,Toast.LENGTH_SHORT).show();}
    void changed() {if(listener!=null) listener.run();}
    private void update() {
        if (current()!=null) controls.show();
        floating.refresh();
        changed();
    }
    private void readShift() {
        lyricShift=current()==null?0:db.prefs.getInt("lrc."+current().key(),0);
    }
    void adjustLyrics(int shift) {
        if(current()==null) return;
        lyricShift=Math.max(-10000,Math.min(10000,shift));
        db.prefs.edit().putInt("lrc."+current().key(),lyricShift).apply();
        changed();
    }
    void uiVisible(boolean value) {foregroundUi=value;floating.refresh();}
    boolean overlayEnabled() {return db.prefs.getBoolean("overlay",false) && android.provider.Settings.canDrawOverlays(this);}
    void overlay(boolean enabled) {
        db.prefs.edit().putBoolean("overlay",enabled).apply();
        floating.refresh(); changed();
    }
    private final Runnable bedtime=()->{stopAt=0;pause();message("定时已到，播放已暂停");};
    void sleep(int minutes) {
        main.removeCallbacks(bedtime);
        stopAt=minutes==0?0:SystemClock.elapsedRealtime()+minutes*60000L;
        if (minutes>0) main.postDelayed(bedtime,minutes*60000L);
        changed();
    }
    void stop() {
        savePosition();
        token++; releasePlayer();
        audio.abandonAudioFocusRequest(focus);
        controls.hide(); floating.hide(); sleep(0); stopSelf();
    }
    @Override public void onDestroy() {
        savePosition(); token++; releasePlayer();
        audio.abandonAudioFocusRequest(focus);
        unregisterReceiver(noisy); controls.release(); floating.hide();
        main.removeCallbacksAndMessages(null);
        network.shutdownNow(); writes.shutdown();
        super.onDestroy();
    }
}
