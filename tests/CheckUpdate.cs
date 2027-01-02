using System;
using System.IO;
using System.Reflection;
class CheckUpdate {
 static int Main(){
 var assembly=Assembly.LoadFile(Path.GetFullPath("obj/Glide.exe"));
 var tp=assembly.GetType("Receiver");var flags=BindingFlags.Static|BindingFlags.NonPublic;
 var verify=tp.GetMethod("CheckRelease",flags);
 string line=File.ReadAllText("dist/public/update.txt");
 object[] values={line,null};
 var hash=verify.Invoke(null,values);
 Console.WriteLine("Verified "+values[1]);
 tp.GetMethod("VerifySetup",flags).Invoke(null,new object[]{"dist/public/HyewonSetup.exe",hash});
 if(values[1].ToString()!=assembly.GetName().Version.ToString(3))return 2;
 try{verify.Invoke(null,new object[]{"8.99.9"+line.Substring(line.IndexOf('|')),null});return 1;}catch(TargetInvocationException e){if(!(e.InnerException is InvalidDataException))throw;}
 Console.WriteLine("Installer verified and modified version rejected");
 return 0;
 }
}
