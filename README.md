# 晚风音乐

Windows 3.1.0 · Android 1.1.0

一款独立开发的双音源音乐播放器。可切换网易云音乐与咪咕音乐，导入本地音乐，收听已下载的歌曲，也可以在电脑与手机之间通过 JSON 文件传递歌单。

## 下载与安装

| 版本 | 下载 | 适合哪种设备 |
| --- | --- | --- |
| Windows x64 便携版 | [下载 ZIP · 35.2 MiB](https://github.com/wanfengqi/netease-desktop/releases/download/v3.1.0/WanfengMusic-3.1.0-Windows-x64-Portable.zip) | 推荐多数电脑使用，内含 Node.js |
| Windows x64 精简版 | [下载 ZIP · 828 KiB](https://github.com/wanfengqi/netease-desktop/releases/download/v3.1.0/WanfengMusic-3.1.0-Windows-x64-Lite.zip) | 系统默认目录已安装 Node.js 22 或更高版本 |
| Android | [下载 APK · 231 KiB](https://github.com/wanfengqi/netease-desktop/releases/download/v3.1.0/WanfengMusic-1.1.0-Android.apk) | Android 8.0 及以上，可覆盖本项目签名的 1.0.0 |

[版本说明与分平台源码](https://github.com/wanfengqi/netease-desktop/releases/tag/v3.1.0) · [SHA-256 校验清单](https://github.com/wanfengqi/netease-desktop/releases/download/v3.1.0/SHA256SUMS.txt) · [安卓使用与构建指南](android/README.md) · [安卓测试记录](android/QA.md)

两种 Windows 包都需要 WebView2 和 .NET Framework 4.8。请完整解压，运行文件夹里的「晚风音乐.exe」。Windows 程序未签名。安卓安装包已签名，升级时请保留旧版数据，直接覆盖安装。

本项目与两家音乐平台没有官方隶属关系。网易云可通过官方客户端扫码确认，咪咕使用公开曲库。可用歌曲、音质及下载权限取决于平台和账号。请勿在反馈中附带登录二维码、凭据或个人配置文件。

## Android 1.1.0

- 在发现页切换音源，浏览歌单广场、新歌、排行榜、歌手与专辑。播放页可切换黑胶和方形封面，点封面打开同步歌词。
- 「我的 → 扫码登录」可连接网易云账号，查看会员状态与云端歌单。使用同一部手机时，可将二维码截屏后在网易云官方应用中从相册识别。
- 从播放页下载单曲，或在歌单和榜单中批量下载。首次下载需选择保存目录。在「我的 → 下载管理」查看进度、重试和离线播放。

## Windows 3.1.0

Windows x64 音乐播放器，支持网易云音乐、咪咕音乐和本地曲库。界面由系统的 Microsoft Edge WebView2 渲染，桌面窗口、托盘和快捷键使用 Windows 原生控件。

## 选择版本

- 两种版本都需要 Windows x64、.NET Framework 4.8 和 WebView2 运行时。本次验证环境为 Windows 10 22H2、WebView2 131 和 Node.js 24。
- 精简版适合已在系统 Program Files 下的 nodejs 目录安装 Node.js 22 或更高版本的电脑。若设备没有 Node.js 或它安装在其他位置，选用便携版。
- 便携版随附独立 Node.js，优先使用包内的 runtime 目录。无需在机器上单独安装 Node.js。

## 启动与升级

1. 先完整解压一份压缩包，双击文件夹里的「晚风音乐.exe」。请保留程序同目录的文件及子目录。
2. 升级前先退出旧程序。首次运行会从 3.0.x 的 %APPDATA%\netease-desktop-tide 目录读取队列、进度、歌单、收藏、主题、曲库索引及下载记录。已有歌曲继续使用原路径，旧配置保持原样。两个版本后续各自保存。
3. 3.1 的精简版与便携版共用 %APPDATA%\WanfengMusic 中的设置。旧版登录凭据不随配置迁移，请在「设置 → 常规」重新扫码。请勿分享个人设置目录。网页临时数据位于 %LOCALAPPDATA%\WanfengMusic\WebView。
4. 如需退回旧版，请退出新版后打开原来的 3.0.1。新版里新增的歌单可以先导出为 JSON。
5. 程序未签名，不会设置开机启动。重启后手动点播放继续收听。歌曲最后两秒内的进度按从头播放处理。

## 常用操作

- 顶部可以切换网易云与咪咕。按 Ctrl + K 或 Ctrl + F 搜索，再按歌曲、歌手、专辑、歌单筛选。音源返回的曲目、可播时长和音质受服务状态、地区、版权与账号权限影响。
- 左下角点歌曲封面进入播放页。点歌词可跳转，点封面展开歌词，点时间调整可校准同步。右下角可进入迷你模式或管理播放队列。
- 播放栏的「词」可开关桌面歌词。锁定后，可从系统托盘右键菜单选择「桌面歌词 / 解锁」。默认 Ctrl + Alt + L 被占用时，可以在「设置 → 快捷键」填写 Ctrl + Alt + Shift + L，再点「应用」并查看状态。
- 空格切换播放和暂停，左右方向键快退或快进 5 秒，Ctrl 加左右方向键切歌，Ctrl 加上下方向键调音量，Esc 收起弹窗或返回。焦点位于输入框时，按键优先用于输入。
- 右上角的月亮图标可设定 15、30 或 60 分钟后暂停。设置中的「播放与音质」可控制最小化后是否继续播放。切换到迷你窗时仍会播放。
- 常规设置可选六套主题、自定颜色或从当前封面取色。首页和播放页跟随真实专辑封面，无封面时显示唱片。线上歌单封面由音乐平台提供。
- 「设置 → 均衡器」提供十段调节和预设。开启后从下一首条件允许的网易云在线歌曲开始处理，咪咕与本地音频保持原声。

## 曲库、歌单和下载

- 在「本地音乐」添加文件夹。扫描读取标签和内嵌封面，不会复制音乐。为同一歌曲放置同名 .lrc 文件即可载入歌词，例如「海风.flac」和「海风.lrc」。文件变化后重新扫描会复用未改动的记录。暂时断开的磁盘会保留索引。
- 右键歌曲或点更多按钮可添加到歌单。歌单内可拖动排序，也可聚焦拖动手柄后按 Alt 加上下方向键。长列表按可见区域显示。咪咕歌单分批加载，尚未加载完时可先播放已加载的歌曲。
- 从「创建的歌单」导入 JSON 或粘贴文本。导出默认跳过本地歌曲以隐藏磁盘路径。勾选本机备份后才会包含路径，文件仍然只保存曲目信息，不包含音频。还原前请把对应目录加入曲库并扫描。单个歌单文件上限为 16 MB。
- 仅下载你有权保存的歌曲。已下载歌曲优先离线播放。仅提供试听的曲目会跳过。选择「移除记录」将保留文件，选择「删除文件」则要确认并移入回收站。旧版记录若缺少校验信息，新版会拒绝代删，请自行核对文件。

## 源码复现

用 Windows x64、Node.js 24、npm、PowerShell 7、.NET SDK 7 或更高版本构建。首次构建从 NuGet 获取指定版本的 WebView2 SDK 并核对 SHA-256。复用系统 .NET Framework 4.8，构建无需下载 Electron 可执行文件。重新构建前请退出正在使用本目录的播放器。

```powershell
npm.cmd ci --ignore-scripts
npm.cmd run typecheck
npm.cmd run build
npm.cmd test
npm.cmd run test:windows
npm.cmd run package:windows
```

- 默认输出为 release/3.1/Windows-x64。打包命令生成两种 Windows 压缩包及源码包。打包使用当前安装的 x64 Node.js 程序和对应版本的许可证。
- app/src 是 Vue 界面。windows 目录包含桌面窗口、私有管道通信、系统快捷键和构建脚本。音乐接口、下载、曲库、原配置解析等逻辑复用 electron 目录里的服务。按接口白名单打包依赖，测试目录和用户配置均不进入运行包。
- 如需隔离调试，可在启动前将 WANFENG_DATA_ROOT 设为专用测试目录。该目录下的 WanfengMusic 存放测试配置，netease-desktop-tide 可放置旧版模拟配置。请勿使用真实登录凭据做测试。
- 原 Electron 版本仍可用 npm.cmd run build:dir 编译到 release/Electron。开发调试及重新生成图标需要 Electron 运行时。头像源文件在 assets/icon.png，执行 npm.cmd run build:icon 可以重新生成多尺寸 ICO 和应用内 PNG。
