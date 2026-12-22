package cn.wanfeng.music;

import android.view.*;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;
import org.json.*;
import static cn.wanfeng.music.Song.str;
import static cn.wanfeng.music.R.drawable.*;

final class Comments extends Ui {
    private final Song song;
    private final List<JSONObject> hot=new ArrayList<>(),recent=new ArrayList<>();
    private final SimpleDateFormat time=new SimpleDateFormat("yyyy-MM-dd HH:mm",Locale.CHINA);
    private final FrameLayout host;
    private final TextView next;
    private final BaseAdapter adapter=new BaseAdapter(){
        public int getCount(){return shown.size();}
        public Object getItem(int at){return shown.get(at);}
        public long getItemId(int at){return at;}
        public View getView(int at,View old,ViewGroup parent){
            JSONObject c=shown.get(at),user=c.optJSONObject("user");
            if(old!=null && old.getTag()==c)return old;
            LinearLayout line=row();line.setTag(c);pad(line,18,13,19,0);line.setGravity(Gravity.TOP);
            String avatar=Catalog.trusted(str(user,"avatarUrl","middleIcon","smallIcon"));
            if(!avatar.isEmpty())add(line,cover(avatar,19,false),34,34);
            else add(line,icon(ic_artist,GRAY,28),34,34);
            gap(line,12);
            LinearLayout body=column(),info=row();flex(line,body);
            String nickname=str(user,"nickname","nickName");
            flex(info,text(nickname.isEmpty()?"音乐用户":nickname,14,DIM,true));
            String likes=str(c,"likedCount");
            if(likes.isEmpty())likes=str(c.optJSONObject("opNumItem"),"thumbNum");
            if(!likes.isEmpty() && !likes.equals("0"))add(info,text(likes+" 赞",12,GRAY,false),WRAP,WRAP);
            add(body,info,FULL,WRAP);gap(body,4);
            String date=c.optLong("time")>0?time.format(new Date(c.optLong("time"))):str(c,"commentTime");
            if(!date.isEmpty())add(body,text(date,11,GRAY,false),FULL,WRAP);
            gap(body,8);
            TextView content=paragraph(str(c,"content","commentInfo"),15,WHITE);
            content.setTextIsSelectable(true);add(body,content,FULL,WRAP);gap(body,16);
            View divider=new View(a);divider.setBackgroundColor(LINE);add(body,divider,FULL,1);return line;
        }
    };
    private List<JSONObject> shown=recent;
    private int offset;
    private String cursor="0";
    private boolean more;

    Comments(MainActivity a,Song song) {
        super(a);this.song=song;host=new FrameLayout(a);
        next=text("加载更多评论",14,RED,true);next.setGravity(Gravity.CENTER);
        click(next,this::fetch);
    }
    void open(){
        LinearLayout page=column();add(page,title("歌曲评论",a::onBackPressed),FULL,56);
        LinearLayout lead=row();pad(lead,18,6,17,9);add(lead,cover(song.cover,9,false),45,45);gap(lead,12);
        LinearLayout names=column();flex(lead,names);add(names,text(song.name,16,WHITE,true),FULL,WRAP);gap(names,5);
        add(names,text(song.artist+"  ·  "+song.label(),12,DIM,false),FULL,WRAP);
        add(lead,button(ic_circleplay,"播放这首歌",WHITE,44,26,()->{
            if(a.player!=null && a.player.current()!=null && a.player.current().key().equals(song.key())) {
                if(!a.player.active())a.player.toggle();
            } else a.start(Collections.singletonList(song),0);
            a.panel.open();
        }),44,44);
        add(page,lead,FULL,WRAP);flex(page,host);a.detail(page);fetch();
    }
    private void addRows(List<JSONObject> target,JSONArray rows){
        Set<String> ids=new HashSet<>();
        for(JSONObject old:target)ids.add(str(old,"commentId"));
        if(rows!=null)for(int n=0;n<rows.length();n++){
            JSONObject c=rows.optJSONObject(n);
            if(!str(c,"content","commentInfo").isEmpty() && ids.add(str(c,"commentId")))target.add(c);
        }
    }
    private void fetch(){
        boolean first=offset==0;
        if(first){host.removeAllViews();host.addView(loading());}
        next.setEnabled(false);next.setText("加载中…");
        a.work(()->Channels.comments(song,offset,cursor),data->{
            int before=recent.size(),total=data.optInt("total",data.optInt("commentNums"));
            if(first)addRows(hot,data.optJSONArray("hotComments"));
            JSONArray rows=data.optJSONArray("comments");
            addRows(recent,rows);
            if(rows!=null && rows.length()>0){
                cursor=str(rows.optJSONObject(rows.length()-1),"commentId");
                offset+=rows.length();
            }
            more=recent.size()>before && data.optBoolean("more",offset<total) && !cursor.isEmpty();
            if(first)show(total);
            next.setEnabled(true);next.setText("加载更多评论");update();
        },()->{
            if(first){
                host.removeAllViews();host.addView(message(ic_chat,"暂时无法读取评论","检查网络后再试","重试",this::fetch));
            } else {next.setEnabled(true);next.setText("加载失败，点此重试");}
        });
    }
    private void update(){
        next.setVisibility(more && shown==recent?View.VISIBLE:View.GONE);
        adapter.notifyDataSetChanged();
    }
    private void show(int total){
        host.removeAllViews();
        if(hot.isEmpty() && recent.isEmpty()){
            host.addView(message(ic_chat,"暂无评论","音源还没有提供公开评论。",null,null));return;
        }
        LinearLayout page=column(),tabs=row();pad(tabs,19,0,12,0);
        flex(tabs,text(total>0?"评论 "+total:"评论",17,WHITE,true));
        ListView list=list();
        if(!hot.isEmpty() && !recent.isEmpty()){
            TextView popular=text("热门",14,WHITE,true),latest=text("最新",14,GRAY,true);
            for(TextView t:new TextView[]{popular,latest}){
                t.setGravity(Gravity.CENTER);add(tabs,t,51,44);
                click(t,()->{
                    shown=t==popular?hot:recent;
                    popular.setTextColor(shown==hot?WHITE:GRAY);latest.setTextColor(shown==hot?GRAY:WHITE);
                    list.setSelection(0);update();
                });
            }
        }
        shown=hot.isEmpty()?recent:hot;
        add(page,tabs,FULL,47);
        LinearLayout footer=column();add(footer,next,FULL,54);list.addFooterView(footer,null,false);
        list.setAdapter(adapter);flex(page,list);host.addView(page);
    }
}
