package cn.wanfeng.music;

import android.app.*;
import android.content.Intent;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.*;
import android.os.Build;

final class NowPlaying {
    static final String PREV="prev", TOGGLE="toggle", NEXT="next", CLOSE="close";
    private static final String CHANNEL="player";
    private final PlayerService service;
    private final MediaSession session;
    private final PendingIntent open;
    private final NotificationManager manager;
    private final Bitmap fox;
    private boolean visible;

    NowPlaying(PlayerService player) {
        service=player;
        manager=player.getSystemService(NotificationManager.class);
        NotificationChannel channel=new NotificationChannel(CHANNEL,"音乐播放",NotificationManager.IMPORTANCE_LOW);
        channel.setShowBadge(false);
        manager.createNotificationChannel(channel);
        open=PendingIntent.getActivity(player,0,new Intent(player,MainActivity.class)
                .setAction("cn.wanfeng.music.PLAYER").addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP),PendingIntent.FLAG_IMMUTABLE);
        fox=android.graphics.BitmapFactory.decodeResource(player.getResources(),R.drawable.fox);
        session=new MediaSession(player,"晚风音乐");
        session.setSessionActivity(open);
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() {player.play();}
            @Override public void onPause() {player.pause();}
            @Override public void onStop() {player.stop();}
            @Override public void onSkipToPrevious() {player.skip(-1);}
            @Override public void onSkipToNext() {player.skip(1);}
            @Override public void onSeekTo(long pos) {player.seek((int)pos);}
        });
    }

    private Notification.Action action(int icon,String title,String command) {
        Intent intent=new Intent(service,PlayerService.class).setAction(command);
        PendingIntent click=PendingIntent.getService(service,0,intent,PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(service,icon),title,click).build();
    }

    void show() {
        Song s=service.current();
        if (s==null) return;
        boolean active=service.active();
        session.setActive(true);
        Bitmap art=service.art==null?fox:service.art;
        session.setMetadata(new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE,s.name)
                .putString(MediaMetadata.METADATA_KEY_ARTIST,s.artist)
                .putString(MediaMetadata.METADATA_KEY_ALBUM,s.album)
                .putLong(MediaMetadata.METADATA_KEY_DURATION,service.duration())
                .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART,art).build());
        int state=service.loading?PlaybackState.STATE_BUFFERING:active?PlaybackState.STATE_PLAYING:PlaybackState.STATE_PAUSED;
        session.setPlaybackState(new PlaybackState.Builder()
            .setActions(PlaybackState.ACTION_PLAY_PAUSE|PlaybackState.ACTION_PLAY|PlaybackState.ACTION_PAUSE|
                PlaybackState.ACTION_SKIP_TO_PREVIOUS|PlaybackState.ACTION_SKIP_TO_NEXT|PlaybackState.ACTION_SEEK_TO|PlaybackState.ACTION_STOP)
            .setState(state,service.position(),state==PlaybackState.STATE_PLAYING?1f:0f).build());
        Notification.Builder b=new Notification.Builder(service,CHANNEL)
                .setSmallIcon(R.drawable.note).setLargeIcon(art).setContentTitle(s.name)
                .setContentText(s.artist).setSubText(service.trial?"试听":service.offline?"已下载":s.label())
                .setContentIntent(open).setShowWhen(false).setOnlyAlertOnce(true).setOngoing(active)
                .setVisibility(Notification.VISIBILITY_PUBLIC).setCategory(Notification.CATEGORY_TRANSPORT)
                .addAction(action(R.drawable.ic_prev,"上一首",PREV))
                .addAction(action(active?R.drawable.ic_pause:R.drawable.ic_play,active?"暂停":"播放",TOGGLE))
                .addAction(action(R.drawable.ic_next,"下一首",NEXT))
                .addAction(action(R.drawable.ic_close,"停止",CLOSE))
                .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()).setShowActionsInCompactView(0,1,2));
        if (Build.VERSION.SDK_INT>=31) b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        if (active) {
            if (!visible) service.startForegroundService(new Intent(service,PlayerService.class));
            service.startForeground(27,b.build());
            visible=true;
        } else if (visible) {
            manager.notify(27,b.build());
            service.stopForeground(Service.STOP_FOREGROUND_DETACH);
            visible=false;
        }
    }
    void hide() {
        session.setActive(false);
        service.stopForeground(Service.STOP_FOREGROUND_REMOVE);
        manager.cancel(27);
        visible=false;
    }
    void release() {hide();session.release();}
}
