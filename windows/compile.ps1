$ErrorActionPreference = 'Stop'
$project = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..')).Path
Set-Location -LiteralPath $project
$pkg = Get-Content -LiteralPath 'package.json' -Encoding UTF8 -Raw | ConvertFrom-Json
$out = Join-Path $project 'release\3.1\Windows-x64'
$name = $pkg.build.productName
$version = $pkg.version
$wv = '1.0.2903.40'
$cache = Join-Path $project '.qa\wv-sdk'
$sdk = Join-Path $cache $wv
$archive = Join-Path $cache "microsoft.web.webview2.$wv.nupkg"
[IO.Directory]::CreateDirectory($cache) | Out-Null
if (!(Test-Path -LiteralPath $archive)) {
    Invoke-WebRequest -UseBasicParsing -Uri "https://api.nuget.org/v3-flatcontainer/microsoft.web.webview2/$wv/microsoft.web.webview2.$wv.nupkg" -OutFile $archive
}
if ((Get-FileHash -LiteralPath $archive).Hash -ne 'EF128016DD1E51C59178C827ED5B8AA3322C57AFA8675D930F8109505542AD74') {
    throw 'Unexpected WebView2 package'
}
if (!(Test-Path -LiteralPath $sdk)) {
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    [IO.Compression.ZipFile]::ExtractToDirectory($archive,$sdk)
}
foreach ($file in @('lib\net462\Microsoft.Web.WebView2.WinForms.dll','lib\net462\Microsoft.Web.WebView2.Core.dll','runtimes\win-x64\native\WebView2Loader.dll')) {
    Copy-Item -LiteralPath (Join-Path $sdk $file) -Destination $out
}
$license = [IO.File]::ReadAllText((Join-Path $sdk 'LICENSE.txt'))+[Environment]::NewLine+[IO.File]::ReadAllText((Join-Path $sdk 'NOTICE.txt'))
[IO.File]::WriteAllText((Join-Path $out 'WebView2-LICENSE.txt'),$license)
$info = Join-Path $cache 'AssemblyInfo.cs'
[IO.File]::WriteAllText($info,@"
using System.Reflection;
[assembly: AssemblyTitle("$name")]
[assembly: AssemblyProduct("$name")]
[assembly: AssemblyVersion("$version.0")]
[assembly: AssemblyFileVersion("$version.0")]
[assembly: AssemblyInformationalVersion("$version")]
"@,[Text.UTF8Encoding]::new($true))
$framework = Join-Path ([Environment]::GetFolderPath('ProgramFilesX86')) 'Reference Assemblies\Microsoft\Framework\.NETFramework\v4.8'
if (!(Test-Path -LiteralPath $framework)) { $framework = Join-Path $env:WINDIR 'Microsoft.NET\Framework64\v4.0.30319' }
$dotnet = (Get-Command dotnet.exe).Source
$compiler = Join-Path (Split-Path -Parent $dotnet) "sdk\$(dotnet --version)\Roslyn\bincore\csc.dll"
$references = @('mscorlib','System','System.Core','System.Drawing','System.Windows.Forms','System.Web.Extensions','System.Security','Microsoft.VisualBasic') | ForEach-Object { "/reference:$framework\$_.dll" }
$references += @("/reference:$out\Microsoft.Web.WebView2.Core.dll","/reference:$out\Microsoft.Web.WebView2.WinForms.dll")
$sources = @(Get-ChildItem -LiteralPath $PSScriptRoot -Filter '*.cs' -File | ForEach-Object {$_.FullName})
& $dotnet $compiler /nologo /noconfig /nostdlib /platform:x64 /optimize+ /deterministic /target:winexe /langversion:latest /codepage:65001 "/out:$out\$name.exe" "/win32icon:$project\assets\icon.ico" @references $info @sources
if ($LASTEXITCODE) { throw 'Compilation failed' }
$files = Get-ChildItem -LiteralPath $out -Recurse -File
Write-Output ("{0} files, {1:N2} MiB" -f $files.Count,(($files | Measure-Object Length -Sum).Sum / 1MB))
