$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath (Join-Path $PSScriptRoot '..')
node --test windows/service.test.cjs
if ($LASTEXITCODE) { throw 'Service tests failed' }
$pkg = Get-Content -LiteralPath package.json -Encoding utf8 -Raw | ConvertFrom-Json
$exe = Get-Item -LiteralPath ('release\3.1\Windows-x64\'+$pkg.build.productName+'.exe')
if ($exe.VersionInfo.ProductName -ne $pkg.build.productName -or $exe.VersionInfo.ProductVersion -ne $pkg.version) {throw 'Wrong product data'}
$assembly = [Reflection.Assembly]::LoadFrom($exe.FullName)
$range = $assembly.GetType('LocalMedia').GetMethod('TryRange',[Reflection.BindingFlags]'NonPublic,Static')
$cases = @(
    @(100,'',0,99), @(100,'bytes=34-',34,99), @(100,'bytes=50-60',50,60),
    @(100,'bytes=75-999',75,99), @(100,'bytes=-5',95,99), @(100,'bytes=-1000',0,99),
    @(5200000000,'bytes=4294967296-',4294967296,5199999999), @(100,'bytes=50-1'),
    @(100,'bytes=100-'), @(100,'bytes=-0'), @(100,'bytes=-'), @(100,'bytes=1-2,4-5'),
    @(100,'bytes=123456789012345678901234567890-'), @(0,'bytes=0-'), @(100,'items=1-2')
)
foreach ($case in $cases) {
    $a = [object[]]@([long]$case[0],$case[1],[long]0,[long]0)
    $ok = $range.Invoke($null,$a)
    if (($ok -ne ($case.Count -eq 4)) -or ($ok -and ($a[2] -ne $case[2] -or $a[3] -ne $case[3]))) {throw "Failed range check $case"}
}
Write-Output ("{0} audio range checks passed" -f $cases.Count)
