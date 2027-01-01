package com.woozam.glideudp;
class PairTest {
 public static void main(String[] args)throws Exception{
  Process p=new ProcessBuilder("obj/pairtest.exe").inheritIO().redirectOutput(ProcessBuilder.Redirect.PIPE).start();
  try{
   String[] line=new java.io.BufferedReader(new java.io.InputStreamReader(p.getInputStream())).readLine().split(" ");
   int port=Integer.parseInt(line[0]);
   try{PairClient.pair("127.0.0.1",port,"9999");throw new AssertionError("accepted wrong pin");}
   catch(IllegalArgumentException expected){}
   if(!PairClient.pair("127.0.0.1",port,line[1]).equals("ABCDEFGH23456789")||p.waitFor()!=0)throw new AssertionError();
   System.out.println("UDP pairing OK: leading zero, wrong PIN, lost reply, single use");
  }finally{p.destroy();}
 }
}
