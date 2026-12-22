param(
    [string]$Serial,
    [string]$SdkRoot=$env:ANDROID_SDK_ROOT,
    [string]$Platform,
    [string]$BuildTools,
    [string]$Adb
)
$ErrorActionPreference='Stop'
$project=Split-Path -Parent $PSScriptRoot
$src=Join-Path $project 'app\src\main\java\cn\wanfeng\music'
$dir=Join-Path $project 'build\tests'
[IO.Directory]::CreateDirectory($dir)|Out-Null
function Invoke-TestProgram($program,[string[]]$arguments) {
    & $program @arguments
    if ($LASTEXITCODE){throw "$program failed ($LASTEXITCODE)"}
}
Invoke-TestProgram 'javac.exe' @('-encoding','UTF-8','-d',$dir,"$PSScriptRoot\LyricsTest.java","$src\Lyrics.java")
Invoke-TestProgram 'java.exe' @('-ea','-cp',$dir,'cn.wanfeng.music.LyricsTest')
if (!$Serial) {return}
if ($Serial -notmatch '^emulator-\d+$'){throw 'Choose a test emulator serial.'}
if (!$SdkRoot){$SdkRoot=$env:ANDROID_HOME}
if (!$SdkRoot){$SdkRoot=Join-Path $env:LOCALAPPDATA 'Android\Sdk'}
if (!$Platform){$Platform=Join-Path $SdkRoot 'platforms\android-35\android.jar'}
if (!$BuildTools){$BuildTools=Join-Path $SdkRoot 'build-tools\35.0.0'}
if (!$Adb){$Adb=Join-Path $SdkRoot 'platform-tools\adb.exe'}
& "$project\build.ps1" -BuildTools $BuildTools -Platform $Platform -Output $dir -TestJar
$temp='/data/local/tmp/wanfeng-'+[guid]::NewGuid().ToString('N')+'.jar'
try {
    Invoke-TestProgram $Adb @('-s',$Serial,'push',"$dir\checks.jar",$temp)
    Invoke-TestProgram $Adb @('-s',$Serial,'shell','chmod','444',$temp)
    Invoke-TestProgram $Adb @('-s',$Serial,'shell',"CLASSPATH=$temp app_process / cn.wanfeng.music.AndroidTest")
} finally {
    & $Adb -s $Serial shell rm -f $temp
}
