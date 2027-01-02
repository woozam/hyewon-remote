package com.woozam.glideudp;

import android.app.*;
import android.animation.ValueAnimator;
import android.os.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.hardware.*;
import android.view.*;
import android.widget.*;
import java.net.*;
import java.nio.*;
import java.security.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import java.util.*;

public class Pad extends Activity implements SensorEventListener {
 static final int bg=0xff080e14,panel=0xff18212a,mint=0xff93e7c5,white=0xfff4f7fa,gray=0xffcad4dd;
 FrameLayout screens;
 LinearLayout root,settingsPage;
 Thread pairingJob;
 TextView connectionStatus,disconnectButton;
 Runnable unregisterBack;
 Surface pad;TextView left,right;
 String connection="연결 대기",feedback;
 Switch air;
 SharedPreferences prefs;
 SensorManager sensors;Sensor gyro,gravity;float upY=1,upZ=0;
 Sensor accel;
 final Shake shake=new Shake();
 boolean flying,armed,multi,tap;
 long lastTime,start;
 float x,y,ox,oy,speed,airSpeed,scroll;
 Link link;
 int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
 // Static tinted glass with a narrow light-catching rim. No live blur on the input surface.
 Drawable glass(int base,float radius){
  GradientDrawable rim=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
   new int[]{0xff62707b,0xff303d47,0xff243039,0xff495661});
  rim.setCornerRadius(dp(radius));
  int edge=Math.max(1,dp(.7f));
  boolean bright=base==mint;
  if(bright)rim.setColors(new int[]{0xffcdffeb,0xff80d9b8,0xffacf6d5});
  GradientDrawable face=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
   new int[]{base+(bright?0x090809:0x0b0d0f),base,base+0x040506});
  face.setCornerRadius(dp(radius)-edge);
  LayerDrawable layers=new LayerDrawable(new Drawable[]{rim,face});
  layers.setLayerInset(1,edge,edge,edge,edge);
  return layers;
 }
 void shape(TextView t,int color,int ink){
  t.setBackground(glass(color,12));t.setTextColor(ink);
 }
 TextView label(LinearLayout p,String text,int size,int h,float weight){
  TextView t=new TextView(this);t.setText(text);t.setTextSize(size);t.setGravity(Gravity.CENTER);t.setTypeface(Typeface.DEFAULT_BOLD);t.setTextColor(white);
  boolean row=p!=root;
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(row?0:-1,dp(h),weight);
  lp.setMargins(dp(3),dp(4),dp(3),dp(4));p.addView(t,lp);return t;
 }
 LinearLayout row(int h){
  LinearLayout l=new LinearLayout(this);root.addView(l,-1,dp(h));return l;
 }
 public void onCreate(Bundle b){
  super.onCreate(b);prefs=getSharedPreferences("glide",0);
  smoothing=prefs.getInt("smoothing",2);
  sensors=(SensorManager)getSystemService(SENSOR_SERVICE);gravity=sensors.getDefaultSensor(Sensor.TYPE_GRAVITY);gyro=sensors.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
  root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(bg);
  if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
  screens=new FrameLayout(this);screens.setBackgroundColor(bg);
  screens.addView(root,-1,-1);
  screens.setOnApplyWindowInsetsListener((v,i)->{
   int m=dp(7);
   if(Build.VERSION.SDK_INT>=30){
    Insets a=i.getInsets(WindowInsets.Type.displayCutout()|WindowInsets.Type.ime()|(editing?WindowInsets.Type.systemBars():0));
    v.setPadding(m+a.left,dp(3)+a.top,m+a.right,dp(4)+a.bottom);

   }else v.setPadding(m+i.getSystemWindowInsetLeft(),m+i.getSystemWindowInsetTop(),m+i.getSystemWindowInsetRight(),m+i.getSystemWindowInsetBottom());
   return i;
  });
  setContentView(screens);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  speed=(prefs.getInt("t",5)+5)/10f;airSpeed=(prefs.getInt("a",5)+5)/10f;
  filter.level=prefs.getInt("steady",2);
  flying=gyro!=null&&prefs.getBoolean("air",false);

  air=new Switch(this){
   final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
   @Override protected void onDraw(Canvas c){
    float y=getHeight()/2f, start=getWidth()/2f-dp(3);
    c.scale(.82f,.82f,getWidth()/2f,y);paint.setTextSize(dp(13));paint.setTextAlign(Paint.Align.CENTER);
    paint.setColor(isChecked()?mint:gray);
    c.drawText("에어",start-dp(20),y-(paint.ascent()+paint.descent())/2,paint);
    paint.setColor(isChecked()?mint:0xff465c73);
    c.drawRoundRect(start,y-dp(11),start+dp(39),y+dp(11),dp(11),dp(11),paint);
    paint.setColor(isChecked()?bg:white);
    c.drawCircle(start+dp(isChecked()?28:11),y,dp(8),paint);
   }
   @Override public CharSequence getAccessibilityClassName(){return "android.widget.Switch";}
  };
  air.setContentDescription("에어 마우스");air.setChecked(flying);
  air.setThumbDrawable(null);air.setTrackDrawable(null);air.setBackground(null);

  pressFeedback(air);
  air.setOnCheckedChangeListener((toggle,on)->{
   if(on&&gyro==null){notice("자이로센서가 없습니다");toggle.setChecked(false);return;}
   flying=on;prefs.edit().putBoolean("air",on).apply();
   if(on)startAir();else disarm();
  });
  toolbar();
  pad=new Surface();pad.setOnTouchListener(this::gesture);
  LinearLayout.LayoutParams panelSize=new LinearLayout.LayoutParams(-1,0,1);
  panelSize.setMargins(dp(3),dp(3),dp(3),dp(4));root.addView(pad,panelSize);
  int side=60;
  LinearLayout keys=row(side+8);keys.setBaselineAligned(false);
  ImageButton play=iconKey(keys,9,"재생 / 일시정지",side,side,16);
  action(play,9);
  left=label(keys,"좌클릭",18,side,1);right=label(keys,"우클릭",14,side,0);
  right.getLayoutParams().width=dp(side);
  button(left,1);button(right,2);
  left.addOnLayoutChangeListener((v,l,t,r,bottomEdge,ol,ot,or,ob)->{if(r-l!=or-ol)styleClick(left,1);});
  LinearLayout upper=row(44),lower=row(44);
  upper.setBaselineAligned(false);lower.setBaselineAligned(false);
  special(upper,30,"뒤로");special(upper,31,"앞으로");
  special(upper,6,"건너뛰기");arrow(upper,24,"위로");special(upper,7,"다음화");
  special(lower,11,"계정전환");special(lower,12,"전체화면");
  arrow(lower,28,"왼쪽");arrow(lower,25,"아래로");arrow(lower,29,"오른쪽");
  createKeys();
  LinearLayout bottom=row(36);bottom.setGravity(Gravity.CENTER_VERTICAL);
  bottom.addView(air,new LinearLayout.LayoutParams(dp(70),dp(36)));
  battery=new BatteryView();bottom.addView(battery,new LinearLayout.LayoutParams(0,dp(36),1));
  ImageButton keyboardToggle=iconKey(bottom,13,"키보드 숨기기",34,28,4);
  pressFeedback(keyboardToggle);
  keyboardToggle.setOnClickListener(v->{
   boolean show=!keyboardShown;
   if(!show){flushText();clearModifiers();}
   slideKeyboard(show);
   keyboardToggle.setContentDescription(show?"키보드 숨기기":"키보드 보이기");
   keyboardToggle.setImageDrawable(new MediaMark(13,show?mint:gray));
  });
  keyboardToggle.setImageDrawable(new MediaMark(13,mint));
  ImageButton settings=iconKey(bottom,0,"설정",34,28,5);
  pressFeedback(settings);settings.setOnClickListener(v->setup());
  hint();
  if(!prefs.contains("ip"))setup();
  checkVersion();
 }
 BatteryView battery;
 final BroadcastReceiver power=new BroadcastReceiver(){
  public void onReceive(Context c,Intent intent){
   int level=intent.getIntExtra(BatteryManager.EXTRA_LEVEL,-1);
   int scale=intent.getIntExtra(BatteryManager.EXTRA_SCALE,100);
   int status=intent.getIntExtra(BatteryManager.EXTRA_STATUS,0);
   battery.percent=level<0||scale<=0?-1:Math.min(100,Math.round(100f*level/scale));
   battery.charging=status==BatteryManager.BATTERY_STATUS_CHARGING;
   battery.refresh();
  }
 };
 protected void onStart(){super.onStart();registerReceiver(power,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));battery.pollWifi.run();}
 protected void onStop(){battery.removeCallbacks(battery.pollWifi);unregisterReceiver(power);super.onStop();}
 class BatteryView extends View {
  int percent=-1;boolean charging;
  String state="대기 중";
  int tint=gray;
  int signal=-1;
  String band="Wi-Fi";
  final android.net.wifi.WifiManager wifi=getApplicationContext().getSystemService(android.net.wifi.WifiManager.class);
  final Runnable pollWifi=new Runnable(){
   public void run(){
    int level=-1;
    String label="확인 불가";
    try{
     android.net.wifi.WifiInfo info=wifi.getConnectionInfo();
     if(info!=null&&info.getSupplicantState()==android.net.wifi.SupplicantState.COMPLETED){
      int f=info.getFrequency();
      label=f>=5925?"6 GHz":f>=4900?"5 GHz":f>=2400?"2.4 GHz":"Wi-Fi";
      level=android.net.wifi.WifiManager.calculateSignalLevel(info.getRssi(),4);
     }else label=wifi.isWifiEnabled()?"미연결":"꺼짐";
    }catch(RuntimeException ignored){}
    if(level!=signal||!band.equals(label)){signal=level;band=label;refresh();}
    postDelayed(this,2000);
   }
  };
  void refresh(){
   setContentDescription("배터리 "+text()+" · 와이파이 "+band+(signal<0?"":" 신호 "+(signal+1)+"/4")+" · PC "+state);
   invalidate();
  }
  void status(String label,int color){
   if(state.equals(label)&&tint==color)return;
   state=label;
   tint=color;
   refresh();
  }
  final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
  BatteryView(){super(Pad.this);p.setTypeface(Typeface.DEFAULT_BOLD);}
  String text(){return (percent<0?"—":percent+"%")+(charging?" 충전 중":"");}
  protected void onDraw(Canvas c){
   float unit=getResources().getDisplayMetrics().density;
   c.save();c.translate(getWidth()/2f,getHeight()/2f);c.scale(unit,unit);
   p.setTextSize(12);
   float dot=75+p.measureText(band);
   float w=dot+9+p.measureText(state)+2,fit=Math.min(1f,getWidth()/(unit*w));
   c.scale(fit,fit);c.translate(-w/2,0);
   p.setColor(charging?mint:percent>=0&&percent<=20?0xffff977d:0xffcedae2);
   c.drawRoundRect(1,-8,36,8,4,4,p);
   c.drawRoundRect(37,-3,39,3,1,1,p);
   String value=percent<0?"—":percent+"%";
   p.setTextSize(11);p.setColor(0xff101820);
   c.drawText(value,18.5f-p.measureText(value)/2,-(p.ascent()+p.descent())/2,p);
   p.setTextSize(12);
   float baseline=-(p.ascent()+p.descent())/2;
   int color=signal<0?0xffff977d:signal<=1?0xffffbd73:mint;
   p.setColor(color);c.drawCircle(56,5,1.55f,p);
   p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.8f);p.setStrokeCap(Paint.Cap.ROUND);
   for(int i=1;i<=3;i++){
    float r=i*3.6f;
    p.setColor(i<=signal?color:0xff47545e);
    c.drawArc(56-r,5-r,56+r,5+r,225,90,false,p);
   }
   if(signal<0){p.setColor(color);c.drawLine(49,-6,62,6,p);}
   p.setStyle(Paint.Style.FILL);p.setColor(signal<2?color:0xffcedae2);
   c.drawText(band,67,baseline,p);
   p.setColor(tint);
   c.drawCircle(dot,0,3.5f,p);
   c.drawText(state,dot+10,baseline,p);
   c.restore();
  }
 }
 void toolbar(){
  HorizontalScrollView scroller=new HorizontalScrollView(this);
  scroller.setHorizontalScrollBarEnabled(false);
  scroller.setHorizontalFadingEdgeEnabled(true);scroller.setFadingEdgeLength(dp(9));
  LinearLayout.LayoutParams tray=new LinearLayout.LayoutParams(-1,dp(62));
  tray.setMargins(dp(3),dp(4),dp(3),dp(5));
  root.addView(scroller,tray);
  scroller.setBackground(glass(0xff111a22,17));scroller.setClipToOutline(true);
  LinearLayout apps=new LinearLayout(this);apps.setBaselineAligned(false);
  scroller.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
   if(r-l==or-ol)return;
   int width=r-l;
   for(int i=0;i<5;i++){
    View card=apps.getChildAt(i);
    ViewGroup.LayoutParams lp=card.getLayoutParams();
    lp.width=Math.max(dp(58),width*(i+1)/5-width*i/5);
    card.setLayoutParams(lp);
   }
  });
  scroller.addView(apps,new FrameLayout.LayoutParams(-2,-1));
  service(apps,1,"youtube","유튜브");service(apps,2,"netflix","넷플릭스");service(apps,3,"tving","티빙");
  service(apps,4,"coupangplay","쿠팡플레이");service(apps,5,"disneyplus","디즈니+");
 }
 void special(LinearLayout row,int code,String text){
  TextView t=label(row,text,13,36,1);t.setSingleLine();
  t.setAutoSizeTextTypeUniformWithConfiguration(9,13,1,android.util.TypedValue.COMPLEX_UNIT_SP);
  boolean ott=code==6||code==7||code==11||code==12;
  t.setBackground(glass(ott?0xff142d29:panel,10));t.setTextColor(ott?mint:white);
  if(ott)action(t,code);else control(t,code);
 }
 void control(View v,int code){
  pressFeedback(v);
  v.setOnClickListener(w->{
   if((modifiers!=0||shift)&&code<30){
    sendShortcut(code==24?0x26:code==25?0x28:code==28?0x25:0x27);
   }else{
    sendText(ime.flush()+(char)code);root.removeCallbacks(commit);hint();
   }
  });
 }
 void arrow(LinearLayout row,int code,String label){
  control(iconKey(row,code,label,0,36,7),code);
 }
 ImageButton iconKey(LinearLayout row,int cmd,String description,int width,int height,int inset){
  ImageButton b=new ImageButton(this);b.setContentDescription(description);
  b.setImageDrawable(new MediaMark(cmd,cmd==9?bg:cmd==0?gray:white));
  b.setBackground(cmd==0||cmd==13?null:glass(cmd==9?mint:panel,cmd==9?16:10));
  b.setScaleType(ImageView.ScaleType.FIT_CENTER);int pad=dp(inset);
  b.setPadding(pad,pad,pad,pad);
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(width),dp(height),width==0?1:0);
  lp.setMargins(dp(3),dp(4),dp(3),dp(4));row.addView(b,lp);return b;
 }
 boolean volumeUpHeld,volumeDownHeld;
 @Override public boolean dispatchKeyEvent(KeyEvent event){
  int code=event.getKeyCode();
  boolean up=code==KeyEvent.KEYCODE_VOLUME_UP;
  if(up||code==KeyEvent.KEYCODE_VOLUME_DOWN){
   boolean held=up?volumeUpHeld:volumeDownHeld;
   if(event.getAction()==KeyEvent.ACTION_UP){
    if(up)volumeUpHeld=false;else volumeDownHeld=false;
    if(held)return true;
   }else if(event.getAction()==KeyEvent.ACTION_DOWN){
    if(event.getRepeatCount()==0)held=active&&!editing&&link!=null&&link.ready;
    if(up)volumeUpHeld=held;else volumeDownHeld=held;
    if(held){
     if(active&&!editing&&link!=null&&link.ready)link.enqueue(String.valueOf((char)(up?22:23)));
     return true;
    }
   }
  }
  return super.dispatchKeyEvent(event);
 }
 void setFeedback(String msg){
  feedback=msg;hint();root.removeCallbacks(clearFeedback);root.postDelayed(clearFeedback,1900);
 }
 final Runnable clearFeedback=()->{feedback=null;hint();};
 final VibrationEffect pulse=VibrationEffect.createOneShot(12,90);
 final android.media.AudioAttributes touchAudio=new android.media.AudioAttributes.Builder()
  .setUsage(android.media.AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build();
 boolean haptics;
 void tick(View v){
  if(!haptics||!v.isHapticFeedbackEnabled())return;
  Vibrator motor=getSystemService(Vibrator.class);
  if(motor!=null&&motor.hasVibrator())motor.vibrate(pulse,touchAudio);
  else v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
 }
 void scalePress(View v,boolean down){
  v.animate().cancel();
  if(down){v.setScaleX(.94f);v.setScaleY(.94f);}
  else v.animate().scaleX(1).scaleY(1).setDuration(140).start();
 }
 void touchFeedback(View v,int action){
  if(action==MotionEvent.ACTION_DOWN){scalePress(v,true);tick(v);}
  else if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)scalePress(v,false);
 }
 void pressFeedback(View v){
  v.setStateListAnimator(null);
  if(v.getBackground() instanceof RippleDrawable)v.setBackground(null);
  v.setOnTouchListener((button,event)->{
   if(button.isEnabled())touchFeedback(button,event.getActionMasked());
   return false;
  });
 }
 void action(View v,int cmd){
  pressFeedback(v);
  v.setOnClickListener(w->{

   flushText();
   setFeedback(link==null?"PC에 연결하세요":link.command(cmd));

  });
 }
 void service(LinearLayout line,int cmd,String asset,String name){
  LinearLayout card=new LinearLayout(this);card.setOrientation(1);card.setGravity(Gravity.CENTER);
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(67),-1);
  line.addView(card,lp);
  GradientDrawable divider=box(0x26ffffff,0,0);
  divider.setSize(1,dp(40));
  LayerDrawable border=new LayerDrawable(new Drawable[]{divider});
  border.setLayerGravity(0,Gravity.END|Gravity.CENTER_VERTICAL);
  card.setBackground(border);
  ImageView icon=new ImageView(this);
  icon.setImageResource(getResources().getIdentifier(asset,"drawable",getPackageName()));

  icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
  icon.setBackground(box(0,8,0));icon.setClipToOutline(true);
  card.addView(icon,dp(30),dp(30));
  TextView t=new TextView(this);t.setText(name);t.setTextColor(white);t.setGravity(Gravity.CENTER);t.setSingleLine();
  t.setPadding(0,dp(2),0,0);t.setAutoSizeTextTypeUniformWithConfiguration(9,12,1,android.util.TypedValue.COMPLEX_UNIT_SP);
  card.addView(t,-1,dp(18));action(card,cmd);
 }
 class MediaMark extends android.graphics.drawable.Drawable{
  final int cmd;Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
  MediaMark(int c,int ink){cmd=c;p.setColor(ink);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);}
  void triangle(Canvas c,float x,float y,float width,float h){
   Path path=new Path();path.moveTo(x,y);path.lineTo(x+width,y+h/2);path.lineTo(x,y+h);path.close();c.drawPath(path,p);
  }
  public void draw(Canvas c){
   c.save();float size=Math.min(getBounds().width(),getBounds().height());c.translate((getBounds().width()-size)/2,(getBounds().height()-size)/2);c.scale(size/32f,size/32f);p.setStrokeWidth(2.4f);
   if(cmd==1){
    p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.8f);
    c.drawRoundRect(6,1,26,31,10,10,p);c.drawLine(16,6,16,11,p);
    c.drawLine(6,14,12,14,p);c.drawLine(20,14,26,14,p);
   }
   if(cmd==6||cmd==7){triangle(c,3,7,12,18);if(cmd==6)triangle(c,16,7,12,18);else {triangle(c,13,7,11,18);c.drawLine(28,8,28,24,p);}}
   if(cmd==9){triangle(c,3,5,15,22);c.drawRoundRect(20,6,23,26,1,1,p);c.drawRoundRect(26,6,29,26,1,1,p);}
   if(cmd==24||cmd==25||cmd==28||cmd==29){
    c.rotate(cmd==24?90:cmd==25?-90:cmd==29?180:0,16,16);
    c.drawLine(5,16,27,16,p);c.drawLine(5,16,14,7,p);c.drawLine(5,16,14,25,p);
   }
   if(cmd==13){
    p.setStyle(Paint.Style.STROKE);
    c.drawRoundRect(2,6,30,26,4,4,p);
    for(int y=12;y<=17;y+=5)for(int x=8;x<=24;x+=4)c.drawPoint(x,y,p);
    c.drawLine(10,22,22,22,p);
   }
   if(cmd==0){
    p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3);
    c.drawCircle(16,16,10,p);c.drawCircle(16,16,3.5f,p);
    for(int i=0;i<8;i++){c.drawLine(16,6,16,2.5f,p);c.rotate(45,16,16);}
   }
   c.restore();
  }
  public void setAlpha(int a){p.setAlpha(a);}public void setColorFilter(ColorFilter f){p.setColorFilter(f);}
  public int getOpacity(){return PixelFormat.TRANSLUCENT;}
 }
 boolean keyboardShown=true;
 float visibleKeys=1f;
 ValueAnimator slide;
 FrameLayout keyboardHolder;
 void slideKeyboard(boolean show){
  keyboardShown=show;
  if(slide!=null)slide.cancel();
  float target=show?1f:0f;
  keyboardHolder.setVisibility(View.VISIBLE);
  slide=ValueAnimator.ofFloat(visibleKeys,target);
  slide.setDuration(Math.round(260*Math.abs(target-visibleKeys)));
  slide.setInterpolator(new android.view.animation.PathInterpolator(.22f,0,.18f,1));
  slide.addUpdateListener(a->{
   visibleKeys=(Float)a.getAnimatedValue();
   keyboardHolder.requestLayout();
   if(!keyboardShown&&visibleKeys==0)keyboardHolder.setVisibility(View.GONE);
  });
  slide.start();
 }
 void createKeys(){
  FrameLayout holder=keyboardHolder=new FrameLayout(this){
   @Override protected void onMeasure(int widthSpec,int heightSpec){
    int column=Math.round(MeasureSpec.getSize(widthSpec)/10f);
    int side=column-2*dp(3);
    int rowHeight=Math.min(dp(37),side+2*dp(1.5f))+dp(6);
    int height=resolveSize(rowHeight*5,heightSpec);
    super.onMeasure(widthSpec,MeasureSpec.makeMeasureSpec(height,MeasureSpec.EXACTLY));
    // Clip full-size keys at the fixed footer. The weighted pad gets the released height.
    setMeasuredDimension(getMeasuredWidth(),Math.round(height*visibleKeys));
   }
   @Override public boolean onInterceptTouchEvent(MotionEvent e){
    return !keyboardShown||super.onInterceptTouchEvent(e);
   }
  };
  root.addView(holder,-1,ViewGroup.LayoutParams.WRAP_CONTENT);
  keyboard=new LinearLayout(this);keyboard.setOrientation(LinearLayout.VERTICAL);
  holder.addView(keyboard,-1,-1);korean=prefs.getBoolean("ko",true);paintKeys();
 }
 LinearLayout keyboard;
 boolean korean,symbols,shift;
 boolean functions;
 int modifiers;
 int modifier(String key){
  switch(key){
   case "Ctrl":return 1;
   case "Alt":return 2;
   case "Win":return 8;
   default:return 0;
  }
 }
 void clearModifiers(){
  if(modifiers==0&&!shift)return;
  modifiers=0;
  shift=false;
  paintKeys();
 }
 void sendShortcut(int vk){
  int mask=modifiers|(shift?4:0);
  root.removeCallbacks(commit);
  sendText(ime.flush()+"\001"+(char)((mask<<8)|vk));
  clearModifiers();
  hint();
 }
 int virtualKey(String key){
  switch(key){
   case "Esc":return 27;
   case "Tab":return 9;
   case "Del":return 46;
   case "Ins":return 45;
   case "Home":return 36;
   case "End":return 35;
   case "PgUp":return 33;
   case "PgDn":return 34;
   case "삭제":return 8;
   case "Space":return 32;
   case "Enter":return 13;
   case ",":return 188;
   case ".":return 190;
   case ";":return 186;
   case "-":return 189;
   case "/":return 191;
  }
  if(key.length()==1)return Character.toUpperCase(key.charAt(0));
  if(key.startsWith("F"))return 111+Integer.parseInt(key.substring(1));
  return 0;
 }
 final Hangul ime=new Hangul();
 final Runnable commit=()->flushText();

 Toast message;
 void sendText(String text){
  if(text.isEmpty()||!active||editing)return;
  if(link==null||!link.ready)notice("PC 연결을 확인하세요");
  else if(!link.enqueue(text))notice("입력 대기열이 가득 찼어요. 짧게 나눠 입력하세요.");
 }
 void notice(String s){
  if(message!=null)message.cancel();
  message=Toast.makeText(this,s,Toast.LENGTH_SHORT);message.show();
 }
 void flushText(){
  root.removeCallbacks(commit);
  sendText(ime.flush());hint();
 }
 void discardText(){
  root.removeCallbacks(commit);ime.flush();hint();
 }
 void type(String s){
  if(s.equals("Fn")){flushText();functions=!functions;paintKeys();return;}
  if(s.equals("Win")&&(modifiers&8)==0){sendShortcut(0x5b);return;}
  if(modifier(s)!=0){
   flushText();symbols=false;modifiers^=modifier(s);paintKeys();return;
  }
  if(s.equals("Shift")){shift=!shift;paintKeys();return;}
  if(s.equals("한/영")||s.equals("기호")||s.equals("문자")){
   flushText();shift=false;modifiers=0;functions=false;
   if(s.equals("한/영")){korean=!korean;symbols=false;prefs.edit().putBoolean("ko",korean).apply();}
   else symbols=!symbols;
   paintKeys();return;
  }
  if(modifiers!=0||functions||s.equals("Del")||(shift&&(s.equals("Tab")||s.equals("Esc")))){
   int vk=virtualKey(s);
   if(vk!=0)sendShortcut(vk);
   return;
  }
  if(link==null||!link.ready){notice("PC 연결을 확인하세요");return;}
  root.removeCallbacks(commit);
  if(s.equals("삭제")&&!ime.raw.isEmpty())ime.erase();
  else if(s.length()==1&&s.charAt(0)>='ㄱ'&&s.charAt(0)<='ㅣ')sendText(ime.add(s.charAt(0)));
  else{
   String key=s.equals("삭제")?"\b":s.equals("Enter")?"\r":s.equals("Space")?" ":s.equals("Tab")?"\t":s.equals("Esc")?"\033":s;
   sendText(ime.flush()+key);
  }
  if(!ime.raw.isEmpty())root.postDelayed(commit,1250);
  if(shift&&!symbols){shift=false;paintKeys();}
  hint();
 }
 static final String[] holds={"1234567890","!@#$%^&()","-_/:.,?"};
 void typeAlternate(String symbol){
  if(modifiers!=0){
   int n="!@#$%^&*()".indexOf(symbol);
   if(n>=0){shift=true;sendShortcut(holds[0].charAt(n));return;}
   int shifted="_:?".indexOf(symbol);
   if(shifted>=0){shift=true;sendShortcut(virtualKey("-;/".substring(shifted,shifted+1)));return;}
  }
  type(symbol);
 }
 class LetterKey extends TextView {
  final Paint legend=new Paint(Paint.ANTI_ALIAS_FLAG);
  final String alternate;
  LetterKey(String name,String alt){
   super(Pad.this);alternate=alt;
   legend.setColor(mint);legend.setTextSize(dp(11));legend.setTextAlign(Paint.Align.RIGHT);
   legend.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
   setContentDescription(name+", 길게 누르면 "+alt);
  }
  @Override protected void onDraw(Canvas c){
   c.save();c.translate(-dp(2),dp(4));super.onDraw(c);c.restore();
   c.drawText(alternate,getScrollX()+getWidth()-dp(4),getScrollY()+dp(2)-legend.ascent(),legend);
  }
 }
 void addKey(LinearLayout row,String name,float weight){addKey(row,name,weight,null);}
 void addKey(LinearLayout row,String name,float weight,String alternate){
  TextView t=alternate==null?new TextView(this):new LetterKey(name,alternate);
  t.setText(name);t.setGravity(Gravity.CENTER);t.setSingleLine();
  t.setTextSize(name.length()>1?13:18);
  t.setAutoSizeTextTypeUniformWithConfiguration(10,name.length()>1?12:16,1,android.util.TypedValue.COMPLEX_UNIT_SP);
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,weight);
  int gap=name.length()==1&&Character.isDigit(name.charAt(0))?dp(3):dp(1.5f);
  lp.setMargins(gap,dp(1.5f),gap,dp(1.5f));row.addView(t,lp);
  boolean highlight=name.equals("Enter")||name.equals("Shift")&&shift||
   (modifier(name)&modifiers)!=0||name.equals("Fn")&&functions;
  Drawable g=glass(highlight?mint:panel,8);
  t.setBackground(g);t.setTextColor(highlight?bg:white);
  t.setOnClickListener(v->{
   int r=keyboard.indexOfChild(row),column=row.indexOfChild(v);
   type(name);
   // Modifier and language changes rebuild the keys immediately on touch-down.
   if(r>=0&&row.getParent()!=keyboard){
    ViewGroup replacement=(ViewGroup)keyboard.getChildAt(r);
    if(replacement!=null&&column>=0&&column<replacement.getChildCount()){
     View key=replacement.getChildAt(column);
     scalePress(key,true);scalePress(key,false);
    }
   }
  });
  if(alternate!=null){
   t.setOnLongClickListener(v->{typeAlternate(alternate);return true;});
   t.setOnTouchListener(new View.OnTouchListener(){
    boolean pending;
    final Runnable hold=()->{
     if(!pending||!t.isAttachedToWindow()||!keyboardShown||row.getParent()!=keyboard)return;
     pending=false;
     typeAlternate(alternate);
    };
    public boolean onTouch(View v,MotionEvent event){
     int action=event.getActionMasked();
     touchFeedback(t,action);
     if(action==MotionEvent.ACTION_DOWN){
      pending=true;t.setPressed(true);t.postDelayed(hold,400);
     }else if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){
      t.removeCallbacks(hold);t.setPressed(false);
      boolean tap=pending&&action==MotionEvent.ACTION_UP&&keyboardShown;
      pending=false;
      if(tap)t.performClick();
     }
     return true;
    }
   });
   return;
  }
  if(name.equals("Win")){
   pressFeedback(t);
   t.setOnLongClickListener(v->{
    flushText();symbols=false;modifiers^=8;paintKeys();
    setFeedback((modifiers&8)!=0?"Win 조합키 선택":"Win 해제");
    return true;
   });
   t.setClickable(true);
   return;
  }

  Runnable repeat=new Runnable(){public void run(){if(t.isPressed()&&t.isAttachedToWindow()&&keyboardShown){type(name);t.postDelayed(this,80);}}};
  t.setOnTouchListener((v,e)->{
   int a=e.getActionMasked();
   touchFeedback(t,a);
   if(a==0){t.setPressed(true);t.performClick();if(name.equals("삭제"))t.postDelayed(repeat,450);}
   if(a==1||a==3){t.setPressed(false);t.removeCallbacks(repeat);}
   return true;
  });
 }
 void paintKeys(){
  keyboard.removeAllViews();
  keyRow("Esc","Tab","Ctrl","Win","Alt","Del","Fn");
  if(functions){
   keyRow("F1","F2","F3","F4","F5","F6");
   keyRow("F7","F8","F9","F10","F11","F12");
   keyRow("Home","End","PgUp","PgDn");
   keyRow("Shift","Ins","Space","Enter");
   return;
  }
  String[] rows=symbols?new String[]{"!@#$%^&*()","-_=+[]{}",";:'\"/?!,"}:
   korean&&modifiers==0?new String[]{shift?"ㅃㅉㄸㄲㅆㅛㅕㅑㅒㅖ":"ㅂㅈㄷㄱㅅㅛㅕㅑㅐㅔ","ㅁㄴㅇㄹㅎㅗㅓㅏㅣ","ㅋㅌㅊㅍㅠㅜㅡ"}:
   new String[]{"qwertyuiop","asdfghjkl","zxcvbnm"};
  for(int i=0;i<=rows.length;i++){
   LinearLayout line=new LinearLayout(this);line.setBaselineAligned(false);keyboard.addView(line,new LinearLayout.LayoutParams(-1,0,1));
   if(i==rows.length){
    addKey(line,"한/영",1.6f);addKey(line,symbols?"문자":"기호",1.4f);
    addKey(line,",",1);addKey(line,"Space",3);addKey(line,".",1);addKey(line,"Enter",2);
   }else{
    if(i==2)addKey(line,symbols?"Tab":"Shift",1.55f);
    boolean indent=!symbols&&i==1;
    if(indent)line.addView(new Space(this),new LinearLayout.LayoutParams(0,-1,.5f));
    String keys=shift?rows[i].toUpperCase(Locale.ROOT):rows[i];
    for(int j=0;j<keys.length();j++){
     String alt=symbols&&i!=0?null:String.valueOf(holds[i].charAt(j));
     addKey(line,String.valueOf(keys.charAt(j)),1,alt);
    }
    if(indent)line.addView(new Space(this),new LinearLayout.LayoutParams(0,-1,.5f));
    if(i==2)addKey(line,"삭제",1.55f);
   }
  }
 }
 void keyRow(String... names){
  LinearLayout line=new LinearLayout(this);
  line.setBaselineAligned(false);
  keyboard.addView(line,new LinearLayout.LayoutParams(-1,0,1));
  for(String name:names)addKey(line,name,1);
 }
 void immersive(){
  if(Build.VERSION.SDK_INT>=30){
   WindowInsetsController c=getWindow().getInsetsController();
   if(c!=null){
    if(editing){
     c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_BARS_BY_SWIPE);
     c.show(WindowInsets.Type.systemBars());
    }else{
     c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
     c.hide(WindowInsets.Type.systemBars());
    }
   }
  }else getWindow().getDecorView().setSystemUiVisibility(editing?0:5894);
  screens.requestApplyInsets();
 }
 @Override public void onWindowFocusChanged(boolean focused){
  super.onWindowFocusChanged(focused);
  if(focused){immersive();}
 }
 GradientDrawable box(int color,float radius,int stroke){
  GradientDrawable g=new GradientDrawable();g.setCornerRadius(dp(radius));g.setColor(color);
  if(stroke!=0)g.setStroke(dp(1),stroke);return g;
 }
 void styleClick(TextView v,int bit){
  v.setBackground(glass(panel,16));
  v.setTextColor(white);
  if(bit==1){
   MediaMark mouse=new MediaMark(1,white);
   mouse.setBounds(0,0,dp(25),dp(25));
   v.setCompoundDrawables(mouse,null,null,null);v.setCompoundDrawablePadding(dp(9));
   v.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
   int inset=(int)((v.getWidth()-dp(34)-v.getPaint().measureText("좌클릭"))/2);
   v.setPadding(Math.max(0,inset),0,0,0);
  }
 }
 class Surface extends TextView {
  Paint dots=new Paint(Paint.ANTI_ALIAS_FLAG);
  boolean edge;
  final Paint rail=new Paint(Paint.ANTI_ALIAS_FLAG);
  int lane(){return dp(44);}
  void drawRail(Canvas c,int w,int h){
   float railLeft=w-lane(),railRight=w-dp(5);
   float center=(railLeft+railRight)/2f,mid=h/2f;
   rail.setStyle(Paint.Style.FILL);rail.setColor(edge?0x405fd9bb:0xff18232c);
   c.drawRoundRect(railLeft,dp(5),railRight,h-dp(5),dp(14),dp(14),rail);
   rail.setStyle(Paint.Style.STROKE);rail.setStrokeWidth(dp(.7f));rail.setColor(0x40ddecfa);
   c.drawRoundRect(railLeft,dp(5),railRight,h-dp(5),dp(14),dp(14),rail);
   rail.setColor(edge?mint:white);rail.setStrokeCap(Paint.Cap.ROUND);rail.setStrokeWidth(dp(1.8f));
   for(int sign:new int[]{-1,1}){
    float tip=mid+sign*Math.min(dp(31),h*.3f);
    c.drawLine(center-dp(5),tip-sign*dp(5),center,tip,rail);
    c.drawLine(center+dp(5),tip-sign*dp(5),center,tip,rail);
   }
   rail.setColor(mint);rail.setStrokeWidth(dp(6));c.drawLine(center,mid-dp(11),center,mid+dp(11),rail);
  }
  Surface(){super(Pad.this);
   setBackground(glass(0xff0e171f,18));
   setContentDescription("탭으로 클릭 · 두 손가락으로 스크롤");
   setGravity(Gravity.CENTER);setTextSize(13);setPadding(dp(5),0,lane(),0);}
  @Override protected void onDraw(Canvas canvas){
   int w=getWidth(),h=getHeight(),step=dp(18);
   dots.setStyle(Paint.Style.FILL);dots.setColor(armed?0x5093e7c5:0x4099adbf);
   for(int x=w/2%step;x<w-lane();x+=step)for(int y=h/2%step;y<h;y+=step){
    if(x>dp(9)&&y>dp(9)&&y<h-dp(9)&&(getText().length()==0||Math.abs(y-h/2)>dp(18)))canvas.drawCircle(x,y,dp(.55f),dots);
   }
   drawRail(canvas,w,h);super.onDraw(canvas);
  }
 }
 final AirFilter filter=new AirFilter();
 volatile int smoothing;
 void stabilization(LinearLayout form,boolean network){
  settingText(form,network?"무선 끊김 보정":"에어 마우스 손떨림 보정",15,white,4);
  int selected=network?smoothing:filter.level;
  LinearLayout row=new LinearLayout(this);row.setBaselineAligned(false);form.addView(row,-1,dp(50));
  String[] titles={"끔","약","중","강"};
  for(int i=0;i<4;i++){
   final int level=i;
   TextView option=label(row,titles[i],14,42,1);pressFeedback(option);
   shape(option,i==selected?mint:panel,i==selected?bg:gray);
   option.setSelected(i==selected);
   option.setOnClickListener(v->{
    if(network){smoothing=level;prefs.edit().putInt("smoothing",level).apply();}
    else{filter.level=level;filter.reset();prefs.edit().putInt("steady",level).apply();}
    for(int k=0;k<row.getChildCount();k++){
     TextView item=(TextView)row.getChildAt(k);
     item.setSelected(k==level);shape(item,k==level?mint:panel,k==level?bg:gray);
    }
   });
  }
 }
 void sensitivity(LinearLayout form,boolean a){
  String key=a?"a":"t",name=(a?"에어 마우스":"터치패드")+" 감도";
  LinearLayout line=new LinearLayout(this);form.addView(line,-1,dp(26));
  TextView title=new TextView(this);title.setText(name);title.setTextColor(white);title.setTextSize(15);
  line.addView(title,new LinearLayout.LayoutParams(0,-2,1));
  TextView caption=new TextView(this);caption.setTextColor(mint);caption.setTypeface(Typeface.DEFAULT_BOLD);
  line.addView(caption,-2,-2);
  SeekBar bar=new SeekBar(this);bar.setContentDescription(name);bar.setMax(35);form.addView(bar,-1,dp(42));
  bar.setProgressTintList(android.content.res.ColorStateList.valueOf(mint));bar.setThumbTintList(android.content.res.ColorStateList.valueOf(mint));
  bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
   public void onProgressChanged(SeekBar s,int p,boolean user){
    caption.setText(((p+5)/10f)+"×");
    if(user){prefs.edit().putInt(key,p).apply();if(a)airSpeed=(p+5)/10f;else speed=(p+5)/10f;}
   }
   public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}
  });
  bar.setProgress(prefs.getInt(key,5));caption.setText(((bar.getProgress()+5)/10f)+"×");
 }
 void startAir(){
  if(armed||!flying||!active||editing)return;
  lastTime=0;
  shake.reset();
  accel=sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
  if(accel!=null)sensors.registerListener(this,accel,10000,0);
  if(gravity!=null)sensors.registerListener(this,gravity,5000,0);
  armed=sensors.registerListener(this,gyro,5000,0);
  if(!armed)sensors.unregisterListener(this);
  hint();
 }

 void hint(){
  pad.setTextColor(armed?mint:white);
  air.setTextColor(flying?mint:gray);
  pad.setText(!ime.raw.isEmpty()?ime.preview():feedback!=null?feedback:"");
 }
 void disarm(){filter.reset();armed=false;lastTime=0;sensors.unregisterListener(this);hint();}
 void steadyClick(boolean down){
  if(armed)filter.click.touch(SystemClock.elapsedRealtimeNanos(),down);
 }
 void button(TextView v,int bit){

  styleClick(v,bit);v.setOnTouchListener((w,e)->{
   int a=e.getActionMasked();
   if(a==0||a==1||a==3){
    boolean down=a==0;
    steadyClick(down);
    scalePress(v,down||(bit==1&&dragging));
    if(down){tick(v);flushText();}
    if(bit==1)manualLeft=down;
    if(link!=null)link.button(bit,down||(bit==1&&dragging));
   }return true;
  });
 }
 void wheel(float row){
  scroll+=(y-row)/dp(34);y=row;
  int steps=(int)scroll;scroll-=steps;
  if(link!=null&&steps!=0)link.move(0,0,steps);
 }
 boolean manualLeft,dragging,secondTap;
 long lastTap=-1;
 float lastTapX,lastTapY;
 final Runnable holdDrag=()->beginDrag();
 void beginDrag(){
  if(!secondTap||link==null||!link.ready)return;
  secondTap=false;
  dragging=true;
  tap=false;
  link.button(1,true);
  scalePress(left,true);
  tick(pad);
 }
 void endDrag(){
  pad.removeCallbacks(holdDrag);
  secondTap=false;
  if(dragging){
   dragging=false;
   if(link!=null&&!manualLeft)link.button(1,false);
   scalePress(left,manualLeft);
  }
 }
 boolean gesture(View v,MotionEvent e){
  int a=e.getActionMasked();
  float px=e.getX(),py=e.getY();
  if(a==MotionEvent.ACTION_DOWN){
   v.requestUnbufferedDispatch(e);
   steadyClick(true);
   flushText();ox=x=px;oy=y=py;multi=false;scroll=0;start=e.getEventTime();
   pad.edge=px>=pad.getWidth()-pad.lane();tap=!pad.edge;pad.invalidate();
   secondTap=tap&&!manualLeft&&lastTap>=0&&start-lastTap<=ViewConfiguration.getDoubleTapTimeout()
    &&Math.hypot(px-lastTapX,py-lastTapY)<=ViewConfiguration.get(this).getScaledDoubleTapSlop();
   lastTap=-1;
   if(secondTap)pad.postDelayed(holdDrag,180);
  }else if(a==MotionEvent.ACTION_POINTER_DOWN){
   endDrag();
   multi=true;tap=false;scroll=0;
   if(e.getPointerCount()==2)y=(py+e.getY(1))/2;
  }else if(a==MotionEvent.ACTION_POINTER_UP){
   tap=false;multi=true;scroll=0;
   if(e.getPointerCount()==3)y=(py+e.getY(1)+e.getY(2)-e.getY(e.getActionIndex()))/2;
  }else if(a==MotionEvent.ACTION_MOVE){
   if(multi&&e.getPointerCount()==2)wheel((py+e.getY(1))/2);
   else if(!multi&&pad.edge)wheel(py);
   else if(!multi){
    if(Math.hypot(px-ox,py-oy)>dp(4)){
     beginDrag();
     tap=false;
    }
    if(secondTap)return true;
    if(link!=null)link.move((px-x)*speed,(py-y)*speed,0);
    x=px;y=py;
   }
  }else if(a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_CANCEL){
   steadyClick(false);
   if(a==MotionEvent.ACTION_UP&&tap&&e.getEventTime()-start<240){
    tick(v);
    if(link!=null)link.click();
    if(!secondTap&&!manualLeft){
     lastTap=e.getEventTime();lastTapX=px;lastTapY=py;
    }
   }
   endDrag();
   pad.edge=false;pad.invalidate();tap=false;
  }
  return true;
 }
 public void onSensorChanged(SensorEvent e){
  if(!armed)return;
  if(e.sensor==gravity){upY=e.values[1]/9.81f;upZ=e.values[2]/9.81f;return;}
  if(e.sensor==accel){
   if(shake.sample(e.timestamp,e.values[0],e.values[1],e.values[2],link!=null&&link.canCenter())&&link.center()){
    filter.reset();tick(pad);setFeedback("화면 중앙  ·  에어 1초 정지");
    root.removeCallbacks(clearFeedback);root.postDelayed(clearFeedback,1000);
   }
   return;
  }
  float dt=(e.timestamp-lastTime)*1e-9f;lastTime=e.timestamp;
  if(shake.paused(e.timestamp)||dragging||secondTap){filter.reset();return;}
  if(link==null){filter.reset();return;}
  float[] g=e.values;
  filter.update(AirFilter.horizontal(g[1],g[2],upY,upZ),g[0],dt);
  float horizontal=filter.click.apply(filter.x,e.timestamp,filter.level,false);
  float vertical=filter.click.apply(filter.y,e.timestamp,filter.level,true);
  link.move(-horizontal*dt*airSpeed*1400,-vertical*dt*airSpeed*1400,0);
 }

 public void onAccuracyChanged(Sensor s,int a){}
 boolean active,editing;
 protected void onResume(){
  super.onResume();Standby.resumeInput();
  haptics=android.provider.Settings.System.getInt(getContentResolver(),android.provider.Settings.System.HAPTIC_FEEDBACK_ENABLED,1)!=0;
  active=true;connect();startAir();
 }
 protected void onPause(){volumeUpHeld=volumeDownHeld=false;if(slide!=null&&slide.isRunning())slide.end();active=false;disconnect();Standby.visible=false;super.onPause();}
 void resetControls(){
  clearModifiers();
  endDrag();lastTap=-1;manualLeft=false;
  root.removeCallbacks(clearFeedback);feedback=null;discardText();disarm();scalePress(left,false);scalePress(right,false);
 }
 void disconnect(){
  resetControls();
  if(link!=null){link.finish();link=null;}
  connection="연결 대기";
  battery.status("대기 중",gray);
  updateSettingsStatus();
 }
 void updateSettingsStatus(){
  boolean off=prefs.getBoolean("manualDisconnect",false);
  if(off)battery.status("연결 끊김",gray);
  if(connectionStatus==null)return;
  connectionStatus.setText(off?"연결 끊김  ·  자동 연결 일시 중지":connection);
  connectionStatus.setTextColor(link!=null&&link.ready?mint:gray);
  boolean canStop=!off&&pairingJob==null&&link!=null;
  disconnectButton.setEnabled(canStop);disconnectButton.setAlpha(canStop?1f:.45f);
 }
 void connect(){
  if(!active||pairingJob!=null||link!=null||!prefs.contains("ip"))return;
  if(prefs.getBoolean("manualDisconnect",false)){updateSettingsStatus();return;}
  Intent service=new Intent(this,Standby.class);
  try{
   if(prefs.getBoolean("standby",true))startForegroundService(service);
   else stopService(service);
  }catch(RuntimeException ignored){notice("백그라운드 연결을 시작할 수 없습니다");}
  link=new Link(prefs.getString("ip",""),prefs.getString("key",""));link.start();
  updateSettingsStatus();
 }
  static String localIp(){
   try{for(NetworkInterface ni:Collections.list(NetworkInterface.getNetworkInterfaces()))
    if(ni.getName().startsWith("wlan"))for(InetAddress a:Collections.list(ni.getInetAddresses()))if(a instanceof Inet4Address)return a.getHostAddress();
   }catch(Exception ignored){}return "Wi-Fi 주소 확인";
  }
 TextView settingText(LinearLayout parent,String value,int size,int ink,int top){
  TextView t=new TextView(this);t.setText(value);t.setTextColor(ink);t.setTextSize(size);
  t.setPadding(0,dp(top),0,dp(5));parent.addView(t,-1,-2);return t;
 }
 LinearLayout section(LinearLayout parent,String name){
  settingText(parent,name,14,mint,12).setTypeface(Typeface.DEFAULT_BOLD);
  LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);
  card.setBackground(glass(0xff101922,18));card.setPadding(dp(15),dp(12),dp(15),dp(10));
  parent.addView(card,-1,-2);return card;
 }
 EditText field(LinearLayout card,String name,String placeholder){
  EditText input=new EditText(this);input.setSingleLine();input.setContentDescription(name);
  input.setTextSize(17);input.setTextColor(white);input.setHintTextColor(0xff9dabb9);input.setHint(placeholder);
  input.setBackground(glass(panel,12));input.setPadding(dp(12),0,dp(12),0);
  card.addView(input,-1,dp(48));return input;
 }
 void enterPage(View page,boolean forward){
  android.view.animation.TranslateAnimation anim=new android.view.animation.TranslateAnimation(
    android.view.animation.Animation.RELATIVE_TO_SELF,forward?1f:-1f,
    android.view.animation.Animation.RELATIVE_TO_SELF,0,0,0,0,0);
  anim.setDuration(220);anim.setInterpolator(new android.view.animation.DecelerateInterpolator());
  page.startAnimation(anim);
 }
 @Override public void onBackPressed(){
  if(editing)closeSettings();else super.onBackPressed();
 }
 @android.annotation.TargetApi(33)
 void registerSettingsBack(){
  android.window.OnBackInvokedDispatcher dispatcher=getOnBackInvokedDispatcher();
  android.window.OnBackInvokedCallback callback=this::closeSettings;
  dispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,callback);
  unregisterBack=()->dispatcher.unregisterOnBackInvokedCallback(callback);
 }
 void closeSettings(){
  if(!editing)return;
  if(unregisterBack!=null){unregisterBack.run();unregisterBack=null;}
  if(pairingJob!=null){pairingJob.interrupt();pairingJob=null;}
  getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(screens.getWindowToken(),0);
  settingsPage.clearAnimation();screens.removeView(settingsPage);settingsPage=null;
  connectionStatus=null;disconnectButton=null;updateButton=null;
  editing=false;root.setVisibility(View.VISIBLE);enterPage(root,false);
  immersive();connect();startAir();
 }
 @Override protected void onDestroy(){
  if(pairingJob!=null)pairingJob.interrupt();
  if(unregisterBack!=null)unregisterBack.run();
  settingsPage=null;super.onDestroy();
 }
 static final String DOWNLOAD="https://github.com/woozam/hyewon-remote/releases/latest/download/";
 static final String PAGE="https://woozam.github.io/hyewon-remote/";
 String currentVersion,latestVersion;
 TextView updateButton;
 void checkVersion(){
  try{currentVersion=getPackageManager().getPackageInfo(getPackageName(),0).versionName;}
  catch(Exception e){return;}
  refreshUpdate();
  new Thread(()->{
   java.net.HttpURLConnection request=null;
   try{
    request=(java.net.HttpURLConnection)new URL(DOWNLOAD+"update.txt").openConnection();
    request.setConnectTimeout(8000);request.setReadTimeout(8000);
    try(java.io.InputStream stream=request.getInputStream()){
     StringBuilder version=new StringBuilder();
     for(int i=0;i<24;i++){
      int c=stream.read();if(c==124)break;if(c<0)return;version.append((char)c);
     }
     String tag=version.toString();
     if(!tag.matches("[0-9]{1,5}([.][0-9]{1,5}){2}"))return;
     int difference=0;
     for(int i=0;i<3&&difference==0;i++)difference=Integer.parseInt(tag.split("[.]")[i])-Integer.parseInt(currentVersion.split("[.]")[i]);
     boolean newer=difference>0;
     runOnUiThread(()->{
      if(isDestroyed())return;
      latestVersion=newer?tag:currentVersion;refreshUpdate();
      if(newer)notice("새 버전 "+tag+" · 설정에서 업데이트하세요");
     });
    }
   }catch(Exception ignored){}finally{if(request!=null)request.disconnect();}
  },"Release check").start();
 }
 void refreshUpdate(){
  if(updateButton==null)return;
  updateButton.setText(latestVersion==null?"최신 APK 받기":latestVersion.equals(currentVersion)?"최신 버전 · APK 받기":latestVersion+" 업데이트");
 }
 String wifiGateway(){
  android.net.ConnectivityManager manager=getSystemService(android.net.ConnectivityManager.class);
  for(android.net.Network network:manager.getAllNetworks()){
   android.net.NetworkCapabilities caps=manager.getNetworkCapabilities(network);
   if(caps==null||!caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)||caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN))continue;
   android.net.LinkProperties props=manager.getLinkProperties(network);
   if(props!=null)for(android.net.RouteInfo route:props.getRoutes()){
    InetAddress gateway=route.getGateway();
    if(route.isDefaultRoute()&&gateway instanceof Inet4Address&&gateway.isSiteLocalAddress())return gateway.getHostAddress();
   }
  }
  return null;
 }
 void setup(){
  if(editing)return;
  String lastError=prefs.getString("lastDisconnect","");
  boolean saved=prefs.contains("key");
  flushText();editing=true;immersive();resetControls();
  LinearLayout page=settingsPage=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);
  page.setBackgroundColor(bg);page.setPadding(dp(7),0,dp(7),dp(9));
  page.setFocusableInTouchMode(true);
  LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);
  page.addView(header,-1,dp(58));
  ImageButton back=iconKey(header,28,"뒤로가기",44,44,9);
  back.setBackground(null);pressFeedback(back);back.setOnClickListener(v->closeSettings());
  TextView heading=new TextView(this);heading.setText("설정");heading.setTextSize(21);
  heading.setTypeface(Typeface.DEFAULT_BOLD);heading.setTextColor(white);header.addView(heading);
  ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);
  page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
  LinearLayout form=new LinearLayout(this);form.setOrientation(LinearLayout.VERTICAL);
  form.setPadding(dp(2),0,dp(2),dp(16));scroll.addView(form,-1,-2);
  LinearLayout pc=section(form,"PC 연결");
  connectionStatus=settingText(pc,"",13,gray,0);
  settingText(pc,"휴대폰 IP   "+localIp(),13,gray,0);
  if(!lastError.isEmpty())settingText(pc,"최근 연결 끊김   "+lastError,12,0xffffbd92,0);
  settingText(pc,"PC 주소",15,white,6);
  EditText ip=field(pc,"PC 주소","PC에서 연결할 때는 비워 두세요");
  ip.setKeyListener(android.text.method.DigitsKeyListener.getInstance("0123456789."));
  ip.setRawInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
  ip.setText(prefs.getString("ip",""));
  LinearLayout direct=new LinearLayout(this);direct.setBaselineAligned(false);pc.addView(direct,-1,dp(50));
  TextView networks=label(direct,"Wi-Fi 설정",14,42,1);
  TextView gateway=label(direct,"핫스팟 주소 사용",14,42,1);
  for(TextView t:new TextView[]{networks,gateway}){shape(t,panel,mint);pressFeedback(t);}
  networks.setOnClickListener(v->startActivity(new Intent(android.provider.Settings.ACTION_WIFI_SETTINGS)));
  gateway.setOnClickListener(v->{
   if(pairingJob!=null)return;
   String address=wifiGateway();
   if(address==null){notice("PC 핫스팟에 먼저 연결하세요");return;}
   ip.setText(address);ip.setError(null);
  });
  settingText(pc,"PC 핫스팟에 연결한 뒤 주소를 불러오세요. Wi-Fi 자동 재연결을 켜 두면 다음에도 사용할 수 있어요.",12,gray,3);
  TextView title=settingText(pc,saved?"연결 코드  ·  저장됨":"연결 코드",15,white,12);
  EditText key=field(pc,"연결 코드",saved?"••••":"0000");
  key.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
  key.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(4)});
  key.setTextSize(22);key.setGravity(Gravity.CENTER);key.setLetterSpacing(.15f);
  key.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
  settingText(pc,saved?"PC를 바꿀 때만 새 코드 4자리를 입력하세요.":"PC의 ‘코드 표시’를 눌러 숫자 4자리를 입력하세요.",13,gray,7);
  Switch standby=new Switch(this);pressFeedback(standby);standby.setText("백그라운드 자동 연결");
  standby.setTextColor(white);standby.setTextSize(15);standby.setChecked(prefs.getBoolean("standby",true));
  int[][] states={{android.R.attr.state_checked},{}};
  standby.setThumbTintList(new android.content.res.ColorStateList(states,new int[]{mint,gray}));
  standby.setTrackTintList(new android.content.res.ColorStateList(states,new int[]{0xff417a69,0xff40505e}));
  pc.addView(standby,-1,dp(46));
  LinearLayout actions=new LinearLayout(this);actions.setBaselineAligned(false);pc.addView(actions,-1,dp(54));
  disconnectButton=label(actions,"연결 끊기",15,46,1);shape(disconnectButton,panel,white);
  pressFeedback(disconnectButton);
  disconnectButton.setOnClickListener(v->{
   prefs.edit().putBoolean("manualDisconnect",true).apply();
   disconnect();stopService(new Intent(this,Standby.class));
  });
  TextView save=label(actions,"연결",15,46,1);shape(save,mint,bg);pressFeedback(save);
  updateSettingsStatus();
  LinearLayout mouse=section(form,"마우스");
  sensitivity(mouse,false);sensitivity(mouse,true);stabilization(mouse,false);
  stabilization(mouse,true);
  settingText(mouse,"무선 신호가 불안정할 때 커서 이동을 나눠 보냅니다. 약 4 ms · 중 8 ms · 강 16 ms. PC 수신기 2.13 이상이 필요합니다.",12,gray,2);
  LinearLayout info=section(form,"혜원리모컨  ·  "+(currentVersion==null?"앱 정보":currentVersion));
  LinearLayout links=new LinearLayout(this);info.addView(links,-1,dp(52));
  updateButton=label(links,"최신 APK 받기",13,44,1);refreshUpdate();
  TextView share=label(links,"PC 설치 링크 공유",13,44,1);
  for(TextView t:new TextView[]{updateButton,share}){shape(t,panel,mint);pressFeedback(t);}
  updateButton.setOnClickListener(v->{
   try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(DOWNLOAD+"HyewonRemote.apk")));}
   catch(ActivityNotFoundException e){notice("브라우저를 확인하세요");}
  });
  share.setOnClickListener(v->startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,"혜원리모컨 설치 "+PAGE),"설치 링크 공유")));
  root.clearAnimation();root.setVisibility(View.GONE);screens.addView(page,-1,-1);
  page.requestFocus();enterPage(page,true);
  if(Build.VERSION.SDK_INT>=33)registerSettingsBack();
  save.setOnClickListener(v->{
   String addr=ip.getText().toString().trim(),k=key.getText().toString().toUpperCase(Locale.US).replace(" ","");
   if(!addr.isEmpty()&&(!android.util.Patterns.IP_ADDRESS.matcher(addr).matches()||addr.contains(":"))){ip.setError("IPv4 주소를 확인하세요");return;}
   if(saved&&k.isEmpty()){
    if(!addr.equals(prefs.getString("ip",""))||standby.isChecked()!=prefs.getBoolean("standby",true))disconnect();
    prefs.edit().putString("ip",addr).putBoolean("standby",standby.isChecked()).remove("manualDisconnect").apply();
    closeSettings();return;
   }
   if(!k.matches("[0-9]{4}")){key.setError("숫자 4자리를 입력하세요");return;}
   disconnect();
   v.setEnabled(false);key.setEnabled(false);ip.setEnabled(false);title.setText("PC 연결 중…");title.setTextColor(mint);save.setText("연결 중…");
   pairingJob=new Thread(()->{
    try{
     String secret=PairClient.pair(addr,41782,k);
     runOnUiThread(()->{
      if(settingsPage!=page||isDestroyed())return;
      pairingJob=null;
      prefs.edit().putString("ip",addr).putString("key",secret).remove("manualDisconnect").remove("lastPeer").remove("lastDisconnect").putBoolean("standby",standby.isChecked()).apply();closeSettings();
     });
    }catch(Exception error){
     runOnUiThread(()->{
      if(settingsPage!=page||isDestroyed())return;
      pairingJob=null;connect();
      v.setEnabled(true);key.setEnabled(true);ip.setEnabled(true);key.selectAll();
      String reason=error instanceof IllegalArgumentException?"4자리 코드가 맞지 않아요":
       error instanceof SocketTimeoutException?"PC 응답 없음 · 주소, 코드 표시, 방화벽 확인":
       error instanceof BindException?"폰 연결 포트 사용 중 · 잠시 후 다시 시도하세요":
       error instanceof GeneralSecurityException?"연결 키 교환 실패 · PC와 앱 버전 확인":"네트워크 연결 실패 · Wi-Fi 확인";
      title.setText(reason);title.setTextColor(0xffffad93);save.setText("다시 연결");key.requestFocus();
     });
    }
   });pairingJob.start();
  });
 }
 // Cumulative counters recover movement and tap events lost in individual UDP packets.
 class Link extends Thread {
  final String ip,key;
  Link(String addr,String secret){ip=addr;key=secret;}
  volatile boolean done;
  int cmd,id;
  long deadline;
  synchronized String command(int c){
   if(!ready)return "PC에 연결하세요";
   if(cmd!=0)return "이전 요청 처리 중";
   cmd=c;id=id%255+1;dirty=true;deadline=SystemClock.elapsedRealtime()+7000;notifyAll();
   return "요청 중  ·  "+new String[]{"","YouTube","Netflix","티빙","쿠팡플레이","Disney+","건너뛰기","다음화","뒤로","재생 / 정지","앞으로","계정 전환","전체 화면"}[c];
  }
  synchronized void result(int code){
   if(cmd==0)return;
   cmd=0;
   String[] messages={"","","명령을 전달했어요","크롬 확장 프로그램 연결을 확인하세요","보고 있는 영상 탭을 먼저 선택하세요","지금은 오프닝 버튼이 없어요","다음 화 또는 다음 영상 버튼이 없어요","플레이어에서 지원하지 않는 동작이에요","응답 없음  ·  PC와 크롬을 확인하세요","유튜브에서 계정을 직접 선택하세요","연결이 끊겨 요청을 취소했어요","넷플릭스에서 프로필을 선택하세요","유튜브나 넷플릭스 탭에서만 사용할 수 있어요","현재 탭에서 재생 중인 영상이 없어요","넷플릭스 홈에서 프로필을 선택하세요"};
   String msg=messages[code>=2&&code<messages.length?code:7];
   runOnUiThread(()->{if(link==this)setFeedback(msg);});
  }
  final StringBuilder queue=new StringBuilder();
  final SecureRandom rng=new SecureRandom();
  int keyId,batch;
  long retry,firstSend;
  synchronized boolean enqueue(String text){
   if(!ready||queue.length()+text.length()>180)return false;
   queue.append(text);dirty=true;notifyAll();return true;
  }
  void dropKeys(String message){
   queue.setLength(0);batch=0;
   runOnUiThread(()->{if(link==this){discardText();if(message!=null)notice(message);}});
  }
  void keyFrame(ByteBuffer out,Cipher aes,SecretKeySpec k,long now)throws GeneralSecurityException{
   if(batch==0){
    int marker=queue.indexOf("\001");
    batch=marker==0?2:Math.min(6,marker<0?queue.length():marker);
    if(batch<queue.length()&&Character.isHighSurrogate(queue.charAt(batch-1)))batch--;
    keyId++;
    firstSend=now;
   }
   ByteBuffer plain=ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN);
   plain.putInt(keyId);for(int i=0;i<batch;i++)plain.putChar(queue.charAt(i));
   byte[] iv=new byte[16];rng.nextBytes(iv);
   aes.init(Cipher.ENCRYPT_MODE,k,new IvParameterSpec(iv));
   out.put(47,(byte)4);out.put(iv);out.put(aes.doFinal(plain.array()));retry=now+45;
  }
  synchronized void confirmKeys(ByteBuffer in){
   if(batch==0||in.getInt(24)!=keyId)return;
   if(in.get(28)!=1){dropKeys("PC에서 키 입력이 차단됐어요");return;}
   queue.delete(0,batch);batch=0;dirty=queue.length()>0||dirty;
  }
  boolean dirty,motion;volatile boolean ready;
  double dx,dy;
  int wheel,taps,rights,held,reported;
  int centers;
  synchronized boolean canCenter(){return ready&&held==0&&!done;}
  synchronized boolean center(){
   if(!canCenter())return false;
   centers=(centers+1)&63;dirty=true;notifyAll();return true;
  }
  long session,client,seq,ack;
  synchronized void move(float x,float y,int z){
   if(!ready||x==0&&y==0&&z==0)return;
   dx+=x;dy+=y;wheel+=z;
   if(z!=0)dirty=true;
   if(!motion||dirty)notifyAll();
   motion=true;
  }
  synchronized void click(){if(ready){taps++;dirty=true;notifyAll();}}
  synchronized void button(int bit,boolean down){
   if(!ready)return;
   if(down)held|=bit;else {if((held&bit)!=0&&(reported&bit)==0){if(bit==1)taps++;else rights++;}held&=~bit;}dirty=true;notifyAll();
  }
  synchronized void finish(){done=true;notifyAll();}
  synchronized void reset(){
   if(ready)dropKeys(queue.length()>0?"연결이 끊겨 키 입력을 취소했어요":null);keyId=0;
   result(10);ready=false;dirty=motion=false;dx=dy=0;reported=held=wheel=taps=rights=0;
   centers=0;session=seq=ack=0;client=new SecureRandom().nextLong()|1;
  }
  void report(String s,String label,int tint){
   runOnUiThread(()->{
    if(link!=this)return;
    connection=s;
    battery.status(label,tint);
    if(editing)updateSettingsStatus();
   });
  }
  boolean recovering;
  boolean tryCachedFirst;
  boolean wasConnected;
  void retry(String reason){
   if(wasConnected&&!done){
    String time=new java.text.SimpleDateFormat("MM/dd HH:mm:ss",Locale.KOREA).format(new Date());
    prefs.edit().putString("lastDisconnect",time+" · "+reason).apply();
    wasConnected=false;
    tryCachedFirst=true;
   }
   recovering=true;
   android.util.Log.i("GlideLink",reason);
   report(reason,"재연결 중",0xffffb86b);
  }
  public void run(){
   android.net.wifi.WifiManager.WifiLock lock=null;
   try{
    android.net.wifi.WifiManager wifi=getApplicationContext().getSystemService(android.net.wifi.WifiManager.class);
    int mode=Build.VERSION.SDK_INT>=29?android.net.wifi.WifiManager.WIFI_MODE_FULL_LOW_LATENCY:android.net.wifi.WifiManager.WIFI_MODE_FULL_HIGH_PERF;
    lock=wifi.createWifiLock(mode,"Glide:input");
    lock.acquire();
   }catch(RuntimeException e){android.util.Log.w("GlideLink","Wi-Fi lock unavailable",e);}
   try{runLink();}finally{if(lock!=null&&lock.isHeld())lock.release();}
  }
  void runLink(){
   android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_DISPLAY);
   while(!done){
    try(java.nio.channels.DatagramChannel ch=java.nio.channels.DatagramChannel.open()){
     boolean reverse=ip.isEmpty();
     if(reverse)ch.socket().bind(new InetSocketAddress(41783));
     else ch.connect(new InetSocketAddress(InetAddress.getByName(ip),41782));
     ch.configureBlocking(false);
     Mac mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(key.getBytes("US-ASCII"),"HmacSHA256"));
     Cipher aes=Cipher.getInstance("AES/CBC/NoPadding");
     SecretKeySpec cipherKey=new SecretKeySpec(mac.doFinal("Glide keyboard v1".getBytes("US-ASCII")),"AES");
     ByteBuffer out=ByteBuffer.allocate(96).order(ByteOrder.LITTLE_ENDIAN),in=ByteBuffer.allocate(65).order(ByteOrder.LITTLE_ENDIAN);
     LinkTiming timing=new LinkTiming();long sent=0,last=0,ui=0;
     reset();
     if(!recovering)report(reverse?"PC 요청 대기 중  ·  "+localIp():ip+"   ·   연결 시도 중","연결 중",gray);
     if(reverse){
      long waitingSince=SystemClock.elapsedRealtime();
      String cached=prefs.getString("lastPeer","");
      while(!done){
       // Retry the last authenticated PC even if our phone address changed.
       if(!cached.isEmpty()&&(tryCachedFirst||SystemClock.elapsedRealtime()-waitingSince>=900)){
        tryCachedFirst=false;
        ch.connect(new InetSocketAddress(InetAddress.getByName(cached),41782));
        break;
       }
       if(!recovering&&SystemClock.elapsedRealtime()-waitingSince>4500){
        retry("PC 요청 대기 중 · "+localIp());
       }
       in.clear();SocketAddress src=ch.receive(in);
       if(src==null){SystemClock.sleep(25);continue;}
       if(in.position()!=64||in.get(47)!=3)continue;
       mac.update(in.array(),0,48);
       if(!MessageDigest.isEqual(Arrays.copyOf(mac.doFinal(),16),Arrays.copyOfRange(in.array(),48,64)))continue;
       ch.connect(src);break;
      }
      if(done)return;
     }
     String peer=ch.socket().getInetAddress().getHostAddress();
     long began=SystemClock.elapsedRealtime();
     boolean warned=false;
     while(true){
      long now=SystemClock.elapsedRealtime();
      if(!reverse&&session==0&&!warned&&now-began>4500){
       warned=true;
       report(ip+" 응답 없음 · 새 코드와 방화벽 확인","응답 없음",0xffff977d);
       runOnUiThread(()->{if(link==this&&!ready)setFeedback("PC 응답 없음 · 설정에서 주소와 코드 확인");});
      }
      if(reverse&&session==0&&now-began>1800){
       if(!recovering)retry("PC 응답 대기 중");
       break;
      }
      if(!reverse&&session==0&&now-began>6000){
       recovering=true;
       break;
      }
      if(session!=0&&now-last>=LinkTiming.CUTOFF){
       retry("PC 응답 지연 "+(now-last)+"ms");
       reset();
       timing=new LinkTiming();
       began=now;
       sent=ui=0;
       warned=false;
      }
      synchronized(this){
       if(cmd!=0&&now>deadline)result(8);if(done&&!ready)return;
       if(done)held=0;
       if(batch!=0&&now-firstSend>1500){dropKeys("PC 수신기를 1.2 이상으로 업데이트하세요");throw new java.io.IOException();}
       boolean typing=!done&&ready&&cmd==0&&queue.length()>0&&(batch==0||now>=retry);
       // Cap motion-only traffic. Clicks, scroll and key commands bypass the cap.
       timing.adaptive=smoothing!=0;
       long interval=timing.interval(session==0,now-began,now-last,motion);
       if(done||typing||dirty||now-sent>=interval){
        out.clear();out.putLong(client).putLong(session).putLong(++seq);
        out.putInt((int)dx).putInt((int)dy).putInt(wheel).putInt(taps).putInt(rights).putInt(held | centers<<2 | (done?0:cmd<<8|id<<16));
        // Reserved non-command range. Older receivers ignore commands above 12.
        if(!typing&&cmd==0&&!done&&ready){
         out.put(45,(byte)(0x80|smoothing));out.put(46,(byte)now);
        }
        if(typing)keyFrame(out,aes,cipherKey,now);
        mac.update(out.array(),0,out.position());out.put(mac.doFinal(),0,16);out.flip();
        timing.sent(seq,now,dirty);ch.write(out);reported=held;sent=now;dirty=motion=false;
        if(done)return;
       }
      }
      for(int i=0;i<32;i++){
       in.clear();int count=ch.read(in);if(count==0)break;if(count!=64)continue;
       mac.update(in.array(),0,48);
       if(!MessageDigest.isEqual(Arrays.copyOf(mac.doFinal(),16),Arrays.copyOfRange(in.array(),48,64)))continue;
       long n=in.getLong(16),s=in.getLong(8);
       if(in.getLong(0)!=client||s==0||n<=ack||n>seq)continue;
       long age=timing.age(seq,n,SystemClock.elapsedRealtime());
       if(age>=LinkTiming.CUTOFF)continue;
       if(session==0&&in.get(47)==1){session=s;sent=0;}
       else if(session==s&&in.get(47)==5){confirmKeys(in);}
       else if(session==s&&in.get(47)==2){
        if(!wasConnected){
         wasConnected=true;
         if(reverse&&!peer.equals(prefs.getString("lastPeer","")))
          prefs.edit().putString("lastPeer",peer).apply();
        }
        timing.sample(n-ack,age);
        synchronized(this){ready=true;if(cmd!=0&&(in.get(45)&255)==cmd&&(in.get(46)&255)==id&&(in.get(44)&252)>=8)result((in.get(44)&255)>>2);}
        if(now-ui>=400||ui==0){
         recovering=false;
         report("연결됨   ·   "+peer+"   /   왕복 약 "+age+" ms\n"+timing.summary(),"연결됨",mint);
         ui=now;
        }
       }else continue;
       timing.confirmed(n);ack=n;last=SystemClock.elapsedRealtime()-age;
      }
      synchronized(this){
       if(!dirty&&!done&&sent!=0){
        long elapsed=SystemClock.elapsedRealtime()-sent;
        long untilSend=timing.interval(session==0,now-began,now-last,motion)-elapsed;
        long delay=Math.min(elapsed<20?4:16,untilSend);
        if(delay>0)wait(delay);
       }
      }
     }
    }catch(Exception e){
     if(done)return;
     if(e instanceof java.io.IOException)tryCachedFirst=true;
     reset();
     retry("연결 재시도 중 · "+e.getClass().getSimpleName());
     SystemClock.sleep(180);
    }
   }
  }
 }
}























