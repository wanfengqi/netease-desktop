package cn.wanfeng.music;

import android.graphics.*;
import android.graphics.drawable.GradientDrawable.Orientation;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.Callable;
import java.util.function.IntConsumer;
import cn.wanfeng.music.Catalog.*;
import static cn.wanfeng.music.R.drawable.*;

final class Discover extends Ui {
    Discover(MainActivity a){super(a);}
    private LinearLayout shortcutBar(boolean mg){
        LinearLayout strip=row();pad(strip,11,2,11,0);
        int[] icons={ic_calendar,ic_grid,ic_charts,ic_artist,ic_disc};
        String[] names={mg?"热歌精选":"每日推荐","歌单广场","排行榜","歌手","新歌新碟"};
        String[] labels=narrow()?new String[]{mg?"热歌":"每日","歌单","榜单","歌手","新歌"}:names;
        Runnable[] actions={()->daily(mg),()->collection(Kind.LIST,mg,0),()->a.choose(1),
                ()->collection(Kind.ARTIST,mg,0),()->newMusic(mg)};
        for(int n=0;n<names.length;n++){
            LinearLayout item=column();item.setGravity(Gravity.CENTER);
            ImageView icon=icon(icons[n],RED,24);pad(icon,10,10,10,10);
            icon.setBackground(gradient(0xff42282f,0xff2c2027,26,Orientation.TL_BR));
            add(item,icon,44,44);gap(item,6);add(item,text(labels[n],12,WHITE,false),WRAP,WRAP);
            item.setContentDescription(names[n]);
            click(item,actions[n]);flex(strip,item);
        }
        return strip;
    }
    private int heroHeight(){return narrow()?169:height()<680?150:166;}
    private void carousel(LinearLayout body,List<Song> tracks,boolean mg) {
        if(tracks.isEmpty())return;
        FrameLayout slot=new FrameLayout(a);
        int total=Math.min(5,tracks.size());
        int[] at={0};
        Runnable show=()->{
            slot.removeAllViews();
            View card=a.browse.hero(tracks,mg,at[0]);
            slot.addView(card,new FrameLayout.LayoutParams(FULL,FULL));
            LinearLayout indicators=row();indicators.setGravity(Gravity.CENTER);
            for(int n=0;n<total;n++){
                View dot=new View(a);dot.setBackground(box(n==at[0]?WHITE:0x66ffffff,4));
                add(indicators,dot,n==at[0]?13:4,4);if(n<total-1)gap(indicators,4);
            }
            place(slot,indicators,WRAP,11,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL,0,5);
        };
        slot.setOnTouchListener(new View.OnTouchListener(){
            float x,y;
            public boolean onTouch(View v,MotionEvent e){
                if(e.getAction()==MotionEvent.ACTION_DOWN){x=e.getX();y=e.getY();}
                if(e.getAction()==MotionEvent.ACTION_UP){
                    float dx=e.getX()-x;
                    if(Math.abs(dx)>dp(42) && Math.abs(dx)>Math.abs(e.getY()-y)){
                        at[0]=(at[0]+(dx<0?1:total-1))%total;show.run();return true;
                    }
                    v.performClick();
                }
                return true;
            }
        });
        click(slot,()->a.start(tracks,at[0]));
        show.run();
        LinearLayout inset=column();pad(inset,17,5,17,0);
        add(inset,slot,FULL,heroHeight());add(body,inset,FULL,WRAP);
    }
    private final class ShelfCover extends ImageView implements ViewTreeObserver.OnPreDrawListener {
        final String url;
        final android.graphics.Rect visible=new android.graphics.Rect();
        ShelfCover(String url,int radius){
            super(Discover.this.a);this.url=url;
            setBackground(box(CARD,radius));setClipToOutline(true);
        }
        @Override protected void onAttachedToWindow(){
            super.onAttachedToWindow();
            if(getTag()==null)getViewTreeObserver().addOnPreDrawListener(this);
        }
        @Override protected void onDetachedFromWindow(){
            getViewTreeObserver().removeOnPreDrawListener(this);super.onDetachedFromWindow();
        }
        @Override public boolean onPreDraw(){
            if(getGlobalVisibleRect(visible) && isShown()){
                getViewTreeObserver().removeOnPreDrawListener(this);
                Art.bind(this,url,false);
            }
            return true;
        }
    }
    private View tile(Card c,int side,boolean grid) {
        boolean artist=c.kind==Kind.ARTIST;
        LinearLayout tile=column();tile.setGravity(Gravity.CENTER_HORIZONTAL);
        FrameLayout frame=new FrameLayout(a);
        int radius=artist?side:13;
        ImageView art=grid?cover(c.cover,radius,false):new ShelfCover(c.cover,radius);
        add(frame,art,FULL,FULL);
        if(c.kind==Kind.LIST) {
            ImageView play=icon(ic_play,WHITE,14);pad(play,7,7,7,7);play.setBackground(box(0x88000000,18));
            place(frame,play,28,28,Gravity.END|Gravity.BOTTOM,6,6);
            if(!c.info.isEmpty() && c.info.endsWith("万次播放")){
                LinearLayout views=row();add(views,icon(ic_headphones,WHITE,11),11,11);gap(views,3);
                add(views,text(c.info.replace("次播放",""),10,WHITE,true),WRAP,WRAP);
                pad(views,5,3,5,3);views.setBackground(box(0x80000000,12));
                place(frame,views,WRAP,WRAP,Gravity.END|Gravity.TOP,5,5);
            }
        }
        add(tile,frame,side,side);gap(tile,7);
        TextView title=paragraph(c.name,artist?13:14,WHITE);title.setMaxLines(artist?1:2);
        title.setGravity(artist?Gravity.CENTER:Gravity.START);
        add(tile,title,side,WRAP);
        if(!c.info.isEmpty() && (c.kind==Kind.ALBUM || grid && !c.info.endsWith("万次播放"))){
            gap(tile,3);TextView note=text(c.info,12,GRAY,false);if(artist)note.setGravity(Gravity.CENTER);add(tile,note,side,WRAP);
        }
        if(grid)gap(tile,13);
        click(tile,()->a.browse.open(c));return tile;
    }
    void shelf(LinearLayout body,String name,List<Card> cards,Runnable more){
        if(cards.isEmpty())return;
        boolean artists=cards.get(0).kind==Kind.ARTIST;
        LinearLayout header=section(name,more==null?null:"更多",more);
        if(more!=null)click(header,more);
        gap(body,9);add(body,header,FULL,49);
        int side=artists?85:Math.min(144,(width()-52)/3+6);
        LinearLayout slides=row();pad(slides,18,1,7,6);slides.setGravity(Gravity.TOP);
        for(Card card:cards.subList(0,Math.min(10,cards.size()))) {add(slides,tile(card,side,false),side,WRAP);gap(slides,12);}
        add(body,lane(slides),FULL,WRAP);
    }
    private void mix(LinearLayout body,List<Song> songs,boolean mg){
        if(songs.isEmpty())return;
        LinearLayout heading=section(mg?"热歌推荐":"新歌推荐",null,null);
        LinearLayout rows=column();int[] start={0};
        Runnable fill=()->{
            rows.removeAllViews();
            for(int n=0;n<Math.min(3,songs.size());n++) {
                int i=(start[0]+n)%songs.size();
                add(rows,a.browse.sample(songs,i),FULL,WRAP);
            }
        };
        LinearLayout change=pill(ic_refresh,"换一批",CARD,DIM,12,()->{
            start[0]=(start[0]+3)%songs.size();fill.run();
        });
        add(heading,change,WRAP,34);
        add(body,heading,FULL,51);add(body,rows,FULL,WRAP);fill.run();
        LinearLayout strip=row();pad(strip,18,12,18,6);
        LinearLayout radio=row();
        radio.setBackground(gradient(0xff3b3347,0xff243242,17,Orientation.LEFT_RIGHT));pad(radio,16,15,13,15);
        add(radio,icon(ic_radio,0xffffb7a9,30),30,30);gap(radio,13);
        LinearLayout titles=column();add(titles,text("随心漫游",16,WHITE,true),FULL,WRAP);gap(titles,5);
        add(titles,text("随机听一组新歌与热歌",12,0xffc1bfce,false),FULL,WRAP);flex(radio,titles);
        add(radio,icon(ic_circleplay,WHITE,31),31,31);
        click(radio,()->{
            a.work(()->{
                List<Song> pool=new ArrayList<>(songs);
                try {pool.addAll(Channels.releases(mg,0));} catch(Exception unavailable) {}
                Collections.shuffle(pool);
                Set<String> unique=new HashSet<>();
                pool.removeIf(s->!unique.add(s.key()));
                return pool;
            },pool->{a.start(pool,0);a.panel.open();},()->a.toast("请稍后再试"));
        });
        add(strip,radio,FULL,WRAP);add(body,strip,FULL,WRAP);
    }
    private void moods(LinearLayout body,boolean mg) {
        String[] labels={"夜晚","学习","运动","治愈","旅行","睡前"};
        int[] colors={0xff55446d,0xff315b5c,0xff874138,0xff6d4157,0xff365680,0xff3f4464};
        add(body,section("场景与心情","全部",()->collection(Kind.LIST,mg,0)),FULL,50);
        for(int r=0;r<2;r++){
            LinearLayout row=row();pad(row,18,0,18,9);
            for(int n=r*3;n<r*3+3;n++){
                int choice=Arrays.asList(Channels.GENRES).indexOf(labels[n]);
                LinearLayout chip=row();chip.setGravity(Gravity.CENTER);pad(chip,2,15,2,15);
                chip.setBackground(gradient(colors[n],Browse.blend(colors[n],BG,.55f),13,Orientation.TL_BR));
                add(chip,text(Channels.GENRES[choice],15,WHITE,true),WRAP,WRAP);
                click(chip,()->collection(Kind.LIST,mg,choice));flex(row,chip);if(n%3<2)gap(row,9);
            }
            add(body,row,FULL,WRAP);
        }
    }
    View home(View bar){
        LinearLayout page=column();add(page,bar,FULL,60);
        LinearLayout content=column();flex(page,scroll(content));
        boolean mg=a.migu;
        LinearLayout search=row();pad(search,17,1,8,8);
        LinearLayout field=row();field.setBackground(box(CARD,24));pad(field,15,11,13,11);
        add(field,icon(ic_find,DIM,19),19,19);gap(field,9);flex(field,text(narrow()?"搜索歌曲、歌手或歌单":"搜索歌曲、歌手、歌单或专辑",14,GRAY,false));
        click(field,()->a.browse.beginSearch());flex(search,field);gap(search,5);
        add(search,button(ic_download,"下载管理",WHITE,44,22,a::showDownloads),44,44);
        add(content,search,FULL,WRAP);
        LinearLayout banner=column(),lists=column(),mix=column(),albums=column(),artists=column();
        add(content,banner,FULL,WRAP);add(content,shortcutBar(mg),FULL,89);add(content,lists,FULL,WRAP);
        add(content,mix,FULL,WRAP);add(content,albums,FULL,WRAP);add(content,artists,FULL,WRAP);
        moods(content,mg);
        if(!mg) {
            LinearLayout picks=column();add(content,picks,FULL,WRAP);
            a.work(()->Channels.curated(0),data->shelf(picks,"精品歌单",data.lists,this::curated),()->{});
        }
        LinearLayout refresh=pill(ic_refresh,"刷新推荐",CARD,DIM,13,a::changeHome);
        LinearLayout footer=row();footer.setGravity(Gravity.CENTER);add(footer,refresh,WRAP,39);add(content,footer,FULL,74);
        View spinner=loading();pad(spinner,0,0,0,0);
        add(banner,spinner,FULL,heroHeight()+5);
        LinearLayout waiting=row();pad(waiting,18,14,0,8);
        int tileSize=Math.min(144,(width()-52)/3+6);
        for(int i=0;i<3;i++){
            View placeholder=new View(a);placeholder.setBackground(box(CARD,13));
            add(waiting,placeholder,tileSize,tileSize);gap(waiting,12);
        }
        add(lists,section("推荐歌单",null,null),FULL,58);add(lists,waiting,FULL,WRAP);
        Runnable retry=()->{
            banner.removeAllViews();
            TextView hint=paragraph("当前音源暂不可用，点此重试\n也可到「我的」收听已下载和本地音乐",14,DIM);
            hint.setGravity(Gravity.CENTER);click(hint,a::changeHome);add(banner,hint,FULL,heroHeight()+5);
        };
        a.work(()->Catalog.fresh(mg),songs->{
            if(songs.isEmpty()){retry.run();return;}
            banner.removeAllViews();carousel(banner,songs,mg);mix(mix,songs,mg);
            if(mg){
                shelf(albums,"热歌专辑",Channels.fromSongs(songs,Kind.ALBUM),()->collection(Kind.ALBUM,true,0));
                shelf(artists,"人气歌手",Channels.fromSongs(songs,Kind.ARTIST),()->collection(Kind.ARTIST,true,0));
            }
        },retry);
        a.work(()->Catalog.recommend(mg),cards->{
            lists.removeAllViews();shelf(lists,"推荐歌单",cards,()->collection(Kind.LIST,mg,0));
        },lists::removeAllViews);
        if(!mg) for(Kind kind:new Kind[]{Kind.ALBUM,Kind.ARTIST}) {
            boolean singer=kind==Kind.ARTIST;
            a.work(()->Channels.collection(kind,false,0,1),data->shelf(singer?artists:albums,
                singer?"热门歌手":"新碟上架",data.lists,()->collection(kind,false,0)),()->{});
        }
        return page;
    }

