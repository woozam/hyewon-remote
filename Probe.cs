using System;
using System.Net;
using System.Net.Sockets;
using System.Security.Cryptography;
using System.Threading;
partial class Receiver {
 public static int Probe(string addr){
  var r=new Receiver(true);
  r.mac=new HMACSHA256(Key());r.cipherKey=Derive(Key());
  r.target=new IPEndPoint(IPAddress.Parse(addr),41783);
  r.socket=new UdpClient(Port);
  var t=new Thread(r.Run);t.Start();
  for(int i=0;i<25;i++){
   Thread.Sleep(1000);
   Console.WriteLine("{0} seq={1} events={2}",r.status,r.seq,r.events);
   if(r.events>=3)break;
  }
  r.stop=true;t.Join();r.socket.Close();
  return r.events>=3?0:1;
 }
}
class ProbeRunner {static int Main(string[] args){return Receiver.Probe(args[0]);}}

