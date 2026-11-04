#requires -Version 5.1
<#
.SYNOPSIS
  Builds dist\cams-tv.apk without Gradle: aapt2 -> javac -> d8 -> zipalign -> apksigner (as Free My TV and Home on Fire).
  Needs JDK 17 and the Android SDK (build-tools 34.0.0, platforms;android-34). Installs nothing on any device.
.PARAMETER Project
  Another source tree to build with the same pipeline (used for the reviewed Home on Fire clone).
#>
[CmdletBinding()]
param(
    [string] $Project,
    [string] $Out,
    [string] $KeyName = 'cams-tv'
)
$ErrorActionPreference = 'Stop'
# PowerShell 5.1 leaves $PSScriptRoot empty inside param() defaults.
if (-not $Project) { $Project = $PSScriptRoot }
if (-not $Out) { $Out = Join-Path $PSScriptRoot 'dist\cams-tv.apk' }
$Project = (Resolve-Path $Project).Path

$Sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { "$env:LOCALAPPDATA\Android\Sdk" }
$Bt = "$Sdk\build-tools\34.0.0"
$AndroidJar = "$Sdk\platforms\android-34\android.jar"
$JavaHome = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { "$env:LOCALAPPDATA\Programs\temurin-17" }
$Java = "$JavaHome\bin\java.exe"; $Javac = "$JavaHome\bin\javac.exe"; $Jar = "$JavaHome\bin\jar.exe"; $Keytool = "$JavaHome\bin\keytool.exe"
foreach ($t in "$Bt\aapt2.exe", $AndroidJar, $Javac) { if (-not (Test-Path $t)) { throw "Missing $t (see README: Building)." } }

$Build = Join-Path $Project 'build'
Remove-Item -Recurse -Force $Build -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force "$Build\gen", "$Build\classes", "$Build\dex", (Split-Path $Out) | Out-Null
function Check($what) { if ($LASTEXITCODE -ne 0) { throw "$what failed." } }

& "$Bt\aapt2.exe" compile --dir (Join-Path $Project 'res') -o "$Build\res.zip"; Check 'aapt2 compile'
$link = @('link', '-o', "$Build\unsigned.apk", '-I', $AndroidJar, '--manifest', (Join-Path $Project 'AndroidManifest.xml'),
    '-R', "$Build\res.zip", '--java', "$Build\gen", '--auto-add-overlay', '--min-sdk-version', '22', '--target-sdk-version', '34')
if (Test-Path (Join-Path $Project 'assets')) { $link += @('-A', (Join-Path $Project 'assets')) }
& "$Bt\aapt2.exe" @link; Check 'aapt2 link'

$sources = @(Get-ChildItem -Recurse -Filter *.java (Join-Path $Project 'src'), "$Build\gen" | ForEach-Object { '"' + $_.FullName.Replace('\', '/') + '"' })
$sources | Set-Content -Encoding ASCII "$Build\sources.txt"
& $Javac -Xlint:all -Xlint:-options -Xlint:-serial -encoding UTF-8 -source 8 -target 8 -classpath $AndroidJar -d "$Build\classes" "@$Build\sources.txt"; Check 'javac'

& $Jar cf "$Build\classes.jar" -C "$Build\classes" .; Check 'jar'
& $Java -cp "$Bt\lib\d8.jar" com.android.tools.r8.D8 --release --min-api 22 --lib $AndroidJar --output "$Build\dex" "$Build\classes.jar"; Check 'd8'

# Windows aapt2 can store asset paths with backslashes, which Android can't find; repack with "/" (as Free My TV's build.sh does).
Copy-Item "$Build\unsigned.apk" "$Build\with-dex.apk"
& $Java (Join-Path $PSScriptRoot 'tools\FixAssets.java') "$Build\with-dex.apk"; Check 'FixAssets'
Push-Location "$Build\dex"; try { & $Jar uf "$Build\with-dex.apk" classes.dex; Check 'jar uf' } finally { Pop-Location }
& "$Bt\zipalign.exe" -f -p 4 "$Build\with-dex.apk" "$Build\aligned.apk"; Check 'zipalign'

# A local signing key, created once and kept out of git; updates must be signed with the same key.
$KeyDir = Join-Path $PSScriptRoot 'keystore'; New-Item -ItemType Directory -Force $KeyDir | Out-Null
$Ks = Join-Path $KeyDir "$KeyName.p12"; $PassFile = Join-Path $KeyDir "$KeyName.pass"
if (-not (Test-Path $Ks)) {
    $pass = -join ((48..57) + (65..90) + (97..122) | Get-Random -Count 24 | ForEach-Object { [char]$_ })
    Set-Content -NoNewline -Encoding ASCII $PassFile $pass
    # keytool reports progress on stderr, which Windows PowerShell would turn into a terminating error.
    $ErrorActionPreference = 'Continue'
    & $Keytool -genkeypair -keystore $Ks -storetype PKCS12 -alias $KeyName -keyalg RSA -keysize 3072 -validity 10000 `
        -storepass $pass -keypass $pass -dname "CN=$KeyName (local build)" 2>$null | Out-Null
    $ErrorActionPreference = 'Stop'; Check 'keytool'
}
$env:CAMS_KS_PASS = (Get-Content -Raw $PassFile).Trim()
& $Java -jar "$Bt\lib\apksigner.jar" sign --ks $Ks --ks-pass env:CAMS_KS_PASS --out $Out "$Build\aligned.apk"; Check 'apksigner'
& $Java -jar "$Bt\lib\apksigner.jar" verify $Out; Check 'apksigner verify'
Remove-Item Env:\CAMS_KS_PASS
Write-Host "Built $Out ($([math]::Round((Get-Item $Out).Length / 1KB)) KB)"
