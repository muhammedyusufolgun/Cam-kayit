package com.olgun.cepguvenlik;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.media.MediaMetadataRetriever;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import android.os.*;
import android.provider.MediaStore;
import android.util.Size;
import android.util.Log;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;

public class MainActivity extends Activity {
 public static volatile boolean uiVisible;
 private final Handler handler=new Handler(Looper.getMainLooper());
 private LinearLayout records;
 private TextView status;
 private Button toggle,unlockArchive;
 private boolean archiveUnlocked=false,authPending=false;
 private CancellationSignal archiveAuth;
 private AlertDialog protectedDialog;
 private String reportExport;
 private LinearLayout archiveHeader;
 private boolean headerPressed=false;
 private final Runnable archiveHold=()->{
  if(!headerPressed||this.closed||isFinishing())return;
  headerPressed=false;
  archiveHeader.setPressed(false);
  pulseArchiveHeader(archiveHeader);
  confirmDeleteAll();
 };
 private boolean deleting=false;
 private Uri exportUri;
 private String listKey="";
 private long observed=-1;
 private final ExecutorService listWorker=Executors.newSingleThreadExecutor();
 private final ExecutorService durationWorker=Executors.newSingleThreadExecutor();
 private final Map<Uri,String> durations=new HashMap<>();
 private final android.util.LruCache<Uri,Bitmap> thumbnails=new android.util.LruCache<>(256);
 private boolean loadingList=false,refreshPending=false,closed=false;
 private int listGeneration=0;
 private final int BLUE=0xff90caf9, RED=0xffe53935;
 private final Runnable poll=new Runnable(){public void run(){
  if(closed)return;
  updateStatus();if(observed!=MotionService.revision){observed=MotionService.revision;refresh();}
  handler.postDelayed(this,MotionService.countdownSeconds>0?500:1500);
 }};
 private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
 private TextView label(String text,int size,int color,boolean bold){
  TextView t=new TextView(this);t.setText(text);t.setTextSize(size);t.setTextColor(color);
  if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;
 }
 private GradientDrawable shape(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
 private LinearLayout vertical(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
 private Button button(String text,int color){Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setTextColor(color==RED?Color.WHITE:Color.BLACK);b.setBackground(shape(color,12));return b;}
 @Override public void onCreate(Bundle state){
  super.onCreate(state);
  CrashDiagnostics.stage("Ana ekran açılıyor");
  getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
  getWindow().setStatusBarColor(Color.WHITE);getWindow().setNavigationBarColor(Color.WHITE);
  getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
  LinearLayout screen=vertical();screen.setBackgroundColor(Color.WHITE);
  if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
  else getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR|View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
  screen.setOnApplyWindowInsetsListener((v,insets)->{
   int left,top,right,bottom;
   if(Build.VERSION.SDK_INT>=30){
    android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
    left=bars.left;top=bars.top;right=bars.right;bottom=bars.bottom;
   }else{left=insets.getSystemWindowInsetLeft();top=insets.getSystemWindowInsetTop();right=insets.getSystemWindowInsetRight();bottom=insets.getSystemWindowInsetBottom();}
   v.setPadding(left,top,right,bottom+dp(40));return insets;
  });
  archiveHeader=vertical();archiveHeader.setGravity(Gravity.CENTER);archiveHeader.setBackgroundColor(Color.BLACK);
  TextView header=label("Cep Güvenlik Kaydı",20,Color.WHITE,true);header.setGravity(Gravity.CENTER);
  archiveHeader.addView(header,new LinearLayout.LayoutParams(-1,dp(29)));
  TextView management=label("Kayıt yönetimi",11,0xffdddddd,false);management.setGravity(Gravity.CENTER);
  archiveHeader.addView(management,new LinearLayout.LayoutParams(-1,dp(19)));
  archiveHeader.setContentDescription("Cep Güvenlik Kaydı. Tüm kayıtları yönetmek için üç saniye basılı tutun.");
  archiveHeader.setFocusable(true);
  archiveHeader.setOnTouchListener((v,event)->{
   switch(event.getActionMasked()){
    case MotionEvent.ACTION_DOWN:
     headerPressed=true;v.setPressed(true);handler.removeCallbacks(archiveHold);handler.postDelayed(archiveHold,3000);return true;
    case MotionEvent.ACTION_MOVE:
     if(event.getX()<0||event.getY()<0||event.getX()>v.getWidth()||event.getY()>v.getHeight())cancelArchiveHold();
     return true;
    case MotionEvent.ACTION_UP:
    case MotionEvent.ACTION_CANCEL:
    case MotionEvent.ACTION_POINTER_DOWN:
     cancelArchiveHold();return true;
    default:return true;
   }
  });
  archiveHeader.setAccessibilityDelegate(new View.AccessibilityDelegate(){
   @Override public void onInitializeAccessibilityNodeInfo(View host,android.view.accessibility.AccessibilityNodeInfo info){
    super.onInitializeAccessibilityNodeInfo(host,info);
    info.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_LONG_CLICK,"Tüm kayıtları yönet"));
   }
   @Override public boolean performAccessibilityAction(View host,int action,Bundle args){
    if(action==android.view.accessibility.AccessibilityNodeInfo.ACTION_LONG_CLICK){pulseArchiveHeader(host);confirmDeleteAll();return true;}
    return super.performAccessibilityAction(host,action,args);
   }
  });
  screen.addView(archiveHeader,new LinearLayout.LayoutParams(-1,dp(54)));
  ScrollView scroll=new ScrollView(this);scroll.setFillViewport(false);scroll.setBackgroundColor(Color.WHITE);
  LinearLayout root=vertical();scroll.addView(root);
  screen.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
  Space space=new Space(this);root.addView(space,new LinearLayout.LayoutParams(1,dp(20)));
  unlockArchive=button("Kayıtların kilidini aç",0xffe2e8f0);root.addView(unlockArchive,new LinearLayout.LayoutParams(-1,dp(42)));
  unlockArchive.setOnClickListener(v->requireArchive(()->{}));
  records=vertical();records.setPadding(dp(5),0,dp(5),0);root.addView(records);
  updateArchiveVisibility();
  status=label("Ön kamera • İzleme kapalı",14,0xff334155,true);status.setGravity(Gravity.CENTER);root.addView(status,new LinearLayout.LayoutParams(-1,-2));
  toggle=button("İzlemeyi başlat",BLUE);
  LinearLayout.LayoutParams ctl=new LinearLayout.LayoutParams(-1,dp(46));ctl.setMargins(dp(12),dp(4),dp(12),dp(8));root.addView(toggle,ctl);
  toggle.setOnClickListener(v->{if(MotionService.running){startService(new Intent(this,MotionService.class).setAction(MotionService.STOP));}else askStart();});
  Button events=button("Güvenlik olay günlüğü",0xffe2e8f0);
  LinearLayout.LayoutParams eventLayout=new LinearLayout.LayoutParams(-1,dp(42));eventLayout.setMargins(dp(12),0,dp(12),dp(8));root.addView(events,eventLayout);
  events.setOnClickListener(v->requireArchive(this::showJournal));
  Button settings=button("Güvenlik ayarları",0xffe2e8f0);
  LinearLayout.LayoutParams settingLayout=new LinearLayout.LayoutParams(-1,dp(42));settingLayout.setMargins(dp(12),0,dp(12),dp(8));root.addView(settings,settingLayout);
  settings.setOnClickListener(v->showSecuritySettings());
  TextView info=label("Ön kamera hareketleri kaydeder; ekran ve kilit olaylarının zamanları yerel günlüğe yazılır. İzleme bildirimi görünür; yalnızca izinli alanlarda kullanın.",12,0xff64748b,false);info.setPadding(dp(12),dp(4),dp(12),dp(12));root.addView(info);
  TextView signature=label("Muhammed Yusuf OLGUN",12,0xffbfc3c7,false);signature.setGravity(Gravity.CENTER);
  screen.addView(signature,new LinearLayout.LayoutParams(-1,dp(24)));
  setContentView(screen);screen.requestApplyInsets();
  MotionService.channel(this);
  handler.post(()->{
   if(closed||isFinishing()||isDestroyed())return;
   android.content.SharedPreferences setup=getSharedPreferences("initial_permissions",MODE_PRIVATE);
   if(!setup.getBoolean("requested",false)){
    setup.edit().putBoolean("requested",true).apply();
    ArrayList<String> required=missingPermissions();
    if(!required.isEmpty()){
     requestPermissions(required.toArray(new String[0]),12);
     return;
    }
   }
   showPreviousCrash();
  });
 }
 private void showPreviousCrash(){
  if(Build.VERSION.SDK_INT<30||closed||isFinishing())return;
  try{
   android.content.SharedPreferences prefs=getSharedPreferences("diagnostics",MODE_PRIVATE);
   long fullTime=prefs.getLong("fullCrashTime",0);
   String full=prefs.getString("fullCrash","");
   if(fullTime>prefs.getLong("seenFullCrash",0)&&!full.isEmpty()){
    prefs.edit().putLong("seenFullCrash",fullTime).putLong("seenCrash",Math.max(fullTime+5000,prefs.getLong("seenCrash",0))).apply();
    showCrashDialog("Ayrıntılı Java hata raporu",full);
    return;
   }
   long seen=prefs.getLong("seenCrash",0);
   ActivityManager am=getSystemService(ActivityManager.class);
   if(am==null)return;
   for(ApplicationExitInfo info:am.getHistoricalProcessExitReasons(getPackageName(),0,8)){
    int reason=info.getReason();
    if(info.getTimestamp()<=seen||!(reason==ApplicationExitInfo.REASON_CRASH||reason==ApplicationExitInfo.REASON_CRASH_NATIVE||reason==ApplicationExitInfo.REASON_ANR))continue;
    String kind=reason==ApplicationExitInfo.REASON_CRASH?"Java çökmesi":reason==ApplicationExitInfo.REASON_CRASH_NATIVE?"Native çökme":"Yanıt vermeme (ANR)";
    String report="Cep Guvenlik • "+kind+"\nAndroid API: "+Build.VERSION.SDK_INT+"\nCihaz: "+Build.MANUFACTURER+" "+Build.MODEL+"\nKod: "+reason+" / "+info.getStatus()+"\n"+String.valueOf(info.getDescription());
    prefs.edit().putLong("seenCrash",info.getTimestamp()).apply();
    showCrashDialog("Önceki kapanma bilgisi (sistem özeti)",report+"\nOlay: "+new java.util.Date(info.getTimestamp())+"\nBu eski sistem kaydı ayrıntılı Java izini içermeyebilir.");
    break;
   }
  }catch(RuntimeException ex){Log.w("CepGuvenlik","Exit diagnostics unavailable",ex);}
 }
 private void showCrashDialog(String title,String report){
  new AlertDialog.Builder(this).setTitle(title).setMessage(report)
   .setNegativeButton("Kapat",null).setPositiveButton("Hata bilgisini kopyala",(dialog,which)->{
    android.content.ClipboardManager cb=getSystemService(android.content.ClipboardManager.class);
    if(cb!=null)cb.setPrimaryClip(ClipData.newPlainText("Cep Guvenlik hata bilgisi",report));
   }).show();
 }
 private void pulseArchiveHeader(View fallback){
  try{
   Vibrator vibrator;
   if(Build.VERSION.SDK_INT>=31){
    VibratorManager manager=getSystemService(VibratorManager.class);
    vibrator=manager!=null?manager.getDefaultVibrator():null;
   }else vibrator=getSystemService(Vibrator.class);
   if(vibrator!=null&&vibrator.hasVibrator()){
    vibrator.vibrate(VibrationEffect.createOneShot(45,VibrationEffect.DEFAULT_AMPLITUDE));
    return;
   }
  }catch(RuntimeException ex){Log.w("CepGuvenlik","Short vibration unavailable",ex);}
  if(fallback!=null)fallback.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
 }
 private void cancelArchiveHold(){headerPressed=false;handler.removeCallbacks(archiveHold);if(archiveHeader!=null)archiveHeader.setPressed(false);}
 private boolean archiveAllowed(){return !ArchiveGuard.enabled(this)||archiveUnlocked;}
 private void updateArchiveVisibility(){
  boolean allowed=archiveAllowed();
  if(records!=null)records.setVisibility(allowed?View.VISIBLE:View.GONE);
  if(unlockArchive!=null)unlockArchive.setVisibility(allowed?View.GONE:View.VISIBLE);
 }
 private void requireArchive(Runnable action){
  if(archiveAllowed()){action.run();return;}
  if(authPending)return;
  authPending=true;
  archiveAuth=ArchiveGuard.authenticate(this,()->{authPending=false;archiveUnlocked=true;updateArchiveVisibility();refresh();action.run();},()->{authPending=false;updateArchiveVisibility();});
 }
 private void showSecuritySettings(){
  new AlertDialog.Builder(this).setTitle("Güvenlik ayarları")
   .setItems(new String[]{"Hareket hassasiyeti: "+ArchiveGuard.LEVELS[ArchiveGuard.sensitivity(this)],"Biyometrik arşiv koruması: "+(ArchiveGuard.enabled(this)?"AÇIK":"KAPALI"),"Pil tasarrufu ve sensör bilgisi"},(dialog,which)->{
    if(which==0){
     if(MotionService.running){toast("Hassasiyeti değiştirmek için izlemeyi durdurun.");return;}
     new AlertDialog.Builder(this).setTitle("Kamera hareket hassasiyeti").setSingleChoiceItems(ArchiveGuard.LEVELS,ArchiveGuard.sensitivity(this),(di,n)->{ArchiveGuard.setSensitivity(this,n);di.dismiss();toast("Hassasiyet: "+ArchiveGuard.LEVELS[n]);}).setNegativeButton("Vazgeç",null).show();
    }else if(which==1){
     if(authPending)return;
     authPending=true;
     archiveAuth=ArchiveGuard.authenticate(this,()->{
      authPending=false;boolean enable=!ArchiveGuard.enabled(this);ArchiveGuard.setEnabled(this,enable);archiveUnlocked=false;updateArchiveVisibility();if(!enable)refresh();
      toast(enable?"Arşiv koruması açıldı. Ortak klasördeki MP4 dosyaları şifrelenmez.":"Arşiv koruması kapatıldı.");
     },()->{authPending=false;});
    }else{
     android.hardware.SensorManager manager=getSystemService(android.hardware.SensorManager.class);
     boolean supported=manager!=null&&manager.getDefaultSensor(android.hardware.Sensor.TYPE_SIGNIFICANT_MOTION,true)!=null;
     new AlertDialog.Builder(this).setTitle("Pil tasarrufu").setMessage("Önemli hareket sensörü: "+(supported?"Destekleniyor":"Desteklenmiyor")+"\nEkran kapalıyken kamera kapalıdır. Destek varsa her bekleme aralığındaki ilk önemli fiziksel hareket yerel günlüğe yazılır. Sensör hassasiyeti donanıma bağlıdır.").setPositiveButton("Kapat",null).show();
    }
   }).setNegativeButton("Kapat",null).show();
 }
 private void exportJournal(){
  if(!archiveAllowed())return;
  reportExport=SecurityJournal.csv(this);
  Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/csv").putExtra(Intent.EXTRA_TITLE,"Guvenlik-Olay-Raporu-"+new java.text.SimpleDateFormat("yyyy-MM-dd_HH-mm",Locale.ROOT).format(new Date())+".csv");
  try{startActivityForResult(intent,24);}catch(RuntimeException ex){reportExport=null;toast("Rapor konumu açılamadı.");}
 }
 private void showJournal(){
  String[] entries=SecurityJournal.entries(this);
  AlertDialog.Builder builder=new AlertDialog.Builder(this).setTitle("Güvenlik olay günlüğü");
  if(!archiveAllowed())return;
  if(entries.length==0)builder.setMessage("Henüz olay yok. İzleme başlatıldığında ekran ve kamera olayları kaydedilir.");
  else builder.setItems(entries,(dialog,which)->{if(archiveAllowed())protectedDialog=new AlertDialog.Builder(this).setTitle("Olay bilgisi").setMessage(entries[which]).setPositiveButton("Kapat",null).show();});
  builder.setNegativeButton("Kapat",null).setNeutralButton("CSV raporu",(dialog,which)->exportJournal());
  if(!MotionService.running&&entries.length>0)builder.setPositiveButton("Günlüğü temizle",(dialog,which)->{
   protectedDialog=new AlertDialog.Builder(this).setTitle("Olay günlüğü silinsin mi?")
    .setMessage("Yalnızca olay geçmişi silinir; MP4 kayıtları korunur.")
    .setNegativeButton("Vazgeç",null).setPositiveButton("Sil",(di,wh)->{
     if(!archiveAllowed()||MotionService.running){toast("Önce izlemeyi durdurun ve arşivin kilidini açın.");return;}
     SecurityJournal.clear(this);toast("Olay günlüğü temizlendi.");
    }).show();
  });
  protectedDialog=builder.show();
 }
 private void askStart(){
  new AlertDialog.Builder(this).setTitle("Kamera izlemeyi başlat")
   .setMessage("5 saniyelik geri sayımdan sonra ön kamera hareketi analiz eder ve hareket olduğunda sessiz MP4 kaydeder. Pil tasarrufu için ekran kapanınca kamera tamamen kapanır; ekran açılınca görünür izleme oturumu devam eder. Ekran kapalıyken görüntü kaydı alınmaz; desteklenen düşük güç sensörü önemli fiziksel hareketi günlüğe yazar. İzleme oturumunda ekran açılma/kapanma, kilit ekranı geçişi ve kamera kayıt zamanları yerel olay günlüğüne yazılır. Ekran içeriği ve diğer uygulamalar izlenmez. Yalnızca izinli alanlarda kullanın.")
   .setNegativeButton("İptal",null).setPositiveButton("Başlat",(d,w)->permissions()).show();
 }
 private ArrayList<String> missingPermissions(){
  ArrayList<String> required=new ArrayList<>();
  if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)required.add(Manifest.permission.CAMERA);
  if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)required.add(Manifest.permission.POST_NOTIFICATIONS);
  return required;
 }
 private void permissions(){
  ArrayList<String> required=missingPermissions();
  if(!required.isEmpty()){requestPermissions(required.toArray(new String[0]),11);return;}
  begin();
 }
 @Override public void onRequestPermissionsResult(int request,String[] p,int[] result){
  super.onRequestPermissionsResult(request,p,result);
  if(request==12){
   // Setup grants permissions only; never starts camera or monitoring.
   if(!missingPermissions().isEmpty())toast("İzleme için kamera ve bildirim izinleri gereklidir. Daha sonra Ayarlar'dan verebilirsiniz.");
   handler.post(this::showPreviousCrash);
   return;
  }
  if(request==11){
   if(result.length==0)return;
   if(!missingPermissions().isEmpty()){
    toast("Kamera ve görünür bildirim izinleri gereklidir. Gerekirse telefon ayarlarından açın.");
    return;
   }
   begin();
  }
 }
 private void begin(){
  CrashDiagnostics.stage("Kamera başlatma isteği");
  if(!MotionService.visibleNotification(this)){toast("Kamera izleme bildirimini ayarlardan açın.");return;}
  if(deleting){toast("Silme işlemi tamamlanmadı.");return;}
  Intent i=new Intent(this,MotionService.class).putExtra("mode","front");
  try{startForegroundService(i);}catch(Exception e){toast("İzleme başlatılamadı.");}
 }
 private void updateStatus(){
  boolean running=MotionService.running;int remaining=MotionService.countdownSeconds;
  toggle.setText(remaining>0?"İptal ("+remaining+" sn)":running?"İzlemeyi durdur":"İzlemeyi başlat");toggle.setEnabled(!deleting);
  status.setText("Ön kamera • "+MotionService.status);
 }
 @Override protected void onResume(){super.onResume();uiVisible=false;updateArchiveVisibility();refresh();handler.removeCallbacks(poll);handler.post(poll);}
 @Override protected void onPause(){cancelArchiveHold();uiVisible=false;handler.removeCallbacks(poll);super.onPause();}
 @Override protected void onStop(){
  archiveUnlocked=false;updateArchiveVisibility();
  if(ArchiveGuard.enabled(this)){
   if(protectedDialog!=null)protectedDialog.dismiss();
   if(records!=null)records.removeAllViews();listKey="";listGeneration++;
  }
  super.onStop();
 }
 private static final class Clip{
  final Uri uri;final String name;
  Clip(Uri u,String n){uri=u;name=n;}
 }
 private static boolean isRecordingName(String name){
  return name!=null&&(name.startsWith("Cam Kayıt-")||name.startsWith("ÖnCam Kayıt-")||name.startsWith("ArkaCam Kayıt-")||name.startsWith("ÖnCam--Kayıt-")||name.startsWith("ArkaCam--Kayıt-"));
 }
 private ArrayList<Clip> readClips(){
  ArrayList<Clip> clips=new ArrayList<>();
  Uri collection=MediaStore.Downloads.EXTERNAL_CONTENT_URI;
  try(Cursor c=getContentResolver().query(collection,new String[]{"_id","_display_name"},
      "relative_path=? AND mime_type=? AND is_pending=0",new String[]{MotionService.PATH,"video/mp4"},"date_added DESC, _id DESC")){
   if(c!=null)while(c.moveToNext()){
    long id=c.getLong(0);String name=c.getString(1);
    if(isRecordingName(name)){
     clips.add(new Clip(ContentUris.withAppendedId(collection,id),name));
    }
   }
  }
  return clips;
 }
 private void refresh(){
  if(closed||!archiveAllowed())return;
  if(loadingList){refreshPending=true;return;}
  loadingList=true;
  listWorker.execute(()->{
   ArrayList<Clip> result=null;
   try{result=readClips();}catch(Exception ex){Log.w("CepGuvenlik","Archive query failed",ex);}
   final ArrayList<Clip> clips=result;
   handler.post(()->{
    loadingList=false;
    if(closed||isFinishing()||isDestroyed()||!archiveAllowed())return;
    if(clips!=null)renderClips(clips);else toast("Kayıtlar okunamadı.");
    if(refreshPending){refreshPending=false;refresh();}
   });
  });
 }
 private void renderClips(ArrayList<Clip> clips){
  if(!MotionService.running)CrashDiagnostics.stage("Kayıt listesi görüntüleniyor");
  StringBuilder key=new StringBuilder();
  for(Clip c:clips)key.append(c.uri).append(':').append(c.name).append(';');
  if(key.toString().equals(listKey)&&records.getChildCount()>0)return;
  listKey=key.toString();int generation=++listGeneration;records.removeAllViews();
  if(clips.isEmpty()){TextView t=label("Henüz kayıt yok.",14,0xff777777,false);t.setGravity(Gravity.CENTER);records.addView(t);return;}
  int number=1;
  for(Clip clip:clips){
   LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(0,dp(7),dp(2),dp(7));
   TextView n=label(String.valueOf(number++),14,Color.BLACK,true);n.setGravity(Gravity.LEFT|Gravity.CENTER_VERTICAL);row.addView(n,new LinearLayout.LayoutParams(dp(30),-2));
   ImageView thumb=new ImageView(this);thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);thumb.setImageResource(android.R.drawable.ic_media_play);
   LinearLayout.LayoutParams ti=new LinearLayout.LayoutParams(16,16);ti.rightMargin=dp(9);row.addView(thumb,ti);
   String title=clip.name.replaceFirst("(--[0-9]{2})[-_]([0-9]{2})[-_]([0-9]{2})(?=\\.mp4|[ (])","$1:$2:$3");
   TextView t=label(title,14,Color.BLACK,true);row.addView(t,new LinearLayout.LayoutParams(0,-2,1));
   TextView duration=label("--:--",12,Color.BLACK,true);
   duration.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
   duration.setSingleLine(true);
   LinearLayout.LayoutParams durationParams=new LinearLayout.LayoutParams(-2,-2);
   durationParams.leftMargin=dp(6);row.addView(duration,durationParams);
   loadMediaInfo(clip,thumb,duration,generation);
   row.setOnClickListener(v->{
    if(!archiveAllowed())return;
    if(MotionService.running){toast("Video oynatmadan önce kamera izlemeyi durdurun.");return;}
    startActivity(new Intent(this,PlayerActivity.class).setData(clip.uri).putExtra("title",title));
   });
   row.setOnLongClickListener(v->{v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);menu(clip);return true;});
   records.addView(row,new LinearLayout.LayoutParams(-1,-2));View line=new View(this);line.setBackgroundColor(0xffe5e7eb);records.addView(line,new LinearLayout.LayoutParams(-1,1));
  }
 }
 private void loadMediaInfo(Clip clip,ImageView thumb,TextView view,int generation){
  if(closed)return;
  String cached=durations.get(clip.uri);
  Bitmap cachedThumb=thumbnails.get(clip.uri);
  if(cached!=null)view.setText(cached);
  if(cachedThumb!=null)thumb.setImageBitmap(cachedThumb);
  if(cached!=null&&cachedThumb!=null)return;
  durationWorker.execute(()->{
   if(Thread.currentThread().isInterrupted())return;
   String value=cached!=null?cached:"--:--";
   Bitmap image=cachedThumb;
   if(value.equals("--:--")){
    MediaMetadataRetriever retriever=null;
    try{
     retriever=new MediaMetadataRetriever();
     retriever.setDataSource(getApplicationContext(),clip.uri);
     String raw=retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
     if(raw!=null){long ms=Long.parseLong(raw);if(ms>=0)value=PlayerActivity.formatDuration(ms);}
    }catch(Exception ex){Log.w("CepGuvenlik","Video duration unavailable",ex);}
    finally{if(retriever!=null)try{retriever.release();}catch(Exception ignored){}}
   }
   if(image==null&&!Thread.currentThread().isInterrupted()){
    try{image=getContentResolver().loadThumbnail(clip.uri,new Size(16,16),null);}
    catch(Exception ex){Log.w("CepGuvenlik","Video thumbnail unavailable",ex);}
   }
   final String result=value;final Bitmap bitmap=image;
   handler.post(()->{
    if(closed||isFinishing()||isDestroyed()||generation!=listGeneration)return;
    if(!"--:--".equals(result))durations.put(clip.uri,result);
    if(bitmap!=null){thumbnails.put(clip.uri,bitmap);thumb.setImageBitmap(bitmap);}
    view.setText(result);
   });
  });
 }
 @Override protected void onDestroy(){
  closed=true;if(archiveAuth!=null)archiveAuth.cancel();handler.removeCallbacksAndMessages(null);listWorker.shutdownNow();durationWorker.shutdownNow();thumbnails.evictAll();super.onDestroy();
 }
 private void menu(Clip clip){
  if(!archiveAllowed())return;
  LinearLayout row=new LinearLayout(this);row.setPadding(dp(16),dp(16),dp(16),dp(16));row.setGravity(Gravity.CENTER);
  Button share=button("Paylaş",BLUE),delete=button("Sil",RED);
  LinearLayout.LayoutParams a=new LinearLayout.LayoutParams(0,dp(48),1);a.rightMargin=dp(8);row.addView(share,a);
  row.addView(delete,new LinearLayout.LayoutParams(0,dp(48),1));
  AlertDialog dialog=new AlertDialog.Builder(this).setView(row).create();protectedDialog=dialog;
  share.setOnClickListener(v->{dialog.dismiss();shareOptions(clip);});delete.setOnClickListener(v->{dialog.dismiss();confirmDelete(clip);});dialog.show();
 }
 private void shareOptions(Clip clip){
  if(!archiveAllowed())return;
  protectedDialog=new AlertDialog.Builder(this).setTitle("Paylaş").setItems(new String[]{"Diğer uygulamalar","Kaydet"},(d,which)->{
   if(which==0){Intent i=new Intent(Intent.ACTION_SEND).setType("video/mp4").putExtra(Intent.EXTRA_STREAM,clip.uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);i.setClipData(ClipData.newUri(getContentResolver(),clip.name,clip.uri));startActivity(Intent.createChooser(i,"Paylaş"));}
   else {exportUri=clip.uri;Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("video/mp4").putExtra(Intent.EXTRA_TITLE,clip.name);startActivityForResult(i,21);}
  }).show();
 }
 @Override protected void onActivityResult(int request,int result,Intent data){
  super.onActivityResult(request,result,data);
  if(request==24){String report=reportExport;reportExport=null;if(result==RESULT_OK&&data!=null&&data.getData()!=null&&report!=null){Uri dest=data.getData();new Thread(()->{try(OutputStream out=getContentResolver().openOutputStream(dest,"w")){if(out==null)throw new IOException();out.write(report.getBytes(java.nio.charset.StandardCharsets.UTF_8));runOnUiThread(()->toast("CSV raporu kaydedildi."));}catch(Exception ex){runOnUiThread(()->toast("Rapor kaydedilemedi."));}}).start();}return;}

  if(request==21&&result==RESULT_OK&&data!=null&&data.getData()!=null&&exportUri!=null){
   Uri src=exportUri,dst=data.getData();exportUri=null;
   if(src.equals(dst)){toast("Aynı dosyanın üzerine yazılamaz.");return;}
   new Thread(()->{
    try(InputStream in=getContentResolver().openInputStream(src);OutputStream out=getContentResolver().openOutputStream(dst,"w")){
     if(in==null||out==null)throw new IOException();byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)out.write(b,0,n);runOnUiThread(()->toast("Kaydedildi."));
    }catch(Exception e){runOnUiThread(()->toast("Kopyalama başarısız."));}
   }).start();
  }
 }
 private void confirmDelete(Clip c){
  if(!archiveAllowed())return;
  protectedDialog=new AlertDialog.Builder(this).setTitle("Kaydı sil?").setMessage(c.name).setNegativeButton("Vazgeç",null).setPositiveButton("Devam",(d,w)->
   protectedDialog=new AlertDialog.Builder(this).setTitle("Kesin olarak sil?").setMessage("Dosya telefon hafızasından da silinecek.").setNegativeButton("Vazgeç",null).setPositiveButton("Sil",(dd,ww)->{
    if(!archiveAllowed())return;
    try{int count=getContentResolver().delete(c.uri,null,null);if(count>0){durations.remove(c.uri);thumbnails.remove(c.uri);MotionService.revision++;refresh();toast("Kayıt silindi.");}else toast("Dosya bulunamadı.");}
    catch(Exception e){toast("Dosya silinemedi.");}
   }).show()).show();
 }
 private void confirmDeleteAll(){
  if(!archiveAllowed()){requireArchive(this::confirmDeleteAll);return;}
  if(MotionService.running||deleting){toast("Önce izlemeyi durdurun.");return;}
  final ArrayList<Clip> clips;
  try{clips=readClips();}catch(Exception e){toast("Kayıtlar okunamadı.");return;}
  if(clips.isEmpty()){toast("Silinecek kayıt yok.");return;}
  protectedDialog=new AlertDialog.Builder(this).setTitle("Tüm kayıtları sil?")
    .setMessage(clips.size()+" video telefon hafızasından silinecek.").setNegativeButton("Vazgeç",null)
    .setPositiveButton("Devam",(d,w)->protectedDialog=new AlertDialog.Builder(this).setTitle("Kesin olarak sil?")
      .setMessage("Bu işlem geri alınamaz. "+clips.size()+" kayıt silinsin mi?").setNegativeButton("Vazgeç",null)
      .setPositiveButton("Tümünü sil",(dd,ww)->{
       if(!archiveAllowed()||MotionService.running||deleting){toast("Önce izlemeyi durdurun ve arşivin kilidini açın.");return;}
       deleting=true;updateStatus();
       new Thread(()->{
        int count=0,failed=0;
        for(Clip c:clips){try{if(getContentResolver().delete(c.uri,null,null)>0)count++;else failed++;}catch(Exception ex){failed++;}}
        final int ok=count,bad=failed;
        runOnUiThread(()->{deleting=false;durations.clear();thumbnails.evictAll();MotionService.revision++;refresh();updateStatus();toast(ok+" kayıt silindi"+(bad>0?", "+bad+" silinemedi":"")+".");});
       }).start();
      }).show()).show();
 }
 private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
}
