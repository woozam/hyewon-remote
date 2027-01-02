param([string]$ReceiverPath="dist/Glide.exe")
$ErrorActionPreference="Stop"
$bt="$env:ANDROID_HOME/build-tools/35.0.1"
$jar="$env:ANDROID_HOME/platforms/android-35/android.jar"
$jdk="$env:JAVA_HOME/bin"
function Invoke-Checked($program) {
 & $program @args
 if($LASTEXITCODE){throw "$program failed"}
}
New-Item -ItemType Directory -Force obj/classes2130,dist | Out-Null
Invoke-Checked C:/Windows/Microsoft.NET/Framework64/v4.0.30319/csc.exe /nologo /target:winexe /define:DISTRIBUTION /win32icon:release\remote.ico "/resource:release\update.pub,update.pub" /optimize+ /r:System.Security.dll /r:System.Runtime.dll "/r:$env:WINDIR\System32\WinMetadata\Windows.Networking.winmd" "/r:$env:WINDIR\System32\WinMetadata\Windows.Foundation.winmd" "/out:$ReceiverPath" Receiver.cs MotionQueue.cs PairWindow.cs Remote.cs Keyboard.cs Update.cs Hotspot.cs
Invoke-Checked "$jdk/javac.exe" -encoding UTF-8 --release 8 -classpath $jar -d obj/classes2130 android/LinkTiming.java android/Pad.java android/Standby.java android/PairClient.java android/Hangul.java android/AirFilter.java
Invoke-Checked "$jdk/jar.exe" cf obj/app.jar -C obj/classes2130 .
Invoke-Checked "$jdk/java.exe" -cp "$bt/lib/d8.jar" com.android.tools.r8.D8 --min-api 26 --lib $jar --output obj obj/app.jar
Invoke-Checked "$bt/aapt.exe" package -f -M android/AndroidManifest.xml -S android/res -I $jar -F obj/base.apk
Push-Location obj
try { Invoke-Checked "$bt/aapt.exe" add base.apk classes.dex } finally {Pop-Location}
Invoke-Checked "$bt/zipalign.exe" -f 4 obj/base.apk obj/aligned.apk
if(!(Test-Path obj/dev.p12)){
 Invoke-Checked "$jdk/keytool.exe" -genkeypair -keystore obj/dev.p12 -storepass android -alias glide -keyalg RSA -keysize 2048 -validity 10000 -dname CN=GlideDev
}
Invoke-Checked "$jdk/java.exe" -jar "$bt/lib/apksigner.jar" sign --ks obj/dev.p12 --ks-pass pass:android --out dist/Glide.apk obj/aligned.apk
Invoke-Checked "$jdk/java.exe" -jar "$bt/lib/apksigner.jar" verify dist/Glide.apk






