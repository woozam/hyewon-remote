package com.woozam.glideudp;

final class LinkTiming {
 static final int CUTOFF=650; // Receiver releases held buttons at 750 ms.
 private long pending;
 boolean adaptive;
 private long previous=-1;
 private double jitter,missing;
 private boolean congested;
 void sample(long gap,long age){
  if(previous>=0){
   jitter+=(Math.abs(age-previous)-jitter)/16;
   missing+=(100.0*(gap-1)/gap-missing)/32;
   if(jitter>=7||missing>=8)congested=true;
   else if(jitter<3&&missing<3)congested=false;
  }
  previous=age;
 }
 String summary(){return "왕복 지터 "+Math.round(jitter)+" ms   ·   응답 누락 약 "+Math.round(missing)+"%";}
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
  if(moving)return adaptive&&congested&&silence<40?6:4;
  if(pending!=0&&silence<160)return 10;
  return silence>=120?20:50;
 }
}
