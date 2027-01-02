using System;
class MotionTest {
 static void Check(bool ok){if(!ok)throw new Exception("Motion queue regression");}
 static void Main(){
  for(int level=0;level<=3;level++){
   var q=new MotionQueue();
   int x=0,y=0;
   Action<int,int> send=(a,b)=>{x+=a;y+=b;};
   for(int i=0;i<10;i++){
    q.Move(i*4,(248+i*4)&255,level,false,5,-2,send);
    Check(!q.Pending&&x==5*(i+1));
   }
   q.Move(53,32,level,false,90,18,send);
   Check(q.Pending==(level!=0));
   int span=level==0?0:2<<level;
   for(int ms=1;ms<span;ms++){q.Drain(53+ms,send);Check(x<140);}
   q.Drain(53+span,send);
   Check(!q.Pending&&x==140&&y==-2);
   q.Move(80,36,level,true,-50,23,send);
   q.Move(80,40,level,false,30,-7,send);
   q.Flush(send);
   Check(x==120&&y==14&&!q.Pending);
   q.Move(200,160,level,false,1,1,send);
   Check(x==121&&y==15&&!q.Pending);
   var rnd=new Random(37);int total=x,totalY=y,now=201;
   for(int j=0;j<10000;j++){
    int dx=rnd.Next(-100,101),dy=rnd.Next(-100,101);
    total+=dx;totalY+=dy;now+=rnd.Next(0,12);
    q.Move(now,(164+j*4)&255,level,false,dx,dy,send);
   }
   q.Drain(now+span,send);
   Check(x==total&&y==totalY&&!q.Pending);
   q.Move(now+span+1,9,level,true,49,2,send);
   int before=x;q.Clear();q.Drain(now+100,send);Check(x==before);
   Console.WriteLine("Level {0}: stable, burst, flush, reset and 10000 deltas OK ({1}ms)",level,span);
  }
 }
}
