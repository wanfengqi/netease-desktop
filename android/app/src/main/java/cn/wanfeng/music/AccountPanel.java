package cn.wanfeng.music;

import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import java.util.*;
import io.nayuki.qrcodegen.QrCode;
import static cn.wanfeng.music.R.drawable.*;

final class AccountPanel extends Ui {
    private final Account account;
    private String verifying="";
    private Sheet login;
    private Runnable afterLogin;
    private int generation;
    private long until;
    private ImageView code;
    private TextView hint;

    AccountPanel(MainActivity a) {super(a);account=db.account;}
    void card(LinearLayout body) {
        LinearLayout inset=row();pad(inset,18,2,18,13);
        LinearLayout box=row();box.setBackground(gradient(0xff3b3136,0xff25252e,18,
                android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT));
        pad(box,14,14,12,14);
        ImageView fox=cover("",14,false);add(box,fox,43,43);gap(box,11);
        LinearLayout identity=column();
        boolean saved=account.saved(),ok=saved&&!account.invalid&&!account.userId.isEmpty();
        String title=ok?account.nickname:"网易云音乐";
        String sub=account.invalid?"登录已失效，请重新扫码":!verifying.isEmpty()?verifying:
                ok?account.membership+"  ·  "+account.userId:saved?"点击重新验证":narrow()?"会员登录":"登录后使用会员权益";
        add(identity,text(title,narrow()?15:16,WHITE,true),FULL,WRAP);gap(identity,6);
        add(identity,text(sub,12,DIM,false),FULL,WRAP);flex(box,identity);gap(box,6);
        add(box,pill(0,saved?"管理":"扫码登录",saved?LIGHT:RED,WHITE,13,this::manage),WRAP,38);
        click(box,this::manage);add(inset,box,FULL,WRAP);add(body,inset,FULL,WRAP);
    }
    private void manage() {
        if(!account.saved()) {showQr();return;}
        Sheet menu=new Sheet("网易云音乐");
        menu.item(ic_disc,"重新验证账号",this::refresh);
        menu.item(ic_find,"重新扫码登录",this::showQr);
        menu.item(ic_close,"退出登录",()->a.mine.confirm("退出网易云音乐","清除本机登录信息，保留本机歌单和已下载的文件。","退出",()->{
            String session=account.forget();
            verifying="";
            a.accountChanged();a.toast("已退出登录");
            if(!session.isEmpty()) a.work(()->{Account.logout(session);return true;},ignored->{},()->{});
        }));
        menu.show();
    }
    void refresh(){refresh(null);}
    private void refresh(Runnable verified) {
        if(!account.saved()) return;
        verifying="正在验证账号…";a.refreshMine();
        a.work(()->{account.refresh();return true;},ok->{
            verifying="";a.accountChanged();
            if(verified!=null && !account.userId.isEmpty() && !account.invalid)verified.run();
        },()->{
            verifying="网络异常，点此重试";a.refreshMine();
        });
    }
    private static Bitmap qr(String key) {
        QrCode data=QrCode.encodeText("https://music.163.com/login?codekey="+key,QrCode.Ecc.MEDIUM);
        int unit=10,side=(data.size+8)*unit;
        int[] pixels=new int[side*side];
        Arrays.fill(pixels,0xffffffff);
        for(int y=0;y<data.size;y++) for(int x=0;x<data.size;x++) if(data.getModule(x,y)) {
            for(int i=0;i<unit;i++) {
                int first=((y+4)*unit+i)*side+(x+4)*unit;
                Arrays.fill(pixels,first,first+unit,0xff101116);
            }
        }
        return Bitmap.createBitmap(pixels,side,side,Bitmap.Config.ARGB_8888);
    }
    private void showQr(){showQr(null);}
    void showQr(Runnable verified) {
        afterLogin=verified;
        login=new Sheet("网易云音乐扫码登录");
        LinearLayout body=login.body;
        body.setGravity(Gravity.CENTER_HORIZONTAL);
        code=new ImageView(a);
        code.setContentDescription("使用网易云音乐扫描此二维码登录");
        int side=Math.min(214,Math.max(142,height()-365));
        add(body,code,side,side);gap(body,12);
        hint=text("",15,WHITE,true);add(body,hint,WRAP,30);
        TextView note=paragraph("使用网易云音乐扫一扫，或截图后从相册识别。\n只在官方应用内确认，请勿转发登录码。",13,DIM);
        note.setGravity(Gravity.CENTER);pad(note,12,6,12,12);add(body,note,FULL,WRAP);
        add(body,pill(0,"刷新二维码",LIGHT,WHITE,14,this::generate),WRAP,44);gap(body,8);
        login.dialog.setOnDismissListener(d->{generation++;login=null;code=null;hint=null;afterLogin=null;});
        login.show();generate();
    }
    void close() {generation++;if(login!=null) login.dialog.dismiss();}
    private boolean live(int n) {return n==generation && login!=null && login.dialog.isShowing();}
    private void generate() {
        int n=++generation;
        code.setImageDrawable(null);hint.setText("正在获取二维码…");
        a.work(Account::qrKey,key->{
            if(!live(n))return;
            until=SystemClock.elapsedRealtime()+120000;
            code.setImageBitmap(qr(key));hint.setText("等待扫码");later(n,key);
        },()->{if(live(n)) hint.setText("暂时连不上网易云，请刷新");});
    }
    private void later(int n,String key) {
        hint.postDelayed(()->{
            if(!live(n))return;
            if(SystemClock.elapsedRealtime()>=until) {expired();return;}
            a.work(()->Account.check(key),check->{
                if(!live(n))return;
                if(check.code==800 || SystemClock.elapsedRealtime()>=until) {expired();return;}
                if(check.code==803) {
                    if(account.accept(check)) {
                        Runnable verified=afterLogin;close();a.toast("授权成功，正在验证账号");refresh(verified);
                    }
                    else {code.setImageDrawable(null);hint.setText("未取得登录信息，请刷新重试");}
                    return;
                }
                if(check.code!=801 && check.code!=802) {expired();return;}
                hint.setText(check.code==802?"已扫码，请在网易云音乐内确认":"等待扫码");
                later(n,key);
            },()->{if(live(n)){hint.setText("网络异常，正在重新连接…");later(n,key);}});
        },2000);
    }
    private void expired(){code.setImageDrawable(null);hint.setText("二维码已失效，请刷新");}
    String qualityText() {
        return Account.NET_LABELS[account.selected(false)]+" / "+Account.MIGU_LABELS[account.selected(true)];
    }
    void quality() {
        Sheet s=new Sheet("播放与下载音质");
        s.item(ic_speaker,"网易云音乐  ·  "+Account.NET_LABELS[account.selected(false)],()->choose(false));
        s.item(ic_speaker,"咪咕音乐  ·  "+Account.MIGU_LABELS[account.selected(true)],()->choose(true));
        TextView note=paragraph("下次在线播放或新建下载时生效。实际音质以平台及账号权限为准，已下载的文件不变。",13,DIM);
        pad(note,21,8,21,12);add(s.body,note,FULL,WRAP);s.show();
    }
    private void choose(boolean mg) {
        String[] labels=mg?Account.MIGU_LABELS:Account.NET_LABELS;
        new AlertDialog.Builder(a).setTitle(mg?"咪咕音乐音质":"网易云音乐音质")
            .setSingleChoiceItems(labels,account.selected(mg),(d,i)->{
                account.select(mg,i);d.dismiss();a.refreshMine();a.toast("已选择"+labels[i]+"音质");
            }).setNegativeButton("取消",null).show();
    }
}
