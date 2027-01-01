package com.woozam.glideudp;
import javax.crypto.*;
import javax.crypto.spec.*;
import java.nio.*;
import java.nio.file.*;
import java.security.*;
class Typing {
 static void check(String raw,String expected){
  Hangul h=new Hangul();String out="";
  for(char c:raw.toCharArray())out+=h.add(c);
  out+=h.flush();
  if(!expected.equals(out))throw new AssertionError(out+" != "+expected);
 }
 public static void main(String[] args)throws Exception{
  check("ㅎㅏㄴㄱㅡㄹ","한글");check("ㄱㅏㄴㅏㄷㅏ","가나다");check("ㄷㅏㄹㄱㅇㅣ","닭이");
  check("ㅇㅏㄴㄴㅕㅇㅎㅏㅅㅔㅇㅛ","안녕하세요");check("ㄱㅗㅏㄴㄱㅖ","관계");check("ㅇㅣㄹㄱㅓ","일거");
  Hangul h=new Hangul();for(char c:"ㄱㅏㅂㅅ".toCharArray())h.add(c);
  h.erase();if(!h.preview().equals("갑"))throw new AssertionError();
  System.out.println("Hangul OK");
  Mac m=Mac.getInstance("HmacSHA256");m.init(new SecretKeySpec(new byte[16],"HmacSHA256"));
  SecretKeySpec k=new SecretKeySpec(m.doFinal("Glide keyboard v1".getBytes("US-ASCII")),"AES");
  for(int n=1;n<=3;n++){
   ByteBuffer out=ByteBuffer.allocate(96).order(ByteOrder.LITTLE_ENDIAN);
   out.putLong(1).putLong(3).putLong(n);out.position(48);out.put(47,(byte)4);
   ByteBuffer plain=ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN);plain.putInt(n==3?2:1);
   for(char c:(n==3?"PC":"한글").toCharArray())plain.putChar(c);
   Cipher aes=Cipher.getInstance("AES/CBC/NoPadding");
   byte[] iv=new byte[16];new SecureRandom().nextBytes(iv);
   aes.init(Cipher.ENCRYPT_MODE,k,new IvParameterSpec(iv));out.put(iv);out.put(aes.doFinal(plain.array()));
   m.update(out.array(),0,80);out.put(m.doFinal(),0,16);
   Files.write(Paths.get("obj/fixture"+n),out.array());
  }
 }
}
