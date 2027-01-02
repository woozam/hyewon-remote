using System;
using System.Net;
using System.Net.NetworkInformation;
using System.Net.Sockets;
using System.Threading;
using System.Windows.Forms;
using System.Drawing;
using Microsoft.Win32;
using Windows.Networking.Connectivity;
using Windows.Networking.NetworkOperators;
using Windows.Foundation;

partial class Receiver {
 volatile IPEndPoint hotspotProbe;
 volatile bool hotspotBusy;
 volatile bool hotspotOwned;
 bool autoHotspot;
 string hotspotPassword;
 string hotspotName;
 Label hotspotState;
 Button hotspotInfo;

 // Wait off the UI thread. The OS can take several seconds to start ICS.
 static void WaitRadio(IAsyncInfo job){
  for(int i=0;i<240;i++){
   if(job.Status==AsyncStatus.Completed)return;
   if(job.Status==AsyncStatus.Error)throw job.ErrorCode;
   if(job.Status==AsyncStatus.Canceled)throw new OperationCanceledException();
   Thread.Sleep(100);
  }
  job.Cancel();
  throw new TimeoutException();
 }
 static IPAddress HotspotAddress(out IPEndPoint probe){
  probe=null;
  foreach(var adapter in NetworkInterface.GetAllNetworkInterfaces()){
   if(adapter.OperationalStatus!=OperationalStatus.Up||
      adapter.Description.IndexOf("Wi-Fi Direct",StringComparison.OrdinalIgnoreCase)<0)continue;
   foreach(var a in adapter.GetIPProperties().UnicastAddresses){
    if(a.Address.AddressFamily!=AddressFamily.InterNetwork||a.IPv4Mask==null)continue;
    var bytes=a.Address.GetAddressBytes();var mask=a.IPv4Mask.GetAddressBytes();
    if(bytes[0]==169||bytes[3]!=1||mask[3]!=0)continue;
    for(int i=0;i<4;i++)bytes[i]=(byte)(bytes[i]|(~mask[i]&255));
    probe=new IPEndPoint(new IPAddress(bytes),41783);
    return a.Address;
   }
  }
  return null;
 }
 static void SetRadioBand(NetworkOperatorTetheringManager manager,NetworkOperatorTetheringAccessPointConfiguration config,TetheringWiFiBand band){
  config.Band=band;
  var change=manager.ConfigureAccessPointAsync(config);WaitRadio(change);change.GetResults();
 }
 static NetworkOperatorTetheringOperationResult StartRadio(NetworkOperatorTetheringManager manager){
  var start=manager.StartTetheringAsync();WaitRadio(start);return start.GetResults();
 }
 string UpdateRadio(bool enable,out string name,out string password,out IPAddress ip){
  name=password=null;ip=null;
  var profile=NetworkInformation.GetInternetConnectionProfile();
  if(profile==null)return "인터넷 연결 대기 중";
  if(profile.IsWwanConnectionProfile)return "모바일 데이터 공유 제외 · 유선 또는 Wi-Fi 연결 필요";
  var manager=NetworkOperatorTetheringManager.CreateFromConnectionProfile(profile);
  if(!enable){
   if(hotspotOwned&&manager.TetheringOperationalState==TetheringOperationalState.On){
    var end=manager.StopTetheringAsync();WaitRadio(end);
    var stopped=end.GetResults();
    if(stopped.Status!=TetheringOperationStatus.Success)return "공유 종료 실패 · "+stopped.Status;
   }
   hotspotOwned=false;
   return "자동 시작 꺼짐";
  }
  var config=manager.GetCurrentAccessPointConfiguration();
  if(manager.TetheringOperationalState==TetheringOperationalState.Off){
   hotspotProbe=null;
   var previous=config.Band;
   bool changed=false;
   if(previous!=TetheringWiFiBand.FiveGigahertz&&config.IsBandSupported(TetheringWiFiBand.FiveGigahertz)){
    try{SetRadioBand(manager,config,TetheringWiFiBand.FiveGigahertz);changed=true;}
    catch(System.Runtime.InteropServices.COMException){config=manager.GetCurrentAccessPointConfiguration();}
   }
   var result=StartRadio(manager);
   if(result.Status!=TetheringOperationStatus.Success&&changed){
    SetRadioBand(manager,config,previous);result=StartRadio(manager);
   }
   if(result.Status!=TetheringOperationStatus.Success)return "다시 시도 중 · "+result.Status;
   hotspotOwned=true;
   config=manager.GetCurrentAccessPointConfiguration();
  }
  if(manager.TetheringOperationalState!=TetheringOperationalState.On)return "핫스팟 준비 중";
  name=config.Ssid;password=config.Passphrase;
  IPEndPoint probe;
  ip=HotspotAddress(out probe);hotspotProbe=probe;
  string band=config.Band==TetheringWiFiBand.FiveGigahertz?"5 GHz":config.Band==TetheringWiFiBand.TwoPointFourGigahertz?"2.4 GHz":"자동";
  return band+"  ·  "+(ip==null?"주소 확인 중":ip.ToString())+"  ·  "+manager.ClientCount+"대 접속";
 }
 void CheckRadio(ComboBox addresses){
  if(hotspotBusy)return;
  bool enable=autoHotspot;
  if(!enable&&!hotspotOwned){hotspotState.Text="자동 시작 꺼짐";return;}
  hotspotBusy=true;
  ThreadPool.QueueUserWorkItem(delegate{
   string name=null,password=null,message;IPAddress ip=null;
   try{message=UpdateRadio(enable,out name,out password,out ip);}
   catch(Exception error){message="핫스팟 확인 필요 · "+error.HResult.ToString("X8");hotspotProbe=null;}
   try{BeginInvoke(new Action(delegate{
    hotspotBusy=false;
   if(autoHotspot!=enable){CheckRadio(addresses);return;}
    hotspotName=name;hotspotPassword=password;
    hotspotInfo.Enabled=name!=null;
    hotspotState.Text=message;
    if(ip!=null&&!addresses.Items.Contains(ip))addresses.Items.Insert(0,ip);
    if(ip!=null&&!ip.Equals(lastHotspotAddress))addresses.SelectedItem=ip;
    lastHotspotAddress=ip;
   }));}catch(InvalidOperationException){}
  });
 }
 IPAddress lastHotspotAddress;
 void AddHotspot(ComboBox addresses,Color mint){
  using(var options=Registry.CurrentUser.CreateSubKey(Options))autoHotspot=(int)options.GetValue("AutoHotspot",0)==1;
  var toggle=new CheckBox{Text="PC 핫스팟 자동 시작 및 복구",Checked=autoHotspot,AutoSize=true,Left=24,Top=414,Font=new Font("Malgun Gothic",10),ForeColor=Color.White};
  Controls.Add(toggle);
  hotspotState=Line(autoHotspot?"핫스팟 준비 중":"자동 시작 꺼짐",448,10,mint);hotspotState.Height=30;
  hotspotInfo=new Button{Left=327,Top=407,Width=145,Height=34,Text="접속 정보",BackColor=mint,Enabled=false};
  Controls.Add(hotspotInfo);hotspotInfo.BringToFront();
  hotspotInfo.Click+=delegate{
   MessageBox.Show(this,"Wi-Fi 이름   "+hotspotName+"\n암호   "+hotspotPassword+"\n\n폰에서 이 Wi-Fi를 저장하고 자동 재연결을 켜세요.\n리모컨 설정에서 ‘핫스팟 주소 사용’을 누르세요.","전용 Wi-Fi 연결",MessageBoxButtons.OK,MessageBoxIcon.Information);
  };
  toggle.CheckedChanged+=delegate{
   autoHotspot=toggle.Checked;hotspotInfo.Enabled=false;hotspotProbe=null;
   using(var options=Registry.CurrentUser.CreateSubKey(Options))options.SetValue("AutoHotspot",autoHotspot?1:0);
   hotspotState.Text=autoHotspot?"핫스팟 준비 중":"공유 종료 중";
   CheckRadio(addresses);
  };
  var radioTimer=new System.Windows.Forms.Timer{Interval=10000};
  radioTimer.Tick+=delegate{if(autoHotspot||hotspotOwned)CheckRadio(addresses);};
  Shown+=delegate{radioTimer.Start();CheckRadio(addresses);};
  FormClosed+=delegate{radioTimer.Dispose();};
 }
}
