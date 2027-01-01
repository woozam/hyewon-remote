using System;
using System.IO;
using System.Security.Cryptography;
using System.Runtime.InteropServices;
using System.Text;

partial class Receiver {
 #if KEY_TEST
 public string testText;
 #endif
 int keyId,keyResult;
 byte[] cipherKey;
 static byte[] Derive(byte[] key){
  using(var h=new HMACSHA256(key))return h.ComputeHash(Encoding.ASCII.GetBytes("Glide keyboard v1"));
 }
 // KEYBDINPUT shares the native INPUT union with MOUSEINPUT.
 [StructLayout(LayoutKind.Sequential)]
 struct KeyStroke {public ushort vk,scan;public int flags,time;public UIntPtr extra;}
 [StructLayout(LayoutKind.Explicit)]
 struct Payload {
  [FieldOffset(0)]public Mouse mouse;
  [FieldOffset(0)]public KeyStroke keyboard;
 }
 static NativeInput Stroke(char c,bool up){
  if(c==30||c==31)return new NativeInput{payload=new Payload{mouse=new Mouse{data=c==30?1:2,flags=up?0x100:0x80}}};
  // Volume up/down, up/down, left/right. Each is an extended Windows key.
  if((c>=22&&c<=25)||c==28||c==29)return new NativeInput{type=1,payload=new Payload{keyboard=new KeyStroke{
   vk=(ushort)(c==22?0xaf:c==23?0xae:c==24?0x26:c==25?0x28:c==28?0x25:0x27),
   scan=(ushort)(c==22?0x30:c==23?0x2e:c==24?0x48:c==25?0x50:c==28?0x4b:0x4d),flags=1|(up?2:0)}}};
  bool special=c<32;
  return new NativeInput{type=1,payload=new Payload{keyboard=new KeyStroke{
   vk=special?(ushort)c:(ushort)0,scan=special?(ushort)0:(ushort)c,flags=(special?0:4)|(up?2:0)}}};
 }
 static NativeInput VirtualKey(int vk,bool up){
  bool extended=vk==0x5b||(vk>=0x21&&vk<=0x28)||vk==0x2d||vk==0x2e;
  return new NativeInput{type=1,payload=new Payload{keyboard=new KeyStroke{
   vk=(ushort)vk,flags=(extended?1:0)|(up?2:0)}}};
 }
 // A complete shortcut travels in one encrypted frame, including all releases.
 static NativeInput[] Shortcut(int packed){
  int vk=packed&255,mask=packed>>8;
  if(mask>15||vk==0)return null;
  int[] modifiers={0x11,0x12,0x10,0x5b};
  var events=new System.Collections.Generic.List<NativeInput>(10);
  for(int i=0;i<4;i++)if((mask&(1<<i))!=0)events.Add(VirtualKey(modifiers[i],false));
  events.Add(VirtualKey(vk,false));
  events.Add(VirtualKey(vk,true));
  for(int i=3;i>=0;i--)if((mask&(1<<i))!=0)events.Add(VirtualKey(modifiers[i],true));
  return events.ToArray();
 }
 bool TypeKeys(string s){
  if(s.Length==0)return false;
  if(s.Length==2&&s[0]==1){
   var keys=Shortcut(s[1]);
   if(keys==null)return false;
   if(dry){events++;return true;}
   return SendInput((uint)keys.Length,keys,Marshal.SizeOf(typeof(NativeInput)))==keys.Length;
  }
  var a=new NativeInput[s.Length*2];
  for(int i=0;i<s.Length;i++){
   char c=s[i];if(c<32&&c!=8&&c!=9&&c!=13&&!(c>=22&&c<=25)&&!(c>=27&&c<=31))return false;
   a[i*2]=Stroke(c,false);a[i*2+1]=Stroke(c,true);
  }
  if(dry){
   #if KEY_TEST
   testText=s;
   #endif
   events+=s.Length;return true;}
  return SendInput((uint)a.Length,a,Marshal.SizeOf(typeof(NativeInput)))==a.Length;
 }
 // The packet MAC is checked before any decryption. ACKs never echo typed text.
 void Keyboard(byte[] b){
  byte[] iv=new byte[16];Array.Copy(b,48,iv,0,16);
  byte[] data;
  using(var aes=Aes.Create()){
   aes.Padding=PaddingMode.None;aes.Mode=CipherMode.CBC;
   using(var dec=aes.CreateDecryptor(cipherKey,iv))data=dec.TransformFinalBlock(b,64,16);
  }
  int id=BitConverter.ToInt32(data,0);
  if(id==keyId+1){
   keyId=id;
   keyResult=TypeKeys(Encoding.Unicode.GetString(data,4,12).TrimEnd((char)0))?1:2;
  }
  Array.Clear(b,24,24);
  Array.Copy(BitConverter.GetBytes(keyId),0,b,24,4);b[28]=(byte)keyResult;b[47]=5;
 }
}



