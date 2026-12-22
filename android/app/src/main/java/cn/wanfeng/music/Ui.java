package cn.wanfeng.music;

import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.Build;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import static cn.wanfeng.music.R.drawable.*;

class Ui {
    static final int FULL=-1, WRAP=-2;
    static final int BG=0xff111216, BASE=0xff191a20, CARD=0xff212228, LIGHT=0xff2d2e35;
    static final int WHITE=0xfff8f8fa, DIM=0xffa6a7b1, GRAY=0xff898b98, RED=0xffff706b, LINE=0x16ffffff;
    final MainActivity a;
    final Library db;
    final float scale;
    Ui(MainActivity activity) {
        a=activity; db=Library.get(activity); scale=a.getResources().getDisplayMetrics().density;
    }
    int dp(float value) {return Math.round(value*scale);}
    int width() {return (int)(a.getResources().getDisplayMetrics().widthPixels/scale);}
    boolean narrow(){return width()<300*a.getResources().getConfiguration().fontScale;}
    int height() {return (int)(a.getResources().getDisplayMetrics().heightPixels/scale);}
    GradientDrawable box(int color,int radius) {
        GradientDrawable d=new GradientDrawable();
        d.setCornerRadius(dp(radius));d.setColor(color);
        return d;
    }
    GradientDrawable gradient(int start,int end,int radius,GradientDrawable.Orientation orientation) {
        GradientDrawable d=new GradientDrawable(orientation,new int[]{start,end});
        d.setCornerRadius(dp(radius));return d;
    }
    LinearLayout column() {LinearLayout l=new LinearLayout(a); l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row() {LinearLayout l=new LinearLayout(a);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    void pad(View v,int l,int t,int r,int b) {v.setPadding(dp(l),dp(t),dp(r),dp(b));}
    void add(ViewGroup parent,View child,int w,int h) {
        parent.addView(child,w<0?w:dp(w),h<0?h:dp(h));
    }
    void place(FrameLayout parent,View view,int w,int h,int gravity,int x,int y) {
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(w<0?w:dp(w),h<0?h:dp(h),gravity);
        lp.setMargins(dp(x),dp(y),dp(x),dp(y));parent.addView(view,lp);
    }
    void flex(LinearLayout parent,View child) {
        boolean col=parent.getOrientation()==LinearLayout.VERTICAL;
        parent.addView(child,new LinearLayout.LayoutParams(col?FULL:0,col?0:WRAP,1));
    }
    void gap(LinearLayout v,int space) {
        boolean col=v.getOrientation()==LinearLayout.VERTICAL;
        add(v,new Space(a),col?1:space,col?space:1);
    }
    void click(View v,Runnable action) {
        v.setFocusable(true);
        v.setOnClickListener(view->action.run());
        if (!(v instanceof ImageView))
            v.setForeground(new RippleDrawable(ColorStateList.valueOf(0x25ffffff),null,box(WHITE,14)));
        else v.setForeground(new RippleDrawable(ColorStateList.valueOf(0x25ffffff),null,box(WHITE,36)));
    }
    TextView text(String value,int size,int color,boolean bold) {
        TextView t=new TextView(a);
        t.setText(value);t.setTextSize(size);t.setTextColor(color);
        t.setIncludeFontPadding(false);t.setGravity(Gravity.CENTER_VERTICAL);
        t.setSingleLine();t.setEllipsize(TextUtils.TruncateAt.END);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }
    TextView paragraph(String value,int size,int color) {
        TextView t=text(value,size,color,false); t.setSingleLine(false);t.setLineSpacing(dp(3),1f);return t;
    }
    ImageView icon(int resource,int color,int content) {
        ImageView v=new ImageView(a);
        v.setImageResource(resource); v.setColorFilter(color);v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        v.setAdjustViewBounds(false);
        v.setMinimumWidth(dp(content));v.setMinimumHeight(dp(content));return v;
    }
    ImageView button(int res,String label,int color,int extent,int size,Runnable action) {
        ImageView v=icon(res,color,size);
        v.setContentDescription(label);int p=(extent-size)/2; pad(v,p,p,p,p);
        v.setMinimumWidth(dp(extent));v.setMinimumHeight(dp(extent));
        click(v,action);return v;
    }
    ImageView cover(String url,int radius,boolean large) {
        ImageView image=new ImageView(a);image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setBackground(box(CARD,radius));image.setClipToOutline(true);Art.bind(image,url,large);
        return image;
    }
    LinearLayout pill(int res,String title,int fill,int color,int size,Runnable tap) {
        LinearLayout l=row(); l.setGravity(Gravity.CENTER); l.setBackground(box(fill,30));
        pad(l,13,0,13,0);
        if (res!=0) {add(l,icon(res,color,size+3),size+3,size+3);gap(l,5);}
        add(l,text(title,size,color,true),WRAP,WRAP);click(l,tap);return l;
    }
    LinearLayout section(String name,String link,Runnable action) {
        LinearLayout header=row();pad(header,20,0,16,0);
        flex(header,text(name,19,WHITE,true));
        if (link!=null) {
            LinearLayout more=row();
            boolean play=link.equals("播放全部");
            if(play){add(more,icon(ic_circleplay,DIM,16),16,16);gap(more,5);}
            add(more,text(link,13,DIM,false),WRAP,WRAP);
            if(!play && action!=null){gap(more,3);add(more,icon(ic_right,GRAY,15),15,15);}
            pad(more,5,0,4,0);add(header,more,WRAP,44);
            if(action!=null) click(more,action);
        }
        return header;
    }
    LinearLayout title(String name,Runnable back) {
        LinearLayout bar=row();pad(bar,back==null?20:3,0,8,0);
        if (back!=null) add(bar,button(ic_back,"返回",WHITE,46,24,back),46,46);
        flex(bar,text(name,back==null?25:19,WHITE,true));
        return bar;
    }
    LinearLayout message(int res,String headline,String tip,String label,Runnable action) {
        LinearLayout l=column();l.setGravity(Gravity.CENTER_HORIZONTAL);pad(l,26,42,26,32);
        ImageView i=icon(res,RED,27);pad(i,14,14,14,14);i.setBackground(box(0x20ff726c,40));add(l,i,60,60);
        gap(l,16);TextView h=text(headline,17,WHITE,true);add(l,h,WRAP,WRAP);
        gap(l,8);TextView t=paragraph(tip,14,DIM);t.setGravity(Gravity.CENTER);add(l,t,WRAP,WRAP);
        if (label!=null) {gap(l,22);add(l,pill(0,label,RED,BG,14,action),WRAP,42);}
        return l;
    }
    View loading() {
        LinearLayout l=column();l.setGravity(Gravity.CENTER);pad(l,0,56,0,48);
        ProgressBar p=new ProgressBar(a);
        p.setIndeterminateTintList(ColorStateList.valueOf(RED));
        add(l,p,28,28);gap(l,14);add(l,text("正在加载",13,DIM,false),WRAP,WRAP);return l;
    }
    ListView list() {
        ListView list=new ListView(a);
        list.setDivider(null);list.setVerticalScrollBarEnabled(false);list.setCacheColorHint(Color.TRANSPARENT);
        list.setSelector(new ColorDrawable(0));list.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        return list;
    }
    ScrollView scroll(View content) {
        ScrollView sv=new ScrollView(a);sv.setVerticalScrollBarEnabled(false);
        sv.addView(content,new ScrollView.LayoutParams(FULL,WRAP));return sv;
    }
    HorizontalScrollView lane(LinearLayout row) {
        HorizontalScrollView scroll=new HorizontalScrollView(a);
        scroll.setHorizontalScrollBarEnabled(false);scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.addView(row);return scroll;
    }
    class Sheet {
        final Dialog dialog=new Dialog(a);
        final LinearLayout body=column();
        final TextView heading;
        Sheet(String title) {this(title,true);}
        Sheet(String title,boolean scrollable) {
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            LinearLayout wrap=column();
            GradientDrawable background=box(0xff202127,0);
            int r=dp(24);background.setCornerRadii(new float[]{r,r,r,r,0,0,0,0});wrap.setBackground(background);
            wrap.setGravity(Gravity.CENTER_HORIZONTAL);pad(wrap,0,10,0,14);
            View handle=new View(a);handle.setBackground(box(0x44ffffff,4));add(wrap,handle,36,4);
            LinearLayout bar=row();pad(bar,22,6,8,2);
            heading=text(title,18,WHITE,true);flex(bar,heading);
            add(bar,button(ic_close,"关闭",DIM,44,20,dialog::dismiss),44,44);add(wrap,bar,FULL,58);
            body.setPadding(0,0,0,dp(6));
            add(wrap,scrollable?scroll(body):body,FULL,WRAP);
            dialog.setContentView(wrap);
        }
        void item(int res,String label,Runnable task) {
            LinearLayout l=row();pad(l,22,0,18,0);add(l,icon(res,DIM,22),22,22);gap(l,16);
            flex(l,text(label,16,WHITE,false));add(body,l,FULL,53);
            click(l,()->{dialog.dismiss();task.run();});
        }
        void show() {
            Window w=dialog.getWindow();
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setGravity(Gravity.BOTTOM);
            w.setDimAmount(.54f);
            w.setNavigationBarColor(0xff202127);
            dialog.show();
            w.setLayout(FULL,WRAP);
        }
    }
}
