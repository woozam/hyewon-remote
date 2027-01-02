$ErrorActionPreference="Stop"
function Invoke-Test($exe){
 & $exe @args
 if($LASTEXITCODE){throw "$exe failed"}
}
$jdk="$env:JAVA_HOME/bin"
$compiler="C:/Windows/Microsoft.NET/Framework64/v4.0.30319/csc.exe"
Invoke-Test $compiler /nologo /out:obj/motiontest.exe MotionQueue.cs 'tests\MotionTest.cs'
Invoke-Test ./obj/motiontest.exe
Invoke-Test "$jdk/javac.exe" -encoding UTF-8 -d obj/testing android/LinkTiming.java tests/LossTest.java
Invoke-Test "$jdk/java.exe" -cp obj/testing com.woozam.glideudp.LossTest
Invoke-Test "$jdk/javac.exe" -encoding UTF-8 -d obj/testing android/Hangul.java tests/Typing.java android/AirFilter.java tests/AirTest.java
Invoke-Test "$jdk/java.exe" -cp obj/testing com.woozam.glideudp.AirTest
Invoke-Test "$jdk/java.exe" -cp obj/testing com.woozam.glideudp.Typing
Invoke-Test $compiler /nologo /r:System.Security.dll /out:obj/test.exe Receiver.cs MotionQueue.cs PairWindow.cs Remote.cs Keyboard.cs
Invoke-Test ./obj/test.exe --test
Invoke-Test $compiler /nologo /r:System.Security.dll /define:KEY_TEST /main:Check /out:obj/check.exe Receiver.cs MotionQueue.cs PairWindow.cs Remote.cs Keyboard.cs 'tests\Check.cs'
Invoke-Test ./obj/check.exe
Invoke-Test $compiler /nologo /out:obj/pairtest.exe PairWindow.cs tests\PairTest.cs
Invoke-Test "$jdk/javac.exe" -encoding UTF-8 -d obj/testing android/PairClient.java tests/PairTest.java
Invoke-Test "$jdk/java.exe" -cp obj/testing com.woozam.glideudp.PairTest
Invoke-Test node test-native.cjs
Invoke-Test node test-player.cjs




