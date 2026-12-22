using System;
using System.Drawing;
using System.IO;
using System.Linq;
using System.Threading.Tasks;
using System.Windows.Forms;
using Microsoft.VisualBasic.FileIO;
using Obj = System.Collections.Generic.Dictionary<string, object>;

sealed partial class MusicApp {
    void Event(PlayerWindow win, string channel, object value=null) {
        win?.Send(json.Serialize(new { @event=channel, value }));
    }
    void Command(string command) {
        if (command=="lyric" && locked) Lock(false);
        else Event(main,"system:command",command);
    }
    async Task OpenExtra(bool small) {
        var win = new PlayerWindow(this,small?"mini":"lyric",icon);
        var area=Screen.FromControl(main).WorkingArea;
        float dpi=main.ScaleFactor;
        int px(int n)=>(int)Math.Round(n*dpi);
        if (small) {
            mini=win;
            win.Size=win.MinimumSize=win.MaximumSize=new Size(px(378),px(108));
            win.Location=new Point(Math.Max(area.X,Math.Min(main.Left,area.Right-win.Width)),
                Math.Max(area.Y,Math.Min(main.Top,area.Bottom-win.Height)));
        } else {
            lyric=win;
            win.MinimumSize=new Size(px(320),px(90));
            win.Size=new Size(Math.Min(area.Width,px(820)),px(150));
            win.Location=new Point(area.X+(area.Width-win.Width)/2,area.Bottom-win.Height-px(50));
        }
        win.FormClosed += (s,e) => {
            if (exiting) return;
            if (small) { mini=null; main.Restore(); Event(main,"mini:exit"); }
            else { lyric=null; locked=false; Event(main,"lyric:closed"); }
        };
        var handle=win.Handle;
        try { await win.LoadPage(env,preload); }
        catch { if (!win.IsDisposed) { win.Close(); throw; } }
    }
    public async void Receive(PlayerWindow sender,string raw) {
        object id=null;
        try {
            var data=(Obj)json.DeserializeObject(raw);
            data.TryGetValue("id",out id);
            string ch=(string)data["channel"];
            var args=(object[])data["args"];
            object arg=args.Length>0?args[0]:null, value=null;
            if (sender!=main && !(sender==mini && (ch=="win:exit-mini" || ch=="mini:cmd" || ch=="mini:request"))
                && !(sender==lyric && (ch=="lyric:close" || ch=="lyric:is-locked" || ch=="lyric:lock" ||
                    ch=="lyric:cmd" || ch=="lyric:request" || ch=="lyric:is-open" || ch=="shortcuts:status")))
                throw new InvalidOperationException("窗口权限不足");
            switch(ch) {
                case "app:versions": value=new {app=version,electron="",chrome=env.BrowserVersionString,node=nodeVersion}; break;
                case "tray:status": value=new {ok=tray.Visible,menuItems=tray.ContextMenuStrip.Items.Cast<ToolStripItem>().Select(i=>i.Text).Where(t=>t!="").ToArray()}; break;
                case "shortcuts:status": value=new {media=mediaKeys,desktopLyric=lyricKey}; break;
                case "win:minimize": main.WindowState=FormWindowState.Minimized; break;
                case "win:is-maximized": value=main.WindowState==FormWindowState.Maximized; break;
                case "win:toggle-maximize":
                    main.UpdateArea();
                    main.WindowState=main.WindowState==FormWindowState.Maximized?FormWindowState.Normal:FormWindowState.Maximized;
                    value=main.WindowState==FormWindowState.Maximized; break;
                case "win:close": Post(main.Close); break;
                case "win:flushed":
                    if (!closing) return;
                    Write("-",new {windowBounds=main.LogicalBounds(),
                        maximized=main.WindowState==FormWindowState.Maximized}); return;
                case "win:save-failed": if (closing) Post(SaveFailed); return;
                case "win:enter-mini": if (mini==null) await OpenExtra(true); value=mini!=null; break;
                case "win:exit-mini": Post(()=>mini?.Close()); value=true; break;
                case "win:is-mini": value=mini!=null; break;
                case "mini:cmd": Event(main,"mini:cmd",arg); return;
                case "mini:request": Event(main,"mini:request-state"); return;
                case "mini:push": Event(mini,"mini:data",arg); return;
                case "lyric:push": Event(lyric,"lyric:data",arg); return;
                case "lyric:cmd": Event(main,"lyric:cmd",arg); return;
                case "lyric:request": Event(main,"lyric:window-ready"); return;
                case "lyric:is-open": value=lyric!=null; break;
                case "lyric:close": Post(()=>lyric?.Close()); value=false; break;
                case "lyric:is-locked": value=locked; break;
                case "lyric:lock": value=Lock(Equals(arg,true)); break;
                case "lyric:toggle":
                    if (lyric==null) { await OpenExtra(false); value=lyric!=null; }
                    else { Post(()=>lyric?.Close()); value=false; }
                    break;
                default:
                    if (sender!=main || !(id is int) || ch=="config:exit") throw new InvalidOperationException();
                    // Only the request namespace can cross from WebView to Node, never native replies.
                    Line("?"+raw.Replace("\n","").Replace("\r",""));
                    return;
            }
            if (id!=null) sender.Send(json.Serialize(new {id,value}));
        } catch(Exception e) {
            if (id!=null && !sender.IsDisposed) sender.Send(json.Serialize(new {id,error=e.Message}));
        }
    }

