package com.woozam.glideudp;

final class LinkTiming {
 static final int CUTOFF=650; // Receiver releases held buttons at 750 ms.
 private long pending;
 private final long[] times=new long[256];

 void sent(long seq,long now,boolean important){
  times[(int)seq&255]=now;
  if(important)pending=seq;
 }
 void confirmed(long seq){if(seq>=pending)pending=0;}
 long age(long latest,long seq,long now){
  return latest-seq>=times.length?Long.MAX_VALUE:now-times[(int)seq&255];
 }
 long interval(boolean handshake,long elapsed,long silence,boolean moving){
  if(handshake)return elapsed<1800?50:300;
  if(moving)return 4;
  if(pending!=0&&silence<160)return 10;
  return silence>=120?20:50;
 }
}
