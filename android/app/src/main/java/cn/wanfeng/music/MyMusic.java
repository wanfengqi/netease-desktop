package cn.wanfeng.music;

import android.app.AlertDialog;
import android.content.*;
import android.net.Uri;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.InputFilter;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Consumer;
import org.json.*;
import static cn.wanfeng.music.R.drawable.*;

final class MyMusic extends Ui {
    private static final int FILES=11, TREE=12, IMPORT=13, EXPORT=14;
    String openList,openTitle;
    boolean waitingPermission;

    MyMusic(MainActivity activity) {super(activity);}
    View page() {
        LinearLayout page=column();
        LinearLayout bar=title("我的音乐",null);
        add(bar,button(ic_download,"下载管理",WHITE,48,22,a::showDownloads),48,48);
        add(page,bar,FULL,68);
        LinearLayout body=column();
        a.accounts.card(body);
        LinearLayout tiles=row();pad(tiles,14,5,14,14);
        String[] codes={Library.LIKES,Library.RECENT,Library.LOCAL};
        String[] labels={"我喜欢的","最近播放","本地音乐"};
        int[] icons={ic_liked,ic_history,ic_folder},colors={RED,0xff89b5ff,0xff89d9b4};
        for(int i=0;i<codes.length;i++) {
            int index=i;
            LinearLayout tile=column();tile.setGravity(Gravity.CENTER_HORIZONTAL);tile.setBackground(box(CARD,17));
            pad(tile,2,16,2,14);
            add(tile,icon(icons[i],colors[i],26),26,26);gap(tile,10);
            add(tile,text(labels[i],14,WHITE,true),WRAP,WRAP);gap(tile,5);
            add(tile,text(db.count(codes[i])+" 首",12,DIM,false),WRAP,WRAP);
            click(tile,()->open(codes[index],labels[index]));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,WRAP,1);lp.setMargins(dp(5),0,dp(5),0);tiles.addView(tile,lp);
        }
        add(body,tiles,FULL,WRAP);
        tool(body,ic_download,"下载管理",db.downloads.completed().size()+" 首已下载",a::showDownloads);
        if(!db.account.userId.isEmpty())tool(body,ic_listadd,"网易云歌单","创建和收藏",a.discover::cloud);
        LinearLayout playlists=section("自建歌单",null,null);
        add(playlists,button(ic_add,"新建歌单",WHITE,44,21,()->create(null)),44,44);
        add(body,playlists,FULL,50);
        Map<String,String> all=db.lists();
        for(Map.Entry<String,String> item:all.entrySet()) {
            String key=item.getKey(),label=item.getValue();
            LinearLayout card=row();pad(card,19,7,7,7);
            ImageView thumb=icon(ic_queue,DIM,22);thumb.setBackground(box(CARD,12));pad(thumb,14,14,14,14);
            add(card,thumb,53,53);gap(card,14);
            LinearLayout captions=column();add(captions,text(label,16,WHITE,true),FULL,WRAP);gap(captions,4);
            add(captions,text(db.count(key)+" 首",13,DIM,false),FULL,WRAP);flex(card,captions);
            add(card,button(ic_more,"管理歌单",DIM,48,21,()->manage(key,label)),48,48);
            click(card,()->open(key,label));add(body,card,FULL,WRAP);
        }
        if (all.isEmpty()) {
            LinearLayout hint=row();pad(hint,19,0,19,7);
            LinearLayout create=row();create.setGravity(Gravity.CENTER);create.setBackground(box(CARD,14));
            add(create,icon(ic_listadd,RED,20),21,21);gap(create,9);add(create,text("新建第一个歌单",14,WHITE,true),WRAP,WRAP);
            click(create,()->create(null));add(hint,create,FULL,61);add(body,hint,FULL,WRAP);
        }
        gap(body,9);add(body,section("音乐工具",null,null),FULL,48);
        tool(body,ic_folder,"添加本地音乐","文件 / 文件夹",this::pickLocal);
        tool(body,ic_upload,"导入电脑歌单","JSON",this::importPlaylist);
        tool(body,ic_speaker,"播放与下载音质",a.accounts.qualityText(),a.accounts::quality);
        tool(body,ic_timer,"定时关闭",timerText(),this::timer);
        tool(body,ic_lyric,"桌面歌词",a.player!=null&&a.player.overlayEnabled()?"已开启":"已关闭",this::overlay);
        gap(body,23);
        TextView ver=text("晚风音乐   1.1.0",12,GRAY,false);ver.setGravity(Gravity.CENTER);add(body,ver,FULL,40);
        flex(page,scroll(body));return page;
    }
    private void tool(LinearLayout body,int icon,String label,String info,Runnable action) {
        LinearLayout l=row();pad(l,22,0,18,0);add(l,icon(icon,DIM,21),21,21);gap(l,15);
        flex(l,text(label,15,WHITE,false));add(l,text(info,13,GRAY,false),WRAP,WRAP);gap(l,7);
        add(l,icon(ic_right,GRAY,16),16,16);add(body,l,FULL,53);click(l,action);
    }
    void open(String id,String title) {
        openList=id;openTitle=title;boolean local=Library.LOCAL.equals(id),recent=Library.RECENT.equals(id);
        LinearLayout page=column(),bar=title(title,a::onBackPressed);
        if (local) add(bar,button(ic_add,"添加音乐",WHITE,46,23,this::pickLocal),46,46);
        else add(bar,button(ic_more,"更多操作",WHITE,46,22,()->manage(id,title)),46,46);
        add(page,bar,FULL,58);
        List<Song> songs=db.songs(id);
        if (songs.isEmpty()) {
            String hint=local?"选择音频文件，或扫描一个音乐文件夹。\n同名 .lrc 文件会随歌曲一起载入。":
                    recent?"播放过的音乐会出现在这里。":"在歌曲右侧的菜单里添加喜欢的音乐。";
            Runnable action=local?this::pickLocal:()->a.choose(2);
            add(page,message(local?ic_folder:ic_disc,"这里还没有歌曲",hint,local?"选择本地音乐":"去搜索",action),FULL,WRAP);
        } else {
            LinearLayout head=section(songs.size()+" 首歌曲","播放全部",()->a.start(songs,0));head.setMinimumHeight(dp(50));
            flex(page,a.browse.rows(head,songs,id,false,null));
        }
        a.detail(page);
    }
    void confirm(String title,String message,String action,Runnable callback) {
        new AlertDialog.Builder(a).setTitle(title).setMessage(message).setNegativeButton("取消",null)
                .setPositiveButton(action,(dialog,which)->callback.run()).show();
    }
    private void ask(String title,String initial,Consumer<String> done) {
        EditText name=new EditText(a);name.setSingleLine();name.setTextSize(17);name.setHint("歌单名称");
        name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(60)});name.setText(initial);name.selectAll();
        LinearLayout wrap=column();pad(wrap,23,12,23,0);add(wrap,name,FULL,WRAP);
        AlertDialog d=new AlertDialog.Builder(a).setTitle(title).setView(wrap)
                .setPositiveButton("确定",null).setNegativeButton("取消",null).show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String value=name.getText().toString().trim();
            if(value.isEmpty()) {name.setError("请输入歌单名称");return;}
            d.dismiss();done.accept(value);
        });
    }
    void copyList(String title,List<Song> songs,boolean more) {
        ask("保存"+(more?"已加载的 ":" ")+songs.size()+" 首到新歌单",title,name->{
            db.create(name,songs);a.toast("已保存到「我的音乐」");
        });
    }
    private void create(Song song) {
        ask("新建歌单","",name->{
            db.create(name,song==null?Collections.emptyList():Collections.singletonList(song));
            a.refreshMine();a.toast("已创建「"+name+"」");
        });
    }
    private void manage(String id,String title) {
        Sheet menu=new Sheet(title);
        if(db.count(id)>0) {
            menu.item(ic_download,"下载歌单",()->a.transfers.start(db.songs(id)));
            menu.item(ic_upload,"导出为电脑歌单",()->exportPlaylist(id,title));
        }
        if(Library.RECENT.equals(id)) {
            menu.item(ic_trash,"清空播放历史",()->confirm("清空播放历史","仅清除本机的最近播放记录。","清空",()->{
                db.save(id,Collections.emptyList(),true);a.refreshMine();
            }));
        } else if (!Library.LIKES.equals(id)) {
            menu.item(ic_queue,"重命名",()->ask("重命名歌单",title,name->{
                db.rename(id,name);if(id.equals(openList)) openTitle=name;a.refreshMine();
            }));
            menu.item(ic_trash,"删除歌单",()->confirm("删除「"+title+"」","歌单删除后无法恢复，原始音频文件会保留。","删除",()->{
                db.delete(id);if(id.equals(openList)) a.onBackPressed();a.refreshMine();
            }));
        } else if (db.count(id)==0) {a.toast("收藏歌曲后即可导出");return;}
        menu.show();
    }
    void like(Song song) {
        boolean has=db.has(Library.LIKES,song);
        if (has) db.remove(Library.LIKES,song);else db.add(Library.LIKES,song);
        a.changed();a.refreshMine();a.toast(has?"已取消喜欢":"已加入我喜欢的");
    }
    private void addTo(Song s) {
        Sheet menu=new Sheet("添加到歌单",false);
        menu.item(ic_add,"新建歌单",()->create(s));
        LinearLayout choices=column();Map<String,String> lists=db.lists();
        for(Map.Entry<String,String> item:lists.entrySet()) {
            TextView t=text(item.getValue(),16,WHITE,false);pad(t,24,0,14,0);add(choices,t,FULL,52);
            click(t,()->{
                menu.dialog.dismiss();
                if(db.has(item.getKey(),s)) {a.toast("歌单已包含这首歌");return;}
                db.add(item.getKey(),s);a.toast("已加入「"+item.getValue()+"」");a.refreshMine();
            });
        }
        if(!lists.isEmpty()) add(menu.body,scroll(choices),FULL,Math.min(height()/2,52*lists.size()));
        menu.show();
    }
    void download(Song song) {
        Downloads.Item task=db.downloads.items.get(song.key());
        if(task!=null && (task.busy() || task.state==Downloads.DONE))a.showDownloads();
        else a.transfers.start(Collections.singletonList(song));
    }
    void options(Song song,String library) {
        Sheet menu=new Sheet(song.name+"  ·  "+song.label());
        boolean liked=db.has(Library.LIKES,song);
        menu.item(liked?ic_liked:ic_fav,liked?"取消喜欢":"加入我喜欢的",()->like(song));
        menu.item(ic_next,"下一首播放",()->{if(a.player!=null) a.player.playNext(song);});
        menu.item(ic_listadd,"添加到歌单",()->addTo(song));
        if(!song.local()) {
            boolean mg=Song.MG.equals(song.source);
            Downloads.Item task=db.downloads.items.get(song.key());
            String title=task==null?"下载歌曲":task.busy()?"下载中 · 查看进度":
                    task.state==Downloads.DONE?"已下载 · 管理文件":"重新下载";
            menu.item(ic_download,title,()->download(song));
            menu.item(ic_chat,"歌曲评论",()->new Comments(a,song).open());
            menu.item(ic_radio,"相似歌曲",()->a.discover.similar(song));
            menu.item(ic_artist,"歌手 · "+song.artist.split(" / ",2)[0],()->a.discover.credit(song,Catalog.Kind.ARTIST));
            if(!song.album.isEmpty())menu.item(ic_disc,"专辑 · "+song.album,()->a.discover.credit(song,Catalog.Kind.ALBUM));
            menu.item(ic_find,"用"+(mg?"网易云":"咪咕")+"搜索这首歌",()->a.browse.find(song.name,!mg));
        }
        if(library!=null && !library.equals(Library.LIKES)) menu.item(ic_trash,
            Library.LOCAL.equals(library)?"从曲库移除，保留原文件":"从列表移除",()->{db.remove(library,song);a.refreshMine();});
        menu.show();
    }
    String timerText() {
        return a.player==null || a.player.stopAt==0?"未设置":"剩余 "+Math.max(1,(a.player.stopAt-SystemClock.elapsedRealtime()+59999)/60000)+" 分钟";
    }
    void timer() {
        if(a.player==null) return;
        Sheet menu=new Sheet("定时关闭  ·  "+timerText());
        for(int min:new int[]{15,30,45,60,90,0}) menu.item(min==0?ic_close:ic_timer,min==0?"取消定时":min+" 分钟后暂停",()->{
            a.player.sleep(min);a.toast(min==0?"定时已取消":min+" 分钟后暂停播放");a.refreshMine();
        });
        menu.show();
    }
    void overlay() {
        if(a.player==null) return;
        if(a.player.overlayEnabled()) {a.player.overlay(false);a.toast("桌面歌词已关闭");a.refreshMine();return;}
        if(Settings.canDrawOverlays(a)) {a.player.overlay(true);a.toast("播放时显示桌面歌词，可上下拖动");a.refreshMine();return;}
        confirm("允许显示桌面歌词","开启后，播放时可以在其他应用上方看到歌词。可拖动歌词调整高度，点击右侧关闭。","去设置",()->{
            try {
                waitingPermission=true;
                a.startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+a.getPackageName())));
            } catch(ActivityNotFoundException e) {waitingPermission=false;a.toast("请在系统设置中启用悬浮窗");}
        });
    }

    private void launch(Intent intent,int code) {
        try {a.startActivityForResult(intent,code);}
        catch(ActivityNotFoundException e) {a.toast("未找到系统文件选择器");}
    }
    private void pickLocal() {
        Sheet menu=new Sheet("添加本地音乐");
        menu.item(ic_disc,"选择音频文件，可多选",()->launch(new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true)
            .addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION|Intent.FLAG_GRANT_READ_URI_PERMISSION),FILES));
        menu.item(ic_folder,"扫描文件夹，包含子目录和歌词",()->launch(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
            .addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION|Intent.FLAG_GRANT_READ_URI_PERMISSION),TREE));
        menu.show();
    }
    private void importPlaylist() {
        launch(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),IMPORT);
    }
    private void exportPlaylist(String id,String name) {
        List<Song> tracks=db.songs(id);
        int local=0;
        for(Song s:tracks) if(s.local()) local++;
        if(tracks.isEmpty() || local==tracks.size()) {a.toast("歌单中没有可跨设备导出的在线歌曲");return;}
        if(local>0) a.toast("已跳过 "+local+" 首本地音乐");
        db.prefs.edit().putString("exportId",id).putString("exportName",name).apply();
        launch(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/json").putExtra(Intent.EXTRA_TITLE,name.replaceAll("[\\\\/:*?\"<>|]","_")+".json"),EXPORT);
    }
    void picked(int request,Intent data) {
        Uri uri=data.getData();
        if (request==FILES || request==TREE) {
            List<Uri> files=new ArrayList<>();
            ClipData selected=data.getClipData();
            if(selected!=null) for(int i=0;i<selected.getItemCount();i++) {
                Uri u=selected.getItemAt(i).getUri(); if(u!=null) files.add(u);
            }
            else if(uri!=null) files.add(uri);
            a.toast("正在读取本地音乐…");
            a.work(()->{
                LocalFiles scanner=new LocalFiles(a.getApplicationContext());
                for(Uri file:files) scanner.read(file,request==TREE);
                db.save(Library.LOCAL,new ArrayList<>(scanner.tracks.values()),false);
                return scanner;
            },scanner->{
                a.toast("已读取 "+scanner.tracks.size()+" 首"+(scanner.skipped==0?"":"，跳过 "+scanner.skipped+" 项"));
                a.choose(3);open(Library.LOCAL,"本地音乐");
            },()->a.toast("读取失败，请重新选择文件或文件夹"));
        } else if(uri!=null && ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())) {
            if(request==IMPORT) a.work(()->{
                String raw=new String(Catalog.read(a.getContentResolver().openInputStream(uri),16*1024*1024),StandardCharsets.UTF_8);
                JSONObject json=new JSONObject(raw.trim().replaceFirst("^\uFEFF",""));
                List<Song> songs=Song.importList(json);
                if(songs.isEmpty()) return "没有可导入的在线歌曲";
                String name=Song.str(json,"name");if(name.isEmpty())name="导入的歌单";
                db.create(name.substring(0,Math.min(60,name.length())),songs);
                return "已导入 "+songs.size()+" 首，跳过 "+(json.getJSONArray("songs").length()-songs.size())+" 项";
            },msg->{a.toast(msg);a.choose(3);},()->a.toast("无法导入，请选择晚风音乐导出的 JSON 歌单"));
            if(request==EXPORT) a.work(()->{
                String id=db.prefs.getString("exportId",""),name=db.prefs.getString("exportName","歌单");
                JSONObject json=Song.exportList(name,db.songs(id));
                try(OutputStream out=a.getContentResolver().openOutputStream(uri,"wt")) {
                    if(out==null) throw new IOException();
                    out.write(json.toString(2).getBytes(StandardCharsets.UTF_8));
                }
                return "已导出 "+json.getInt("count")+" 首";
            },a::toast,()->a.toast("保存失败，请重新选择文件位置"));
        }
    }
}
