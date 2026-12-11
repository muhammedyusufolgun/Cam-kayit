package com.olgun.cepguvenlik;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.hardware.Sensor;
import android.hardware.SensorManager;
import android.hardware.TriggerEvent;
import android.hardware.TriggerEventListener;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.util.Log;
import android.view.WindowManager;
import android.view.Surface;
import androidx.camera.core.*;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.video.*;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.LifecycleService;
import com.google.common.util.concurrent.ListenableFuture;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;

public class MotionService extends LifecycleService {
 public static final String CHANNEL="camera_monitor";
 public static final String STOP="com.olgun.cepguvenlik.STOP";
 public static final String PATH="Download/Cep Guvenlik/";
 public static volatile boolean running=false;
 public static volatile String status="İzleme kapalı";
 public static volatile Bitmap frontFrame, backFrame;
 public static volatile long revision=0;
 private final Handler main=new Handler(Looper.getMainLooper());
 private final ArrayList<Feed> feeds=new ArrayList<>();
 private ProcessCameraProvider provider;
 private boolean screenPaused=false, releasingForStandby=false, cameraOpening=false, receiverRegistered=false;
 private boolean journalActive=false;
 private SensorManager sensorManager;
 private Sensor standbySensor;
 private boolean sensorArmed=false;
 private final TriggerEventListener standbyTrigger=new TriggerEventListener(){
  @Override public void onTrigger(TriggerEvent event){
   main.post(()->{
    if(!sensorArmed)return;
    sensorArmed=false;
    if(!running||stopping||destroyed||!screenPaused||!visibleNotification(MotionService.this))return;
    journal("Beklemede fiziksel hareket algılandı","Önemli hareket sensörü • kamera kapalı");
    report("Pil tasarrufu • Hareket olayı kaydedildi, kamera kapalı");
   });
  }
 };
 private boolean armStandbySensor(){
  if(sensorArmed)return true;
  try{
   sensorManager=getSystemService(SensorManager.class);
   standbySensor=sensorManager==null?null:sensorManager.getDefaultSensor(Sensor.TYPE_SIGNIFICANT_MOTION,true);
   sensorArmed=standbySensor!=null&&sensorManager.requestTriggerSensor(standbyTrigger,standbySensor);
  }catch(RuntimeException ex){sensorArmed=false;Log.w("CepGuvenlik","Low power sensor unavailable",ex);}
  return sensorArmed;
 }
 private void disarmStandbySensor(){
  if(sensorArmed&&sensorManager!=null&&standbySensor!=null)try{sensorManager.cancelTriggerSensor(standbyTrigger,standbySensor);}catch(RuntimeException ignored){}
  sensorArmed=false;
 }
 private long screenOnSince=-1;
 private void journal(String event,String detail){if(journalActive)SecurityJournal.add(this,event,detail);}
 private void closeScreenInterval(){
  if(screenOnSince>=0){journal("Ekran açık kalma süresi",SecurityJournal.duration(SystemClock.elapsedRealtime()-screenOnSince));screenOnSince=-1;}
 }
 private void closeJournal(){
  if(!journalActive)return;
  closeScreenInterval();journal("İzleme sona erdi","");journalActive=false;
 }
 private final BroadcastReceiver screenEvents=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){
  if(!running||stopping||destroyed)return;
  if(Intent.ACTION_SCREEN_OFF.equals(i.getAction())){
   if(!screenPaused){journal("Ekran kapandı","");closeScreenInterval();}
   enterStandby();
  }else if(Intent.ACTION_SCREEN_ON.equals(i.getAction())){
   if(screenPaused){screenOnSince=SystemClock.elapsedRealtime();journal("Ekran açıldı","");}
   leaveStandby();
  }else if(Intent.ACTION_USER_PRESENT.equals(i.getAction()))journal("Kilit ekranı geçildi","Sistem bildirimi");

 }};
 private int rotation=Surface.ROTATION_0;
 private boolean stopping=false, destroyed=false;
 public static volatile int countdownSeconds=0;
 private long countdownDeadline;


 public static void channel(Context c) {
  NotificationManager nm=c.getSystemService(NotificationManager.class);
  if(nm!=null)nm.createNotificationChannel(new NotificationChannel(CHANNEL,"Kamera izleme",NotificationManager.IMPORTANCE_LOW));
 }
 public static boolean visibleNotification(Context c) {
  channel(c);
  NotificationManager nm=c.getSystemService(NotificationManager.class);
  if(nm==null||!nm.areNotificationsEnabled())return false;
  NotificationChannel ch=nm.getNotificationChannel(CHANNEL);
  return ch!=null&&ch.getImportance()!=NotificationManager.IMPORTANCE_NONE;
 }
 private Notification notice(String message) {
  PendingIntent open=PendingIntent.getActivity(this,1,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
  PendingIntent stop=PendingIntent.getService(this,2,new Intent(this,MotionService.class).setAction(STOP),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
  return new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.ic_menu_camera)
    .setContentTitle("Cep Guvenlik • Kamera ve olay günlüğü açık").setContentText(message)
    .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true)
    .setVisibility(Notification.VISIBILITY_PUBLIC)
    .addAction(new Notification.Action.Builder(null,"Durdur",stop).build()).build();
 }
 private void report(String s) {
  status=s;
  if(running && !destroyed)try{getSystemService(NotificationManager.class).notify(41,notice(s));}catch(RuntimeException ex){Log.e("CepGuvenlik","Notification update failed",ex);main.post(()->fail("İzleme bildirimi güncellenemedi"));}
 }
 private final Runnable countdown=new Runnable(){public void run(){
  if(!running||stopping||destroyed||screenPaused)return;
  long remaining=countdownDeadline-SystemClock.elapsedRealtime();
  if(remaining>0){
   countdownSeconds=(int)((remaining+999)/1000);
   report("İzleme başlayacak: "+countdownSeconds+" sn");
   main.postDelayed(this,Math.max(1,remaining-(countdownSeconds-1L)*1000));
   return;
  }
  countdownSeconds=0;
  openCamera();
 }};
 private boolean interactive(){
  PowerManager p=getSystemService(PowerManager.class);return p!=null&&p.isInteractive();
 }
 private void openCamera(){
  if(!running||stopping||destroyed||screenPaused||releasingForStandby||cameraOpening||!feeds.isEmpty())return;
  if(!interactive()){enterStandby();return;}
  if(!visibleNotification(this)||ContextCompat.checkSelfPermission(this,android.Manifest.permission.CAMERA)!=android.content.pm.PackageManager.PERMISSION_GRANTED){requestStop();return;}
  CrashDiagnostics.stage("CameraX hazırlanıyor");
  cameraOpening=true;report("Ön kamera hazırlanıyor");
  try{
   ListenableFuture<ProcessCameraProvider> future=ProcessCameraProvider.getInstance(this);
   future.addListener(()->{
    cameraOpening=false;
    if(stopping||destroyed||!running||screenPaused||releasingForStandby)return;
    if(!interactive()){enterStandby();return;}
    try{provider=future.get();provider.unbindAll();single(true,null);}
    catch(Exception | AssertionError ex){Log.e("CepGuvenlik","Camera initialization failed",ex);fail("Kamera açılamadı: "+ex.getClass().getSimpleName());}
   },ContextCompat.getMainExecutor(this));
  }catch(Exception | AssertionError ex){cameraOpening=false;Log.e("CepGuvenlik","Camera provider failed",ex);fail("Kamera açılamadı");}
 }
 private void enterStandby(){
  if(!running||stopping||destroyed)return;
  screenPaused=true;main.removeCallbacks(countdown);countdownSeconds=0;
  report(armStandbySensor()?"Pil tasarrufu • Hareket sensörü açık, kamera kapalı":"Pil tasarrufu • Kamera kapalı, sensör kullanılamıyor");
  releasingForStandby=true;
  for(Feed f:feeds)f.end();
  completeStandbyIfReady();
 }
 private void completeStandbyIfReady(){
  if(!releasingForStandby||stopping||destroyed)return;
  for(Feed f:feeds)if(f.recording!=null||f.finalizing)return;
  if(provider!=null)try{provider.unbindAll();}catch(RuntimeException ex){Log.w("CepGuvenlik","Standby camera release failed",ex);fail("Kamera kapatılamadı");return;}
  for(Feed f:feeds)f.release();feeds.clear();frontFrame=null;backFrame=null;
  releasingForStandby=false;
  if(!screenPaused)openCamera();
 }
 private void leaveStandby(){
  if(!running||stopping||destroyed||!screenPaused)return;
  if(!interactive())return;
  disarmStandbySensor();
  screenPaused=false;
  if(releasingForStandby){report("Ön kamera yeniden hazırlanıyor");return;}
  if(SystemClock.elapsedRealtime()<countdownDeadline)main.post(countdown);
  else openCamera();
 }
 private void unregisterScreenEvents(){
  disarmStandbySensor();
  if(receiverRegistered){receiverRegistered=false;try{unregisterReceiver(screenEvents);}catch(IllegalArgumentException ignored){}}
 }
 private final Runnable guard=new Runnable() {public void run(){
  if(!running || stopping) return;
  if(!visibleNotification(MotionService.this) || ContextCompat.checkSelfPermission(MotionService.this,android.Manifest.permission.CAMERA)!=android.content.pm.PackageManager.PERMISSION_GRANTED){requestStop();return;}
  main.postDelayed(this,screenPaused?15000:5000);
 }};
 @Override public int onStartCommand(Intent intent,int flags,int startId) {
  super.onStartCommand(intent,flags,startId);
  CrashDiagnostics.stage("Kamera servisi komutu");
  if(intent==null || STOP.equals(intent.getAction())){requestStop();return START_NOT_STICKY;}
  if(running)return START_NOT_STICKY;
  if(!visibleNotification(this)){stopSelf();return START_NOT_STICKY;}
  try {
   if(Build.VERSION.SDK_INT>=30) startForeground(41,notice("İzleme başlayacak: 5 sn"),ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA);
   else startForeground(41,notice("İzleme başlayacak: 5 sn"));
  } catch(Exception e){Log.e("CepGuvenlik","Foreground service start failed",e);status="Kamera izleme başlatılamadı";stopSelf();return START_NOT_STICKY;}
  running=true; stopping=false; countdownSeconds=5; status="İzleme başlayacak: 5 sn";
  screenPaused=false;releasingForStandby=false;cameraOpening=false;
  journalActive=true;screenOnSince=interactive()?SystemClock.elapsedRealtime():-1;
  journal("İzleme başlatıldı",interactive()?"Ekran açık":"Ekran kapalı");
  try {
   IntentFilter filter=new IntentFilter();filter.addAction(Intent.ACTION_SCREEN_OFF);filter.addAction(Intent.ACTION_SCREEN_ON);filter.addAction(Intent.ACTION_USER_PRESENT);
   if(Build.VERSION.SDK_INT>=33)registerReceiver(screenEvents,filter,Context.RECEIVER_NOT_EXPORTED);
   else registerReceiver(screenEvents,filter);
   receiverRegistered=true;
   countdownDeadline=SystemClock.elapsedRealtime()+5000;
   if(interactive())main.post(countdown);else enterStandby();
   main.postDelayed(guard,5000);
  }catch(Exception e){fail("İzleme başlatılamadı");}
  return START_NOT_STICKY;
 }
 private void fail(String msg){requestStop();status=msg;}
 private void single(boolean front,String message)throws Exception{
  CrashDiagnostics.stage("Kamera analiz ve video akışları bağlanıyor");
  CameraSelector sel=front?CameraSelector.DEFAULT_FRONT_CAMERA:CameraSelector.DEFAULT_BACK_CAMERA;
  if(!provider.hasCamera(sel))throw new IllegalStateException("Kamera yok");
  Feed f=new Feed(front);
  try {provider.bindToLifecycle(this,sel,f.analysis,f.video);feeds.add(f);}
  catch(Exception e){f.release();throw e;}
  CrashDiagnostics.stage("Kamera hareket analizi");
  report(message!=null?message:(front?"Ön kamera izleniyor":"Arka kamera izleniyor"));
 }
 private String currentStatus(){
  StringBuilder b=new StringBuilder();
  for(Feed f:feeds){if(b.length()>0)b.append(" • ");b.append(f.front?"ÖnCam":"ArkaCam").append(f.recording!=null?" kayıt":" izleme");}
  return b.toString();
 }
 private final class Feed {
  final boolean front;
  final ImageAnalysis analysis;
  final VideoCapture<Recorder> video;
  final ExecutorService worker=Executors.newSingleThreadExecutor();
  final MotionDetector detector=new MotionDetector(ArchiveGuard.sensitivity(MotionService.this));
  Recording recording;
  Uri output;
  String clipName;
  ParcelFileDescriptor descriptor;
  long lastSample=0,retryAfter=0,firstFrameAt=-1;
  final int[] sampleData=new int[32*24];
  volatile boolean fastSampling=false;
  volatile boolean released=false;
  final MotionWindow motionWindow=new MotionWindow();
  boolean finalizing=false;
  Feed(boolean front){
   this.front=front;
   analysis=new ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
     .setTargetResolution(new android.util.Size(320,240)).build();
   Recorder recorder=new Recorder.Builder().setQualitySelector(QualitySelector.from(Quality.SD,FallbackStrategy.lowerQualityOrHigherThan(Quality.SD))).build();
   video=VideoCapture.withOutput(recorder);
   video.setTargetRotation(rotation);
   analysis.setAnalyzer(worker,this::analyze);
  }
  void analyze(ImageProxy img){
   try{
    long now=SystemClock.elapsedRealtime();
    if(released||now-lastSample<(fastSampling?180:400))return;
    lastSample=now;
    ImageProxy.PlaneProxy p=img.getPlanes()[0];
    ByteBuffer buf=p.getBuffer();
    int w=img.getWidth(),h=img.getHeight(),stride=p.getRowStride(),pixel=p.getPixelStride();
    int[] data=sampleData;
    for(int y=0;y<24;y++)for(int x=0;x<32;x++){
     int idx=(y*h/24)*stride+(x*w/32)*pixel;
     data[y*32+x]=idx<buf.limit()?buf.get(idx)&255:0;
    }
    // Let exposure settle and establish a fresh baseline; never record startup changes.
    if(firstFrameAt<0)firstFrameAt=now;
    boolean warming=now-firstFrameAt<1200;
    if(warming)detector.baseline(data);
    int evidence=warming?0:detector.update(data);
    // No preview is displayed; avoid bitmap allocation and rotation on every sample.
    if(evidence>0)fastSampling=true;
    main.post(()->sample(evidence,now));
   }catch(Exception ex){Log.w("CepGuvenlik","Frame analysis failed",ex);}finally{img.close();}
  }
  void sample(int evidence,long now){
   if(stopping||destroyed||screenPaused||releasingForStandby||!feeds.contains(this))return;
   fastSampling=evidence>0||recording!=null;
   int action=motionWindow.sample(evidence,now,recording!=null,finalizing);
   try{if(action==MotionWindow.START && now>=retryAfter)begin();
   else if(action==MotionWindow.STOP)end();}catch(RuntimeException | AssertionError ex){Log.e("CepGuvenlik","Recording state failed",ex);fail("Kamera kayıt hatası");}
  }
  void begin(){
   CrashDiagnostics.stage("MP4 kaydı başlatılıyor");
   try{
    WindowManager wm=getSystemService(WindowManager.class);
    if(wm!=null){rotation=wm.getDefaultDisplay().getRotation();video.setTargetRotation(rotation);}
    fastSampling=true;
    String date=new SimpleDateFormat("dd, MM, yyyy HH-mm",Locale.ROOT).format(new Date());
    String name="Cam Kayıt-"+date+".mp4";
    clipName=name;
    ContentValues v=new ContentValues();
    // Shared storage sanitizes colons on many devices; keep a portable disk name.
    v.put(MediaStore.MediaColumns.DISPLAY_NAME,name.replace(':','-'));v.put(MediaStore.MediaColumns.MIME_TYPE,"video/mp4");
    v.put(MediaStore.MediaColumns.RELATIVE_PATH,PATH);v.put(MediaStore.MediaColumns.IS_PENDING,1);
    output=getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,v);
    if(output==null)throw new IllegalStateException("Dosya oluşturulamadı");
    descriptor=getContentResolver().openFileDescriptor(output,"rw");
    if(descriptor==null)throw new IllegalStateException("Dosya açılamadı");
    FileDescriptorOutputOptions opts=new FileDescriptorOutputOptions.Builder(descriptor).build();
    final Uri saved=output;
    recording=video.getOutput().prepareRecording(MotionService.this,opts)
      .start(ContextCompat.getMainExecutor(MotionService.this),event->{
       if(event instanceof VideoRecordEvent.Start){journal("Ön kamera kaydı başladı",name);}
       if(event instanceof VideoRecordEvent.Finalize){try{finish(saved,(VideoRecordEvent.Finalize)event);}catch(RuntimeException | AssertionError ex){Log.e("CepGuvenlik","Recording finalization failed",ex);fail("Kayıt tamamlanamadı");}}
      });
    CrashDiagnostics.stage("MP4 kaydı devam ediyor");
    report(currentStatus());
   }catch(Exception | AssertionError e){Log.e("CepGuvenlik","Recording start failed",e);cleanup(false,output);retryAfter=SystemClock.elapsedRealtime()+5000;report("Kayıt başlatılamadı • "+(front?"ÖnCam":"ArkaCam"));}
  }
  void end(){if(recording!=null&&!finalizing){finalizing=true;try{recording.stop();}catch(RuntimeException | AssertionError ex){Log.e("CepGuvenlik","Recording stop failed",ex);cleanup(false,output);revision++;}}}
  void finish(Uri saved,VideoRecordEvent.Finalize event){
   CrashDiagnostics.stage("MP4 kaydı tamamlanıyor");
   int error=event.getError();
   boolean valid=event.getRecordingStats().getRecordedDurationNanos()>0 && (!event.hasError()||error==VideoRecordEvent.Finalize.ERROR_SOURCE_INACTIVE||error==VideoRecordEvent.Finalize.ERROR_INSUFFICIENT_STORAGE);
   String finishedName=clipName;
   if(saved!=null&&valid)try(android.database.Cursor row=getContentResolver().query(saved,new String[]{MediaStore.MediaColumns.DISPLAY_NAME},null,null,null)){
    if(row!=null&&row.moveToFirst())finishedName=row.getString(0);
   }catch(Exception ignored){}
   cleanup(valid,saved);
   journal(valid?"Ön kamera kaydı tamamlandı":"Ön kamera kayıt hatası",valid?finishedName+" • "+SecurityJournal.duration(event.getRecordingStats().getRecordedDurationNanos()/1000000):"Kod "+error);
   revision++;
   retryAfter=SystemClock.elapsedRealtime()+(valid?0:3000);
   fastSampling=false;
   if(stopping){completeStopIfReady();}else if(releasingForStandby){completeStandbyIfReady();}else report(valid?currentStatus():"Kayıt hatası: "+error+" • "+currentStatus());
  }
  void cleanup(boolean keep,Uri uri){
   try{if(descriptor!=null)descriptor.close();}catch(Exception ignored){}
   descriptor=null;recording=null;finalizing=false;output=null;
   if(uri!=null){
    try{if(keep){ContentValues v=new ContentValues();v.put(MediaStore.MediaColumns.IS_PENDING,0);getContentResolver().update(uri,v,null,null);}
     else getContentResolver().delete(uri,null,null);
    }catch(Exception e){status="Dosya işlemi başarısız";}
   }
  }
  void release(){released=true;try{analysis.clearAnalyzer();}catch(RuntimeException ex){Log.w("CepGuvenlik","Analyzer release failed",ex);}finally{worker.shutdown();}}
 }
 private void requestStop(){
  CrashDiagnostics.stage("Kamera servisi durduruluyor");
  if(stopping)return;
  stopping=true;countdownSeconds=0;main.removeCallbacks(countdown);main.removeCallbacks(guard);unregisterScreenEvents();
  for(Feed f:feeds)f.end();
  completeStopIfReady();
 }
 private void completeStopIfReady(){
  for(Feed f:feeds)if(f.recording!=null||f.finalizing)return;
  if(provider!=null)try{provider.unbindAll();}catch(RuntimeException ex){Log.w("CepGuvenlik","Camera release failed",ex);}
  for(Feed f:feeds)f.release();feeds.clear();
  closeJournal();
  running=false;frontFrame=null;backFrame=null;status="İzleme kapalı";
  unregisterScreenEvents();
  stopForeground(STOP_FOREGROUND_REMOVE);
  if(!destroyed)stopSelf();
 }
 @Override public void onDestroy(){
  destroyed=true;countdownSeconds=0;main.removeCallbacks(countdown);main.removeCallbacks(guard);
  unregisterScreenEvents();
  for(Feed f:feeds){try{f.end();}catch(Exception ignored){}f.release();}
  if(provider!=null)try{provider.unbindAll();}catch(RuntimeException ex){Log.w("CepGuvenlik","Camera release failed",ex);}
  closeJournal();
  running=false;frontFrame=null;backFrame=null;
  super.onDestroy();
 }
}
