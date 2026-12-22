using System;
using System.Diagnostics;
using System.Drawing;
using System.IO;
using System.Runtime.InteropServices;
using System.Security.Cryptography;
using System.Text;
using System.Threading;
using System.Web.Script.Serialization;
using System.Windows.Forms;
using Microsoft.Web.WebView2.Core;
using Obj = System.Collections.Generic.Dictionary<string, object>;

internal static class Program {
    [DllImport("user32.dll")] static extern bool SetProcessDpiAwarenessContext(IntPtr value);
    [DllImport("shell32.dll", CharSet=CharSet.Unicode)] static extern int SetCurrentProcessExplicitAppUserModelID(string id);
    [STAThread]
    static void Main() {
        SetProcessDpiAwarenessContext((IntPtr)(-4));
        SetCurrentProcessExplicitAppUserModelID("WanfengMusic.Windows");
        Application.EnableVisualStyles();
        Application.SetCompatibleTextRenderingDefault(false);
        var root = Environment.GetEnvironmentVariable("WANFENG_DATA_ROOT");
        try {
            string data = root ?? Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData);
            string cache = root ?? Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData);
            var name = @"Local\WanfengMusic-" + BitConverter.ToString(
                SHA256.Create().ComputeHash(Encoding.UTF8.GetBytes(Path.GetFullPath(data).ToUpperInvariant())));
            using var active = new Mutex(true, name, out bool owner);
            using var show = new EventWaitHandle(false, EventResetMode.AutoReset, name+"-show");
            if (!owner) { show.Set(); return; }
            using var app = new MusicApp(data, cache);
            var listener = ThreadPool.RegisterWaitForSingleObject(show, (_,__)=>app.Post(app.Present), null,-1,false);
            Application.Run(app);
            listener.Unregister(null);
        } catch(Exception e) {
            MusicApp.Error(e.Message);
        }
    }
}

sealed partial class MusicApp : ApplicationContext {
    const string Title = "晚风音乐";
    readonly string dir, previous, cache;
    readonly JavaScriptSerializer json = new JavaScriptSerializer {MaxJsonLength=96*1024*1024, RecursionLimit=128};
    readonly Process service = new Process();
    StreamWriter input;
    readonly PlayerWindow main;
    PlayerWindow mini, lyric;
    readonly Icon icon;
    CoreWebView2Environment env;
    readonly string preload;
    readonly string version = Application.ProductVersion;
    string nodeVersion;
    bool closing, exiting, maximized, locked;
    readonly System.Windows.Forms.Timer guard = new System.Windows.Forms.Timer {Interval=10000};
    public readonly LocalMedia Media;

