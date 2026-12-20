param(
    [string]$KeystorePath = "",
    [string]$KeystorePass = $env:KEYSTORE_PASS,
    [string]$KeyAlias = $env:KEY_ALIAS
)

$ErrorActionPreference = "Stop"

$AppDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$BuildDir = Join-Path $AppDir "build"
$GenDir = Join-Path $BuildDir "gen"
$ResCompiledDir = Join-Path $BuildDir "res_compiled"
$ClassesDir = Join-Path $BuildDir "classes"
$DexDir = Join-Path $BuildDir "dex"
$SrcDir = Join-Path $AppDir "src"
$ResDir = Join-Path $AppDir "res"
$Manifest = Join-Path $AppDir "AndroidManifest.xml"

# Locate Android SDK
$SdkDir = @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT, "$env:LOCALAPPDATA\Android\Sdk") |
    Where-Object { $_ -and (Test-Path -LiteralPath $_) } |
    Select-Object -First 1

if (-not $SdkDir) {
    throw "Android SDK not found. Set ANDROID_HOME or install Android SDK in $env:LOCALAPPDATA\Android\Sdk."
}

$BuildToolsDir = Get-ChildItem -LiteralPath (Join-Path $SdkDir "build-tools") -Directory |
    Sort-Object { [version]($_.Name -replace '[^0-9.]', '') } -Descending |
    Select-Object -First 1

if (-not $BuildToolsDir) {
    throw "No Android build-tools found under $SdkDir\build-tools."
}

$PlatformJar = Join-Path $SdkDir "platforms\android-34\android.jar"
if (-not (Test-Path -LiteralPath $PlatformJar)) {
    $LatestPlatform = Get-ChildItem -LiteralPath (Join-Path $SdkDir "platforms") -Directory |
        Sort-Object Name -Descending |
        Select-Object -First 1
    if (-not $LatestPlatform) {
        throw "No Android platform jar found under $SdkDir\platforms."
    }
    $PlatformJar = Join-Path $LatestPlatform.FullName "android.jar"
}

$Aapt2 = Join-Path $BuildToolsDir.FullName "aapt2.exe"
$D8 = Join-Path $BuildToolsDir.FullName "d8.bat"
$ZipAlign = Join-Path $BuildToolsDir.FullName "zipalign.exe"
$ApkSigner = Join-Path $BuildToolsDir.FullName "apksigner.bat"

Write-Host "SDK          : $SdkDir"
Write-Host "Build Tools  : $($BuildToolsDir.Name)"
Write-Host "Platform Jar : $PlatformJar"

# Clean build workspace
foreach ($d in @($GenDir, $ResCompiledDir, $ClassesDir, $DexDir)) {
    if (Test-Path -LiteralPath $d) {
        Remove-Item -LiteralPath $d -Recurse -Force
    }
    New-Item -ItemType Directory -Path $d -Force | Out-Null
}

$UnsignedApk = Join-Path $BuildDir "unsigned.apk"
$AlignedApk = Join-Path $BuildDir "aligned.apk"
$FinalApk = Join-Path $BuildDir "RealmeC35VolumeFix.apk"
foreach ($f in @($UnsignedApk, $AlignedApk, $FinalApk, "$FinalApk.idsig")) {
    if (Test-Path -LiteralPath $f) {
        Remove-Item -LiteralPath $f -Force
    }
}

# 1. Compile resources
Write-Host "`n[1/6] Compiling resources with aapt2..."
$ResFiles = Get-ChildItem -LiteralPath $ResDir -Recurse -File
foreach ($rf in $ResFiles) {
    & $Aapt2 compile $rf.FullName -o $ResCompiledDir
    if ($LASTEXITCODE -ne 0) { throw "aapt2 compile failed for $($rf.FullName)" }
}

# 2. Link resources and generate R.java
Write-Host "[2/6] Linking resources and generating R.java..."
[string[]]$FlatFiles = @(Get-ChildItem -LiteralPath $ResCompiledDir -Filter "*.flat" | ForEach-Object { $_.FullName })
& $Aapt2 link -o $UnsignedApk -I $PlatformJar --manifest $Manifest --java $GenDir --auto-add-overlay $FlatFiles
if ($LASTEXITCODE -ne 0) { throw "aapt2 link failed" }

# 3. Compile Java sources
Write-Host "[3/6] Compiling Java sources..."
[string[]]$JavaFiles = @(
    @(Get-ChildItem -LiteralPath $SrcDir -Recurse -Filter "*.java" | ForEach-Object { $_.FullName }) +
    @(Get-ChildItem -LiteralPath $GenDir -Recurse -Filter "*.java" | ForEach-Object { $_.FullName })
)
& javac --release 11 -encoding UTF-8 -classpath $PlatformJar -d $ClassesDir $JavaFiles
if ($LASTEXITCODE -ne 0) { throw "javac compilation failed" }

# 4. Convert bytecode to DEX
Write-Host "[4/6] Dexing classes with d8..."
[string[]]$ClassFiles = @(Get-ChildItem -LiteralPath $ClassesDir -Recurse -Filter "*.class" | ForEach-Object { $_.FullName })
& $D8 --lib $PlatformJar --min-api 28 --output $DexDir $ClassFiles
if ($LASTEXITCODE -ne 0) { throw "d8 failed" }

# Add classes.dex to unsigned APK (zip)
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
$DexFile = Join-Path $DexDir "classes.dex"
$Zip = [System.IO.Compression.ZipFile]::Open($UnsignedApk, [System.IO.Compression.ZipArchiveMode]::Update)
try {
    $Existing = $Zip.GetEntry("classes.dex")
    if ($Existing) { $Existing.Delete() }
    [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($Zip, $DexFile, "classes.dex") | Out-Null
} finally {
    $Zip.Dispose()
}

# 5. Zipalign
Write-Host "[5/6] Aligning APK..."
& $ZipAlign -f -p 4 $UnsignedApk $AlignedApk
if ($LASTEXITCODE -ne 0) { throw "zipalign failed" }

# 6. Sign APK
Write-Host "[6/6] Signing APK..."
if ($KeystorePath -and (Test-Path -LiteralPath $KeystorePath) -and $KeystorePass) {
    $SignArgs = @("sign", "--ks", $KeystorePath, "--ks-pass", "pass:$KeystorePass")
    if ($KeyAlias) { $SignArgs += @("--ks-key-alias", $KeyAlias) }
    $SignArgs += @("--out", $FinalApk, $AlignedApk)
    & $ApkSigner @SignArgs
} else {
    $DebugKs = Join-Path $BuildDir "debug.keystore"
    if (-not (Test-Path -LiteralPath $DebugKs)) {
        & keytool -genkeypair -v `
            -keystore $DebugKs `
            -storepass android `
            -alias androiddebugkey `
            -keypass android `
            -keyalg RSA `
            -keysize 2048 `
            -validity 10000 `
            -dname "CN=Android Debug,O=Android,C=US" | Out-Null
        if ($LASTEXITCODE -ne 0) { throw "keytool failed to generate debug keystore" }
    }
    & $ApkSigner sign `
        --ks $DebugKs `
        --ks-pass pass:android `
        --ks-key-alias androiddebugkey `
        --key-pass pass:android `
        --out $FinalApk `
        $AlignedApk
}
if ($LASTEXITCODE -ne 0) { throw "apksigner failed" }

& $ApkSigner verify $FinalApk
if ($LASTEXITCODE -ne 0) { throw "apksigner verify failed" }

Write-Host "`n[OK] Built and verified: $FinalApk"
