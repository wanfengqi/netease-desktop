package cn.wanfeng.music;

import android.animation.ObjectAnimator;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import java.util.*;
import static cn.wanfeng.music.R.drawable.*;

final class PlayerPanel extends Ui {
    private LinearLayout mini,page;
    private ImageView thumb,toggle,art,heart,mode,play,lyricButton,download,comments;
    private TextView smallName,artist,name,by,source,elapsed,total,caption;
    private ProgressBar progress;
    private SeekBar seek;
    private ListView words;
    private Lyrics displayed;
    private Song last;
    private boolean scrubbing,showWords;
    private int line=-2;
    private Runnable refreshQueue;
    private long touched;
    private FrameLayout stage,coverView;
    private ObjectAnimator spin;

    PlayerPanel(MainActivity a) {super(a);}

    View mini() {
        mini=column();mini.setBackgroundColor(BASE);mini.setVisibility(View.GONE);
        progress=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);
        progress.setPadding(0,0,0,0);progress.setMax(1000);
        progress.setProgressTintList(ColorStateList.valueOf(RED));
        progress.setProgressBackgroundTintList(ColorStateList.valueOf(LIGHT));
        add(mini,progress,FULL,2);
        LinearLayout content=row();pad(content,15,6,6,5);
        thumb=cover("",9,false);add(content,thumb,43,43);gap(content,12);
        LinearLayout labels=column();smallName=text("",15,WHITE,true);artist=text("",12,DIM,false);
        add(labels,smallName,FULL,WRAP);gap(labels,3);add(labels,artist,FULL,WRAP);flex(content,labels);
        toggle=button(ic_play,"播放",WHITE,46,25,()->a.player.toggle());
        add(content,toggle,46,46);
        add(content,button(ic_next,"下一首",WHITE,43,23,()->a.player.skip(1)),43,46);
        add(content,button(ic_queue,"播放队列",WHITE,46,22,this::queue),46,46);
        add(mini,content,FULL,58);click(content,this::open);
        content.setOnTouchListener(new View.OnTouchListener() {
            float x,y;
            public boolean onTouch(View v,MotionEvent e) {
                if(e.getAction()==MotionEvent.ACTION_DOWN){x=e.getX();y=e.getY();}
                if(e.getAction()==MotionEvent.ACTION_UP) {
                    float dx=e.getX()-x,dy=e.getY()-y;
                    if(Math.abs(dx)>dp(54) && Math.abs(dx)>Math.abs(dy)) {a.player.skip(dx<0?1:-1);v.setPressed(false);return true;}
                    if(dy<-dp(24)) {v.setPressed(false);open();return true;}
                }
                return false;
            }
        });
        return mini;
    }

    boolean isOpen() {return page!=null;}
    void close() {
        if(page==null) return;
        if(spin!=null)spin.cancel();
        spin=null;coverView=null;download=comments=null;
        a.hidePanel(page);page=null;showWords=false;displayed=null;line=-2;words=null;stage=null;
        art=heart=mode=play=lyricButton=null;name=by=source=elapsed=total=caption=null;seek=null;scrubbing=false;
    }
    void open() {
        if(page!=null || a.player==null || a.player.current()==null) return;
        page=column();page.setBackgroundColor(BG);
        boolean compact=height()<720;
        LinearLayout top=row();pad(top,7,0,7,0);
        add(top,button(ic_down,"收起播放器",WHITE,49,26,this::close),49,49);
        source=text("",15,WHITE,true);source.setGravity(Gravity.CENTER);flex(top,source);
        add(top,button(ic_more,"播放选项",WHITE,49,22,this::options),49,49);
        add(page,top,FULL,compact?51:62);
        stage=new FrameLayout(a);flex(page,stage);
        coverView=new FrameLayout(a);
        place(stage,coverView,1,1,Gravity.CENTER,0,0);
        stage.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            if(coverView==null)return;
            int side=Math.max(1,Math.min(dp(400),Math.min(r-l-dp(46),b-t-dp(12))));
            FrameLayout.LayoutParams params=(FrameLayout.LayoutParams)coverView.getLayoutParams();
            if(params.width!=side){params.width=params.height=side;coverView.setLayoutParams(params);}
        });
        coverView.setContentDescription("查看歌词");click(coverView,this::switchView);
        buildCover();
        words=list();words.setClipToPadding(false);words.setVisibility(View.GONE);
        words.setOnTouchListener((v,e)->{touched=SystemClock.elapsedRealtime()+3400;return false;});
        stage.addView(words,new FrameLayout.LayoutParams(FULL,FULL));
        words.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            int h=b-t;
            if(h>0 && (ob-ot)!=h) {words.setPadding(0,h/2-dp(28),0,h/2-dp(28));line=-2;tick();}
        });
        caption=text("轻触封面查看歌词",13,DIM,false);
        caption.setGravity(Gravity.CENTER);click(caption,this::switchView);add(page,caption,FULL,35);
        gap(page,compact?4:15);
        LinearLayout info=row();pad(info,28,0,15,0);
        LinearLayout labels=column();
        name=text("",23,WHITE,true);by=text("",15,DIM,false);
        click(by,()->{
            Song s=a.player.current();
            if(!s.local())a.discover.credit(s,Catalog.Kind.ARTIST);
        });
        add(labels,name,FULL,WRAP);gap(labels,6);add(labels,by,FULL,WRAP);flex(info,labels);
        heart=button(ic_fav,"喜欢",WHITE,52,26,()->a.mine.like(a.player.current()));
        add(info,heart,52,52);add(page,info,FULL,62);
        gap(page,compact?1:10);
        LinearLayout time=column();pad(time,12,0,12,0);
        seek=new SeekBar(a);seek.setMax(10000);
        seek.setProgressTintList(ColorStateList.valueOf(RED));
        seek.setProgressBackgroundTintList(ColorStateList.valueOf(0x42ffffff));
        seek.setThumbTintList(ColorStateList.valueOf(WHITE));
        seek.setContentDescription("播放进度");
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar,int pos,boolean user) {
                if(user) elapsed.setText(time((int)((long)a.player.duration()*pos/10000)));
            }
            public void onStartTrackingTouch(SeekBar bar){scrubbing=true;}
            public void onStopTrackingTouch(SeekBar bar){
                a.player.seek((int)((long)a.player.duration()*bar.getProgress()/10000));scrubbing=false;
            }
        });
        add(time,seek,FULL,36);
        LinearLayout stamps=row();pad(stamps,16,0,16,0);elapsed=text("00:00",12,DIM,false);total=text("00:00",12,DIM,false);
        flex(stamps,elapsed);add(stamps,total,WRAP,WRAP);add(time,stamps,FULL,17);add(page,time,FULL,WRAP);
        gap(page,compact?3:12);
        LinearLayout controls=row();pad(controls,10,0,10,0);
        mode=button(ic_loop,"播放模式",DIM,48,22,()->a.player.cycle());
        flex(controls,mode);
        flex(controls,button(ic_prev,"上一首",WHITE,54,33,()->a.player.skip(-1)));
        int circle=compact?60:70;
        play=button(ic_play,"播放",0xff19181e,circle,34,()->a.player.toggle());play.setBackground(box(WHITE,48));add(controls,play,circle,circle);
        flex(controls,button(ic_next,"下一首",WHITE,54,33,()->a.player.skip(1)));
        flex(controls,button(ic_queue,"播放队列",DIM,48,23,this::queue));
        add(page,controls,FULL,circle+4);
        gap(page,compact?4:12);
        LinearLayout foot=row();pad(foot,14,0,14,0);
        download=button(ic_download,"下载歌曲",DIM,48,21,()->a.mine.download(a.player.current()));
        comments=button(ic_chat,"歌曲评论",DIM,48,21,()->new Comments(a,a.player.current()).open());
        lyricButton=button(ic_lyric,"歌词",DIM,48,22,this::switchView);
        flex(foot,download);flex(foot,comments);flex(foot,lyricButton);
        flex(foot,button(ic_timer,"定时关闭",DIM,48,21,a.mine::timer));
        flex(foot,button(ic_listadd,"歌曲菜单",DIM,48,22,()->a.mine.options(a.player.current(),null)));
        add(page,foot,FULL,48);gap(page,compact?5:16);
        a.showPanel(page);last=null;update();
    }
    private void buildCover(){
        if(spin!=null) spin.cancel();
        spin=null;coverView.removeAllViews();
        boolean vinyl=db.prefs.getBoolean("vinyl",true);
        if(vinyl)add(coverView,new Record(),FULL,FULL);
        art=cover("",vinyl?300:22,true);
        if(!vinyl)art.setElevation(dp(12));
        add(coverView,art,FULL,FULL);
        if(vinyl){
            art.setScaleX(.638f);art.setScaleY(.638f);
            spin=ObjectAnimator.ofFloat(art,"rotation",0,360);
            spin.setDuration(24000);spin.setRepeatCount(ObjectAnimator.INFINITE);
            spin.setInterpolator(new android.view.animation.LinearInterpolator());
        }
    }
    void motion(){
        if(spin==null)return;
        if(a.visible && a.player!=null && a.player.active() && !a.player.loading && coverView.getVisibility()==View.VISIBLE){
            if(!spin.isStarted())spin.start();else if(spin.isPaused())spin.resume();
        } else if(spin.isRunning())spin.pause();
    }
    private final class Record extends View {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        Record(){super(PlayerPanel.this.a);}
        @Override protected void onDraw(Canvas canvas){
            float r=getWidth()/2f;
            Paint p=paint;
            p.setStyle(Paint.Style.FILL);p.setColor(0x22ffffff);canvas.drawCircle(r,r,r,p);
            int black=0xff0b0c10,gray=0xff35353a;
            p.setAlpha(255);p.setShader(new SweepGradient(r,r,new int[]{black,black,gray,black,black,black,gray,black,black},null));
            canvas.drawCircle(r,r,r*.975f,p);p.setShader(null);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(.8f*scale);p.setColor(0x15ffffff);
            for(float f=.667f;f<.97f;f+=.016f)canvas.drawCircle(r,r,r*f,p);
            p.setColor(0xff08090c);p.setStrokeWidth(.024f*r);canvas.drawCircle(r,r,.649f*r,p);
            // Short tonearm, anchored outside the grooves.
            float x=1.74f*r,y=.098f*r;
            p.setStyle(Paint.Style.FILL);p.setColor(0xff24242b);canvas.drawCircle(x,y,r*.084f,p);
            p.setColor(0xffbcbcc3);canvas.drawCircle(x,y,r*.061f,p);
            p.setStrokeWidth(.026f*r);p.setStrokeCap(Paint.Cap.ROUND);p.setColor(0xffefeff1);
            canvas.drawLine(x,y,1.87f*r,.51f*r,p);canvas.drawLine(1.87f*r,.51f*r,1.79f*r,.69f*r,p);
            canvas.save();canvas.rotate(24,1.79f*r,.69f*r);
            p.setColor(0xffb8b7be);canvas.drawRoundRect(1.74f*r,.59f*r,1.84f*r,.81f*r,dp(4),dp(4),p);
            p.setColor(RED);canvas.drawCircle(1.79f*r,.755f*r,.017f*r,p);canvas.restore();
        }
    }
    private void options() {
        Sheet sheet=new Sheet(a.player.current().name);
        boolean vinyl=db.prefs.getBoolean("vinyl",true);
        sheet.item(ic_disc,vinyl?"切换为方形封面":"切换为黑胶唱片",()->{
            db.prefs.edit().putBoolean("vinyl",!vinyl).apply();
            buildCover();last=null;showWords=false;lyricButton.setColorFilter(DIM);update();
        });
        sheet.item(ic_headphones,"音质  ·  "+a.accounts.qualityText(),a.accounts::quality);
        if(a.player.lyrics!=null && !a.player.lyrics.lines.isEmpty()) sheet.item(ic_speaker,"校准歌词时间",this::calibrate);
        sheet.item(ic_lyric,a.player.overlayEnabled()?"关闭桌面歌词":"开启桌面歌词",a.mine::overlay);
        sheet.item(ic_timer,"定时关闭  ·  "+a.mine.timerText(),a.mine::timer);
        sheet.item(ic_listadd,"歌曲选项",()->a.mine.options(a.player.current(),null));
        sheet.item(ic_close,"停止播放",()->{a.player.stop();close();});
        sheet.show();
    }
    private void calibrate() {
        Sheet sheet=new Sheet("校准歌词时间");
        TextView value=text("",19,WHITE,true);value.setGravity(Gravity.CENTER);
        add(sheet.body,value,FULL,42);
        TextView hint=text("仅对这首歌生效",13,DIM,false);hint.setGravity(Gravity.CENTER);
        add(sheet.body,hint,FULL,29);
        LinearLayout actions=row();actions.setGravity(Gravity.CENTER);
        Runnable refresh=()->{
            int shift=a.player.lyricShift;
            value.setText(shift==0?"与原歌词同步":(shift<0?"延后 ":"提前 ")+String.format(Locale.ROOT,"%.1f 秒",Math.abs(shift)/1000f));
            line=-2;touched=0;tick();
        };
        for(int delta:new int[]{-500,0,500}) {
            String label=delta<0?"延后 0.5 秒":delta>0?"提前 0.5 秒":"重置";
            add(actions,pill(0,label,LIGHT,WHITE,13,()->{
                a.player.adjustLyrics(delta==0?0:a.player.lyricShift+delta);
                refresh.run();
            }),WRAP,42);
            if (delta!=500) gap(actions,8);
        }
        refresh.run();add(sheet.body,actions,FULL,78);sheet.show();
    }
    private void switchView() {
        showWords=!showWords;
        lyricButton.setColorFilter(showWords?RED:DIM);
        line=-2;touched=0;
        update();
    }
    private void renderLyrics() {
        displayed=a.player.lyrics;line=-2;touched=0;
        if (displayed==null || displayed.lines.isEmpty()) {words.setAdapter(null);return;}
        words.setAdapter(new BaseAdapter() {
            @Override public int getCount(){return displayed==null?0:displayed.lines.size();}
            @Override public Object getItem(int i){return displayed.lines.get(i);}
            @Override public long getItemId(int i){return i;}
            @Override public View getView(int i,View convert,ViewGroup parent) {
                TextView t=convert==null?paragraph("",17,DIM):((TextView)convert);
                t.setText(displayed.lines.get(i));t.setTextColor(i==line?WHITE:0x99ffffff);
                t.setTypeface(i==line?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);
                t.setMinHeight(dp(53));t.setGravity(Gravity.CENTER);
                pad(t,24,10,24,10);
                click(t,()->{touched=0;a.player.seek(displayed.times.get(i)-a.player.lyricShift);});return t;
            }
        });
    }
    private static String time(int ms) {return String.format(Locale.ROOT,"%02d:%02d",ms/60000,ms/1000%60);}
    private void toggleIcon(ImageView view) {
        boolean running=a.player.active();
        view.setImageResource(running?ic_pause:ic_play);view.setContentDescription(running?"暂停":"播放");
    }
    void update() {
        PlayerService player=a.player;
        Song s=player.current();
        if(refreshQueue!=null) refreshQueue.run();
        if(s==null) {mini.setVisibility(View.GONE);close();last=null;return;}
        mini.setVisibility(View.VISIBLE);
        String status=player.loading?"正在加载…":!player.failure.isEmpty()?player.failure:(player.trial?"试听  ·  ":"")+s.artist;
        smallName.setText(s.name);artist.setText(status);toggleIcon(toggle);
        if(s!=last) Art.bind(thumb,s.cover,false);
        if(page!=null) {
            if(s!=last) {
                Art.bind(art,s.cover,true);
                page.setBackgroundColor(BG);
                Art.load(a.getApplicationContext(),s.cover,true,b->{
                    if (b==null || page==null || a.player==null || s!=a.player.current()) return;
                    int start=Browse.blend(Browse.theme(b),BG,.36f);
                    page.setBackground(gradient(start,BG,0,GradientDrawable.Orientation.TOP_BOTTOM));
                });
            }
            String heading=player.loading?"正在加载":!player.failure.isEmpty()?"播放失败":!player.active()?"已暂停":player.trial?"试听":"正在播放";
            source.setText(heading+"  ·  "+(player.offline?"已下载":s.label()));
            name.setText(s.name);by.setText(status);by.setClickable(!s.local());
            comments.setVisibility(s.local()?View.GONE:View.VISIBLE);
            download.setVisibility(s.local()?View.GONE:View.VISIBLE);
            boolean saved=!db.downloads.offline(s).isEmpty();
            download.setColorFilter(saved?RED:DIM);
            download.setContentDescription(saved?"管理已下载文件":"下载歌曲");
            boolean liked=db.has(Library.LIKES,s);
            heart.setImageResource(liked?ic_liked:ic_fav);heart.setColorFilter(liked?RED:WHITE);
            heart.setContentDescription(liked?"取消喜欢":"加入我喜欢的");
            mode.setImageResource(new int[]{ic_loop,ic_shuffle,ic_one}[player.mode]);
            mode.setContentDescription(player.modeName());toggleIcon(play);
            if(displayed!=player.lyrics || s!=last) renderLyrics();
            boolean has=displayed!=null && !displayed.lines.isEmpty();
            boolean show=showWords&&has;
            coverView.setVisibility(show?View.GONE:View.VISIBLE);words.setVisibility(show?View.VISIBLE:View.GONE);motion();
            if (showWords) caption.setText(show?"切换到封面":displayed==null&&player.loading?"正在加载歌词…":"暂无同步歌词");
            else if (!has || line<0) caption.setText("轻触封面查看歌词");
            total.setText(time(player.duration()));
        }
        last=s;tick();
    }
    void tick() {
        PlayerService p=a.player;
        if(p==null || p.current()==null) return;
        int ms=p.position(),duration=p.duration();
        int value=duration==0?0:(int)(ms*10000L/duration);
        progress.setProgress(value/10);
        if (page==null) return;
        if (!scrubbing) {
            seek.setProgress(value);
            String current=time(ms);
            if(!current.contentEquals(elapsed.getText())) elapsed.setText(current);
        }
        if (displayed==null || displayed.lines.isEmpty()) return;
        int now=displayed.at(ms+p.lyricShift);
        if(!showWords && now!=line) caption.setText(now<0?"轻触封面查看歌词":displayed.lines.get(now).split("\n")[0]);
        if (now==line && (touched==0 || touched>SystemClock.elapsedRealtime())) return;
        line=now;
        if(!showWords || words.getHeight()==0) return;
        ((BaseAdapter)words.getAdapter()).notifyDataSetChanged();
        if (touched<SystemClock.elapsedRealtime()) {
            touched=0;
            words.setSelectionFromTop(Math.max(0,line),0);
        }
    }

    private void queue() {
        PlayerService p=a.player;
        if(p==null || p.current()==null) return;
        Sheet sheet=new Sheet("播放队列  ·  "+p.queue.size()+" 首",false);
        ListView list=list();
        BaseAdapter songs=new BaseAdapter() {
            public int getCount(){return p.queue.size();}
            public Object getItem(int i){return p.queue.get(i);}
            public long getItemId(int i){return i;}
            public View getView(int i,View convert,ViewGroup parent) {
                Song s=p.queue.get(i);
                LinearLayout r=row();pad(r,21,3,8,3);
                if(i==p.index) {add(r,icon(ic_speaker,RED,17),17,17);gap(r,9);}
                flex(r,text(s.name+"  ·  "+s.artist,15,i==p.index?RED:WHITE,i==p.index));
                add(r,button(ic_close,"从队列移除",DIM,45,17,()->{
                    if(i>=p.queue.size()) return;
                    p.remove(i);
                }),45,45);
                click(r,()->{sheet.dialog.dismiss();if(i<p.queue.size()) a.start(p.queue,i);});return r;
            }
        };
        list.setAdapter(songs);list.setSelection(Math.max(0,p.index-1));
        refreshQueue=()->{
            if(p.queue.isEmpty()) {sheet.dialog.dismiss();return;}
            sheet.heading.setText("播放队列  ·  "+p.queue.size()+" 首");
            songs.notifyDataSetChanged();
        };
        sheet.dialog.setOnDismissListener(d->refreshQueue=null);
        add(sheet.body,list,FULL,Math.min(height()/2,51*p.queue.size()));
        sheet.item(ic_trash,"清空播放队列",()->a.mine.confirm("清空播放队列","将停止播放，保留歌单和收藏。","清空",p::clear));
        sheet.show();
    }
}
