using System;
using System.Collections.Generic;
using System.Drawing;
using System.IO;
using System.Threading.Tasks;
using System.Windows.Forms;
using Microsoft.Web.WebView2.Core;
using Microsoft.Web.WebView2.WinForms;

sealed class PlayerWindow : Form {
    public const string Origin = "http://wanfeng.invalid";
    public readonly string Page;
    readonly WebView2 view;
    readonly MusicApp app;
    public bool Loaded { get; private set; }

    public PlayerWindow(MusicApp app, string page, Icon icon) {
        this.app = app;
        Page = page;
        Text = "晚风音乐" + (page == "index" ? "" : page == "mini" ? " · 迷你" : " · 桌面歌词");
        Icon = icon;
        FormBorderStyle = FormBorderStyle.None;
        StartPosition = FormStartPosition.Manual;
        AutoScaleMode = AutoScaleMode.None;
        TopMost = page != "index";
        ShowInTaskbar = page != "lyric";
        BackColor = Color.FromArgb(18,19,22);
        if (page == "lyric") BackColor = TransparencyKey = Color.FromArgb(2, 1, 4);
        if (page != "mini") Padding = new Padding(4);
        view = new WebView2 {
            Dock = DockStyle.Fill,
            DefaultBackgroundColor = page == "lyric" ? Color.Transparent : BackColor,
            AllowExternalDrop = false
        };
        Controls.Add(view);
    }

    public static Task<CoreWebView2Environment> EnvironmentAsync(string cache) {
        var media = new CoreWebView2CustomSchemeRegistration("local-media") {
            HasAuthorityComponent = true, TreatAsSecure = true, AllowedOrigins = new List<string>{Origin}
        };
        var options = new CoreWebView2EnvironmentOptions(
            "--disable-gpu-shader-disk-cache --autoplay-policy=no-user-gesture-required",
            "zh-CN", null, false, new List<CoreWebView2CustomSchemeRegistration>{media});
        return CoreWebView2Environment.CreateAsync(null, cache, options);
    }

    public async Task LoadPage(CoreWebView2Environment env, string preload) {
        var options = env.CreateCoreWebView2ControllerOptions();
        options.IsInPrivateModeEnabled = true;
        await view.EnsureCoreWebView2Async(env, options);
        if (IsDisposed) return;
        var web = view.CoreWebView2;
        var settings = web.Settings;
        settings.AreDefaultContextMenusEnabled = false;
        settings.AreDevToolsEnabled = false;
        settings.AreHostObjectsAllowed = false;
        settings.AreBrowserAcceleratorKeysEnabled = false;
        settings.IsStatusBarEnabled = false;
        settings.IsZoomControlEnabled = false;
        settings.IsSwipeNavigationEnabled = false;
        settings.IsNonClientRegionSupportEnabled = true;
        settings.IsPasswordAutosaveEnabled = false;
        settings.IsGeneralAutofillEnabled = false;
        string url = Origin + "/" + Page + ".html";
        web.SetVirtualHostNameToFolderMapping("wanfeng.invalid", Path.Combine(AppContext.BaseDirectory, "ui"),
            CoreWebView2HostResourceAccessKind.Deny);
        web.NavigationStarting += (s,e) => { if (e.Uri != url || Loaded) e.Cancel = true; };
        web.FrameNavigationStarting += (s,e) => e.Cancel = true;
        web.NewWindowRequested += (s,e) => e.Handled = true;
        web.DownloadStarting += (s,e) => e.Cancel = true;
        web.PermissionRequested += (s,e) => e.State = CoreWebView2PermissionState.Deny;
        web.WebMessageReceived += (s,e) => {
            if (e.Source == url && !IsDisposed) app.Receive(this, e.WebMessageAsJson);
        };
        web.AddWebResourceRequestedFilter("local-media://*", CoreWebView2WebResourceContext.All);
        web.WebResourceRequested += (s,e) => app.Media.Serve(env, e);
        web.NavigationCompleted += (s,e) => {
            if (Loaded || IsDisposed) return;
            if (!e.IsSuccess) { app.Failure("界面加载失败 " + e.WebErrorStatus); return; }
            Loaded = true;
            app.Ready(this);
        };
        await web.AddScriptToExecuteOnDocumentCreatedAsync(preload);
        if (!IsDisposed) web.Navigate(url);
    }

    public void Send(string json) {
        if (!IsDisposed && view.CoreWebView2 != null) view.CoreWebView2.PostWebMessageAsJson(json);
    }

    public float ScaleFactor {
        get { using var g=CreateGraphics(); return g.DpiX/96f; }
    }
    public object LogicalBounds() {
        var b=WindowState==FormWindowState.Normal?Bounds:RestoreBounds;
        float dpi=ScaleFactor;
        int dip(int value)=>(int)Math.Round(value/dpi);
        return new {x=dip(b.X),y=dip(b.Y),width=dip(b.Width-Padding.Horizontal),height=dip(b.Height-Padding.Vertical)};
    }
    public void UpdateArea() {
        var screen = Screen.FromControl(this);
        var area = screen.WorkingArea;
        area.Offset(-screen.Bounds.X,-screen.Bounds.Y);
        MaximizedBounds = area;
    }

    public void Restore() {
        if (!Visible) Show();
        if (WindowState == FormWindowState.Minimized) WindowState = FormWindowState.Normal;
        Activate();
        view.Focus();
    }

    protected override void WndProc(ref Message m) {
        if (m.Msg == 0x0312) { app.Hotkey(m.WParam.ToInt32()); return; }
        if (m.Msg == 0x0084 && Page != "mini" && WindowState == FormWindowState.Normal) {
            var p = PointToClient(Cursor.Position);
            int col = p.X < Padding.Left ? -1 : p.X >= Width-Padding.Right ? 1 : 0;
            int row = p.Y < Padding.Top ? -1 : p.Y >= Height-Padding.Bottom ? 1 : 0;
            if (col != 0 || row != 0) {
                m.Result = (IntPtr)(row < 0 ? (col == 0 ? 12 : col < 0 ? 13 : 14) :
                    row > 0 ? (col == 0 ? 15 : col < 0 ? 16 : 17) : col < 0 ? 10 : 11);
                return;
            }
        }
        base.WndProc(ref m);
    }
}
