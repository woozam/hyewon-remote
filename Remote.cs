using System;
using System.IO;
using System.IO.Pipes;
using System.Security.AccessControl;
using System.Security.Principal;
using System.Text;
using System.Threading;
using System.Diagnostics;
using Microsoft.Win32;

partial class Receiver {
 const string Origin="chrome-extension://ecnfepaakfelimfdoahbaekpjlideidm/";
 const string Host="com.woozam.glide";
 static string PipeName {get{return "GlideChrome-"+WindowsIdentity.GetCurrent().User.Value;}}
 static void RegisterChrome(){
  string path=Path.Combine(AppDomain.CurrentDomain.BaseDirectory,"host.json");
  if(!File.Exists(path))return;
  using(var key=Registry.CurrentUser.CreateSubKey(@"Software\Google\Chrome\NativeMessagingHosts\"+Host))key.SetValue("",path);
 }
 // Chrome starts a separate copy of this executable for its native port.
 static int Native(){
  var input=new BinaryReader(Console.OpenStandardInput());
  var output=new BinaryWriter(Console.OpenStandardOutput());
  var replies=new System.Collections.Concurrent.BlockingCollection<int>();
  var reader=new Thread(delegate(){
   try{while(true){
    int len=input.ReadInt32();if(len<1||len>3)break;
    int n;if(!int.TryParse(Encoding.ASCII.GetString(input.ReadBytes(len)),out n))break;
    replies.Add(n);
   }}catch(IOException){}finally{Environment.Exit(0);}
  }){IsBackground=true};reader.Start();
  var acl=new PipeSecurity();
  acl.AddAccessRule(new PipeAccessRule(WindowsIdentity.GetCurrent().User,PipeAccessRights.FullControl,AccessControlType.Allow));
  acl.AddAccessRule(new PipeAccessRule(new SecurityIdentifier(WellKnownSidType.NetworkSid,null),PipeAccessRights.FullControl,AccessControlType.Deny));
  while(true){
   using(var pipe=new NamedPipeServerStream(PipeName,PipeDirection.InOut,1,PipeTransmissionMode.Byte,PipeOptions.None,64,64,acl)){
    pipe.WaitForConnection();
    try{
     int cmd=pipe.ReadByte();if(cmd<1||cmd>12)continue;
     byte[] json=Encoding.ASCII.GetBytes(cmd.ToString());
     output.Write(json.Length);output.Write(json);output.Flush();
     int r;if(!replies.TryTake(out r,4300))return 1;
     pipe.WriteByte((byte)r);
    }catch(IOException){}
   }
  }
 }
 static readonly string[] sites={"","youtube.com","netflix.com","tving.com","coupangplay.com","disneyplus.com"};
 static ProcessStartInfo ChromeShortcut(int cmd){
  if(cmd<1||cmd>=sites.Length)return null;
  const string app=@"\SOFTWARE\Microsoft\Windows\CurrentVersion\App Paths\chrome.exe";
  foreach(string hive in new[]{"HKEY_CURRENT_USER","HKEY_LOCAL_MACHINE"}){
   string path=Registry.GetValue(hive+app,"",null) as string;
   if(String.IsNullOrEmpty(path))continue;
   path=path.Trim('"');
   if(Path.IsPathRooted(path)&&File.Exists(path))
    return new ProcessStartInfo(path,"https://www."+sites[cmd]+"/"){UseShellExecute=false};
  }
  foreach(string root in new[]{Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
    Environment.GetEnvironmentVariable("ProgramW6432"),Environment.GetEnvironmentVariable("ProgramFiles"),
    Environment.GetEnvironmentVariable("ProgramFiles(x86)")}){
   if(String.IsNullOrEmpty(root))continue;
   string path=Path.Combine(root,@"Google\Chrome\Application\chrome.exe");
   if(File.Exists(path))return new ProcessStartInfo(path,"https://www."+sites[cmd]+"/"){UseShellExecute=false};
  }
  return null;
 }
 static int OpenShortcut(int cmd){
  try{
   var info=ChromeShortcut(cmd);
   if(info!=null)using(var browser=Process.Start(info)){return 2;}
  }catch(Exception){return 3;}
  return 3;
 }
 static int Dispatch(int cmd){
  bool sent=false;
  try{
   using(var pipe=new NamedPipeClientStream(".",PipeName,PipeDirection.InOut,PipeOptions.Asynchronous,TokenImpersonationLevel.Identification)){
    pipe.Connect(350);pipe.WriteByte((byte)cmd);sent=true;
    byte[] buf=new byte[1];var pending=pipe.BeginRead(buf,0,1,null,null);
    using(var wait=pending.AsyncWaitHandle){
     if(!wait.WaitOne(5000))return 8;
     if(pipe.EndRead(pending)!=1)return 8;
     // A background Chrome instance can have a native port but no tab window.
     if(buf[0]==7&&cmd>=1&&cmd<sites.Length)return OpenShortcut(cmd);
     return buf[0];
    }
   }
  }catch(TimeoutException){}catch(IOException){}catch(UnauthorizedAccessException){}
  catch(Exception){return 3;}
  // Never repeat a command whose reply was lost.
  return sent?8:OpenShortcut(cmd);
 }
 sealed class Request {public int id;public volatile int result=1;}
 Request request;
 void Remote(byte[] packet){
  int cmd=packet[45],id=packet[46];
  if(cmd==0||id==0||cmd>12)return;
  if(request==null||request.id!=id){
   var next=new Request{id=id};request=next;
   if(dry)next.result=2;
   else ThreadPool.QueueUserWorkItem(delegate{next.result=Dispatch(cmd);});
  }
  packet[44]=(byte)((packet[44]&3)|(request.result<<2));
 }
}

