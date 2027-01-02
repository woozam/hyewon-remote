using System;
using System.IO;
using System.Runtime.InteropServices;
partial class Receiver {
 public static void VerifyMotion(){
  var r=new Receiver(true);r.Reset();
  byte[] b=new byte[64];b[0]=1;b[45]=130;
  Array.Copy(BitConverter.GetBytes(r.session),0,b,8,8);
  Action<byte,byte,byte,byte> frame=(seq,tick,x,buttons)=>{
   b[16]=seq;b[24]=x;b[44]=buttons;b[46]=tick;b[47]=0;r.Sign(b);
   if(!r.Accept(b)||r.request!=null)throw new Exception("timing metadata interpreted as command");
  };
  frame(1,10,5,0);
  if(r.events!=1||r.motion.Pending)throw new Exception("initial motion");
  frame(3,18,55,0);
  if(!r.motion.Pending)throw new Exception("packet gap");
  frame(4,19,55,1);
  if(r.motion.Pending||r.held!=1)throw new Exception("click delayed");
  frame(5,20,55,0);
  if(r.held!=0)throw new Exception("release delayed");
  Console.WriteLine("Motion metadata, gap recovery and immediate click OK");
 }
 public static void VerifyTyping(){
  var r=new Receiver(true);r.Reset();r.session=3;
  foreach(int packed in new[]{0x5b,0x143,0x209,0x844,0x51b,0x2e,0x7b}){
   var keys=Shortcut(packed);
   int middle=keys.Length/2-1;
   if(keys[middle].payload.keyboard.vk!=(packed&255))throw new Exception("shortcut key");
   for(int i=0;i<=middle;i++){
    var down=keys[i].payload.keyboard;
    var up=keys[keys.Length-1-i].payload.keyboard;
    if(down.vk!=up.vk||up.flags!=(down.flags|2))throw new Exception("release order");
   }
  }
  if(Shortcut(0x844)[0].payload.keyboard.vk!=0x5b||Shortcut(0x209)[0].payload.keyboard.vk!=18||
     Shortcut(0x143)[0].payload.keyboard.vk!=17||Shortcut(0x51b).Length!=6)throw new Exception("modifier");
  int[] vk={0xaf,0xae,0x26,0x28};
  for(int i=0;i<4;i++){
   var press=Stroke((char)(22+i),false).payload.keyboard;
   var lift=Stroke((char)(22+i),true).payload.keyboard;
   if(press.vk!=vk[i]||lift.vk!=vk[i]||press.flags!=1||lift.flags!=3)throw new Exception("volume or arrow");
  }
  if(Stroke((char)31,false).payload.mouse.data!=2||Stroke((char)31,true).payload.mouse.flags!=256)throw new Exception("mouse forward");
  if(Marshal.SizeOf(typeof(NativeInput))!=(IntPtr.Size==8?40:28))throw new Exception("ABI");
  if(Stroke('한',false).payload.keyboard.scan!=54620||Stroke((char)8,true).payload.keyboard.vk!=8)throw new Exception("input");
  foreach(char key in new char[]{(char)28,(char)29}){
   var down=Stroke(key,false).payload.keyboard;var up=Stroke(key,true).payload.keyboard;
   if(down.vk!=(key==28?37:39)||down.vk!=up.vk||down.flags!=1||up.flags!=3)throw new Exception("arrow");
  }
  var back=Stroke((char)30,false);var release=Stroke((char)30,true);
  if(back.type!=0||back.payload.mouse.data!=1||back.payload.mouse.flags!=128||release.payload.mouse.flags!=256)throw new Exception("mouse back");
  for(int i=1;i<=3;i++){
   var b=File.ReadAllBytes("obj/fixture"+i);
   b[71]^=1;if(r.Accept(b))throw new Exception("invalid tag");
   b[71]^=1;
   if(!r.Accept(b)||b[47]!=5||b[28]!=1||r.events!=(i==3?4:2))throw new Exception("retry or ack");
   var expected=i==3?"PC":"한글";
   if(r.testText!=expected)throw new Exception("text");
   if(r.Accept(File.ReadAllBytes("obj/fixture"+i)))throw new Exception("replay");
  }
  Console.WriteLine("Java to C# encrypted key packets, Unicode, duplicate suppression, ABI OK");
 }
}
class Check {static void Main(){Receiver.VerifyMotion();Receiver.VerifyTyping();}}


