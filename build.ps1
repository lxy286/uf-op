#Requires -Version 7.0
# 无 Gradle 构建脚本：javac -> d8 -> aapt2 -> zipalign -> apksigner
# 需要：JDK 17+、Android SDK（platform + build-tools）
# SDK 位置按 -Sdk 参数 / ANDROID_HOME / ANDROID_SDK_ROOT / 常见路径查找

param(
    [string]$Sdk = ''
)

$ErrorActionPreference = 'Stop'

$root = $PSScriptRoot

if (-not $Sdk) { $Sdk = $env:ANDROID_HOME }
if (-not $Sdk) { $Sdk = $env:ANDROID_SDK_ROOT }
if (-not $Sdk) {
    foreach ($p in @("$env:LOCALAPPDATA\Android\Sdk", "$env:USERPROFILE\Android\Sdk", 'C:\Android\Sdk')) {
        if (Test-Path $p) { $Sdk = $p; break }
    }
}
if (-not $Sdk -or -not (Test-Path $Sdk)) {
    throw 'Android SDK not found. Set ANDROID_HOME or pass -Sdk <path>.'
}

$platform = Get-ChildItem (Join-Path $Sdk 'platforms') -Directory |
    Sort-Object { [int]($_.Name -replace '\D', '') } -Descending | Select-Object -First 1
$buildToolsDir = Get-ChildItem (Join-Path $Sdk 'build-tools') -Directory |
    Sort-Object { [version]($_.Name -replace '[^\d\.].*$', '') } -Descending | Select-Object -First 1

$androidJar = Join-Path $platform.FullName 'android.jar'
$buildTools = $buildToolsDir.FullName

$d8 = Join-Path $buildTools 'd8.bat'
if (-not (Test-Path $d8)) { $d8 = Join-Path $buildTools 'd8' }
$aapt2 = Join-Path $buildTools 'aapt2.exe'
if (-not (Test-Path $aapt2)) { $aapt2 = Join-Path $buildTools 'aapt2' }
$zipalign = Join-Path $buildTools 'zipalign.exe'
if (-not (Test-Path $zipalign)) { $zipalign = Join-Path $buildTools 'zipalign' }
$apksigner = Join-Path $buildTools 'apksigner.bat'
if (-not (Test-Path $apksigner)) { $apksigner = Join-Path $buildTools 'apksigner' }

Write-Host ("SDK: {0} / platform {1} / build-tools {2}" -f $Sdk, $platform.Name, $buildToolsDir.Name)

$out = Join-Path $root 'build'
$classes = Join-Path $out 'classes'
$dexDir = Join-Path $out 'dex'
$unsigned = Join-Path $out 'unsigned.apk'
$aligned = Join-Path $out 'aligned.apk'
$finalApk = Join-Path $root 'uf-op.apk'
$keystore = Join-Path $root 'debug.keystore'

Remove-Item $out -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force -Path $classes | Out-Null
New-Item -ItemType Directory -Force -Path $dexDir | Out-Null

Write-Host '== javac =='
$sources = @()
$sources += Get-ChildItem (Join-Path $root 'stubs') -Recurse -Filter *.java | ForEach-Object { $_.FullName }
$sources += Get-ChildItem (Join-Path $root 'app\src\main\java') -Recurse -Filter *.java | ForEach-Object { $_.FullName }
& javac --release 11 -nowarn -cp $androidJar -d $classes $sources
if ($LASTEXITCODE -ne 0) { throw 'javac failed' }

Write-Host '== d8 =='
# Xposed 的 stub 只用于编译，不能打进 APK（真实实现由 LSPosed 注入）
$allClasses = @(Get-ChildItem $classes -Recurse -Filter *.class)
$classFiles = @($allClasses |
    Where-Object { $_.FullName -notmatch '\\de\\robv\\android\\xposed\\' } |
    Select-Object -ExpandProperty FullName)
Write-Host ("classes: {0} -> dex inputs: {1}" -f $allClasses.Count, $classFiles.Count)
if ($classFiles.Count -eq 0) { throw 'no class files to dex' }

$d8Args = @('--lib', $androidJar, '--min-api', '34', '--output', $dexDir) + $classFiles
$d8Proc = Start-Process -FilePath $d8 -ArgumentList ($d8Args -join ' ') -NoNewWindow -Wait -PassThru
if ($d8Proc.ExitCode -ne 0) { throw 'd8 failed' }
$dex = Join-Path $dexDir 'classes.dex'
if (-not (Test-Path $dex)) { throw 'd8 produced no classes.dex' }

Write-Host '== aapt2 compile =='
$resDir = Join-Path $root 'app\src\main\res'
$resZip = Join-Path $out 'res.zip'
$aapt2Args = @('compile', '--dir', $resDir, '-o', $resZip)
& $aapt2 @aapt2Args
if ($LASTEXITCODE -ne 0) { throw 'aapt2 compile failed' }

Write-Host '== aapt2 link =='
& $aapt2 link -o $unsigned -I $androidJar --manifest (Join-Path $root 'app\src\main\AndroidManifest.xml') `
    $resZip -A (Join-Path $root 'app\src\main\assets') --auto-add-overlay --min-sdk-version 34 --target-sdk-version 37
if ($LASTEXITCODE -ne 0) { throw 'aapt2 failed' }

Write-Host '== add classes.dex =='
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [System.IO.Compression.ZipFile]::Open($unsigned, 'Update')
[System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip, $dex, 'classes.dex', 'Optimal') | Out-Null
$zip.Dispose()

Write-Host '== keystore =='
if (-not (Test-Path $keystore)) {
    & keytool -genkeypair -keystore $keystore -alias androiddebugkey -storepass android -keypass android `
        -dname 'CN=Android Debug,O=Android,C=US' -validity 10000 -keyalg RSA -keysize 2048 | Out-Null
}

Write-Host '== zipalign + sign =='
& $zipalign -f 4 $unsigned $aligned
if ($LASTEXITCODE -ne 0) { throw 'zipalign failed' }
& $apksigner sign --ks $keystore --ks-pass pass:android --key-pass pass:android --out $finalApk $aligned
if ($LASTEXITCODE -ne 0) { throw 'apksigner failed' }

Write-Host ''
Write-Host ("OK -> {0} ({1} bytes)" -f $finalApk, (Get-Item $finalApk).Length)