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
 private Button toggle,driveButton;
 private String pendingDriveAddress;
 private boolean createDriveFolder;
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
  handler.postDelayed(this,500);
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
  records=vertical();records.setPadding(dp(5),0,dp(5),0);root.addView(records);
  status=label("Ön kamera • İzleme kapalı",14,0xff334155,true);status.setGravity(Gravity.CENTER);root.addView(status,new LinearLayout.LayoutParams(-1,-2));
  toggle=button("İzlemeyi başlat",BLUE);
  LinearLayout.LayoutParams ctl=new LinearLayout.LayoutParams(-1,dp(46));ctl.setMargins(dp(12),dp(4),dp(12),dp(8));root.addView(toggle,ctl);
  toggle.setOnClickListener(v->{if(MotionService.running){startService(new Intent(this,MotionService.class).setAction(MotionService.STOP));}else askStart();});
  TextView info=label("Ön kamera hareketleri kaydeder. İzleme bildirimi görünür; yalnızca izinli alanlarda kullanın.",12,0xff64748b,false);info.setPadding(dp(12),dp(4),dp(12),dp(12));root.addView(info);
  driveButton=button("Drive",0xffe2e8f0);
  LinearLayout.LayoutParams driveLayout=new LinearLayout.LayoutParams(-1,dp(42));driveLayout.setMargins(dp(12),0,dp(12),dp(8));root.addView(driveButton,driveLayout);
  driveButton.setOnClickListener(v->showDrive());
  refreshDriveLabel();
  TextView signature=label("Muhammed Yusuf OLGUN",12,0xffbfc3c7,false);signature.setGravity(Gravity.CENTER);
  screen.addView(signature,new LinearLayout.LayoutParams(-1,dp(24)));
  setContentView(screen);screen.requestApplyInsets();
  MotionService.channel(this);
  handler.post(this::showPreviousCrash);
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
 private void askStart(){
  new AlertDialog.Builder(this).setTitle("Kamera izlemeyi başlat")
   .setMessage("5 saniyelik geri sayımdan sonra ön kamera hareketi sürekli analiz eder, hareket olduğunda sessiz MP4 dosyası kaydeder. Ana ekrana dönseniz bile görünür bildirimle devam eder. Yalnızca izinli alanlarda kullanın."+(DriveBackup.enabled(this)?"\n\nDrive otomatik yedekleme AÇIK: yeni videolar yetkilendirdiğiniz klasöre aktarılır.":"\n\nDrive otomatik yedekleme kapalı."))
   .setNegativeButton("İptal",null).setPositiveButton("Başlat",(d,w)->permissions()).show();
 }
 private void permissions(){
  ArrayList<String> required=new ArrayList<>();
  if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)required.add(Manifest.permission.CAMERA);
  if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)required.add(Manifest.permission.POST_NOTIFICATIONS);
  if(!required.isEmpty()){requestPermissions(required.toArray(new String[0]),11);return;}
  begin();
 }
 @Override public void onRequestPermissionsResult(int request,String[] p,int[] result){
  super.onRequestPermissionsResult(request,p,result);
  if(request==11){for(int g:result)if(g!=PackageManager.PERMISSION_GRANTED){toast("Kamera ve görünür bildirim izni gereklidir.");return;}if(result.length>0)begin();}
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
  status.setText("Ön kamera • "+MotionService.status);refreshDriveLabel();
 }
 @Override protected void onResume(){super.onResume();uiVisible=false;refresh();handler.removeCallbacks(poll);handler.post(poll);}
 @Override protected void onPause(){cancelArchiveHold();uiVisible=false;handler.removeCallbacks(poll);super.onPause();}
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
  if(closed)return;
  if(loadingList){refreshPending=true;return;}
  loadingList=true;
  listWorker.execute(()->{
   ArrayList<Clip> result=null;
   try{result=readClips();}catch(Exception ex){Log.w("CepGuvenlik","Archive query failed",ex);}
   final ArrayList<Clip> clips=result;
   handler.post(()->{
    loadingList=false;
    if(closed||isFinishing()||isDestroyed())return;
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
  closed=true;handler.removeCallbacksAndMessages(null);listWorker.shutdownNow();durationWorker.shutdownNow();thumbnails.evictAll();super.onDestroy();
 }
 private void menu(Clip clip){
  LinearLayout row=new LinearLayout(this);row.setPadding(dp(16),dp(16),dp(16),dp(16));row.setGravity(Gravity.CENTER);
  Button share=button("Paylaş",BLUE),delete=button("Sil",RED);
  LinearLayout.LayoutParams a=new LinearLayout.LayoutParams(0,dp(48),1);a.rightMargin=dp(8);row.addView(share,a);
  row.addView(delete,new LinearLayout.LayoutParams(0,dp(48),1));
  AlertDialog dialog=new AlertDialog.Builder(this).setView(row).create();
  share.setOnClickListener(v->{dialog.dismiss();shareOptions(clip);});delete.setOnClickListener(v->{dialog.dismiss();confirmDelete(clip);});dialog.show();
 }
 private String driveAddress(){return getSharedPreferences("drive_settings",MODE_PRIVATE).getString("folder","");}
 private void refreshDriveLabel(){if(driveButton!=null)driveButton.setText(DriveBackup.enabled(this)?"Drive • Otomatik yedekleme AÇIK":"Drive • Otomatik yedekleme KAPALI");}
 private boolean validDriveFolder(String value){
  try{
   Uri u=Uri.parse(value);
   if(!"https".equalsIgnoreCase(u.getScheme())||!"drive.google.com".equalsIgnoreCase(u.getHost())||u.getUserInfo()!=null)return false;
   String path=u.getPath();
   if(path==null)return false;
   if(path.matches("/drive/(u/[0-9]+/)?folders/[A-Za-z0-9_-]+/?"))return true;
   return path.equals("/open")&&u.getQueryParameter("id")!=null&&u.getQueryParameter("id").matches("[A-Za-z0-9_-]+");
  }catch(RuntimeException ex){return false;}
 }
 private void showDrive(){
  String address=driveAddress();
  new AlertDialog.Builder(this).setTitle("Drive yedekleme")
   .setMessage((DriveBackup.enabled(this)?"Otomatik yedekleme AÇIK":"Otomatik yedekleme KAPALI")+"\n"+DriveBackup.state(this)+"\nHesap: "+DriveBackup.prefs(this).getString("email","Yetkilendirilmedi")+"\nKlasör: "+(address.isEmpty()?"Ayarlanmadı":DriveBackup.prefs(this).getString("folderName","Adres kayıtlı"))+"\n\nYalnızca yeni kayıtlar otomatik aktarılır. Yerel kayıtlar silinmez.")
   .setNegativeButton("Kapat",null)
   .setNeutralButton("Ayarlar",(dialog,which)->editDriveAddress())
   .setPositiveButton(DriveBackup.enabled(this)?"Yedeklemeyi durdur":"Yetkilendir ve aç",(dialog,which)->{
    if(DriveBackup.enabled(this)){DriveBackup.disable(this);refreshDriveLabel();toast("Otomatik yedekleme kapatıldı.");}
    else if(address.isEmpty())editDriveAddress();else authorizeDrive(address,false);
   }).show();
 }
 private void editDriveAddress(){
  if(MotionService.running||deleting){toast("Adres düzenlemek için izlemeyi durdurun.");return;}
  LinearLayout panel=vertical();panel.setPadding(dp(20),dp(8),dp(20),dp(8));
  EditText input=new EditText(this);input.setSingleLine(true);input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);
  input.setHint("https://drive.google.com/drive/folders/...");input.setText(driveAddress());panel.addView(input,new LinearLayout.LayoutParams(-1,-2));
  panel.addView(label("Adres değiştirilirse otomatik yedekleme kapanır. Paylaşılan klasörde Google hesabınıza Düzenleyici izni verin. Yetkilendirme sırasında Google klasör seçicisinden klasörü onaylayın.",12,0xff64748b,false));
  Button create=button("Drive'da yeni yedek klasörü oluştur",0xffe2e8f0);panel.addView(create);
  Button oauth=button("Google yetkilendirme bilgileri",0xffe2e8f0);panel.addView(oauth);oauth.setOnClickListener(v->showOAuthInfo("OAuth kurulumu"));
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Drive klasör adresi").setView(panel)
   .setNegativeButton("Vazgeç",null).setNeutralButton("Adresi sil",null).setPositiveButton("Kaydet",null).create();
  create.setOnClickListener(v->{dialog.dismiss();authorizeDrive("",true);});
  dialog.setOnShowListener(ignored->{
   dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
    String value=input.getText().toString().trim();
    if(DriveBackup.id(value).isEmpty()){input.setError("Geçerli Google Drive klasör bağlantısı girin.");return;}
    DriveBackup.disable(this);DriveBackup.prefs(this).edit().putString("folder",value).remove("folderName").commit();refreshDriveLabel();dialog.dismiss();toast("Adres kaydedildi. Yetkilendir ve aç seçeneğini kullanın.");
   });
   dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->{
    DriveBackup.disable(this);DriveBackup.prefs(this).edit().remove("folder").remove("folderName").commit();refreshDriveLabel();dialog.dismiss();toast("Adres silindi. Aktarım kapalı.");
   });
  });dialog.show();
 }
 private void authorizeDrive(String address,boolean create){
  if(MotionService.running||deleting){toast("Önce izlemeyi durdurun.");return;}
  if(!DriveBackup.visible(this)){toast("Drive yedekleme bildirimini açın.");return;}
  new AlertDialog.Builder(this).setTitle("Otomatik Drive yedeklemeyi aç?")
   .setMessage("Bundan sonra çekilecek videolar, seçtiğiniz Google hesabı ve klasöre otomatik yüklenir. Aktarım görünür bildirimle yapılır. Yalnızca izinli alanlarda kullanın. İstediğinizde ayarlardan kapatabilirsiniz.")
   .setNegativeButton("Vazgeç",null).setPositiveButton("Google hesabını yetkilendir",(dialog,which)->{
    pendingDriveAddress=address;createDriveFolder=create;
    com.google.android.gms.auth.api.identity.AuthorizationRequest request;
    try{request=create?DriveBackup.request():DriveBackup.folderRequest(DriveBackup.id(address));}
    catch(RuntimeException ex){pendingDriveAddress=null;new AlertDialog.Builder(this).setTitle("Klasör seçimi kullanılamıyor").setMessage("Google klasör seçimi bu kütüphanede desteklenmiyor. Ayarlardan yeni yedek klasörü oluşturabilirsiniz.").setPositiveButton("Kapat",null).show();return;}
    com.google.android.gms.auth.api.identity.Identity.getAuthorizationClient(this).authorize(request)
     .addOnSuccessListener(result->{
      if(isFinishing()||isDestroyed())return;
      if(result.hasResolution()){
       try{startIntentSenderForResult(result.getPendingIntent().getIntentSender(),53,null,0,0,0);}
       catch(Exception ex){toast("Google yetkilendirme ekranı açılamadı.");}
      }else finishDriveAuthorization(result);
     }).addOnFailureListener(ex->showOAuthInfo(ex instanceof com.google.android.gms.common.api.ApiException?"Google yetkilendirme hatası: "+((com.google.android.gms.common.api.ApiException)ex).getStatusCode():"Google yetkilendirme başarısız"));
   }).show();
 }
 private void finishDriveAuthorization(com.google.android.gms.auth.api.identity.AuthorizationResult result){
  String token=result.getAccessToken(),address=pendingDriveAddress;boolean create=createDriveFolder;
  pendingDriveAddress=null;
  if(token==null||address==null){toast("Google yetkisi alınamadı. Tekrar deneyin.");return;}
  if(!create){
   Bundle params=result.getTokenResponseParams();String picked=params==null?"":params.getString("picked_file_ids","");
   if(!DriveBackup.id(address).equals(picked.trim())){toast("Kayıtlı hedef klasörü Google seçim ekranında onaylayın.");return;}
  }
  listWorker.execute(()->{
   try{
    org.json.JSONObject user=DriveBackup.user(token);
    String folderId=create?DriveBackup.createFolder(token):DriveBackup.id(address);
    String name=DriveBackup.verifyFolder(token,folderId);
    String confirmedAddress=create?"https://drive.google.com/drive/folders/"+folderId:address;
    handler.post(()->{
     if(closed||isFinishing()||MotionService.running||deleting||(!create&&!driveAddress().equals(address)))return;
     new AlertDialog.Builder(this).setTitle("Yedekleme hedefini onayla")
      .setMessage("Google hesabı: "+user.optString("emailAddress","Bilinmiyor")+"\nKlasör: "+name+"\n\nYeni kamera kayıtları otomatik aktarılacak.")
      .setNegativeButton("Vazgeç",null).setPositiveButton("Otomatik yedeklemeyi aç",(di,wh)->{
       if(MotionService.running||deleting||!DriveBackup.visible(this)||(!create&&!driveAddress().equals(address)))return;
       DriveBackup.disable(this);
       DriveBackup.prefs(this).edit().putString("folder",confirmedAddress).putString("folderName",name).putString("accountId",user.optString("permissionId")).putString("email",user.optString("emailAddress")).putString("generation",java.util.UUID.randomUUID().toString()).putBoolean("enabled",true).putString("status","Yeni kayıtlar bekleniyor").commit();
       refreshDriveLabel();DriveBackup.notice(this,"Otomatik yedekleme açıldı",false);
      }).show();
    });
   }catch(Exception ex){
    final String message=ex instanceof DriveBackup.HttpFailure?"Drive HTTP "+((DriveBackup.HttpFailure)ex).code:"Klasöre yazma yetkisi doğrulanamadı";
    handler.post(()->{if(!closed&&!isFinishing())new AlertDialog.Builder(this).setTitle("Drive bağlantısı başarısız")
     .setMessage(message+"\n\nKlasörde Düzenleyici izni, doğru Google hesabı ve uygulama için klasör seçimi gerekir. Google Cloud'da Drive API ve Picker API açık olmalıdır.")
     .setNegativeButton("Kapat",null).setPositiveButton("OAuth bilgileri",(di,wh)->showOAuthInfo(message)).show();});
   }
  });
 }
 private void showOAuthInfo(String title){
  if(isFinishing()||isDestroyed())return;
  String info="Paket: "+getPackageName()+"\nSHA-1: "+DriveBackup.signingSha1(this)+"\n\nGoogle Cloud: Drive API ve Google Picker API etkin olmalı. Android OAuth istemcisi bu paket ve imza ile kayıtlı olmalı; test hesabı onay ekranında eklenmeli.";
  new AlertDialog.Builder(this).setTitle(title).setMessage(info).setNegativeButton("Kapat",null).setPositiveButton("Bilgiyi kopyala",(di,wh)->{
   android.content.ClipboardManager cb=getSystemService(android.content.ClipboardManager.class);if(cb!=null)cb.setPrimaryClip(ClipData.newPlainText("OAuth kurulum bilgisi",info));
  }).show();
 }
 private void chooseDriveClip(){
  if(driveAddress().isEmpty()||MotionService.running||deleting){toast("Klasör ayarlayın ve izlemeyi durdurun.");return;}
  listWorker.execute(()->{
   ArrayList<Clip> result=null;
   try{result=readClips();}catch(Exception ex){Log.w("CepGuvenlik","Drive archive query",ex);}
   final ArrayList<Clip> clips=result;
   handler.post(()->{
    if(closed||isFinishing()||isDestroyed())return;
    if(clips==null||clips.isEmpty()){toast("Aktarılacak kayıt bulunamadı.");return;}
    String[] names=new String[clips.size()];for(int i=0;i<names.length;i++)names[i]=clips.get(i).name;
    new AlertDialog.Builder(this).setTitle("Drive'a aktarılacak kaydı seçin").setItems(names,(dialog,which)->confirmDriveClip(clips.get(which))).setNegativeButton("Vazgeç",null).show();
   });
  });
 }
 private void confirmDriveClip(Clip clip){
  String address=driveAddress();
  if(address.isEmpty()||MotionService.running||deleting){toast("Aktarım yapılamıyor.");return;}
  new AlertDialog.Builder(this).setTitle("Drive'a gönder?")
   .setMessage(clip.name+"\n\nHedef klasör: "+address+"\n\nDrive ekranında yetkili hesabı ve hedef klasörü seçip yüklemeyi onaylayın. Yerel dosya silinmez.")
   .setNegativeButton("Vazgeç",null)
   .setNeutralButton("Klasörü aç",(dialog,which)->{
    try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(address)));}catch(RuntimeException ex){toast("Klasör açılamadı.");}
   })
   .setPositiveButton("Drive'da devam et",(dialog,which)->{
    if(!address.equals(driveAddress())||MotionService.running||deleting){toast("Ayarlar değişti. Yeniden deneyin.");return;}
    Intent intent=new Intent(Intent.ACTION_SEND).setType("video/mp4").setPackage("com.google.android.apps.docs")
     .putExtra(Intent.EXTRA_STREAM,clip.uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    intent.setClipData(ClipData.newUri(getContentResolver(),clip.name,clip.uri));
    try{startActivity(intent);}catch(RuntimeException ex){toast("Google Drive uygulaması bulunamadı veya dosyayı kabul etmedi.");}
   }).show();
 }
 private void shareOptions(Clip clip){
  new AlertDialog.Builder(this).setTitle("Paylaş").setItems(new String[]{"WhatsApp, Drive ve diğer uygulamalar","Kaydet"},(d,which)->{
   if(which==0){Intent i=new Intent(Intent.ACTION_SEND).setType("video/mp4").putExtra(Intent.EXTRA_STREAM,clip.uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);i.setClipData(ClipData.newUri(getContentResolver(),clip.name,clip.uri));startActivity(Intent.createChooser(i,"Paylaş"));}
   else {exportUri=clip.uri;Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("video/mp4").putExtra(Intent.EXTRA_TITLE,clip.name);startActivityForResult(i,21);}
  }).show();
 }
 @Override protected void onActivityResult(int request,int result,Intent data){
  super.onActivityResult(request,result,data);
  if(request==53){if(result==RESULT_OK&&data!=null)try{finishDriveAuthorization(com.google.android.gms.auth.api.identity.Identity.getAuthorizationClient(this).getAuthorizationResultFromIntent(data));}catch(Exception ex){toast("Google yetkisi alınamadı.");}else pendingDriveAddress=null;return;}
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
  new AlertDialog.Builder(this).setTitle("Kaydı sil?").setMessage(c.name).setNegativeButton("Vazgeç",null).setPositiveButton("Devam",(d,w)->
   new AlertDialog.Builder(this).setTitle("Kesin olarak sil?").setMessage("Dosya telefon hafızasından da silinecek.").setNegativeButton("Vazgeç",null).setPositiveButton("Sil",(dd,ww)->{
    try{int count=getContentResolver().delete(c.uri,null,null);if(count>0){durations.remove(c.uri);thumbnails.remove(c.uri);MotionService.revision++;refresh();toast("Kayıt silindi.");}else toast("Dosya bulunamadı.");}
    catch(Exception e){toast("Dosya silinemedi.");}
   }).show()).show();
 }
 private void confirmDeleteAll(){
  if(MotionService.running||deleting){toast("Önce izlemeyi durdurun.");return;}
  final ArrayList<Clip> clips;
  try{clips=readClips();}catch(Exception e){toast("Kayıtlar okunamadı.");return;}
  if(clips.isEmpty()){toast("Silinecek kayıt yok.");return;}
  new AlertDialog.Builder(this).setTitle("Tüm kayıtları sil?")
    .setMessage(clips.size()+" video telefon hafızasından silinecek.").setNegativeButton("Vazgeç",null)
    .setPositiveButton("Devam",(d,w)->new AlertDialog.Builder(this).setTitle("Kesin olarak sil?")
      .setMessage("Bu işlem geri alınamaz. "+clips.size()+" kayıt silinsin mi?").setNegativeButton("Vazgeç",null)
      .setPositiveButton("Tümünü sil",(dd,ww)->{
       if(MotionService.running||deleting){toast("Önce izlemeyi durdurun.");return;}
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
