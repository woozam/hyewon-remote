package com.woozam.glideudp;

import android.app.*;
import android.content.*;
import android.os.*;
import java.net.*;
import java.nio.*;
import java.security.*;
import java.util.Arrays;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

// The standby channel has no input queue, sensors, or control session.
public final class Standby extends Service {
 private static final String CHANNEL="glide_connection";
 private volatile boolean closed;
 private static volatile DatagramSocket socket;
 static void resumeInput(){
  visible=true;
  DatagramSocket s=socket;
  if(s!=null)s.close();
 }
 private Thread thread;
 private String label="";
 static volatile boolean visible;
 public IBinder onBind(Intent i){return null;}
 private Notification notification(String state){
  PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,Pad.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE);
  return new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.ic_menu_share)
   .setContentTitle(getApplicationInfo().loadLabel(getPackageManager())).setContentText(state).setContentIntent(open)
   .setOnlyAlertOnce(true).setOngoing(true).build();
 }
 private void show(String message){
  if(closed||message.equals(label))return;android.util.Log.d("GlideIdle",message);
  label=message;getSystemService(NotificationManager.class).notify(41,notification(message));
 }
 public int onStartCommand(Intent intent,int flags,int startId){
  NotificationManager nm=getSystemService(NotificationManager.class);
  nm.createNotificationChannel(new NotificationChannel(CHANNEL,"PC 자동 연결",NotificationManager.IMPORTANCE_LOW));
  label="PC 자동 연결 켜짐";startForeground(41,notification(label));
  if(getSharedPreferences("glide",0).getBoolean("manualDisconnect",false)){
   stopSelf();return START_NOT_STICKY;
  }
  if(thread==null){thread=new Thread(this::runIdle,"Glide standby");thread.start();}
  return START_STICKY;
 }
 public void onDestroy(){
  closed=true;DatagramSocket s=socket;if(s!=null)s.close();
  if(thread!=null)thread.interrupt();
  super.onDestroy();
 }
 private void runIdle(){
  SharedPreferences prefs=getSharedPreferences("glide",0);
  SecureRandom random=new SecureRandom();
  while(!closed){
   if(visible||prefs.getBoolean("manualDisconnect",false)||!prefs.contains("key")){SystemClock.sleep(250);continue;}
   String ip=prefs.getString("ip","");
   try(DatagramSocket s=new DatagramSocket(ip.isEmpty()?41783:0)){
    socket=s;
    if(visible||closed)continue;
    s.setSoTimeout(900);
    Mac mac=Mac.getInstance("HmacSHA256");
    mac.init(new SecretKeySpec(prefs.getString("key","").getBytes("US-ASCII"),"HmacSHA256"));
    byte[] buf=new byte[65];
    if(ip.isEmpty()){
     DatagramPacket probe=new DatagramPacket(buf,buf.length);s.receive(probe);
     if(probe.getLength()!=64||buf[47]!=3||probe.getPort()!=41782)continue;
     mac.update(buf,0,48);
     if(!MessageDigest.isEqual(Arrays.copyOf(mac.doFinal(),16),Arrays.copyOfRange(buf,48,64)))continue;
     s.connect(probe.getSocketAddress());
    }else s.connect(InetAddress.getByName(ip),41782);
    long nonce=random.nextLong()|1;
    byte[] hello=new byte[64];
    ByteBuffer.wrap(hello).order(ByteOrder.LITTLE_ENDIAN).putLong(nonce).putLong(0).putLong(1);
    hello[47]=6;mac.update(hello,0,48);System.arraycopy(mac.doFinal(),0,hello,48,16);
    if(closed||visible)continue;
    s.setSoTimeout(300);
    DatagramPacket ack=new DatagramPacket(buf,buf.length);
    for(int attempt=0;attempt<3;attempt++){
     if(closed||visible)break;
     s.send(new DatagramPacket(hello,64,s.getRemoteSocketAddress()));
     try{s.receive(ack);break;}
     catch(SocketTimeoutException timeout){if(attempt==2)throw timeout;}
    }
    if(closed||visible)continue;
    mac.update(buf,0,48);
    if(ack.getLength()==64&&buf[47]==7&&ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN).getLong()==nonce&&
       MessageDigest.isEqual(Arrays.copyOf(mac.doFinal(),16),Arrays.copyOfRange(buf,48,64)))show("PC 연결됨 · 눌러서 조작");
    else show("PC 연결 대기 중");
   }catch(Exception error){if(!visible)android.util.Log.d("GlideIdle",error.toString());if(!visible)show("PC 연결 대기 중");}
   finally{socket=null;}
   for(int i=0;i<20&&!closed&&!visible;i++)SystemClock.sleep(200);
  }
 }
}
