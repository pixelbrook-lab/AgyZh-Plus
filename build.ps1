$ErrorActionPreference = 'Stop'

$Root = Split-Path -Parent $MyInvocation.MyCommand.Path
$BuildDir = Join-Path $Root 'build'
$OutDir = Join-Path $Root 'dist'

$JavaHome = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { throw 'Please set JAVA_HOME (JDK 11+).' }
$AndroidHome = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } elseif ($env:ANDROID_SDK_ROOT) { $env:ANDROID_SDK_ROOT } else { throw 'Please set ANDROID_HOME or ANDROID_SDK_ROOT.' }
$BuildToolsVer = if ($env:ANDROID_BUILD_TOOLS) { $env:ANDROID_BUILD_TOOLS } else {
    (Get-ChildItem (Join-Path $AndroidHome 'build-tools') -Directory | Sort-Object Name -Descending | Select-Object -First 1).Name
}
$PlatformVer = if ($env:ANDROID_PLATFORM) { $env:ANDROID_PLATFORM } elseif (Test-Path (Join-Path $AndroidHome 'platforms\android-36')) { 'android-36' } elseif (Test-Path (Join-Path $AndroidHome 'platforms\android-35')) { 'android-35' } else {
    (Get-ChildItem (Join-Path $AndroidHome 'platforms') -Directory | Sort-Object Name -Descending | Select-Object -First 1).Name
}

$JdkBin = Join-Path $JavaHome 'bin'
$BuildTools = Join-Path (Join-Path $AndroidHome 'build-tools') $BuildToolsVer
$AndroidJar = Join-Path (Join-Path (Join-Path $AndroidHome 'platforms') $PlatformVer) 'android.jar'

function Resolve-LibxposedArtifact([string]$EnvVal, [string]$ArtifactName) {
    if ($EnvVal -and (Test-Path $EnvVal)) { return $EnvVal }
    $gradleHome = if ($env:GRADLE_USER_HOME) { $env:GRADLE_USER_HOME } else { Join-Path $env:USERPROFILE '.gradle' }
    $searchRoot = Join-Path $gradleHome "caches\modules-2\files-2.1\io.github.libxposed\$ArtifactName"
    if (Test-Path $searchRoot) {
        $found = Get-ChildItem $searchRoot -Recurse -Filter '*.aar' | Sort-Object FullName -Descending | Select-Object -First 1
        if ($found) { return $found.FullName }
    }
    throw "Cannot find libxposed $ArtifactName artifact. Set LIBXPOSED_$($ArtifactName.ToUpper())_AAR (or JAR)."
}

$ApiArtifact = Resolve-LibxposedArtifact $env:LIBXPOSED_API_AAR 'api'
$InterfaceArtifact = Resolve-LibxposedArtifact $env:LIBXPOSED_INTERFACE_AAR 'interface'
$ServiceArtifact = Resolve-LibxposedArtifact $env:LIBXPOSED_SERVICE_AAR 'service'

if (Test-Path $BuildDir) { Remove-Item -Recurse -Force $BuildDir }
New-Item -ItemType Directory -Force -Path "$BuildDir\libs", "$BuildDir\classes", "$BuildDir\dex", "$BuildDir\res_flat", $OutDir | Out-Null

function Extract-ClassesJar([string]$Artifact, [string]$OutJar) {
    if ($Artifact.EndsWith('.jar')) {
        Copy-Item -Force $Artifact $OutJar
    } else {
        python -X utf8 -c "import zipfile; z=zipfile.ZipFile(r'$Artifact'); open(r'$OutJar','wb').write(z.read('classes.jar'))"
        if ($LASTEXITCODE -ne 0) { throw "Failed to extract classes.jar from $Artifact" }
    }
}

Write-Host "[1/6] Preparing libxposed compileOnly (api) & runtime (interface + service) jars..."
$ApiJar = "$BuildDir\libs\libxposed-api.jar"
$InterfaceJar = "$BuildDir\libs\libxposed-interface.jar"
$ServiceJar = "$BuildDir\libs\libxposed-service.jar"
Extract-ClassesJar $ApiArtifact $ApiJar
Extract-ClassesJar $InterfaceArtifact $InterfaceJar
Extract-ClassesJar $ServiceArtifact $ServiceJar

