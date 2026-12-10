package com.olgun.cepguvenlik;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.util.Log;
import android.view.OrientationEventListener;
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
 private PowerManager.WakeLock wake;
 private OrientationEventListener orientation;
 private int rotation=Surface.ROTATION_0;
 private boolean stopping=false, destroyed=false;
 public static volatile int countdownSeconds=0;
 private long countdownDeadline;
 private String selectedMode;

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
    .setContentTitle("Cep Guvenlik • Kamera izleme açık").setContentText(message+(DriveBackup.enabled(this)?" • Drive yedekleme açık":""))
    .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true)
    .setVisibility(Notification.VISIBILITY_PUBLIC)
    .addAction(new Notification.Action.Builder(null,"Durdur",stop).build()).build();
 }
 private void report(String s) {
  status=s;
  if(running && !destroyed)try{getSystemService(NotificationManager.class).notify(41,notice(s));}catch(RuntimeException ex){Log.e("CepGuvenlik","Notification update failed",ex);main.post(()->fail("İzleme bildirimi güncellenemedi"));}
 }
 private final Runnable countdown=new Runnable(){public void run(){
  if(!running||stopping||destroyed)return;
  long remaining=countdownDeadline-SystemClock.elapsedRealtime();
  if(remaining>0){
   countdownSeconds=(int)((remaining+999)/1000);
   report("İzleme başlayacak: "+countdownSeconds+" sn");
   main.postDelayed(this,Math.max(1,remaining-(countdownSeconds-1L)*1000));
   return;
  }
  countdownSeconds=0;
  CrashDiagnostics.stage("CameraX hazırlanıyor");
  report("Kameralar hazırlanıyor");
  try {
   ListenableFuture<ProcessCameraProvider> future=ProcessCameraProvider.getInstance(MotionService.this);
   future.addListener(()->{
    if(stopping||destroyed)return;
    try{provider=future.get();configure(selectedMode);}
    catch(Exception | AssertionError e){Log.e("CepGuvenlik","Camera initialization failed",e);fail("Kamera açılamadı: "+e.getClass().getSimpleName());}
   },ContextCompat.getMainExecutor(MotionService.this));
  }catch(Exception | AssertionError e){Log.e("CepGuvenlik","Camera provider failed",e);fail("Kamera açılamadı");}
 }};
 private final Runnable guard=new Runnable() {public void run(){
  if(!running || stopping) return;
  if(!visibleNotification(MotionService.this) || ContextCompat.checkSelfPermission(MotionService.this,android.Manifest.permission.CAMERA)!=android.content.pm.PackageManager.PERMISSION_GRANTED){requestStop();return;}
  main.postDelayed(this,1000);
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
  String mode=intent.getStringExtra("mode");
  if(mode==null)mode="front";
  selectedMode=mode;
  try {
   wake=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"CepGuvenlik:active-monitor");
   wake.acquire();
   orientation=new OrientationEventListener(this) {public void onOrientationChanged(int degrees){
    if(degrees==ORIENTATION_UNKNOWN)return;
    int next=degrees>=315||degrees<45?Surface.ROTATION_0:degrees<135?Surface.ROTATION_270:degrees<225?Surface.ROTATION_180:Surface.ROTATION_90;
    if(next!=rotation&&!stopping&&!destroyed){rotation=next;for(Feed f:feeds)try{f.video.setTargetRotation(next);}catch(RuntimeException ex){Log.w("CepGuvenlik","Camera rotation update failed",ex);}}
   }};
   if(orientation.canDetectOrientation())orientation.enable();
   countdownDeadline=SystemClock.elapsedRealtime()+5000;
   main.post(countdown);
   main.postDelayed(guard,1000);
  }catch(Exception e){fail("İzleme başlatılamadı");}
  return START_NOT_STICKY;
 }
 private void fail(String msg){requestStop();status=msg;}
 private void configure(String mode) throws Exception {
  provider.unbindAll();
  if("both".equals(mode)){
   if(Build.VERSION.SDK_INT>=30){
    for(List<CameraInfo> group:provider.getAvailableConcurrentCameraInfos()){
     CameraInfo front=null,back=null;
     for(CameraInfo i:group){if(i.getLensFacing()==CameraSelector.LENS_FACING_FRONT)front=i;else if(i.getLensFacing()==CameraSelector.LENS_FACING_BACK)back=i;}
     if(front==null||back==null)continue;
     Feed a=new Feed(true),b=new Feed(false);
     try{
      List<ConcurrentCamera.SingleCameraConfig> cfg=Arrays.asList(
        new ConcurrentCamera.SingleCameraConfig(front.getCameraSelector(),a.group(),this),
        new ConcurrentCamera.SingleCameraConfig(back.getCameraSelector(),b.group(),this));
      provider.bindToLifecycle(cfg);
      feeds.add(a);feeds.add(b);
      report("Ön ve arka kamera izleniyor");return;
     }catch(Exception e){provider.unbindAll();a.release();b.release();}
    }
   }
   // Explicitly report fallback; never suggest unsupported cameras are being monitored.
   single(false,"Çift kamera desteklenmiyor • yalnızca arka kamera");
  }else single("front".equals(mode),null);
 }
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
  final MotionDetector detector=new MotionDetector();
  Recording recording;
  Uri output;
  ParcelFileDescriptor descriptor;
  long lastSample=0,retryAfter=0,firstFrameAt=-1;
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
  UseCaseGroup group(){return new UseCaseGroup.Builder().addUseCase(analysis).addUseCase(video).build();}
  void analyze(ImageProxy img){
   try{
    long now=SystemClock.elapsedRealtime();
    if(now-lastSample<180)return;
    lastSample=now;
    ImageProxy.PlaneProxy p=img.getPlanes()[0];
    ByteBuffer buf=p.getBuffer();
    int w=img.getWidth(),h=img.getHeight(),stride=p.getRowStride(),pixel=p.getPixelStride();
    int[] data=new int[32*24];
    for(int y=0;y<24;y++)for(int x=0;x<32;x++){
     int idx=(y*h/24)*stride+(x*w/32)*pixel;
     data[y*32+x]=idx<buf.limit()?buf.get(idx)&255:0;
    }
    // Let exposure settle and establish a fresh baseline; never record startup changes.
    if(firstFrameAt<0)firstFrameAt=now;
    boolean warming=now-firstFrameAt<1200;
    if(warming)detector.baseline(data);
    int evidence=warming?0:detector.update(data);
    if(MainActivity.uiVisible){
     int[] colors=new int[160*120];
     for(int y=0;y<120;y++)for(int x=0;x<160;x++){
      int idx=(y*h/120)*stride+(x*w/160)*pixel;
      int v=idx<buf.limit()?buf.get(idx)&255:0;
      colors[y*160+x]=0xff000000|(v<<16)|(v<<8)|v;
     }
     Bitmap raw=Bitmap.createBitmap(colors,160,120,Bitmap.Config.ARGB_8888);
     android.graphics.Matrix m=new android.graphics.Matrix();m.postRotate(img.getImageInfo().getRotationDegrees());
     Bitmap preview=Bitmap.createBitmap(raw,0,0,raw.getWidth(),raw.getHeight(),m,true);
     if(front)frontFrame=preview;else backFrame=preview;
    }
    main.post(()->sample(evidence,now));
   }catch(Exception ex){Log.w("CepGuvenlik","Frame analysis failed",ex);}finally{img.close();}
  }
  void sample(int evidence,long now){
   if(stopping||destroyed||!feeds.contains(this))return;
   int action=motionWindow.sample(evidence,now,recording!=null,finalizing);
   try{if(action==MotionWindow.START && now>=retryAfter)begin();
   else if(action==MotionWindow.STOP)end();}catch(RuntimeException | AssertionError ex){Log.e("CepGuvenlik","Recording state failed",ex);fail("Kamera kayıt hatası");}
  }
  void begin(){
   CrashDiagnostics.stage("MP4 kaydı başlatılıyor");
   try{
    String date=new SimpleDateFormat("dd, MM, yyyy HH-mm",Locale.ROOT).format(new Date());
    String name="Cam Kayıt-"+date+".mp4";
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
   cleanup(valid,saved);
   revision++;
   retryAfter=SystemClock.elapsedRealtime()+(valid?0:3000);
   if(stopping){completeStopIfReady();}else report(valid?currentStatus():"Kayıt hatası: "+error+" • "+currentStatus());
  }
  void cleanup(boolean keep,Uri uri){
   try{if(descriptor!=null)descriptor.close();}catch(Exception ignored){}
   descriptor=null;recording=null;finalizing=false;output=null;
   if(uri!=null){
    try{if(keep){ContentValues v=new ContentValues();v.put(MediaStore.MediaColumns.IS_PENDING,0);if(getContentResolver().update(uri,v,null,null)>0)try{DriveBackup.queue(MotionService.this,uri);}catch(RuntimeException ex){Log.w("CepGuvenlik","Drive backup queue failed",ex);}}
     else getContentResolver().delete(uri,null,null);
    }catch(Exception e){status="Dosya işlemi başarısız";}
   }
  }
  void release(){try{analysis.clearAnalyzer();}catch(RuntimeException ex){Log.w("CepGuvenlik","Analyzer release failed",ex);}finally{worker.shutdown();}}
 }
 private void requestStop(){
  CrashDiagnostics.stage("Kamera servisi durduruluyor");
  if(stopping)return;
  stopping=true;countdownSeconds=0;main.removeCallbacks(countdown);main.removeCallbacks(guard);
  for(Feed f:feeds)f.end();
  completeStopIfReady();
 }
 private void completeStopIfReady(){
  for(Feed f:feeds)if(f.recording!=null||f.finalizing)return;
  if(provider!=null)try{provider.unbindAll();}catch(RuntimeException ex){Log.w("CepGuvenlik","Camera release failed",ex);}
  for(Feed f:feeds)f.release();feeds.clear();
  running=false;frontFrame=null;backFrame=null;status="İzleme kapalı";
  if(orientation!=null)orientation.disable();
  if(wake!=null&&wake.isHeld())wake.release();
  stopForeground(STOP_FOREGROUND_REMOVE);
  if(!destroyed)stopSelf();
 }
 @Override public void onDestroy(){
  destroyed=true;countdownSeconds=0;main.removeCallbacks(countdown);main.removeCallbacks(guard);
  if(orientation!=null)orientation.disable();
  if(wake!=null&&wake.isHeld())wake.release();
  for(Feed f:feeds){try{f.end();}catch(Exception ignored){}f.release();}
  if(provider!=null)try{provider.unbindAll();}catch(RuntimeException ex){Log.w("CepGuvenlik","Camera release failed",ex);}
  running=false;frontFrame=null;backFrame=null;
  super.onDestroy();
 }
}