    async void FromService(string line) {
        if (line.Length==0) return;
        object id=null;
        try {
            if (line[0]!='!') { if (line[0]=='{') main.Send(line); return; }
            var msg=(Obj)json.DeserializeObject(line.Substring(1));
            msg.TryGetValue("id",out id);
            msg.TryGetValue("data",out object arg);
            var data=arg as Obj;
            object value=null;
            switch ((string)msg["op"]) {
                case "ready": Initialize(data); return;
                case "failed": Failure("音乐服务初始化失败，请检查配置目录或改用便携包。"); return;
                case "closed": Finish(); return;
                case "saveFailed": SaveFailed(); return;
                case "media": Media.Files[(string)data["token"]]=(string)data["file"]; return;
                case "forget": Media.Files.Remove((string)arg); return;
                case "cover": await Task.Run(()=>Media.Thumbnail((string)data["name"],(string)data["bytes"])); break;
                case "choose":
                    using (var dialog=new FolderBrowserDialog{Description=(string)arg,ShowNewFolderButton=true}) {
                        bool ok=dialog.ShowDialog(main)==DialogResult.OK;
                        value=new {canceled=!ok,filePaths=ok?new[]{dialog.SelectedPath}:Array.Empty<string>()};
                    }
                    break;
                case "save":
                    using (var dialog=new SaveFileDialog{Title="另存歌单",FileName=(string)arg,Filter="歌单文件|*.json",
                        DefaultExt="json",AddExtension=true,OverwritePrompt=true,RestoreDirectory=true}) {
                        bool ok=dialog.ShowDialog(main)==DialogResult.OK;
                        value=new {canceled=!ok,filePath=ok?dialog.FileName:null};
                    }
                    break;
                case "cache":
                    value=await Task.Run(()=>{
                        var folder=Path.Combine(cache,"EBWebView","Default","Cache");
                        return Directory.Exists(folder)?new DirectoryInfo(folder).EnumerateFiles("*",System.IO.SearchOption.AllDirectories).Sum(f=>f.Exists?f.Length:0):0L;
                    }); break;
                case "trash":
                    FileSystem.DeleteFile((string)arg,UIOption.OnlyErrorDialogs,RecycleOption.SendToRecycleBin,UICancelOption.ThrowException);
                    break;
                case "shortcut": value=SetShortcut((string)arg); break;
                default: throw new InvalidOperationException();
            }
            if (!exiting) Write("!",new {id,value});
        } catch(Exception e) {
            if (exiting) return;
            if (id!=null) Write("!",new {id,error=e.Message});
            else Failure("音乐服务响应错误\n"+e.Message);
        }
    }
}
