param(
    [string]$SdkRoot = $env:ANDROID_SDK_ROOT,
    [string]$BuildTools,
    [string]$Platform,
    [string]$Output,
    [switch]$TestJar
)
$ErrorActionPreference='Stop'
Set-Location -LiteralPath $PSScriptRoot
if (!$SdkRoot) { $SdkRoot=$env:ANDROID_HOME }
if (!$SdkRoot) { $SdkRoot=Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
if (!$BuildTools) { $BuildTools=Join-Path $SdkRoot 'build-tools\35.0.0' }
if (!$Platform) { $Platform=Join-Path $SdkRoot 'platforms\android-35\android.jar' }
if (!$env:JAVA_HOME) { $env:JAVA_HOME=Split-Path -Parent (Split-Path -Parent (Get-Command javac.exe).Source) }
$env:Path=(Join-Path $env:JAVA_HOME 'bin')+';'+$env:Path
if (!(Test-Path -LiteralPath $Platform) -or !(Test-Path -LiteralPath (Join-Path $BuildTools 'aapt2.exe'))) {throw 'Android 35 and build-tools 35.0.0 are required.'}
$src=Join-Path $PSScriptRoot 'app\src\main'
$qr=Join-Path $PSScriptRoot 'app\libs\qrcodegen-1.8.0.jar'
if ((Get-FileHash -LiteralPath $qr).Hash -ne '1D1AEF3CAEA19387E7DD8034835054BAB83DB57A02B69CFC6DBC849746F0BE21') {throw 'QR library checksum mismatch'}
$gradle=Get-Content -LiteralPath app/build.gradle -Encoding utf8 -Raw
$version=[regex]::Match($gradle,"versionName '(.+)'").Groups[1].Value
$code=[regex]::Match($gradle,'versionCode (\d+)').Groups[1].Value
$id=[regex]::Match($gradle,"applicationId '(.+)'").Groups[1].Value
if (!$Output) { $Output=Join-Path $PSScriptRoot 'build\release' }
[IO.Directory]::CreateDirectory($Output) | Out-Null
$dir = Join-Path $PSScriptRoot ('build\intermediate-'+[guid]::NewGuid().ToString('N'))
foreach($f in @('gen','classes','dex')){[IO.Directory]::CreateDirectory((Join-Path $dir $f)) | Out-Null}
$apk=Join-Path $Output "晚风音乐-$version.apk"
$aapt=Join-Path $BuildTools 'aapt2.exe'
$manifest=[IO.File]::ReadAllText((Join-Path $src 'AndroidManifest.xml')).Replace('<manifest ','<manifest package="'+$id+'" ')
[IO.File]::WriteAllText("$dir\AndroidManifest.xml",$manifest)
function Invoke-BuildTool($program,[string[]]$arguments) {
    & $program @arguments
    if($LASTEXITCODE){throw "$program failed with exit code $LASTEXITCODE"}
}
try {
    Invoke-BuildTool $aapt @('compile','--dir',"$src\res",'-o',"$dir\res.zip")
    Invoke-BuildTool $aapt @('link','-I',$Platform,'-A',"$src\assets",'--manifest',"$dir\AndroidManifest.xml",'--min-sdk-version','26','--target-sdk-version','35','--version-code',$code,'--version-name',$version,'--java',"$dir\gen",'-o',"$dir\app.zip","$dir\res.zip")
    $sources=@(Get-ChildItem -LiteralPath "$src\java","$dir\gen" -Recurse -File -Filter '*.java'|ForEach-Object {$_.FullName})
    if ($TestJar) { $sources += (Join-Path $PSScriptRoot 'tests\AndroidTest.java') }
    $cp=$Platform+';'+(Join-Path $BuildTools 'core-lambda-stubs.jar')
    Invoke-BuildTool 'javac.exe' (@('-J-Duser.language=en','-J-Dfile.encoding=UTF-8','-encoding','UTF-8','-source','8','-target','8','-g:none','-bootclasspath',$cp,'-classpath',$qr,'-d',"$dir\classes")+$sources)
    Invoke-BuildTool 'jar.exe' @('cf',"$dir\classes.jar",'-C',"$dir\classes",'.')
    Invoke-BuildTool (Join-Path $BuildTools 'd8.bat') @('--release','--lib',$Platform,'--min-api','26','--output',"$dir\dex","$dir\classes.jar",$qr)
    $z=[IO.Compression.ZipFile]::Open("$dir\app.zip",[IO.Compression.ZipArchiveMode]::Update)
    try {
        foreach($dex in (Get-ChildItem -LiteralPath "$dir\dex" -File -Filter '*.dex')) {
            [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($z,$dex.FullName,$dex.Name,[IO.Compression.CompressionLevel]::Optimal)|Out-Null
        }
    } finally { $z.Dispose() }
    if ($TestJar) {
        Copy-Item -LiteralPath "$dir\app.zip" -Destination (Join-Path $Output 'checks.jar')
        return
    }
    Invoke-BuildTool (Join-Path $BuildTools 'zipalign.exe') @('-f','4',"$dir\app.zip","$dir\aligned.apk")
    $keys=Join-Path $env:LOCALAPPDATA 'WanfengAndroid\Signing'
    [IO.Directory]::CreateDirectory($keys) |Out-Null
    $keystore=Join-Path $keys 'wanfeng.p12'
    $keyfile=Join-Path $keys 'password.dpapi'
    $scope=[Security.Cryptography.DataProtectionScope]::CurrentUser
    if (!(Test-Path -LiteralPath $keyfile)) {
        if(Test-Path -LiteralPath $keystore){throw 'Signing password file missing. Restore the original signing files.'}
        $bytes=[Security.Cryptography.RandomNumberGenerator]::GetBytes(32)
        [IO.File]::WriteAllBytes($keyfile,[Security.Cryptography.ProtectedData]::Protect($bytes,$null,$scope))
    }
    $env:WANFENG_SIGN_PASSWORD=[Convert]::ToBase64String([Security.Cryptography.ProtectedData]::Unprotect([IO.File]::ReadAllBytes($keyfile),$null,$scope))
    if (!(Test-Path -LiteralPath $keystore)) {
        Invoke-BuildTool 'keytool.exe' @('-genkeypair','-storetype','PKCS12','-keystore',$keystore,'-alias','wanfeng','-storepass:env','WANFENG_SIGN_PASSWORD','-keyalg','RSA','-keysize','3072','-validity','10000','-dname','CN=Wanfeng Music, O=Wanfeng')
    }
    $signer=Join-Path $BuildTools 'apksigner.bat'
    Invoke-BuildTool $signer @('sign','--ks',$keystore,'--ks-key-alias','wanfeng','--ks-pass','env:WANFENG_SIGN_PASSWORD','--min-sdk-version','26','--v1-signing-enabled','false','--v2-signing-enabled','true','--v3-signing-enabled','true','--v4-signing-enabled','false','--out',"$dir\signed.apk","$dir\aligned.apk")
    Invoke-BuildTool $signer @('verify','--verbose',"$dir\signed.apk")
    Invoke-BuildTool (Join-Path $BuildTools 'zipalign.exe') @('-c','4',"$dir\signed.apk")
    Copy-Item -LiteralPath "$dir\signed.apk" -Destination $apk
    (Get-Item -LiteralPath $apk) |Select-Object FullName,Length |Format-List
} finally {
    Remove-Item -LiteralPath Env:\WANFENG_SIGN_PASSWORD -ErrorAction SilentlyContinue
    $actual=(Resolve-Path -LiteralPath $dir).Path
    if ($actual -ceq $dir -and $actual.StartsWith((Join-Path $PSScriptRoot 'build\intermediate-')) -and !((Get-Item -LiteralPath $dir).Attributes -band [IO.FileAttributes]::ReparsePoint)) {
        Remove-Item -LiteralPath $actual -Recurse
    }
}
