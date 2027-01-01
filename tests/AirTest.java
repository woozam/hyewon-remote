package com.woozam.glideudp;
class AirTest {
 public static void main(String[] args){
  for(int hz:new int[]{50,100,200}){
   AirFilter slow=new AirFilter(),fast=new AirFilter();
   float dt=1f/hz;
   double drift=0,wobble=0;
   for(int i=0;i<3*hz;i++){
    float noise=(float)(.06*Math.sin(2*Math.PI*9*i/hz));
    slow.update(.020f,noise,dt);
    fast.update(.300f,noise,dt);
    if(slow.y!=fast.y)throw new AssertionError("cross-axis leakage");
    float x=slow.x;
    float y=fast.y;
    if(i>=hz){
     drift+=x*dt;
     wobble+=Math.abs(y)*dt;
    }
   }
   if(drift<.014||wobble>.006)throw new AssertionError("fine control at "+hz);
  }
  for(int hz:new int[]{50,100,200})for(int sign:new int[]{-1,1})for(int level=0;level<=3;level++){
   AirFilter f=new AirFilter();f.level=level;
   float dt=1f/hz,slow=.06f*sign;
   for(int i=0;i<hz;i++)f.update(0,0,dt);
   long time=2_000_000_000L;
   if(f.click.apply(slow,time,level,true)!=slow)throw new AssertionError("idle suppression");
   f.click.touch(time,true);
   for(boolean vertical:new boolean[]{false,true}){
    float first=f.click.apply(slow,time,level,vertical);
    if(first/slow<.36f||first/slow>1||level==0&&first!=slow)throw new AssertionError("blocked click");
    if(f.click.apply(sign*.4f,time,level,vertical)!=sign*.4f)throw new AssertionError("fast");
    if(f.click.apply(slow,time+48_000_000L,level,vertical)!=slow)throw new AssertionError("press duration");
   }
   int firstMs=-1;
   for(int i=1;i<=hz/5;i++){
    long now=time+i*1_000_000_000L/hz;
    f.update(slow,slow,dt);
    if(f.click.apply(f.y,now,level,true)*sign>0&&firstMs<0)firstMs=i*1000/hz;
   }
   if(firstMs<0||firstMs>40)throw new AssertionError("slow start "+firstMs);
   if(sign==1&&level==3)System.out.println(hz+"Hz, strong: initial output "+firstMs+"ms");
   f.click.touch(time,false);
   if(f.click.apply(slow,time+32_000_000L,level,true)!=slow)throw new AssertionError("release");
   if(f.click.apply(slow,time-1,level,true)!=slow)throw new AssertionError("queued sample");
  }
  for(double pitch:new double[]{0,Math.PI/4,Math.PI/2}){
   float y=(float)Math.sin(pitch),z=(float)Math.cos(pitch);
   if(Math.abs(AirFilter.horizontal(y,z,y,z)-1)>.001)throw new AssertionError("yaw");
   if(Math.abs(AirFilter.horizontal(z,-y,y,z)+.65)>.001)throw new AssertionError("right tilt");
   if(Math.abs(AirFilter.horizontal(-z,y,y,z)-.65)>.001)throw new AssertionError("left tilt");
  }
  Shake s=new Shake();
  long t=1_000_000_000L;
  s.sample(t,0,9.8f,0,true);
  if(s.sample(t+=10000000,18,9.8f,0,true))throw new AssertionError("single bump");
  if(s.sample(t+=90000000,-24,9.8f,0,false))throw new AssertionError("drag");
  s.sample(t+=90000000,24,9.8f,0,true);
  if(s.sample(t+=90000000,-24,9.8f,0,true))throw new AssertionError("single reversal");
  if(!s.sample(t+=90000000,24,9.8f,0,true))throw new AssertionError("shake");
  if(!s.paused(t+999999999)||s.paused(t+1000000000))throw new AssertionError("pause");
  for(int i=1;i<100;i++)if(s.sample(t+i*10000000L,i%2==0?20:-20,9.8f,0,true))throw new AssertionError("repeat");
  for(int strength:new int[]{12,22}){
   s.reset();int hits=0;
   for(int i=0;i<65;i++){
    float x=(float)(strength*Math.sin(i*Math.PI/12));
    if(s.sample(t+=10000000,x,9.8f,0,true))hits++;
   }
   if(hits!=(strength==12?0:1))throw new AssertionError("strength "+strength);
  }
  double prev=Double.MAX_VALUE;
  for(int level=0;level<=3;level++){
   AirFilter f=new AirFilter();f.level=level;double sum=0;
   for(int n=0;n<400;n++){
    f.update((float)(.045*Math.sin(n*Math.PI/10)),0,.005f);
    sum+=Math.abs(f.x);
   }
   if(sum>=prev)throw new AssertionError("jitter");prev=sum;
   f.reset();f.update(1,0,.005f);
   if(f.x<.70)throw new AssertionError("response");
   System.out.printf("level %d: 10Hz mean absolute speed %.5f, fast first sample %.3f%n",level,sum/400,f.x);
   f.update(0,0,.005f);if(f.x!=0||f.y!=0)throw new AssertionError("stop");
   f.update(.1f,.1f,.2f);if(f.x!=0||f.y!=0)throw new AssertionError("gap");
  }
 }
}

