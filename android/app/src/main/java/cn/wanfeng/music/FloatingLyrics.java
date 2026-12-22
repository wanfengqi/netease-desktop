package cn.wanfeng.music;

import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

final class FloatingLyrics {
    private final PlayerService service;
    private final WindowManager windows;
    private final float scale;
    private LinearLayout bar;
    private TextView line;
    private final Runnable tick=new Runnable() {
        @Override public void run() {
            if (bar==null) return;
            if (!Settings.canDrawOverlays(service)) {hide();return;}
            Song s=service.current();
            if (s==null) {hide();return;}
            Lyrics l=service.lyrics;
            int index=l==null?-1:l.at(service.position()+service.lyricShift);
            String words=index<0?s.name+"  ·  "+s.artist:l.lines.get(index);
            if (!words.contentEquals(line.getText())) line.setText(words);
            bar.postDelayed(this,250);
        }
    };

    FloatingLyrics(PlayerService service) {
        this.service=service;
        windows=service.getSystemService(WindowManager.class);
        scale=service.getResources().getDisplayMetrics().density;
    }
    void refresh() {
        if (service.foregroundUi || !service.active() || !service.overlayEnabled()) {hide();return;}
        if (bar!=null) return;
        WindowManager.LayoutParams p=new WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);
        p.gravity=Gravity.TOP|Gravity.CENTER_HORIZONTAL;
        p.y=Library.get(service).prefs.getInt("lyricY",(int)(100*scale));
        bar=new LinearLayout(service);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        int pad=(int)(12*scale);
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(0xd921222a); bg.setCornerRadius(16*scale);
        bar.setBackground(bg);
        line=new TextView(service); line.setTextColor(0xffffb4ac); line.setTextSize(17);
        line.setGravity(Gravity.CENTER); line.setPadding(pad,pad,pad,pad); line.setMaxLines(4);
        bar.addView(line,new LinearLayout.LayoutParams(0,-2,1));
        TextView close=new TextView(service); close.setText("×"); close.setTextSize(23); close.setTextColor(0xffeeeeee);
        close.setContentDescription("关闭桌面歌词"); close.setGravity(Gravity.CENTER);
        bar.addView(close,pad*4,pad*4);
        close.setOnClickListener(v->service.overlay(false));
        line.setOnTouchListener(new View.OnTouchListener() {
            private int from;
            @Override public boolean onTouch(View view,MotionEvent event) {
                if (event.getAction()==MotionEvent.ACTION_DOWN) from=p.y-(int)event.getRawY();
                if (event.getAction()==MotionEvent.ACTION_MOVE) {
                    p.y=Math.max(0,Math.min(from+(int)event.getRawY(),service.getResources().getDisplayMetrics().heightPixels-bar.getHeight()));
                    if (bar.isAttachedToWindow()) windows.updateViewLayout(bar,p);
                }
                if (event.getAction()==MotionEvent.ACTION_UP) Library.get(service).prefs.edit().putInt("lyricY",p.y).apply();
                return true;
            }
        });
        try {windows.addView(bar,p);tick.run();}
        catch (RuntimeException ex) {bar=null;service.overlay(false);service.message("请在系统设置中允许显示悬浮窗");}
    }
    void hide() {
        if (bar==null) return;
        bar.removeCallbacks(tick);
        if (bar.isAttachedToWindow()) windows.removeView(bar);
        bar=null;
    }
}
