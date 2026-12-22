$ErrorActionPreference = 'Stop'
$project = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..')).Path
Set-Location -LiteralPath $project
$pkg = Get-Content -LiteralPath 'package.json' -Encoding UTF8 -Raw | ConvertFrom-Json
$output = Join-Path $project 'release\3.1'
$dir = Join-Path $output 'Windows-x64'
$baseName = $pkg.build.productName + '-' + $pkg.version
$exe = Get-Item -LiteralPath (Join-Path $dir ($pkg.build.productName+'.exe'))
if ($exe.VersionInfo.ProductVersion -ne $pkg.version) { throw 'Rebuild the Windows desktop application first' }
$help = [IO.File]::ReadAllText((Join-Path $project 'README.md'))
$help = $help.Substring(0,$help.IndexOf('## 源码复现')).Trim() -replace '(?m)^#+ ','' -replace '\r?\n',[Environment]::NewLine
[IO.File]::WriteAllText((Join-Path $dir '使用说明.txt'),$help,[Text.UTF8Encoding]::new($true))

function Get-PackageContents($root, $items) {
    $files = [ordered]@{}
    foreach ($item in $items) {
        $entry = Get-Item -LiteralPath (Join-Path $root $item) -Force
        $list = if ($entry.PSIsContainer) {Get-ChildItem -LiteralPath $entry.FullName -Recurse -File -Force} else {$entry}
        foreach ($f in $list) {
            $name = [IO.Path]::GetRelativePath($root,$f.FullName).Replace('\','/')
            if ($name -match '(^|/)(node_modules|\.qa|release|\.env|\.git|user\.key|tide-config\.json|\.\.)(/|$)') {throw "Unexpected file $name"}
            $files[$name] = $f.FullName
        }
    }
    return $files
}
function Write-Package($suffix,$prefix,$files) {
    $path=Join-Path $output "$baseName-$suffix.zip"
    $temp=Join-Path $output ([IO.Path]::GetRandomFileName())
    $zip=[IO.Compression.ZipFile]::Open($temp,[IO.Compression.ZipArchiveMode]::Create,[Text.Encoding]::UTF8)
    try {
        foreach ($entry in $files.GetEnumerator()) {
            [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip,$entry.Value,($prefix+$entry.Key),[IO.Compression.CompressionLevel]::Optimal) | Out-Null
        }
    } finally { $zip.Dispose() }
    $zip=[IO.Compression.ZipFile]::OpenRead($temp)
    $total=0L
    try {
        if ($zip.Entries.Count -ne $files.Count) { throw 'File count mismatch' }
        foreach ($entry in $zip.Entries) {
            if (!$entry.FullName.StartsWith($prefix)) {throw $entry.FullName}
            $raw=[IO.File]::OpenRead($files[$entry.FullName.Substring($prefix.Length)])
            $copy=$entry.Open()
            try {
                $original=[Convert]::ToHexString([Security.Cryptography.SHA256]::HashData($raw))
                $compressed=[Convert]::ToHexString([Security.Cryptography.SHA256]::HashData($copy))
                if ($original -ne $compressed) {throw "Mismatch in $($entry.FullName)"}
            } finally { $raw.Dispose();$copy.Dispose() }
            $total+=$entry.Length
        }
    } finally { $zip.Dispose() }
    Move-Item -LiteralPath $temp -Destination $path -Force
    [PSCustomObject]@{Name=(Split-Path $path -Leaf);Files=$files.Count;Size=$total;Zip=(Get-Item -LiteralPath $path).Length;SHA256=(Get-FileHash -LiteralPath $path).Hash} | Format-List
}
$src = Get-PackageContents $project @('app\src','app\public','app\index.html','app\lyric.html','app\mini.html','assets','electron','scripts','windows','.gitignore','README.md','package.json','package-lock.json','vite.config.mts','vitest.config.mts','tsconfig.json','tsconfig.app.json','tsconfig.node.json')
Write-Package '源码' ("WanfengMusic-"+$pkg.version+"/") $src
$files=Get-PackageContents $dir @($exe.Name,'bridge.js','service.cjs','Microsoft.Web.WebView2.WinForms.dll','Microsoft.Web.WebView2.Core.dll','WebView2Loader.dll','WebView2-LICENSE.txt','ThirdParty.txt','ui','使用说明.txt')
Write-Package '精简版-x64' '晚风音乐/' $files
$node=(Get-Command node.exe).Source
$version=& $node -p "process.version"
if ((& $node -p "process.arch") -ne 'x64' -or (Get-Item -LiteralPath $node).VersionInfo.FileMajorPart -lt 22) {throw 'Need Node.js x64 >= 22'}
$license=Join-Path $project ".qa\node-$version-LICENSE"
if (!(Test-Path -LiteralPath $license)) {
    Invoke-WebRequest -Uri "https://raw.githubusercontent.com/nodejs/node/$version/LICENSE" -OutFile $license -TimeoutSec 45
}
if (![IO.File]::ReadAllText($license).StartsWith('Node.js is licensed')) { throw 'Node.js license missing' }
$files['runtime/node.exe']=$node
$files['runtime/LICENSE.txt']=$license
Write-Package '便携版-x64' '晚风音乐/' $files
