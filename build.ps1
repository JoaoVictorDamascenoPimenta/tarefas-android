# Compila o Tarefas.apk sem Gradle: aapt2 -> javac -> R8 -> aapt -> zipalign -> apksigner
#   .\build.ps1             so compila
#   .\build.ps1 -Instalar   compila, instala no celular via adb e abre o app
param([switch]$Instalar)

$sdk = 'C:\Program Files (x86)\Android\android-sdk'
$bt  = "$sdk\build-tools\36.0.0"
$jar = "$sdk\platforms\android-36\android.jar"
$jdk = 'C:\Program Files\Android\openjdk\jdk-21.0.8\bin'
$adb = "$sdk\platform-tools\adb.exe"

function Check($etapa) {
    if ($LASTEXITCODE -ne 0) { Write-Host "ERRO em: $etapa" -ForegroundColor Red; exit 1 }
}

Set-Location $PSScriptRoot
Remove-Item build -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory build\classes, build\dex, build\gen | Out-Null

# 1) Manifesto + recursos (icone, tema, widget) -> APK parcial e R.java (ids dos recursos)
& "$bt\aapt2.exe" compile --dir res -o build\res.zip; Check 'aapt2 compile'
& "$bt\aapt2.exe" link -I $jar --manifest AndroidManifest.xml --java build\gen -o build\app.apk build\res.zip; Check 'aapt2 link'

# 2) Java -> .class
$fontes = (Get-ChildItem src, build\gen -Recurse -Filter *.java).FullName
& "$jdk\javac.exe" -source 8 -target 8 -Xlint:-options -encoding UTF-8 -bootclasspath $jar -d build\classes $fontes; Check 'javac'

# 3) .class -> classes.dex, encolhido e otimizado pelo R8
$classes = (Get-ChildItem build\classes -Recurse -Filter *.class).FullName
& "$jdk\java.exe" -cp "$bt\lib\d8.jar" com.android.tools.r8.R8 --release --min-api 26 --lib $jar --pg-conf r8.pro --output build\dex $classes; Check 'R8'

# 4) Poe o dex no APK, alinha e assina (a chave e criada na primeira vez; guarde o chave.jks)
Push-Location build\dex
& "$bt\aapt.exe" add ..\app.apk classes.dex | Out-Null
Pop-Location
Check 'aapt add'
& "$bt\zipalign.exe" -f -p 4 build\app.apk build\aligned.apk; Check 'zipalign'
if (-not (Test-Path chave.jks)) {
    & "$jdk\keytool.exe" -genkeypair -keystore chave.jks -storepass android -alias tarefas -keyalg EC -groupname secp256r1 -validity 36500 -dname 'CN=Tarefas'; Check 'keytool'
}
& "$jdk\java.exe" -jar "$bt\lib\apksigner.jar" sign --ks chave.jks --ks-pass pass:android --v1-signing-enabled false --v4-signing-enabled false --out Tarefas.apk build\aligned.apk; Check 'apksigner'

Write-Host ("Tarefas.apk pronto: {0:N0} bytes" -f (Get-Item Tarefas.apk).Length) -ForegroundColor Green

if ($Instalar) {
    & $adb install -r Tarefas.apk; Check 'adb install'
    & $adb shell am start -n app.tarefas/.Main | Out-Null
}
