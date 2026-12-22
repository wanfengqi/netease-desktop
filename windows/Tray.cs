using System;
using System.Collections.Generic;
using System.Runtime.InteropServices;
using System.Windows.Forms;

sealed partial class MusicApp {
    [DllImport("user32.dll")] static extern bool RegisterHotKey(IntPtr hwnd,int id,uint modifiers,int key);
    [DllImport("user32.dll")] static extern bool UnregisterHotKey(IntPtr hwnd,int id);
    [DllImport("user32.dll",EntryPoint="GetWindowLongW")] static extern int GetStyle(IntPtr hwnd,int index);
    [DllImport("user32.dll",EntryPoint="SetWindowLongW")] static extern int SetStyle(IntPtr hwnd,int index,int value);
    readonly Dictionary<string,object> mediaKeys=new Dictionary<string,object>();
    readonly string[] mediaCommands={"toggle","next","prev"};
    NotifyIcon tray;
    int lyricId;
    string accelerator;
    object lyricKey;

    bool Lock(bool value) {
        if (lyric==null) return false;
        locked=value;
        int style=GetStyle(lyric.Handle,-20);
        SetStyle(lyric.Handle,-20,value?style|0x80020:style&~0x20);
        Event(lyric,"lyric:locked",value);
        return value;
    }
    public void Hotkey(int id) {
        if (id==lyricId && id!=0) Command("lyric");
        else if (id>=1 && id<=3) Command(mediaCommands[id-1]);
    }
    static object Result(bool ok,string accelerator) => new {ok,accelerator,error=ok?"":"快捷键可能被其他应用占用"};
    object SetShortcut(string value) {
        if (value==accelerator) return lyricKey;
        var keys=value.Split('+');
        uint modifiers=0x4000;
        for (int i=0;i<keys.Length-1;i++) {
            uint flag=keys[i] switch {
                "Ctrl"=>2u,"Alt" or "Option"=>1u, "Shift"=>4u, "Super" or "Meta" or "Command"=>8u, _=>0u
            };
            if (flag==0 || (modifiers&flag)!=0) return new {ok=false,error="修饰键重复或无效"};
            modifiers|=flag;
        }
        string name=keys[keys.Length-1];
        Keys key=name switch {
            "Plus"=>Keys.Oemplus,"Minus"=>Keys.OemMinus,"Esc"=>Keys.Escape,"Backspace"=>Keys.Back,
            _=>(Keys)Enum.Parse(typeof(Keys),name.Length==1 && char.IsDigit(name[0])?"D"+name:name)
        };
        int next=lyricId==100?101:100;
        if (!RegisterHotKey(main.Handle,next,modifiers,(int)key)) return Result(false,value);
        if (lyricId!=0) UnregisterHotKey(main.Handle,lyricId);
        lyricId=next; accelerator=value;
        return lyricKey=Result(true,value);
    }
    void InitTray(string shortcut) {
        Keys[] media={Keys.MediaPlayPause,Keys.MediaNextTrack,Keys.MediaPreviousTrack};
        for (int i=0;i<media.Length;i++) {
            string label=media[i].ToString();
            mediaKeys[label]=Result(RegisterHotKey(main.Handle,i+1,0x4000,(int)media[i]),label);
        }
        lyricKey=SetShortcut(shortcut);
        var menu=new ContextMenuStrip();
        menu.Items.Add("显示 / 隐藏播放器",null,(s,e)=>{
            var win=mini??main;
            if (win.Visible && win.WindowState!=FormWindowState.Minimized) {
                win.Hide(); Command("background");
            } else Present();
        });
        menu.Items.Add("播放 / 暂停",null,(s,e)=>Command("toggle"));
        menu.Items.Add("上一首",null,(s,e)=>Command("prev"));
        menu.Items.Add("下一首",null,(s,e)=>Command("next"));
        menu.Items.Add("桌面歌词 / 解锁",null,(s,e)=>Command("lyric"));
        menu.Items.Add(new ToolStripSeparator());
        menu.Items.Add("退出",null,(s,e)=>main.Close());
        tray=new NotifyIcon {Icon=icon,Text=Title,ContextMenuStrip=menu,Visible=true};
        tray.MouseClick += (s,e)=>{if (e.Button==MouseButtons.Left) Present();};
    }
}