    public MusicApp(string data, string cacheRoot) {
        dir=Path.Combine(data,"WanfengMusic");
        previous=Path.Combine(data,"netease-desktop-tide");
        cache=Path.Combine(cacheRoot,"WanfengMusic","WebView");
        Directory.CreateDirectory(dir);
        Media=new LocalMedia(dir,previous);
        preload=File.ReadAllText(Path.Combine(AppContext.BaseDirectory,"bridge.js"));
        icon=Icon.ExtractAssociatedIcon(Application.ExecutablePath);
        main=new PlayerWindow(this,"index",icon);
        main.FormClosing += (s,e) => {
            if (exiting || !main.Loaded) return;
            e.Cancel=true;
            if (closing) return;
            closing=true;
            guard.Start();
            Event(main,"host:close");
        };
        main.FormClosed += (s,e) => { exiting=true; ExitThread(); };
        guard.Tick += (s,e) => SaveFailed();
        bool minimized=false;
        main.Resize += (s,e) => {
            if (!main.Loaded || mini!=null) return;
            bool next=main.WindowState==FormWindowState.Minimized;
            if (minimized!=next) Command((minimized=next)?"background":"foreground");
        };
        var handle=main.Handle;
        Post(Start);
    }
    public void Post(Action action) {
        if (exiting || main.IsDisposed) return;
        try { main.BeginInvoke(new Action(()=>{ if (!exiting) action(); })); }
        catch (InvalidOperationException) { if (!exiting) throw; }
    }
    public static void Error(string message) {
        if (Environment.GetEnvironmentVariable("WANFENG_DATA_ROOT")!=null) Console.Error.WriteLine(message);
        else MessageBox.Show(message, Title, MessageBoxButtons.OK, MessageBoxIcon.Error);
    }
    public void Failure(string message) {
        if (exiting) return;
        exiting=true;
        Error(message);
        main.Close();
    }
    byte[] StorageKey() {
        string file=Path.Combine(dir,"user.key");
        if (File.Exists(file))
            return ProtectedData.Unprotect(File.ReadAllBytes(file),null,DataProtectionScope.CurrentUser);
        byte[] key=new byte[32];
        using (var rng=RandomNumberGenerator.Create()) rng.GetBytes(key);
        using var output=new FileStream(file,FileMode.CreateNew,FileAccess.Write,FileShare.None);
        byte[] data=ProtectedData.Protect(key,null,DataProtectionScope.CurrentUser);
        output.Write(data,0,data.Length);
        return key;
    }
    void Start() {
        try {
            string node=Path.Combine(AppContext.BaseDirectory,"runtime","node.exe");
            if (!File.Exists(node)) node=Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ProgramFiles),"nodejs","node.exe");
            if (!File.Exists(node) || FileVersionInfo.GetVersionInfo(node).FileMajorPart<22) {
                Failure("未找到 Node.js 22 或更高版本。请使用自带 Node.js 的晚风音乐便携包。"); return;
            }
            byte[] key=StorageKey();
            string script=Path.Combine(AppContext.BaseDirectory,"service.cjs");
            var start = new ProcessStartInfo(node, "\""+script+"\" \""+dir+"\" "+version) {
                UseShellExecute=false, CreateNoWindow=true, WorkingDirectory=AppContext.BaseDirectory,
                RedirectStandardInput=true, RedirectStandardOutput=true, RedirectStandardError=true,
                StandardOutputEncoding=Encoding.UTF8, StandardErrorEncoding=Encoding.UTF8
            };
            start.EnvironmentVariables.Remove("NODE_OPTIONS");
            start.EnvironmentVariables.Remove("NODE_PATH");
            service.StartInfo=start;
            service.EnableRaisingEvents=true;
            service.OutputDataReceived += (s,e) => { if (e.Data!=null) Post(()=>FromService(e.Data)); };
            service.ErrorDataReceived += (s,e) => { if (e.Data!=null && Environment.GetEnvironmentVariable("WANFENG_DATA_ROOT")!=null) Console.Error.WriteLine(e.Data); };
            service.Exited += (s,e) => Post(()=>Failure("音乐服务已退出，请重新打开晚风音乐。"));
            service.Start();
            input=new StreamWriter(service.StandardInput.BaseStream,new UTF8Encoding(false)){AutoFlush=true};
            service.BeginOutputReadLine();
            service.BeginErrorReadLine();
            Write("+",new {key=Convert.ToBase64String(key),previous});
        } catch(Exception e) { Failure("启动失败\n"+e.Message); }
    }
    void Write(string tag, object value) => Line(tag+json.Serialize(value));
    void Line(string value) {
        try { input.WriteLine(value); }
        catch(IOException) { Failure("无法连接音乐服务。"); }
    }
    static int Number(Obj d,string key,int fallback) =>
        d!=null && d.TryGetValue(key,out var n) && n is int i ? i : fallback;
    async void Initialize(Obj data) {
        try {
            nodeVersion=(string)data["node"];
            var b=data["bounds"] as Obj;
            maximized=Equals(data["maximized"],true);
            float dpi=main.ScaleFactor;
            int px(int v)=>(int)Math.Round(v*dpi);
            int x=Number(b,"x",int.MinValue),y=Number(b,"y",int.MinValue);
            bool valid=x!=int.MinValue && y!=int.MinValue;
            if (valid) { x=px(x); y=px(y); }
            var area=(valid?Screen.FromPoint(new Point(x,y)):Screen.PrimaryScreen).WorkingArea;
            main.MinimumSize=new Size(Math.Min(px(880)+8,area.Width),Math.Min(px(520)+8,area.Height));
            int w=Math.Min(area.Width,Math.Max(main.MinimumSize.Width,px(Number(b,"width",1240))+8));
            int h=Math.Min(area.Height,Math.Max(main.MinimumSize.Height,px(Number(b,"height",810))+8));
            main.Bounds=new Rectangle(valid?Math.Max(area.X,Math.Min(x,area.Right-w)):area.X+(area.Width-w)/2,
                valid?Math.Max(area.Y,Math.Min(y,area.Bottom-h)):area.Y+(area.Height-h)/2,w,h);
            main.UpdateArea();
            InitTray((string)data["shortcut"]);
            env=await PlayerWindow.EnvironmentAsync(cache);
            await main.LoadPage(env,preload);
        } catch(WebView2RuntimeNotFoundException) { Failure("未找到 Microsoft Edge WebView2 运行时。请安装后重试。"); }
        catch(Exception e) { Failure("窗口初始化失败\n"+e.Message); }
    }
    public void Ready(PlayerWindow win) {
        if (win==main) {
            if (maximized) main.WindowState=FormWindowState.Maximized;
            main.Show();
        } else if (win==mini) {
            mini.Show(); main.Hide(); Event(main,"mini:request-state");
        } else if (win==lyric) {
            lyric.Show(); Event(main,"lyric:window-ready");
        }
    }
    public void Present() { var target=mini??main; if (target.Loaded) { target.Restore(); Command("foreground"); } }
    void SaveFailed() {
        guard.Stop();
        closing=false;
        if (Environment.GetEnvironmentVariable("WANFENG_DATA_ROOT")!=null) { Failure("保存失败"); return; }
        if (MessageBox.Show("未能确认播放进度已保存，仍要退出吗？",Title,MessageBoxButtons.YesNo,
            MessageBoxIcon.Warning,MessageBoxDefaultButton.Button2)==DialogResult.Yes) Finish();
    }
    void Finish() { exiting=true; guard.Stop(); main.Close(); }
    protected override void Dispose(bool disposing) {
        if (disposing) {
            exiting=true; guard.Dispose();
            tray?.Dispose(); mini?.Dispose(); lyric?.Dispose(); main.Dispose(); icon?.Dispose();
            if (input!=null) {
                try { input.Close(); service.StandardInput.Close(); if (!service.WaitForExit(1800)) service.Kill(); }
                catch (Exception e) when (e is IOException || e is InvalidOperationException) { }
            }
            service.Dispose();
        }
        base.Dispose(disposing);
    }
}