Write-Host "[2/6] Compiling Java sources (--release 11)..."
$sources = @(Get-ChildItem "$Root\src" -Recurse -Filter '*.java' | Select-Object -ExpandProperty FullName)
& "$JdkBin\javac.exe" -encoding UTF-8 --release 11 `
    -cp "$AndroidJar;$ApiJar;$InterfaceJar;$ServiceJar" `
    -d "$BuildDir\classes" `
    @sources
if ($LASTEXITCODE -ne 0) { throw 'javac failed' }

Write-Host "[3/6] Running d8 (min-api 26, bundling libxposed service + interface)..."
$classFiles = @(Get-ChildItem "$BuildDir\classes" -Recurse -Filter '*.class' | Select-Object -ExpandProperty FullName)
& "$BuildTools\d8.bat" --release --min-api 26 `
    --lib $AndroidJar `
    --classpath $ApiJar `
    --output "$BuildDir\dex" `
    @classFiles `
    $InterfaceJar `
    $ServiceJar
if ($LASTEXITCODE -ne 0) { throw 'd8 failed' }

Write-Host "[4/6] Compiling resources & linking base APK with aapt2..."
& "$BuildTools\aapt2.exe" compile --dir "$Root\res" -o "$BuildDir\res_flat\res.zip"
if ($LASTEXITCODE -ne 0) { throw 'aapt2 compile failed' }

$UnsignedApk = "$BuildDir\unsigned.apk"
& "$BuildTools\aapt2.exe" link `
    -o $UnsignedApk `
    -I $AndroidJar `
    --manifest "$Root\AndroidManifest.xml" `
    --min-sdk-version 26 `
    --target-sdk-version 35 `
    "$BuildDir\res_flat\res.zip"
if ($LASTEXITCODE -ne 0) { throw 'aapt2 link failed' }

Write-Host "[5/6] Packaging classes*.dex, assets/zh_CN.json & META-INF/xposed/*..."
python -X utf8 -c @"
import zipfile, os, glob
apk = r'$UnsignedApk'
root = r'$Root'
dex_dir = r'$BuildDir\dex'
with zipfile.ZipFile(apk, 'a', compression=zipfile.ZIP_DEFLATED) as z:
    for dex in sorted(glob.glob(os.path.join(dex_dir, '*.dex'))):
        z.write(dex, os.path.basename(dex))
    assets_root = os.path.join(root, 'assets')
    for dirpath, _, filenames in os.walk(assets_root):
        for fn in sorted(filenames):
            full = os.path.join(dirpath, fn)
            rel = os.path.relpath(full, root).replace('\\', '/')
            z.write(full, rel)
    for fn in ['module.prop', 'java_init.list', 'scope.list']:
        z.write(os.path.join(root, 'xposed_meta', fn), f'META-INF/xposed/{fn}')
"@
if ($LASTEXITCODE -ne 0) { throw 'zip packaging failed' }

$AlignedApk = "$BuildDir\aligned.apk"
& "$BuildTools\zipalign.exe" -f -p 4 $UnsignedApk $AlignedApk
if ($LASTEXITCODE -ne 0) { throw 'zipalign failed' }

Write-Host "[6/6] Signing APK..."
$Keystore = $env:KEYSTORE_PATH
$KeyAlias = if ($env:KEY_ALIAS) { $env:KEY_ALIAS } else { 'agyzhplus' }
$StorePass = $env:KEYSTORE_PASS
$KeyPass = if ($env:KEY_PASS) { $env:KEY_PASS } else { $StorePass }

if (-not $Keystore) {
    $Keystore = "$BuildDir\debug.p12"
    $KeyAlias = 'androiddebugkey'
    $StorePass = 'android'
    $KeyPass = 'android'
    & "$JdkBin\keytool.exe" -genkeypair -noprompt `
        -keystore $Keystore -storetype PKCS12 `
        -alias $KeyAlias -keyalg RSA -keysize 2048 -validity 3650 `
        -storepass $StorePass -keypass $KeyPass `
        -dname 'CN=Android Debug, O=Android, C=US'
    if ($LASTEXITCODE -ne 0) { throw 'debug keytool failed' }
}

$ApkName = if ($env:APK_NAME) { $env:APK_NAME } else { 'AgyZh-Plus-v1.4.0.apk' }
$FinalApk = Join-Path $OutDir $ApkName
& "$BuildTools\apksigner.bat" sign `
    --v2-signing-enabled true `
    --v3-signing-enabled true `
    --ks $Keystore `
    --ks-key-alias $KeyAlias `
    --ks-pass "pass:$StorePass" `
    --key-pass "pass:$KeyPass" `
    --out $FinalApk `
    $AlignedApk
if ($LASTEXITCODE -ne 0) { throw 'apksigner failed' }

Remove-Item -Force -ErrorAction SilentlyContinue "$FinalApk.idsig"
& "$BuildTools\apksigner.bat" verify --verbose $FinalApk
if ($LASTEXITCODE -ne 0) { throw 'apksigner verify failed' }

Get-Item $FinalApk | Select-Object FullName, Length
