using System;
using System.Net;
using System.IO;
using System.Text;
using System.Diagnostics;
using System.Security.Cryptography;
using System.Windows.Forms;
using System.Threading;

[assembly:System.Reflection.AssemblyVersion("2.12.0.0")]
partial class Receiver {
 const string Releases="https://github.com/woozam/hyewon-remote/releases/";
 static string CheckRelease(string line, out Version version){
  var fields=line.Trim().Split('|');
  if(fields.Length!=4||fields[1].Length!=64||fields[2].Length!=64)throw new InvalidDataException();
  using(var rsa=new RSACryptoServiceProvider()){
   rsa.PersistKeyInCsp=false;
   using(var file=new StreamReader(typeof(Receiver).Assembly.GetManifestResourceStream("update.pub")))rsa.FromXmlString(file.ReadToEnd());
   var data=Encoding.ASCII.GetBytes(string.Join("|",fields,0,3));
   if(!rsa.VerifyData(data,"SHA256",Convert.FromBase64String(fields[3])))throw new InvalidDataException("Invalid update signature");
  }
  version=new Version(fields[0]);
  return fields[1];
 }
 static void VerifySetup(string file,string hash){
  using(var input=File.OpenRead(file))
  using(var sha=SHA256.Create()){
   if(BitConverter.ToString(sha.ComputeHash(input)).Replace("-","")!=hash)throw new InvalidDataException("Invalid installer");
  }
 }
 static void FetchUpdate(string path,Stream output,int limit){
  var request=(HttpWebRequest)WebRequest.Create(Releases+path);
  request.Timeout=12000;request.ReadWriteTimeout=15000;request.UserAgent="HyewonRemote";
  using(var res=request.GetResponse())
  using(var input=res.GetResponseStream()){
   if(res.ResponseUri.Scheme!="https")throw new InvalidDataException();
   byte[] b=new byte[32768];int n;
   while((n=input.Read(b,0,b.Length))>0){
    limit-=n;if(limit<0)throw new InvalidDataException();
    output.Write(b,0,n);
   }
  }
 }
 void AutoUpdate(){
  if(!File.Exists(Path.Combine(Application.StartupPath,"installed.flag")))return;
  ThreadPool.QueueUserWorkItem(delegate{
   try{
    ServicePointManager.SecurityProtocol|=SecurityProtocolType.Tls12;
    Version next;string hash;
    using(var m=new MemoryStream()){
     FetchUpdate("latest/download/update.txt",m,4096);
     hash=CheckRelease(Encoding.ASCII.GetString(m.ToArray()),out next);
    }
    if(next<=typeof(Receiver).Assembly.GetName().Version)return;
    string folder=Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),"HyewonUpdates");
    Directory.CreateDirectory(folder);
    string exe=Path.Combine(folder,Guid.NewGuid().ToString("N")+".exe");
    using(var stream=new FileStream(exe,FileMode.CreateNew,FileAccess.Write,FileShare.None))
     FetchUpdate("download/v"+next+"/HyewonSetup.exe",stream,32000000);
    VerifySetup(exe,hash);
    BeginInvoke(new Action(delegate{
     try{
      using(var locked=File.OpenRead(exe)){
       VerifySetup(exe,hash);
       var proc=Process.Start(new ProcessStartInfo(exe,"/VERYSILENT /NORESTART /SUPPRESSMSGBOXES /UPDATE"){UseShellExecute=false});
       if(proc!=null){proc.Dispose();ExitReceiver();}
      }
     }catch(Exception e){Debug.WriteLine(e.Message);}
    }));
   }catch(Exception e){Debug.WriteLine(e.Message);}
  });
 }
}
