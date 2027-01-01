using System;
using System.Security.Cryptography;
using System.Text;
using System.Diagnostics;

// One short-lived pairing window. Never use the PIN for data packets.
sealed class PairWindow : IDisposable {
 readonly RSACryptoServiceProvider rsa=new RSACryptoServiceProvider(2048){PersistKeyInCsp=false};
 readonly Stopwatch clock=Stopwatch.StartNew();
 readonly byte[] key;
 byte[] request,reply;
 long expires;
 int failures;
 internal string Pin {get;private set;}
 internal PairWindow(byte[] secret){key=secret;}
 internal int Seconds {get{lock(this)return (int)Math.Max(0,(expires-clock.ElapsedMilliseconds+999)/1000);}}
 internal void Toggle(){
  lock(this){
   if(Seconds>0){expires=0;return;}
   byte[] b=new byte[2];int n;
   using(var generator=RandomNumberGenerator.Create()){
    do{generator.GetBytes(b);n=BitConverter.ToUInt16(b,0);}while(n>=60000);
   }
   Pin=(n%10000).ToString("D4",System.Globalization.CultureInfo.InvariantCulture);
   expires=clock.ElapsedMilliseconds+120000;failures=0;request=reply=null;
  }
 }
 static byte[] Frame(byte type,byte[] body){
  var frame=new byte[body.Length+4];frame[0]=71;frame[1]=76;frame[2]=50;frame[3]=type;
  body.CopyTo(frame,4);return frame;
 }
 internal byte[] Handle(byte[] b){
  if(b.Length<4||b[0]!=71||b[1]!=76||b[2]!=50)return null;
  lock(this){
   if(b.Length==516&&request!=null&&clock.ElapsedMilliseconds<retryUntil&&Convert.ToBase64String(b)==Convert.ToBase64String(request))return reply;
   if(Seconds==0)return null;
   if(b.Length==4&&b[3]==1)return Frame(2,rsa.ExportParameters(false).Modulus);
   if(b.Length!=516||b[3]!=3)return null;
   try{
    var encrypted=new byte[256];Array.Copy(b,4,encrypted,0,256);
    var pub=new byte[256];Array.Copy(b,260,pub,0,256);
    var proof=rsa.Decrypt(encrypted,true);
    if(proof.Length!=36)return null;
    using(var hash=SHA256.Create()){
     var digest=hash.ComputeHash(pub);
     for(int i=0;i<32;i++)if(proof[i+4]!=digest[i])return null;
    }
    if(Encoding.ASCII.GetString(proof,0,4)!=Pin){
     if(++failures>=5)expires=0;
     return Frame(5,new byte[0]);
    }
    using(var phone=new RSACryptoServiceProvider(){PersistKeyInCsp=false}){
     phone.ImportParameters(new RSAParameters{Modulus=pub,Exponent=new byte[]{1,0,1}});
     reply=Frame(4,phone.Encrypt(key,true));
    }
    request=b;expires=0;retryUntil=clock.ElapsedMilliseconds+15000;
    return reply;
   }catch(CryptographicException){return null;}catch(ArgumentException){return null;}
  }
 }
 long retryUntil;
 public void Dispose(){rsa.Dispose();}
}
