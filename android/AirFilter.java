package com.woozam.glideudp;

// Require three strong alternating peaks so a flick and stop won't recenter.
final class Shake {
 private static final float MIN_ACCEL=14f; // m/s² after gravity filtering
 private int peaks;
 private long first,until,last;
 private float ax,ay,az,gx,gy,gz;
 void reset(){first=until=last=0;}
 boolean paused(long t){return t<until;}
 boolean sample(long t,float x,float y,float z,boolean allowed){
  if(last==0||t-last>150_000_000L){
   last=t;gx=x;gy=y;gz=z;first=0;return false;
  }
  float k=(t-last)/(180_000_000f+(t-last));last=t;
  gx+=k*(x-gx);gy+=k*(y-gy);gz+=k*(z-gz);
  if(!allowed||paused(t)){first=0;return false;}
  x-=gx;y-=gy;z-=gz;
  float power=x*x+y*y+z*z;
  if(power<MIN_ACCEL*MIN_ACCEL)return false;
  if(first==0||t-first>260_000_000L){
   peaks=1;first=t;ax=x;ay=y;az=z;return false;
  }
  if(t-first<70_000_000L||ax*x+ay*y+az*z>-.75*Math.sqrt(power*(ax*ax+ay*ay+az*az)))return false;
  if(++peaks<3){first=t;ax=x;ay=y;az=z;return false;}
  first=0;until=t+1_000_000_000L;return true;
 }
}

// Only attenuate motion near an actual touch. Never blank a gyro sample or
// restart the low-pass filters when the button state changes.
final class ClickGuard {
 private long start,duration;
 void reset(){duration=0;}
 void touch(long time,boolean down){
  start=time;
  duration=down?48_000_000L:32_000_000L;
 }
 float apply(float velocity,long time,int level,boolean vertical){
  long age=time-start;
  if(level==0||age<0||age>=duration)return velocity;
  float remaining=1f-(float)age/duration;
  float small=Math.max(0f,1f-Math.abs(velocity)/(vertical?.30f:.22f));
  return velocity*(1f-(vertical?.21f:.13f)*level*remaining*small);
 }
}
// Angular velocity in rad/s. The low-pass time constant shrinks with movement
// speed. The resting threshold is applied after filtering, before sensitivity.
final class AirFilter {
 // Project onto gravity for yaw and its perpendicular for sideways wrist roll.
 static float horizontal(float gy,float gz,float upY,float upZ){
  float yaw=gy*upY+gz*upZ;
  float roll=gz*upY-gy*upZ;
  return yaw+.52f*roll;
 }
 int level=2;
 final ClickGuard click=new ClickGuard();
 float x,y;
 private final Axis horizontalAxis=new Axis();
 private final Axis verticalAxis=new Axis();

 // Compare signed motion with total travel over the same time window.
 // Alternating motion cancels out, while a steady slow pan stays coherent.
 private static final class Axis {
  float filtered,net,travel;
  void reset(){
   filtered=net=travel=0;
  }
  float update(float input,float dt,int level,float weight){
   float speed=Math.abs(input);
   net+=weight*(input-net);
   travel+=weight*(speed-travel);
   float rest=.012f+level*.005f;
   if(speed<.008f){
    filtered=0;
    return 0;
   }
   float coherence=Math.min(1,Math.abs(net)/Math.max(.001f,travel));
   float ratio=speed/.20f;
   float fast=ratio*ratio/(1+ratio*ratio);
   float jitter=(1-coherence)*(1-fast);
   float tau=.0015f+.009f*level*(1-fast)*(1+2*jitter);
   float alpha=(float)-Math.expm1(-dt/tau);
   filtered+=alpha*(input-filtered);

   // Ease the threshold only after sustained movement in one direction.
   float steady=Math.min(1,Math.abs(net)/.014f)*coherence*coherence;
   float threshold=rest-(rest-.006f)*steady;
   float magnitude=Math.max(0,Math.abs(filtered)-threshold);
   float damping=1/(1+level*3*jitter*jitter);
   return Math.copySign(magnitude*damping,filtered);
  }
 }
 void reset(){
  x=y=0;
  horizontalAxis.reset();
  verticalAxis.reset();
  click.reset();
 }
 void update(float rx,float ry,float dt){
  if(dt<=0||dt>.06f||!Float.isFinite(dt)||!Float.isFinite(rx)||!Float.isFinite(ry)){
   reset();
   return;
  }
  if(level==0){
   x=legacy(rx);
   y=legacy(ry);
   return;
  }
  float weight=(float)-Math.expm1(-dt/.065f);
  x=horizontalAxis.update(rx,dt,level,weight);
  y=verticalAxis.update(ry,dt,level,weight);
 }
 private float legacy(float v){return Math.copySign(Math.max(0,Math.abs(v)-.016f),v);}
}
