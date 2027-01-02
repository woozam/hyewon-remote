package com.woozam.glideudp;

public class LossTest {
 static void check(boolean ok){if(!ok)throw new AssertionError();}
 public static void main(String[] args){
  LinkTiming t=new LinkTiming();
  t.sent(1,0,true);
  t.sent(2,10,true);
  t.confirmed(1);
  check(t.interval(false,0,15,false)==10);
  t.confirmed(2);
  check(t.interval(false,0,15,false)==50);
  check(t.age(2,2,700)>=LinkTiming.CUTOFF);
  check(t.age(258,2,20)>=LinkTiming.CUTOFF);
  check(t.interval(false,0,150,true)==4);
  t.adaptive=true;
  for(int j=0;j<20;j++)t.sample(1,j%2==0?3:30);
  check(t.interval(false,0,10,true)==6);
  t.adaptive=false;
  check(t.interval(false,0,10,true)==4);
  t.adaptive=true;
  for(int j=0;j<120;j++)t.sample(1,4);
  check(t.interval(false,0,10,true)==4);
  for(int gap=0;gap<=600;gap++){
   t=new LinkTiming();
   int sent=0,received=0,clicks=0;
   for(int ms=0;ms<LinkTiming.CUTOFF;ms++){
    if(ms>0&&ms-sent<t.interval(false,ms,ms,false))continue;
    t.sent(ms+1,ms,ms==0);
    sent=ms;
    if(ms<gap)continue;
    // Cumulative tap count, first return packet also lost.
    clicks+=1-received;
    if(received==1){t.confirmed(ms+1);break;}
    received=1;
   }
   check(clicks==1&&t.interval(false,0,0,false)==50);
  }
  System.out.println("OK: 601 simulated bursts, lost reply, stale ACKs, motion cadence");
 }
}
