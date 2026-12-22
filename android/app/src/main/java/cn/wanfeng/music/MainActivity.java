package cn.wanfeng.music;

import android.app.*;
import android.content.*;
import android.graphics.Insets;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import static cn.wanfeng.music.Ui.*;
import static cn.wanfeng.music.R.drawable.*;

public final class MainActivity extends Activity {
    private final ExecutorService io=Executors.newFixedThreadPool(4);
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final View[] pages=new View[4];
    private FrameLayout root,content;
    private LinearLayout nav;
    private View detail;
    private final ArrayDeque<View> parents=new ArrayDeque<>();
    private int tab;
    private boolean bound,wantsPlayer;
    boolean visible;
    Browse browse;
    Discover discover;
    MyMusic mine;
    AccountPanel accounts;
    DownloadPage transfers;
    PlayerPanel panel;
    PlayerService player;
    boolean migu;

    private final ServiceConnection connection=new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name,IBinder service) {
            player=((PlayerService.LocalBinder)service).get();
            player.listener=MainActivity.this::changed;
            player.uiVisible(visible);
            changed();
            if (wantsPlayer) {wantsPlayer=false;panel.open();}
        }
        @Override public void onServiceDisconnected(ComponentName name) {player=null; panel.close();}
    };
    private final Runnable ticker=new Runnable() {
        @Override public void run() {
            if (!visible) return;
            if(player==null || !player.active()) return;
            panel.tick();handler.postDelayed(this,400);
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        browse=new Browse(this);discover=new Discover(this);accounts=new AccountPanel(this);mine=new MyMusic(this);transfers=new DownloadPage(this);panel=new PlayerPanel(this);
        migu=browse.db.prefs.getBoolean("migu",false);
        wantsPlayer="cn.wanfeng.music.PLAYER".equals(getIntent().getAction()) || (state!=null && state.getBoolean("player"));
        root=new FrameLayout(this);root.setBackgroundColor(BG);
        LinearLayout shell=browse.column();
        content=new FrameLayout(this);browse.flex(shell,content);
        browse.add(shell,panel.mini(),FULL,WRAP);
        nav=browse.row();nav.setBackgroundColor(BASE);browse.add(shell,nav,FULL,61);
        root.addView(shell,new FrameLayout.LayoutParams(FULL,FULL));
        if (Build.VERSION.SDK_INT>=30) {
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v,insets)->{
                Insets safe=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                v.setPadding(safe.left,safe.top,safe.right,safe.bottom);
                return WindowInsets.CONSUMED;
            });
        }
        setContentView(root);
        choose(state==null?0:state.getInt("tab"));
        if(DownloadService.OPEN.equals(getIntent().getAction())) showDownloads();
        accounts.refresh();
        bound=bindService(new Intent(this,PlayerService.class),connection,BIND_AUTO_CREATE);
        if(Build.VERSION.SDK_INT>=33) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,this::onBackPressed);
    }
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);setIntent(intent);
        if(DownloadService.OPEN.equals(intent.getAction())) {showDownloads();return;}
        if ("cn.wanfeng.music.PLAYER".equals(intent.getAction())) {
            if (player!=null) panel.open();else wantsPlayer=true;
        }
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);out.putInt("tab",tab);out.putBoolean("player",panel.isOpen());
    }
    @Override protected void onStart() {
        super.onStart();visible=true;
        if (player!=null) player.uiVisible(true);
        changed();
    }
    @Override protected void onResume() {
        super.onResume();
        if (player!=null && mine.waitingPermission) {
            mine.waitingPermission=false;
            player.overlay(Settings.canDrawOverlays(this));
            toast(player.overlayEnabled()?"桌面歌词已开启":"未开启悬浮窗权限");refreshMine();
        }
    }
    @Override protected void onStop() {
        visible=false;panel.motion();handler.removeCallbacks(ticker);if (player!=null) {player.savePosition();player.uiVisible(false);}super.onStop();
    }
    @Override protected void onDestroy() {
        accounts.close();
        if (player!=null) player.listener=null;
        if (bound) unbindService(connection);
        io.shutdownNow();
        super.onDestroy();
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(request==DownloadPage.DIRECTORY) transfers.picked(result==RESULT_OK && data!=null?data.getData():null);
        else if (result==RESULT_OK && data!=null) mine.picked(request,data);
    }
    @Override public void onBackPressed() {
        hideKeyboard();
        if(panel.isOpen()){panel.close();return;}
        boolean reopen=detail!=null && detail.getTag()==panel;
        if(!parents.isEmpty()){detail=parents.pop();display(detail);}
        else if (detail!=null) {detail=null; mine.openList=null;if(tab==3)choose(3);else display(pages[tab]);}
        else if (tab!=0) choose(0);
        else moveTaskToBack(true);
        if(reopen)panel.open();
    }
    void toast(String msg) {Toast.makeText(this,msg,Toast.LENGTH_SHORT).show();}
    <T> void work(Callable<T> task, Consumer<T> success,Runnable error) {
        io.execute(()->{
            try {
                T data=task.call();
                runOnUiThread(()->{if(!isDestroyed()&&!isFinishing()) success.accept(data);});
            } catch(Exception e) {
                android.util.Log.w("Wanfeng","Request failed: "+e.getClass().getSimpleName());
                runOnUiThread(()->{if(!isDestroyed()&&!isFinishing()) error.run();});
            }
        });
    }
    void hideKeyboard() {
        View v=getCurrentFocus();
        if (v!=null) {
            getSystemService(InputMethodManager.class).hideSoftInputFromWindow(v.getWindowToken(),0);
            v.clearFocus();
        }
    }
    void resetSearch(boolean mg) {setSource(mg);pages[2]=null;choose(2);}
    void accountChanged() {
        if(!migu) {
            pages[0]=null;
            if(tab==0 && detail==null) choose(0);
        }
        refreshMine();
    }
    void changeHome() {pages[0]=null;choose(0);}
    void changeSource(boolean mg) {
        if(migu!=mg) {setSource(mg);choose(tab);}
    }
    private void setSource(boolean mg) {
        if(migu==mg) return;
        migu=mg; browse.online(); browse.db.prefs.edit().putBoolean("migu",mg).apply();
        pages[0]=pages[1]=pages[2]=null;
    }
    void choose(int id) {
        hideKeyboard();
        tab=id;detail=null;parents.clear();mine.openList=null;
        nav.removeAllViews();
        int[] ids={ic_home,ic_charts,ic_find,ic_library};
        String[] names={"发现","榜单","搜索","我的"};
        for(int i=0;i<ids.length;i++) {
            final int to=i;
            int color=i==tab?RED:GRAY;
            LinearLayout cell=browse.column();cell.setGravity(Gravity.CENTER);
            browse.add(cell,browse.icon(ids[i],color,23),23,23);browse.gap(cell,4);
            browse.add(cell,browse.text(names[i],11,color,i==tab),WRAP,WRAP);
            cell.setSelected(i==tab);cell.setContentDescription(names[i]);
            browse.click(cell,()->choose(to));nav.addView(cell,new LinearLayout.LayoutParams(0,FULL,1));
        }
        if(id==3) pages[id]=mine.page();
        if(pages[id]==null) pages[id]=id==0?browse.home():id==1?browse.charts():browse.search();
        display(pages[id]);
    }
    void refreshMine() {
        if(tab!=3) return;
        pages[3]=mine.page();
        if (detail==null) display(pages[3]);
        else if (mine.openList!=null && parents.isEmpty()) {detail=null;mine.open(mine.openList,mine.openTitle);}
    }
    void detail(View page) {
        hideKeyboard();
        if(panel.isOpen()){page.setTag(panel);panel.close();}
        if(detail!=null){
            if(parents.size()==8)parents.removeLast();
            parents.push(detail);
        }
        detail=page;display(page);
    }
    private void display(View page) {
        content.removeAllViews();
        content.addView(page,new FrameLayout.LayoutParams(FULL,FULL));
    }
    void showDownloads() {
        if(transfers.showing()){panel.close();return;}
        transfers.open();
    }
    void showPanel(View page) {
        hideKeyboard();root.getChildAt(0).setVisibility(View.INVISIBLE);
        root.addView(page,new FrameLayout.LayoutParams(FULL,FULL));
    }
    void hidePanel(View page) {root.removeView(page);root.getChildAt(0).setVisibility(View.VISIBLE);}
    void changed() {
        if (player==null) return;
        panel.update();
        handler.removeCallbacks(ticker);
        if(visible && player.active()) handler.postDelayed(ticker,400);
        browse.highlight(content);
    }
    void start(List<Song> queue,int at) {
        if(player==null) {toast("播放器正在启动");return;}
        player.startList(queue,at);
        requestNotifications();
    }
    void requestNotifications() {
        if (Build.VERSION.SDK_INT>=33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=
                android.content.pm.PackageManager.PERMISSION_GRANTED && !browse.db.prefs.getBoolean("notifyAsked",false)) {
            browse.db.prefs.edit().putBoolean("notifyAsked",true).apply();
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},8);
        }
    }
}
