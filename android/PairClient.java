package com.woozam.glideudp;

import java.net.*;
import java.util.Arrays;
import java.security.*;
import java.security.spec.RSAPublicKeySpec;
import java.math.BigInteger;
import javax.crypto.Cipher;
import java.nio.charset.StandardCharsets;

final class PairClient {
 static byte[] exchange(DatagramSocket socket,byte[] request,int type) throws Exception {
  byte[] buf=new byte[261];
  for(int i=0;i<8;i++){
   if(Thread.interrupted())throw new InterruptedException();
   socket.send(new DatagramPacket(request,request.length,socket.getRemoteSocketAddress()));
   long end=System.nanoTime()+500000000L;
   while(System.nanoTime()<end){
    DatagramPacket packet=new DatagramPacket(buf,buf.length);
    try{socket.receive(packet);}catch(SocketTimeoutException timeout){break;}
    if(packet.getLength()<4||buf[0]!=71||buf[1]!=76||buf[2]!=50)continue;
    if(packet.getLength()==4&&buf[3]==5)throw new IllegalArgumentException();
    if(packet.getLength()==260&&buf[3]==type)return Arrays.copyOfRange(buf,4,260);
   }
  }
  throw new SocketTimeoutException();
 }
 static String pair(String ip,int port,String pin) throws Exception {
  KeyPairGenerator gen=KeyPairGenerator.getInstance("RSA");
  gen.initialize(2048);KeyPair phone=gen.generateKeyPair();
  try(DatagramSocket s=new DatagramSocket(ip.isEmpty()?41783:0)){
   s.setSoTimeout(500);
   if(ip.isEmpty()){
    long end=System.nanoTime()+10000000000L;
    byte[] probe=new byte[65];
    while(!s.isConnected()){
     if(Thread.interrupted())throw new InterruptedException();
     if(System.nanoTime()>end)throw new SocketTimeoutException();
     DatagramPacket packet=new DatagramPacket(probe,probe.length);
     try{s.receive(packet);}catch(SocketTimeoutException timeout){continue;}
     if(packet.getLength()==64&&probe[47]==3&&packet.getPort()==port)s.connect(packet.getSocketAddress());
    }
   }else s.connect(InetAddress.getByName(ip),port);
   byte[] pc=exchange(s,new byte[]{71,76,50,1},2);
   PublicKey pub=KeyFactory.getInstance("RSA").generatePublic(new RSAPublicKeySpec(new BigInteger(1,pc),BigInteger.valueOf(65537)));
   byte[] modulus=((java.security.interfaces.RSAPublicKey)phone.getPublic()).getModulus().toByteArray();
   byte[] req=new byte[516];req[0]=71;req[1]=76;req[2]=50;req[3]=3;
   System.arraycopy(modulus,modulus.length-256,req,260,256);
   byte[] proof=new byte[36];
   System.arraycopy(pin.getBytes(StandardCharsets.US_ASCII),0,proof,0,4);
   MessageDigest hash=MessageDigest.getInstance("SHA-256");hash.update(req,260,256);
   System.arraycopy(hash.digest(),0,proof,4,32);
   Cipher rsa=Cipher.getInstance("RSA/ECB/OAEPWithSHA-1AndMGF1Padding");
   rsa.init(Cipher.ENCRYPT_MODE,pub);
   System.arraycopy(rsa.doFinal(proof),0,req,4,256);
   byte[] reply=exchange(s,req,4);
   rsa.init(Cipher.DECRYPT_MODE,phone.getPrivate());
   String key=new String(rsa.doFinal(reply),StandardCharsets.US_ASCII);
   if(!key.matches("[A-HJ-NP-Z2-9]{16}"))throw new GeneralSecurityException();
   return key;
  }
 }
}
