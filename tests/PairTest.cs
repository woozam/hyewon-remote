using System;
using System.Net;
using System.Net.Sockets;
using System.Text;
class PairTest {
 static void Main(){
  using(var pc=new PairWindow(Encoding.ASCII.GetBytes("ABCDEFGH23456789")))
  using(var udp=new UdpClient(new IPEndPoint(IPAddress.Loopback,0))){
   do{if(pc.Seconds>0)pc.Toggle();pc.Toggle();}while(pc.Pin[0]!='0');
   Console.WriteLine(((IPEndPoint)udp.Client.LocalEndPoint).Port+" "+pc.Pin);
   udp.Client.ReceiveTimeout=12000;
   bool dropped=false;
   while(true){
    IPEndPoint peer=null;var b=udp.Receive(ref peer);var reply=pc.Handle(b);
    if(reply==null)continue;
    if(reply[3]==4&&!dropped){dropped=true;continue;}
    udp.Send(reply,reply.Length,peer);
    if(reply[3]==4){
     if(pc.Seconds!=0||pc.Handle(new byte[]{71,76,50,1})!=null)throw new Exception("still open");
     return;
    }
   }
  }
 }
}
