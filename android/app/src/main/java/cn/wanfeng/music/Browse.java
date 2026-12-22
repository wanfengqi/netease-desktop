package cn.wanfeng.music;

import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.text.*;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.util.*;
import java.util.concurrent.Callable;
import org.json.JSONArray;
import cn.wanfeng.music.Catalog.Kind;
import static cn.wanfeng.music.R.drawable.*;

final class Browse extends Ui {
    private String query="";
    private Kind filter=Kind.SONG;
    Browse(MainActivity a) {super(a);}

    private LinearLayout sourceBar(String heading) {
        LinearLayout bar=row();pad(bar,20,0,18,0);
        if (heading==null) {
            ImageView fox=cover("",11,false); fox.setImageResource(R.drawable.fox);
            add(bar,fox,35,35);gap(bar,10);
        }
        flex(bar,text(heading==null?"晚风音乐":heading,heading==null?(narrow()?18:22):25,WHITE,true));
        LinearLayout toggle=row();toggle.setBackground(box(CARD,18));pad(toggle,3,3,3,3);
        for(int i=0;i<2;i++) {
            boolean mg=i==1,selected=mg==a.migu;
            TextView t=text(mg?"咪咕":"网易云",13,selected?WHITE:DIM,selected);
            t.setGravity(Gravity.CENTER);
            if(selected) t.setBackground(box(0xff41424c,16));
            t.setSelected(selected);click(t,()->a.changeSource(mg));add(toggle,t,mg?55:63,29);
        }
        add(bar,toggle,WRAP,35);return bar;
    }
    View home(){return a.discover.home(sourceBar(null));}
    View hero(List<Song> songs,boolean mg,int at) {
        Song s=songs.get(at);
        int size=Math.min(126,Math.max(100,(int)(width()*.31f)));
        FrameLayout card=new FrameLayout(a);
        card.setBackground(gradient(0xff59302e,0xff8e5542,22,GradientDrawable.Orientation.BL_TR));
        card.setClipToOutline(true);
        View vinyl=new View(a) {
            @Override protected void onDraw(Canvas canvas) {
                float r=getWidth()/2f;
                Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setColor(0xff17171a);
                canvas.drawCircle(r,r,r,p);
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(1)/2f);
                p.setColor(0x32ffffff);
                for(float f=r*.47f;f<r-2;f+=dp(3)) canvas.drawCircle(r,r,f,p);
            }
        };
        place(card,vinyl,size-4,size-4,Gravity.END|Gravity.CENTER_VERTICAL,0,0);
        vinyl.setTranslationX(dp(12));
        ImageView art=cover(s.cover,12,true);
        place(card,art,size,size,Gravity.END|Gravity.CENTER_VERTICAL,33,0);
        art.setRotation(-7);art.setElevation(dp(8));
        Art.load(a.getApplicationContext(),s.cover,true,b->{
            if (b==null) return;
            int color=theme(b);
            card.setBackground(gradient(blend(color,0xff19181f,.54f),color,22,GradientDrawable.Orientation.LEFT_RIGHT));
        });
        LinearLayout label=column();label.setGravity(Gravity.CENTER_VERTICAL);
        pad(label,19,0,size+46,narrow()?9:0);
        LinearLayout small=row();add(small,icon(ic_speaker,0xffffd3c3,14),15,15);gap(small,6);
        TextView eyebrow=text(mg?"热歌精选":"今日推荐",12,0xffffded6,true);
        eyebrow.setLetterSpacing(.1f);
        add(small,eyebrow,WRAP,WRAP);add(label,small,FULL,19);gap(label,9);
        add(label,text(s.name,narrow()?20:22,WHITE,true),FULL,WRAP);gap(label,4);
        add(label,text(s.artist,13,0xdfffffff,false),FULL,WRAP);gap(label,16);
        add(label,pill(ic_play,narrow()?"播放":"立即播放",WHITE,0xff292329,13,()->a.start(songs,at)),WRAP,34);
        add(card,label,FULL,FULL);return card;
    }
    static int blend(int c,int base,float factor) {
        return Color.rgb((int)(Color.red(c)*(1-factor)+Color.red(base)*factor),
            (int)(Color.green(c)*(1-factor)+Color.green(base)*factor),
            (int)(Color.blue(c)*(1-factor)+Color.blue(base)*factor));
    }
    static int theme(Bitmap b) {
        int r=0,g=0,blue=0,weights=0;
        for (int y=1;y<=16;y++) for(int x=1;x<=16;x++) {
            int color=b.getPixel(b.getWidth()*x/17,b.getHeight()*y/17);
            int red=Color.red(color),green=Color.green(color),value=Color.blue(color);
            int chroma=Math.max(red,Math.max(green,value))-Math.min(red,Math.min(green,value));
            if (chroma<12) continue;
            r+=red*chroma;g+=green*chroma;blue+=value*chroma;weights+=chroma;
        }
        if(weights==0) return 0xff655664;
        float[] hsv=new float[3];Color.RGBToHSV(r/weights,g/weights,blue/weights,hsv);
        hsv[1]=Math.max(.28f,Math.min(.65f,hsv[1]*1.28f));hsv[2]=.56f;
        return Color.HSVToColor(hsv);
    }
    View charts() {
        LinearLayout page=column();add(page,sourceBar("榜单"),FULL,70);
        FrameLayout body=new FrameLayout(a);flex(page,body);
        boolean mg=a.migu;
        load(body,()->{Catalog.Page data=new Catalog.Page();data.lists.addAll(Catalog.ranks(mg));return data;},null);
        return page;
    }
    void open(Catalog.Card c) {
        LinearLayout page=column();add(page,title(c.kind.label,a::onBackPressed),FULL,58);
        FrameLayout body=new FrameLayout(a);flex(page,body);a.detail(page);
        load(body,()->Catalog.detail(c,1,db.account),c);
    }
    private void load(FrameLayout body,Callable<Catalog.Page> task,Catalog.Card c) {
        body.removeAllViews();body.addView(loading());
        String term=query;boolean mg=a.migu;Kind kind=filter;
        a.work(task,p->{
            body.removeAllViews();
            if (p.needsAccount && c!=null) {
                body.addView(message(ic_disc,"此专辑需要账号验证","网易云暂未公开此专辑的曲目列表。可以搜索同名歌曲。","搜索「"+c.name+"」",()->find(c.name,c.migu)));return;
            }
            if (p.songs.isEmpty() && p.lists.isEmpty()) {
                body.addView(message(ic_find,"暂无结果",c==null?"换个关键词或切换音源试试":"音源没有返回可用曲目",null,null));return;
            }
            LinearLayout head=column();
            if (c!=null) {
                LinearLayout hero=row();pad(hero,20,6,20,8);
                add(hero,cover(c.cover,14,false),98,98);gap(hero,17);
                LinearLayout meta=column();
                TextView title=paragraph(c.name,18,WHITE);title.setMaxLines(3);title.setTypeface(Typeface.DEFAULT_BOLD);
                add(meta,title,FULL,WRAP);gap(meta,10);add(meta,text(c.migu?"咪咕音乐":"网易云音乐",13,DIM,false),FULL,WRAP);flex(hero,meta);
                add(head,hero,FULL,WRAP);gap(head,4);
                if(!p.description.isEmpty()){
                    TextView about=paragraph(p.description,13,DIM);about.setMaxLines(2);
                    about.setEllipsize(TextUtils.TruncateAt.END);pad(about,20,7,20,10);
                    click(about,()->about.setMaxLines(about.getMaxLines()==2?Integer.MAX_VALUE:2));add(head,about,FULL,WRAP);
                }
                if(c.kind==Kind.ARTIST){
                    LinearLayout albums=column();add(head,albums,FULL,WRAP);
                    a.work(()->Channels.artistAlbums(c),cards->a.discover.shelf(albums,"热门专辑",cards,null),()->{});
                }
                ImageView save=button(ic_listadd,"保存到我的歌单",WHITE,45,22,()->a.mine.copyList(c.name,p.songs,p.more));
                add(hero,save,45,45);
                LinearLayout controls=section("歌曲列表","播放全部",()->a.start(p.songs,0));
                add(controls,button(ic_download,"下载已加载的歌曲",DIM,46,21,()->a.transfers.start(p.songs)),46,46);
                add(head,controls,FULL,48);
            }
            ListView list=list();list.addHeaderView(head,null,false);
            TextView next=text("加载更多",14,RED,true);next.setGravity(Gravity.CENTER);
            if (p.more) {
                LinearLayout footer=column();add(footer,next,FULL,54);list.addFooterView(footer,null,false);
            }
            BaseAdapter adapter=p.songs.isEmpty()?cardAdapter(p.lists):songAdapter(p.songs,null,c!=null&&c.kind==Kind.RANK);
            list.setAdapter(adapter);
            int[] page={1};
            click(next,()->{
                int n=page[0]+1;
                next.setEnabled(false);next.setText("加载中…");
                a.work(()->c==null?Catalog.search(term,mg,kind,n):Catalog.detail(c,n,db.account),extra->{
                    page[0]=n;
                    int before=adapter.getCount();
                    Set<String> ids=new HashSet<>();
                    for(Song s:p.songs) ids.add(s.key());
                    for(Song s:extra.songs) if(ids.add(s.key())) p.songs.add(s);
                    for(Catalog.Card item:p.lists) ids.add(item.id);
                    for(Catalog.Card item:extra.lists) if(ids.add(item.id)) p.lists.add(item);
                    p.more=extra.more && adapter.getCount()>before;
                    next.setVisibility(p.more?View.VISIBLE:View.GONE);next.setText("加载更多");next.setEnabled(true);
                    adapter.notifyDataSetChanged();
                },()->{next.setEnabled(true);next.setText("加载失败，点击重试");});
            });
            body.addView(list);
        },()->{
            body.removeAllViews();
            body.addView(message(ic_disc,"加载失败","请检查网络，或稍后重试。","重试",()->load(body,task,c)));
        });
    }
    private BaseAdapter cardAdapter(List<Catalog.Card> cards) {
        return new BaseAdapter() {
            public int getCount() {return cards.size();}
            public Object getItem(int i) {return cards.get(i);}
            public long getItemId(int i) {return i;}
            public View getView(int i,View old,ViewGroup parent) {
                Catalog.Card c=cards.get(i);
                LinearLayout line=row();pad(line,19,8,17,8);
                int size=c.kind==Kind.RANK?88:68;
                add(line,cover(c.cover,c.kind==Kind.ARTIST?size:12,false),size,size);gap(line,16);
                LinearLayout labels=column();
                TextView name=paragraph(c.name,16,WHITE);name.setTypeface(Typeface.DEFAULT_BOLD);
                name.setMaxLines(2);add(labels,name,FULL,WRAP);gap(labels,7);
                String info=c.info.isEmpty()?(c.migu?"咪咕音乐":"网易云音乐"):c.info;
                if(c.preview.isEmpty())add(labels,text(info,13,DIM,false),FULL,WRAP);
                else for(int n=0;n<c.preview.size();n++){
                    add(labels,text((n+1)+"   "+c.preview.get(n),12,n==0?WHITE:DIM,false),FULL,21);
                }
                flex(line,labels);
                if(c.preview.isEmpty())add(line,icon(ic_right,GRAY,18),18,18);
                click(line,()->open(c));return line;
            }
        };
    }
    View rows(View header,List<Song> songs,String library,boolean rank,View footer) {
        ListView list=list();
        if(header!=null) list.addHeaderView(header,null,false);
        if(footer!=null) list.addFooterView(footer,null,false);
        list.setAdapter(songAdapter(songs,library,rank));return list;
    }
    void highlight(View view) {
        if(view instanceof ListView) {
            ListView list=(ListView)view;
            for (int i=0;i<list.getChildCount();i++) {
                Object tag=list.getChildAt(i).getTag();
                if(tag instanceof SongRow) ((SongRow)tag).highlight();
            }
        } else if(view instanceof ViewGroup) {
            ViewGroup parent=(ViewGroup)view;
            for (int i=0;i<parent.getChildCount();i++) highlight(parent.getChildAt(i));
        }
    }
    private class SongRow {
        final LinearLayout line=row();
        final TextView number=text("",14,DIM,true),name=text("",16,WHITE,true),info=text("",13,DIM,false);
        final ImageView art=cover("",10,false);
        Song song;
        int at;
        SongRow(boolean rank,List<Song> songs,String library) {
            line.setTag(this);pad(line,18,8,5,8);
            if (rank) add(line,number,32,WRAP);
            add(line,art,48,48);gap(line,13);
            LinearLayout labels=column();
            add(labels,name,FULL,WRAP);gap(labels,5);add(labels,info,FULL,WRAP);
            flex(line,labels);
            add(line,button(ic_more,"歌曲选项",DIM,46,20,()->a.mine.options(song,library)),46,46);
            click(line,()->a.start(songs,at));
            line.setOnLongClickListener(v->{a.mine.options(song,library);return true;});
        }
        void bind(int i,Song s) {
            at=i;song=s;
            number.setText(String.valueOf(i+1));number.setTextColor(i<3?RED:GRAY);
            name.setText(s.name);info.setText(s.artist+(s.album.isEmpty()||s.album.equals(s.name)?"":"  ·  "+s.album));
            Art.bind(art,s.cover,false);highlight();
        }
        void highlight() {
            Song now=a.player==null?null:a.player.current();
            name.setTextColor(now!=null&&now.key().equals(song.key())?RED:WHITE);
        }
    }
    View sample(List<Song> songs,int at) {
        SongRow row=new SongRow(false,songs,null);
        row.bind(at,songs.get(at));return row.line;
    }

    private BaseAdapter songAdapter(List<Song> songs,String library,boolean rank) {
        return new BaseAdapter() {
            public int getCount(){return songs.size();}
            public Object getItem(int i){return songs.get(i);}
            public long getItemId(int i){return i;}
            public View getView(int i,View old,ViewGroup parent) {
                SongRow row=old==null?new SongRow(rank,songs,library):(SongRow)old.getTag();
                row.bind(i,songs.get(i));return row.line;
            }
        };
    }

    private boolean focusSearch;
    void beginSearch() {focusSearch=true;query="";filter=Kind.SONG;a.resetSearch(a.migu);}
    View search() {
        LinearLayout page=column();add(page,sourceBar("搜索"),FULL,68);
        LinearLayout form=row();pad(form,18,4,16,10);
        LinearLayout field=row();pad(field,14,0,0,0);field.setBackground(box(CARD,16));
        add(field,icon(ic_find,GRAY,20),20,20);gap(field,8);
        EditText input=new EditText(a);
        input.setTextSize(15);input.setTextColor(WHITE);input.setHintTextColor(GRAY);
        input.setSingleLine();input.setBackground(null);input.setHint("歌曲、歌手、专辑或歌单");
        input.setImeOptions(EditorInfo.IME_ACTION_SEARCH);input.setText(query);input.setSelection(query.length());
        input.setPadding(0,dp(10),0,dp(10));
        flex(field,input);
        ImageView clear=button(ic_close,"清空关键词",DIM,42,16,()->input.setText(""));
        clear.setVisibility(query.isEmpty()?View.GONE:View.VISIBLE);
        add(field,clear,42,42);
        form.addView(field,new LinearLayout.LayoutParams(0,dp(46),1));gap(form,9);
        TextView go=text("搜索",15,RED,true);go.setGravity(Gravity.CENTER);add(form,go,47,45);
        add(page,form,FULL,WRAP);
        LinearLayout results=column();flex(page,results);
        Runnable submit=()->{
            String q=input.getText().toString().trim();
            if (q.isEmpty()) {a.toast("请输入歌名或歌手");return;}
            input.setTag(null);a.hideKeyboard();query=q;
            List<String> terms=history();terms.remove(q);terms.add(0,q);
            db.prefs.edit().putString("terms",new JSONArray(terms.subList(0,Math.min(8,terms.size()))).toString()).apply();
            results(results);
        };
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(100)});
        input.setOnEditorActionListener((v,action,e)->{submit.run();return true;});
        click(go,submit);
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            public void onTextChanged(CharSequence s,int start,int before,int count) {}
            public void afterTextChanged(Editable s) {
                clear.setVisibility(s.length()==0?View.GONE:View.VISIBLE);
                String term=s.toString().trim();
                Object key=new Object();input.setTag(key);
                if(term.isEmpty()){query="";suggestions(results,input,submit);return;}
                if(filter==Kind.DEVICE || term.length()>36) return;
                boolean mg=a.migu;
                input.postDelayed(()->{
                    if(input.getTag()!=key || !input.isShown())return;
                    a.work(()->Channels.suggest(term,mg),words->{
                        if(input.getTag()!=key || !input.isShown())return;
                        results.removeAllViews();
                        LinearLayout choices=column();flex(results,scroll(choices));
                        add(choices,suggestRow("搜索「"+term+"」",RED,submit),FULL,48);
                        for(String word:words.subList(0,Math.min(7,words.size())))
                            add(choices,suggestRow(word,WHITE,()->{input.setText(word);submit.run();}),FULL,49);
                    },()->{});
                },280);
            }
        });
        if (query.isEmpty()) suggestions(results,input,submit);else results(results);
        if(focusSearch){
            focusSearch=false;
            input.post(()->{input.requestFocus();a.getSystemService(android.view.inputmethod.InputMethodManager.class).showSoftInput(input,0);});
        }
        return page;
    }
    private View suggestRow(String title,int color,Runnable press) {
        LinearLayout line=row();pad(line,23,0,23,0);
        add(line,icon(ic_find,GRAY,17),17,17);gap(line,15);flex(line,text(title,15,color,false));
        click(line,press);return line;
    }
    void online() {if(filter==Kind.DEVICE) filter=Kind.SONG;}
    void find(String name,boolean mg) {find(name,mg,Kind.SONG);}
    void find(String name,boolean mg,Kind kind) {
        a.panel.close();query=name;filter=kind;a.resetSearch(mg);
    }
    private void results(LinearLayout container) {
        boolean mg=a.migu;Kind kind=filter;String term=query;
        container.removeAllViews();
        LinearLayout filters=row();pad(filters,18,2,18,10);
        for(Kind option:new Kind[]{Kind.SONG,Kind.LIST,Kind.ARTIST,Kind.ALBUM,Kind.DEVICE}) {
            boolean selected=option==kind;
            TextView label=text(option.label,15,selected?RED:DIM,true);
            label.setGravity(Gravity.CENTER);
            if(selected) label.setBackground(box(0x22ff716b,17));
            click(label,()->{filter=option;results(container);});
            filters.addView(label,new LinearLayout.LayoutParams(0,dp(35),1));
        }
        add(container,filters,FULL,WRAP);
        FrameLayout body=new FrameLayout(a);flex(container,body);
        if (kind==Kind.DEVICE) {
            String needle=term.toLowerCase(Locale.ROOT);
            List<Song> offline=db.downloads.completed();
            a.work(()->{
                List<Song> matches=db.songs(Library.LOCAL);matches.addAll(offline);
                matches.removeIf(s->!(s.name+" "+s.artist+" "+s.album).toLowerCase(Locale.ROOT).contains(needle));
                return matches;
            },matches->{
                if(matches.isEmpty()) body.addView(message(ic_folder,"没有匹配的本地歌曲","可在「我的」中添加本地文件，或先下载歌曲。","打开本地音乐",()->{
                    a.choose(3);a.mine.open(Library.LOCAL,"本地音乐");
                }));
                else body.addView(rows(null,matches,null,false,null));
            },()->a.toast("无法读取本地曲库"));
        } else load(body,()->Catalog.search(term,mg,kind,1),null);
    }
    private List<String> history() {
        List<String> out=new ArrayList<>();
        try {
            JSONArray terms=new JSONArray(db.prefs.getString("terms","[]"));
            for (int i=0;i<terms.length();i++) out.add(terms.getString(i));
        } catch(org.json.JSONException ignored) {}
        return out;
    }
    private void suggestions(LinearLayout container,EditText input,Runnable submit) {
        container.removeAllViews();
        LinearLayout content=column();flex(container,scroll(content));
        List<String> terms=history();
        if (!terms.isEmpty()) {
            LinearLayout header=section("搜索历史",null,null);
            add(header,button(ic_trash,"清空搜索历史",GRAY,42,18,()->{
                db.prefs.edit().remove("terms").apply();suggestions(container,input,submit);
            }),42,42);
            add(content,header,FULL,48);
            LinearLayout lane=row();pad(lane,19,0,8,0);
            for(String term:terms) {
                LinearLayout p=pill(0,term,CARD,DIM,13,()->{input.setText(term);submit.run();});
                add(lane,p,WRAP,35);gap(lane,9);
            }
            HorizontalScrollView scroller=new HorizontalScrollView(a);
            scroller.setHorizontalScrollBarEnabled(false);scroller.addView(lane);add(content,scroller,FULL,WRAP);gap(content,16);
        }
        add(content,section("热门搜索",null,null),FULL,48);
        boolean mg=a.migu;
        a.work(()->Catalog.hot(mg),termsHot->{
            LinearLayout line=null;
            for(int i=0;i<termsHot.size();i++) {
                if(i%2==0) {line=row();pad(line,20,0,13,0);add(content,line,FULL,49);}
                LinearLayout cell=row();
                add(cell,text(String.valueOf(i+1),15,i<3?RED:GRAY,true),28,WRAP);
                String word=termsHot.get(i);
                flex(cell,text(word,14,WHITE,false));pad(cell,0,0,9,0);
                click(cell,()->{input.setText(word);input.setSelection(word.length());submit.run();});
                line.addView(cell,new LinearLayout.LayoutParams(0,FULL,1));
            }
        },()->{TextView fail=text("暂时无法获取热搜，可直接输入关键词",14,DIM,false);pad(fail,20,4,20,0);add(content,fail,FULL,WRAP);});
    }
}