    private View categories(String[] labels,int selected,IntConsumer change) {
        LinearLayout tags=row();pad(tags,16,2,10,8);List<TextView> texts=new ArrayList<>();
        HorizontalScrollView scroll=lane(tags);
        IntConsumer select=n->{
            for(int k=0;k<texts.size();k++){
                TextView label=texts.get(k);label.setSelected(k==n);
                label.setTextColor(k==n?RED:DIM);label.setBackground(box(k==n?0x30ff726c:CARD,20));
            }
            TextView target=texts.get(n);
            scroll.post(()->scroll.smoothScrollTo(target.getLeft()-(scroll.getWidth()-target.getWidth())/2,0));
        };
        for(int k=0;k<labels.length;k++){
            int index=k;
            TextView t=text(labels[k],14,WHITE,true);pad(t,15,0,15,0);t.setGravity(Gravity.CENTER);
            add(tags,t,WRAP,37);gap(tags,9);texts.add(t);
            click(t,()->{select.accept(index);change.accept(index);});
        }
        select.accept(selected);
        return scroll;
    }
    private void curated(){
        LinearLayout page=column();add(page,title("精品歌单",a::onBackPressed),FULL,58);
        FrameLayout host=new FrameLayout(a);flex(page,host);a.detail(page);
        new Grid(host,Kind.LIST,false,-1).start();
    }
    private void collection(Kind kind,boolean mg,int selected){
        String name=kind==Kind.LIST?"歌单广场":kind==Kind.ARTIST?"歌手":"新碟上架";
        LinearLayout page=column(),bar=title(name,a::onBackPressed);
        if(!mg && kind==Kind.LIST)add(bar,pill(ic_headphones,"精品",CARD,WHITE,13,this::curated),WRAP,36);
        add(page,bar,FULL,58);
        FrameLayout host=new FrameLayout(a);
        String[] options=kind==Kind.LIST?Channels.GENRES:mg?Channels.MG_HOT:kind==Kind.ARTIST?Channels.ARTISTS:Channels.AREAS;
        IntConsumer load=n->new Grid(host,kind,mg,n).start();
        add(page,categories(options,selected,load),FULL,WRAP);flex(page,host);
        a.detail(page);load.accept(selected);
    }
    private final class Grid {
        final FrameLayout host;
        final Kind kind;
        final boolean mg;
        final int tab;
        final List<Card> cards=new ArrayList<>();
        final GridView grid=new GridView(a);
        boolean busy,more=true;
        int page;
        long beforeTime;
        Grid(FrameLayout host,Kind kind,boolean mg,int tab){this.host=host;this.kind=kind;this.mg=mg;this.tab=tab;}
        void show(){
            int cols=Math.max(3,width()/124),side=(width()-36-12*(cols-1))/cols;
            grid.setNumColumns(cols);grid.setHorizontalSpacing(dp(12));grid.setVerticalSpacing(dp(7));
            grid.setClipToPadding(false);grid.setVerticalScrollBarEnabled(false);pad(grid,18,10,18,16);
            grid.setAdapter(new BaseAdapter(){
                public int getCount(){return cards.size();}
                public Object getItem(int at){return cards.get(at);}
                public long getItemId(int at){return at;}
                public View getView(int at,View old,ViewGroup parent){
                    if(old!=null && old.getTag()==cards.get(at))return old;
                    View v=tile(cards.get(at),side,true);v.setTag(cards.get(at));return v;
                }
            });
            host.removeAllViews();
            if(cards.isEmpty()){host.addView(message(ic_grid,"暂无内容","试试其他分类","重新加载",this::start));return;}
            host.addView(grid);
        }
        void start(){
            host.setTag(this);host.removeAllViews();host.addView(loading());fetch();
        }
        void fetch(){
            if(busy || !more || host.getTag()!=this)return;
            busy=true;
            a.work(()->tab<0?Channels.curated(beforeTime):Channels.collection(kind,mg,tab,page+1),data->{
                if(host.getTag()!=this)return;
                int before=cards.size();Channels.append(cards,data.lists);page++;
                beforeTime=data.nextTime;more=data.more && before<cards.size();busy=false;
                if(page==1){
                    show();
                    grid.setOnScrollListener(new AbsListView.OnScrollListener(){
                        public void onScrollStateChanged(AbsListView view,int state){}
                        public void onScroll(AbsListView view,int first,int count,int total){
                            if(total>0 && first+count>=total-3)fetch();
                        }
                    });
                } else ((BaseAdapter)grid.getAdapter()).notifyDataSetChanged();
            },()->{
                if(host.getTag()!=this)return;
                busy=false;
                if(page>0){a.toast("加载失败，滑动重试");return;}
                host.removeAllViews();host.addView(message(ic_disc,"暂时无法加载","请检查网络或切换分类","重试",this::start));
            });
        }
    }
    void cloud(){
        LinearLayout page=column();add(page,title("网易云歌单",a::onBackPressed),FULL,58);
        FrameLayout body=new FrameLayout(a);flex(page,body);a.detail(page);body.addView(loading());
        a.work(()->Channels.cloud(db.account),cards->{
            Grid grid=new Grid(body,Kind.LIST,false,0);
            grid.cards.addAll(cards);
            if(cards.isEmpty()){body.removeAllViews();body.addView(message(ic_listadd,"暂无云端歌单","账号创建和收藏的歌单会显示在这里。",null,null));}
            else grid.show();
        },()->{body.removeAllViews();body.addView(message(ic_listadd,"无法获取云端歌单","请重新验证账号或稍后再试。","返回我的音乐",()->a.choose(3)));});
    }
    private void newMusic(boolean mg){
        LinearLayout page=column(),bar=title("新歌速递",a::onBackPressed);
        add(bar,pill(ic_disc,"新碟",CARD,WHITE,13,()->collection(Kind.ALBUM,mg,0)),WRAP,36);
        add(page,bar,FULL,58);
        FrameLayout host=new FrameLayout(a);
        IntConsumer show=n->loadSongs(host,"新歌速递",()->Channels.releases(mg,n),"换个地区看看","返回",a::onBackPressed);
        add(page,categories(mg?Channels.MG_AREAS:Channels.AREAS,0,show),FULL,WRAP);
        flex(page,host);a.detail(page);show.accept(0);
    }
    void credit(Song song,Kind kind){
        Card card=Channels.credit(song,kind);
        if(card!=null)a.browse.open(card);
        else a.browse.find(kind==Kind.ARTIST?song.artist.split(" / ",2)[0]:song.album,Song.MG.equals(song.source),kind);
    }
    void similar(Song song){
        LinearLayout page=column();add(page,title("相似歌曲",a::onBackPressed),FULL,58);
        FrameLayout body=new FrameLayout(a);flex(page,body);a.detail(page);
        Runnable artist=()->credit(song,Kind.ARTIST);
        loadSongs(body,"相似歌曲 · "+song.name,()->Channels.similar(song),
            "暂时没有「"+song.name+"」的相关推荐","听同歌手的作品",artist);
    }
    private void daily(boolean mg){
        String title=mg?"热歌精选":"每日推荐";
        songPage(title,()->mg?Catalog.fresh(true):Catalog.daily(db.account),"音源暂未提供今日推荐");
    }
    private void songPage(String title,Callable<List<Song>> songs,String empty){
        LinearLayout page=column();add(page,title(title,a::onBackPressed),FULL,58);
        FrameLayout host=new FrameLayout(a);flex(page,host);a.detail(page);
        loadSongs(host,title,songs,empty,"返回",a::onBackPressed);
    }
    private void loadSongs(FrameLayout body,String title,Callable<List<Song>> query,String empty,String label,Runnable action){
        body.setTag(query);body.removeAllViews();body.addView(loading());
        a.work(query,tracks->{
            if(body.getTag()!=query)return;
            body.removeAllViews();
            if(tracks.isEmpty()){
                body.addView(message(ic_disc,"暂时没有歌曲",empty,label,action));return;
            }
            LinearLayout controls=section(tracks.size()+" 首","播放全部",()->a.start(tracks,0));
            add(controls,button(ic_listadd,"保存为歌单",WHITE,46,21,()->a.mine.copyList(title,tracks,false)),46,46);
            add(controls,button(ic_download,"下载全部",WHITE,46,21,()->a.transfers.start(tracks)),46,46);
            body.addView(a.browse.rows(controls,tracks,null,false,null));
        },()->{
            if(body.getTag()!=query)return;
            body.removeAllViews();body.addView(message(ic_disc,"暂时无法加载","请检查网络或账号状态","重试",()->loadSongs(body,title,query,empty,label,action)));
        });
    }
}
