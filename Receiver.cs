using System;
using System.IO;
using System.Net;
using System.Net.Sockets;
using System.Drawing;
using System.Windows.Forms;
using System.Security.Cryptography;
using System.Runtime.InteropServices;
using System.Diagnostics;
using System.Threading;
using Microsoft.Win32;

partial class Receiver : Form {
 const int Port=41782;
 static readonly RandomNumberGenerator rng=RandomNumberGenerator.Create();
 static byte[] RandomBytes(int n){var b=new byte[n];rng.GetBytes(b);return b;}
 static byte[] Key(){
  var dir=Directory.CreateDirectory(Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),"GlideUDP"));
  string file=Path.Combine(dir.FullName,"key");
  if(File.Exists(file))return ProtectedData.Unprotect(File.ReadAllBytes(file),null,DataProtectionScope.CurrentUser);
  var b=RandomBytes(16);
  for(int i=0;i<b.Length;i++)b[i]=(byte)"ABCDEFGHJKLMNPQRSTUVWXYZ23456789"[b[i]%32];
  File.WriteAllBytes(file,ProtectedData.Protect(b,null,DataProtectionScope.CurrentUser));return b;
 }
 [StructLayout(LayoutKind.Sequential)]
 struct NativeInput {public int type;public Payload payload;}
 [StructLayout(LayoutKind.Sequential)]
 struct Mouse {public int dx,dy,data,flags,time;public UIntPtr extra;}
 [DllImport("user32.dll")] static extern uint SendInput(uint count,NativeInput[] inputs,int size);
 bool dry;
 int events;
 void Emit(int flag,int x=0,int y=0,int data=0){
  events++;
  if(dry)return;
  var e=new NativeInput{payload=new Payload{mouse=new Mouse{dx=x,dy=y,flags=flag,data=data}}};
  if(SendInput(1,new[]{e},Marshal.SizeOf(e))!=1) status="입력 차단됨 • 일반 창에서 다시 시도하세요";
 }
 int held;
 void Buttons(int b){
  if(((held^b)&1)!=0)Emit((b&1)!=0?2:4);
  if(((held^b)&2)!=0)Emit((b&2)!=0?8:16);
  held=b;
 }
 long session,client,seq;
 int[] previous=new int[6];
 readonly MotionQueue motion=new MotionQueue();
 readonly Stopwatch movementClock=Stopwatch.StartNew();
 readonly Action<int,int> move;
 [DllImport("winmm.dll")] static extern uint timeBeginPeriod(uint period);
 [DllImport("winmm.dll")] static extern uint timeEndPeriod(uint period);
 void Reset(){
  motion.Clear();
  Buttons(0);session=BitConverter.ToInt64(RandomBytes(8),0)|1;
  keyId=keyResult=0;request=null;client=seq=0;Array.Clear(previous,0,6);
 }
 HMACSHA256 mac;
 void Sign(byte[] b){Array.Copy(mac.ComputeHash(b,0,48),0,b,48,16);}
 // Zero session requests a challenge. Only the first authenticated client owns the session.
 bool Accept(byte[] b){
  bool typing=b.Length==96;
  if(typing?(b[47]!=4||session==0||BitConverter.ToInt64(b,8)==0):b.Length!=64)return false;
  int offset=b.Length-16;
  var tag=mac.ComputeHash(b,0,offset);int bad=0;
  for(int i=0;i<16;i++)bad|=tag[i]^b[offset+i];
  if(bad!=0)return false;
  long c=BitConverter.ToInt64(b,0),s=BitConverter.ToInt64(b,8),n=BitConverter.ToInt64(b,16);
  if(c==0||n<=0||(client!=0&&client!=c))return false;
  if(s==0){Array.Copy(BitConverter.GetBytes(session),0,b,8,8);b[47]=1;Sign(b);return true;}
  if(s!=session||n<=seq||(!typing&&b[47]!=0))return false;
  bool gap=n-seq>1;
  client=c;seq=n;
  // Upper six bits of the button byte count shakes, including in key frames.
  bool center=(b[44]&252)!=(previous[5]&252);
  int[] d=new int[6];
  for(int i=0;i<6;i++){int v=BitConverter.ToInt32(b,24+i*4);d[i]=unchecked(v-previous[i]);previous[i]=v;}
  int buttons=previous[5]&3;

  bool timed=(b[45]&252)==128;
  int level=timed?b[45]&3:0;
  bool direct=level==0||typing||buttons!=held||d[2]!=0||d[3]!=0||d[4]!=0;
  if(center)motion.Clear();
  else if(direct)motion.Flush(move);
  Buttons(held|buttons);
  if(center && (held|buttons)==0)Emit(0x8001,32768,32768); // absolute move on primary display
  else if(Math.Abs((long)d[0])<4096&&Math.Abs((long)d[1])<4096&&(d[0]!=0||d[1]!=0)){
   if(direct)move(d[0],d[1]);
   else motion.Move(movementClock.ElapsedMilliseconds,b[46],level,gap,d[0],d[1],move);
  }
  if(d[2]!=0&&Math.Abs((long)d[2])<20)Emit(2048,0,0,d[2]*120);
  Buttons(buttons);
  for(int i=0;i<2;i++)if((held&(1<<i))==0)
   for(int j=0;j<Math.Min(4,d[i+3]);j++){Emit(i==0?2:8);Emit(i==0?4:16);}
  if(typing)Keyboard(b);else{Remote(b);b[47]=2;}
  Sign(b);return true;
 }
 volatile string status="연결 대기 중";
 volatile string diagnostic="";
 volatile bool stop;
 volatile IPEndPoint target;
 volatile string lastPhone;
 const string RunKey=@"Software\Microsoft\Windows\CurrentVersion\Run";
 const string Options=@"Software\GlideUDP";
 static void SetStartup(bool enabled){
  using(var run=Registry.CurrentUser.CreateSubKey(RunKey)){
   if(enabled)run.SetValue("GlideUDP","\""+Application.ExecutablePath+"\" --startup");
   else run.DeleteValue("GlideUDP",false);
  }
  using(var options=Registry.CurrentUser.CreateSubKey(Options))options.SetValue("Startup",enabled?1:0);
 }
 UdpClient socket;
 Thread worker;
 PairWindow pairing;
 void Run(){
  bool precise=false;long releaseTimer=0;
  var clock=Stopwatch.StartNew();long last=0,probe=-1000,standby=-1;
  Reset();
  try{
   while(!stop){
    if(client!=0&&clock.ElapsedMilliseconds-last>750){Reset();status="연결 대기 중";}
    if(standby>=0&&clock.ElapsedMilliseconds-standby>15000){standby=-1;if(client==0)status="연결 대기 중";}
    var dest=target;
#if DISTRIBUTION
    var direct=hotspotProbe;
    if(dest==null)dest=direct;
#endif
    if(dest!=null&&client==0&&clock.ElapsedMilliseconds-probe>=600){
     probe=clock.ElapsedMilliseconds;
     var hello=new byte[64];hello[47]=3;Array.Copy(BitConverter.GetBytes(session),0,hello,8,8);Sign(hello);
     try{socket.Send(hello,64,dest);}catch(SocketException){}
#if DISTRIBUTION
     if(direct!=null&&!direct.Equals(dest)){
      try{socket.Send(hello,64,direct);}catch(SocketException){}
     }
#endif
    }
    long now=movementClock.ElapsedMilliseconds;
    motion.Drain(now,move);
    if(motion.Pending){
     if(!precise)precise=timeBeginPeriod(1)==0;
     releaseTimer=now+250;
    }else if(precise&&now>=releaseTimer){timeEndPeriod(1);precise=false;}
    if(!socket.Client.Poll(motion.WaitMicros(now),SelectMode.SelectRead))continue;
    IPEndPoint peer=null;
    try{
     byte[] b=socket.Receive(ref peer);
     if(b.Length==4||b.Length==516){
      var reply=pairing.Handle(b);
      if(b[0]==71&&b[1]==76&&b[2]==50){
       diagnostic=reply==null?(pairing.Seconds==0?"요청 도착 · 코드 표시를 다시 누르세요":"코드 확인 실패 · 다시 시도하세요"):
        reply[3]==5?"코드 불일치 · 4자리 숫자를 확인하세요":
        reply[3]==4?"코드 확인 완료 · 폰 응답 대기 중":"폰 요청 도착 · 코드 확인 대기 중";
      }
      if(reply!=null)socket.Send(reply,reply.Length,peer);
      continue;
     }
     bool idle=b.Length==64&&b[47]==6&&BitConverter.ToInt64(b,8)==0;
     if(!Accept(b)){
      if(client==0&&b.Length==64&&b[47]==0&&BitConverter.ToInt64(b,8)==0)
       diagnostic="인증 실패 · 이 PC의 새 코드를 폰에 입력하세요";
      continue;
     }
     if(idle){
      standby=clock.ElapsedMilliseconds;status="연결됨   "+peer.Address+"   ·   폰 대기";
      b[47]=7;Sign(b);
     }
     if(b[47]==2||b[47]==5){
      diagnostic="";
      standby=-1;last=clock.ElapsedMilliseconds;
      if(!status.StartsWith("입력"))status="연결됨   "+peer.Address;
      if(lastPhone!=peer.Address.ToString())lastPhone=peer.Address.ToString();
     }
     socket.Send(b,64,peer);
    }catch(SocketException){}
   }
  }finally{if(precise)timeEndPeriod(1);Buttons(0);}
 }
 Label Line(string s,int y,int size,Color col){
  var l=new Label{Text=s,Left=24,Top=y,Width=460,Height=44,Font=new Font("Malgun Gothic",size,FontStyle.Bold),ForeColor=col};
  Controls.Add(l);return l;
 }
 bool exiting;
 void ExitReceiver(){exiting=true;Close();}
 void RestoreReceiver(){Show();WindowState=FormWindowState.Normal;Activate();}
 static string InstanceEvent(string name){
  return @"Local\HyewonRemote-"+System.Security.Principal.WindowsIdentity.GetCurrent().User.Value+"-"+name;
 }
 Receiver(bool test,string addr=null,bool startup=false){
  move=(x,y)=>Emit(1,x,y);
  dry=test;var key=test?new byte[16]:Key();mac=new HMACSHA256(key);cipherKey=Derive(key);
  if(test)return;
#if DISTRIBUTION
  Shown+=delegate{AutoUpdate();};
#endif
  pairing=new PairWindow(key);
  socket=new UdpClient(new IPEndPoint(IPAddress.Any,Port));
  socket.EnableBroadcast=true;
  Text="혜원리모컨";Icon=Icon.ExtractAssociatedIcon(Application.ExecutablePath);ClientSize=new Size(510,474);BackColor=Color.FromArgb(16,26,39);FormBorderStyle=FormBorderStyle.FixedSingle;MaximizeBox=false;
  var menu=new ContextMenuStrip();
  menu.Items.Add("혜원리모컨 열기",null,delegate{RestoreReceiver();});
  menu.Items.Add("종료",null,delegate{ExitReceiver();});
  var tray=new NotifyIcon{Icon=Icon,Text="혜원리모컨",ContextMenuStrip=menu,Visible=true};
  tray.DoubleClick+=delegate{RestoreReceiver();};
  if(startup){WindowState=FormWindowState.Minimized;Shown+=delegate{Hide();};}
  bool enabled;
  using(var options=Registry.CurrentUser.CreateSubKey(Options)){
   enabled=(int)options.GetValue("Startup",1)!=0;
   if(addr==null)addr=options.GetValue("Phone") as string;
  }
  if(enabled)SetStartup(true);
  var auto=new CheckBox{Text="Windows 로그인 시 자동 실행",Checked=enabled,AutoSize=true,Left=24,Top=374,Font=new Font("Malgun Gothic",10),ForeColor=Color.White};
  auto.CheckedChanged+=delegate{SetStartup(auto.Checked);};
  Controls.Add(auto);
  var mint=Color.FromArgb(98,230,200);
  Line("혜원리모컨    /    UDP  41782",20,14,mint);
  var ips=Array.FindAll(Dns.GetHostAddresses(Dns.GetHostName()),a=>a.AddressFamily==AddressFamily.InterNetwork);
  Line("PC 주소  •  휴대폰에 입력",70,10,Color.LightGray);
  var list=new ComboBox{Left=24,Top=99,Width=450,Font=new Font("Consolas",15),DropDownStyle=ComboBoxStyle.DropDownList};
  list.Items.AddRange(ips);if(ips.Length>0)list.SelectedIndex=0;Controls.Add(list);list.BringToFront();
  var caption=Line("새 휴대폰 연결  •  숫자 4자리",145,10,Color.LightGray);caption.Height=28;
  var code=Line("••••",173,22,Color.White);code.Width=235;code.Height=54;
  code.TextAlign=ContentAlignment.MiddleLeft;
  var show=new Button{Text="코드 표시",Left=302,Top=179,Width=170,Height=40,BackColor=mint};
  Controls.Add(show);
  Action refresh=delegate{
   int seconds=pairing.Seconds;
   caption.Text=seconds>0?"연결 코드  •  "+seconds+"초 남음":"새 휴대폰 연결  •  숫자 4자리";
   code.Text=seconds>0?pairing.Pin:"••••";
   show.Text=seconds>0?"코드 닫기":"코드 표시";
  };
  show.Click+=delegate{pairing.Toggle();diagnostic=pairing.Seconds>0?"폰 요청 미수신 · PC 주소와 Wi-Fi 확인":"";refresh();};
  Line("PC에서 먼저 연결  •  휴대폰 IPv4 입력 (선택)",235,10,Color.LightGray);
  var phone=new TextBox{Left=24,Top=267,Width=290,Font=new Font("Consolas",15)};
  var send=new Button{Left=327,Top=266,Width=145,Height=34,Text="연결 요청",BackColor=mint};
  Controls.Add(phone);Controls.Add(send);send.BringToFront();phone.BringToFront();
  send.Click+=delegate{
   if(target!=null){target=null;lastPhone=null;phone.Enabled=true;send.Text="연결 요청";
    using(var options=Registry.CurrentUser.CreateSubKey(Options))options.DeleteValue("Phone",false);return;}
   IPAddress ip;
   if(!IPAddress.TryParse(phone.Text.Trim(),out ip)||ip.AddressFamily!=AddressFamily.InterNetwork){MessageBox.Show("휴대폰 IPv4 주소를 확인하세요.");return;}
   target=new IPEndPoint(ip,41783);phone.Enabled=false;send.Text="요청 중지";
  };
  if(addr!=null){phone.Text=addr;IPAddress dest;if(IPAddress.TryParse(addr,out dest)&&dest.AddressFamily==AddressFamily.InterNetwork){target=new IPEndPoint(dest,41783);phone.Enabled=false;send.Text="요청 중지";}}
  var state=Line(status,313,12,mint);state.Height=30;
  var detail=Line("",344,10,Color.LightGray);detail.Height=28;
#if DISTRIBUTION
  ClientSize=new Size(510,532);
  AddHotspot(list,mint);
#endif
  Line("창을 닫아도 연결됩니다. 트레이 메뉴에서 종료하세요.",ClientSize.Height-48,10,Color.LightGray);
  string saved=null;
  var restore=new EventWaitHandle(false,EventResetMode.AutoReset,InstanceEvent("Show"));
  var quit=new EventWaitHandle(false,EventResetMode.AutoReset,InstanceEvent("Exit"));
  var timer=new System.Windows.Forms.Timer{Interval=200};timer.Tick+=delegate{
   if(quit.WaitOne(0)){ExitReceiver();return;}
   if(restore.WaitOne(0))RestoreReceiver();
   state.Text=status;detail.Text=diagnostic;refresh();
   var current=lastPhone;
   if(saved!=current){
    saved=current;
    if(current!=null){
     using(var options=Registry.CurrentUser.CreateSubKey(Options))options.SetValue("Phone",current);
    }
   }
  };timer.Start();
  worker=new Thread(Run){IsBackground=true};worker.Start();
  FormClosing+=delegate(object sender,FormClosingEventArgs e){
   if(!exiting&&e.CloseReason==CloseReason.UserClosing){e.Cancel=true;Hide();return;}
   timer.Dispose();restore.Dispose();quit.Dispose();
   tray.Visible=false;tray.Dispose();menu.Dispose();
   stop=true;worker.Join();socket.Close();pairing.Dispose();
  };
 }
 [STAThread] static int Main(string[] args){
  try{
   if(args.Length>0&&args[0]==Origin)return Native();
   Application.EnableVisualStyles();
   if(args.Length==1&&args[0]=="--test"){
    var r=new Receiver(true);r.Reset();
    var b=new byte[64];b[0]=1;b[16]=1;r.Sign(b);
    if(!r.Accept(b))return 1;
    b[47]=0;b[24]=8;b[32]=1;b[36]=1;b[44]=2;r.Sign(b);
    var clone=(byte[])b.Clone();
    if(!r.Accept(b)||r.events!=5||r.Accept(clone))return 2;
    clone[16]=2;if(r.Accept(clone))return 3;
    clone[45]=7;clone[46]=1;r.Sign(clone);
    if(!r.Accept(clone)||clone[44]!=10)return 6;
    var req=r.request;clone[47]=0;clone[16]=3;clone[44]=2;r.Sign(clone);
    if(!r.Accept(clone)||r.request!=req)return 7;
    int before=r.events;
    clone[47]=0;clone[16]=4;clone[44]=0;r.Sign(clone);
    if(!r.Accept(clone)||r.events!=before+1)return 8;
    clone[47]=0;clone[16]=6;clone[44]=4;clone[24]=35;r.Sign(clone);
    if(!r.Accept(clone)||r.events!=before+2)return 9;
    clone[47]=0;clone[16]=7;clone[44]=4;r.Sign(clone);
    if(!r.Accept(clone)||r.events!=before+2)return 10;
    r.Reset();r.Sign(clone);if(r.held!=0||r.Accept(clone))return 4;
    return 0;
   }
   bool shutdown=args.Length==1&&args[0]=="--quit";
   EventWaitHandle signal;
   if(EventWaitHandle.TryOpenExisting(InstanceEvent(shutdown?"Exit":"Show"),out signal)){
    using(signal)signal.Set();
    return 0;
   }
   if(shutdown)return 0;
   try{RegisterChrome();}catch(Exception e){MessageBox.Show(e.Message,"Glide Chrome");}
   Application.Run(new Receiver(false,args.Length==2&&args[0]=="--phone"?args[1]:null,args.Length==1&&args[0]=="--startup"));return 0;
  }catch(Exception e){if(args.Length==0||args[0]!="--test"&&args[0]!=Origin)MessageBox.Show(e.Message,"Glide UDP");return 5;}
 }
}







