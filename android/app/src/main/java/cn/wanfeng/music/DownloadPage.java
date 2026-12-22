package cn.wanfeng.music;

import android.app.AlertDialog;
import android.content.*;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.view.*;
import android.widget.*;
import java.util.*;
import static cn.wanfeng.music.R.drawable.*;

final class DownloadPage extends Ui {
    static final int DIRECTORY=15;
    private final Downloads jobs;
    private List<Song> pending;
    private TextView directory;
    private int filter;

    DownloadPage(MainActivity a){super(a);jobs=db.downloads;}
    boolean showing(){return jobs.listener!=null;}
    private void folder(List<Song> songs){
        pending=songs;
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            .putExtra(DocumentsContract.EXTRA_INITIAL_URI,DocumentsContract.buildDocumentUri("com.android.externalstorage.documents","primary:Music"));
        try{a.startActivityForResult(i,DIRECTORY);}
        catch(ActivityNotFoundException e){pending=null;a.toast("未找到文件夹选择器");}
    }
    void picked(Uri uri){
        List<Song> songs=pending;pending=null;
        if(uri==null)return;
        try {jobs.choose(uri);}
        catch(RuntimeException e){a.toast("此目录没有读写权限，请重新选择");return;}
        if(directory!=null)directory.setText(jobs.folderName());
        if(songs!=null) queue(songs);
        else a.toast("下载目录已设置");
    }
    void start(List<Song> songs){
        List<Song> todo=new ArrayList<>();
        Set<String> unique=new HashSet<>();
        for(Song s:songs){
            Downloads.Item i=jobs.items.get(s.key());
            if(!s.local() && unique.add(s.key()) && (i==null || (!i.busy() && i.state!=Downloads.DONE)))todo.add(s);
        }
        if(todo.isEmpty()){a.toast("歌曲已在本地或下载列表中");return;}
        Runnable go=()->{if(jobs.folder().isEmpty())folder(todo);else queue(todo);};
        String label="下载 "+todo.size()+" 首歌曲";
        String note="仅保存音源授权的完整歌曲，跳过已下载、本地和重复曲目。";
        if((!db.account.saved() || db.account.invalid) && todo.stream().anyMatch(s->Song.NE.equals(s.source))){
            new AlertDialog.Builder(a).setTitle(label).setMessage("部分网易云歌曲需要登录才能下载。\n"+note)
                .setPositiveButton("先扫码登录",(d,i)->login(todo))
                .setNeutralButton("直接尝试",(d,i)->go.run()).setNegativeButton("取消",null).show();
        } else if(songs.size()>1) a.mine.confirm(label,note,"加入下载",go);
        else go.run();
    }
    private void login(List<Song> songs){
        a.accounts.showQr(()->a.mine.confirm("账号验证通过","继续下载选中的 "+songs.size()+" 首歌曲？","继续下载",()->{
            if(jobs.folder().isEmpty())folder(songs);else queue(songs);
        }));
    }
    private void queue(List<Song> songs){
        filter=0;
        int n=jobs.enqueue(songs);
        if(n==0){a.toast("歌曲已在下载列表中");return;}
        a.toast(n+" 首已加入下载");
        a.requestNotifications();
        a.showDownloads();
    }
    private void more(Downloads.Item i){
        Sheet sheet=new Sheet(i.song.name);
        if(i.busy())sheet.item(ic_close,"取消下载",()->jobs.cancel(i));
        else {
            if(i.state==Downloads.DONE){
                sheet.item(ic_play,"播放已下载的歌曲",()->play(i));
                sheet.item(ic_listadd,"歌曲选项",()->a.mine.options(i.song,null));
            } else {
                if(Song.NE.equals(i.song.source) && i.error.contains("登录"))
                    sheet.item(ic_artist,"扫码登录网易云",()->login(Collections.singletonList(i.song)));
                sheet.item(ic_download,"重新下载",()->start(Collections.singletonList(i.song)));
            }
            sheet.item(ic_close,"只移除记录，保留文件",()->jobs.remove(i));
            if(i.state==Downloads.DONE) sheet.item(ic_trash,"删除下载文件",()->a.mine.confirm(
                "永久删除这首歌的下载文件？",i.file+"\n此操作不能撤销。若只想清理列表，请选择「只移除记录」。","删除文件",()->{
                    a.work(()->{DownloadFile.delete(a,i);return true;},ok->{jobs.remove(i);a.toast("已删除下载文件");},
                        ()->a.toast("文件已变动或目录无权限，未删除"));
                }));
        }
        sheet.show();
    }
    private void play(Downloads.Item i){
        List<Song> list=jobs.completed();
        int at=list.indexOf(i.song);
        if(at>=0)a.start(list,at);
    }
    void open(){
        filter=0;
        LinearLayout page=column(),bar=title("下载管理",a::onBackPressed);
        ImageView cancel=button(ic_close,"取消全部下载",DIM,44,21,()->a.mine.confirm(
                "取消所有进行中的下载？","已经下载完成的文件会保留。","全部取消",jobs::cancelAll));
        add(bar,cancel,44,44);
        add(bar,button(ic_folder,"更改下载目录",WHITE,48,22,()->folder(null)),48,48);
        add(page,bar,FULL,58);
        LinearLayout location=row();pad(location,21,0,18,0);
        add(location,icon(ic_folder,DIM,19),19,19);gap(location,11);
        TextView locationText=text(jobs.folderName(),13,DIM,false);flex(location,locationText);
        add(location,icon(ic_right,GRAY,16),16,16);click(location,()->folder(null));
        add(page,location,FULL,44);
        LinearLayout tabs=row();pad(tabs,14,2,14,4);add(page,tabs,FULL,48);
        LinearLayout section=section("已下载","播放全部",()->{
            List<Song> saved=jobs.completed();
            if(saved.isEmpty())a.toast("还没有下载完成的歌曲");else a.start(saved,0);
        });
        add(page,section,FULL,46);
        LinearLayout fixes=row();pad(fixes,19,0,17,0);
        List<Song> failed=new ArrayList<>();
        TextView retry=text("重试失败任务",14,RED,true);flex(fixes,retry);
        click(retry,()->start(failed));
        TextView clean=text("清理记录",13,DIM,false);add(fixes,clean,WRAP,44);
        click(clean,()->a.mine.confirm("清理未完成的记录？","仅移除失败和已取消的记录，保留所有文件。","清理",jobs::clearStopped));
        add(page,fixes,FULL,46);
        List<Downloads.Item> visible=new ArrayList<>();
        ListView list=list();
        BaseAdapter adapter=new BaseAdapter(){
            public int getCount(){return visible.size();}
            public Object getItem(int pos){return visible.get(pos);}
            public long getItemId(int pos){return pos;}
            public View getView(int pos,View old,ViewGroup parent){
                Line line=old==null?new Line():(Line)old.getTag();
                line.bind(visible.get(pos));return line.row;
            }
        };
        list.setAdapter(adapter);flex(page,list);
        LinearLayout empty=message(ic_download,"还没有下载任务","在歌曲菜单中选择「下载歌曲」。仅保存音源授权的完整歌曲，下载完成后优先离线播放。","去发现",()->a.choose(0));
        View start=scroll(empty);flex(page,start);
        TextView none=text("",14,DIM,false);none.setGravity(Gravity.CENTER);flex(page,none);
        TextView[] pills=new TextView[4];
        String[] names={"全部","下载中","已完成","需处理"};
        Runnable refresh=()->{
            visible.clear();failed.clear();long size=0;int done=0,busy=0;
            for(Downloads.Item i:jobs.items.values()){
                if(i.busy())busy++;
                if(i.state==Downloads.FAILED)failed.add(i.song);
                if(i.state==Downloads.DONE){size+=i.bytes;done++;}
                if(filter==0 || filter==(i.busy()?1:i.state==Downloads.DONE?2:3))visible.add(i);
            }
            Collections.reverse(visible);
            for(int n=0;n<4;n++) {
                pills[n].setTextColor(n==filter?WHITE:DIM);
                pills[n].setBackground(n==filter?box(LIGHT,18):null);pills[n].setSelected(n==filter);
            }
            ((TextView)section.getChildAt(0)).setText("已下载 "+done+" 首"+(done==0?"":"  ·  "+Downloads.size(size)));
            section.setVisibility(done==0 || filter==3 || filter==1?View.GONE:View.VISIBLE);
            fixes.setVisibility(filter==3 && !visible.isEmpty()?View.VISIBLE:View.GONE);
            retry.setText(failed.isEmpty()?"已取消的任务":"重试 "+failed.size()+" 个失败任务");
            retry.setEnabled(!failed.isEmpty());retry.setTextColor(failed.isEmpty()?DIM:RED);
            list.setVisibility(visible.isEmpty()?View.GONE:View.VISIBLE);
            cancel.setVisibility(busy>1?View.VISIBLE:View.GONE);
            start.setVisibility(visible.isEmpty() && filter==0?View.VISIBLE:View.GONE);
            none.setVisibility(visible.isEmpty() && filter!=0?View.VISIBLE:View.GONE);
            none.setText(filter==1?"当前没有正在下载的歌曲":filter==2?"还没有下载完成的歌曲":"没有需要处理的任务");
            adapter.notifyDataSetChanged();
        };
        for(int n=0;n<4;n++){
            int which=n;
            TextView t=pills[n]=text(names[n],14,DIM,true);t.setGravity(Gravity.CENTER);
            click(t,()->{filter=which;refresh.run();});
            tabs.addView(t,new LinearLayout.LayoutParams(0,dp(35),1));
        }
        page.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(View v){directory=locationText;jobs.listener=refresh;refresh.run();}
            public void onViewDetachedFromWindow(View v){if(jobs.listener==refresh){jobs.listener=null;directory=null;}}
        });
        a.detail(page);
    }

    private final class Line{
        final LinearLayout row=row();
        final ImageView art=cover("",11,false),action;
        final TextView title=text("",15,WHITE,true),info=text("",12,DIM,false),status=text("",12,DIM,false);
        Downloads.Item item;
        Line(){
            action=button(ic_more,"管理下载",DIM,46,22,()->{if(item.busy())jobs.cancel(item);else more(item);});
            row.setTag(this);pad(row,18,9,6,9);add(row,art,52,52);gap(row,12);
            LinearLayout copy=column();add(copy,title,FULL,WRAP);gap(copy,3);add(copy,info,FULL,WRAP);gap(copy,3);
            add(copy,status,FULL,WRAP);flex(row,copy);add(row,action,46,48);
            click(row,()->{if(item.state==Downloads.DONE)play(item);else more(item);});
        }
        void bind(Downloads.Item i){
            if(item!=i){
                item=i;Art.bind(art,i.song.cover,false);title.setText(i.song.name);
                info.setText(i.song.label()+" · "+i.song.artist);
            }
            action.setImageResource(i.busy()?ic_close:ic_more);
            action.setContentDescription(i.busy()?"取消下载":"管理下载");
            status.setTextColor(i.state==Downloads.FAILED?RED:i.state==Downloads.DONE?0xff89d9b4:DIM);
            status.setText((i.state==Downloads.DONE?"已下载  ·  ":"")+i.label());
        }
    }
}
