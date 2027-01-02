using System;

// One receiver thread owns the queue. Each packet has a fixed deadline,
// so subsequent packets cannot prolong the tail of an earlier movement.
sealed class MotionQueue {
 readonly int[] xs=new int[32],ys=new int[32];
 long next=long.MaxValue,end,last=-1,unstableUntil;
 int stamp;
 public bool Pending {get{return next<=end;}}
 public int WaitMicros(long now){return Pending?(int)Math.Max(0,next-now)*1000:50000;}
 public void Clear(){
  Array.Clear(xs,0,32);Array.Clear(ys,0,32);
  next=long.MaxValue;last=-1;unstableUntil=0;end=0;
 }
 public void Drain(long now,Action<int,int> send){
  int x=0,y=0;
  while(next<=end&&next<=now){
   int i=(int)(next++ & 31);
   x+=xs[i];y+=ys[i];xs[i]=ys[i]=0;
  }
  if(x!=0||y!=0)send(x,y);
 }
 public void Flush(Action<int,int> send){Drain(end,send);last=-1;unstableUntil=0;}
 public void Move(long now,int sent,int level,bool gap,int x,int y,Action<int,int> send){
  Drain(now,send);
  long arrival=now-last;
  int spacing=(sent-stamp)&255;
  bool first=last<0||arrival>48||spacing>48;
  if(first)unstableUntil=0;
  else if(gap||Math.Abs(arrival-spacing)>=4)unstableUntil=now+72;
  stamp=sent;last=now;
  if(level==0||now>=unstableUntil){
   Drain(end,send);send(x,y);return;
  }
  int span=2<<level;
  int parts=span/2+1;
  int px=0,py=0;
  // A second datagram can arrive in a millisecond we have already drained.
  next=now;
  for(int k=1;k<=parts;k++){
   int tx=(int)Math.Round((double)x*k/parts),ty=(int)Math.Round((double)y*k/parts);
   long due=now+2*(k-1);
   int i=(int)(due&31);
   xs[i]+=tx-px;ys[i]+=ty-py;px=tx;py=ty;
   end=Math.Max(end,due);
  }
  Drain(now,send);
 }
}
