package com.olgun.cepguvenlik;

import android.app.*;
import android.content.*;
import android.net.Uri;
import androidx.work.*;
import com.google.android.gms.auth.api.identity.*;
import com.google.android.gms.common.api.Scope;
import java.util.Collections;
import java.util.UUID;
import org.json.JSONObject;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

public final class DriveBackup {
 static final String TAG="drive-backup", CHANNEL="drive_backup_visible", SCOPE="https://www.googleapis.com/auth/drive.file";
 static final int NOTICE=52;
 static SharedPreferences prefs(Context c){return c.getSharedPreferences("drive_settings",Context.MODE_PRIVATE);}
 static String folder(Context c){return prefs(c).getString("folder","");}
 static String id(String address){
  Uri u=Uri.parse(address);if(!"https".equals(u.getScheme())||!"drive.google.com".equals(u.getHost())||u.getUserInfo()!=null)return "";
  String p=u.getPath();if(p==null)return "";
  String candidate=p.equals("/open")?u.getQueryParameter("id"):p.matches("/drive/(u/[0-9]+/)?folders/[A-Za-z0-9_-]+/?")?u.getLastPathSegment():null;
  return candidate!=null&&candidate.matches("[A-Za-z0-9_-]+")?candidate:"";
 }
 static boolean enabled(Context c){return prefs(c).getBoolean("enabled",false)&&!folder(c).isEmpty()&&!prefs(c).getString("accountId","").isEmpty();}
 static String state(Context c){return prefs(c).getString("status","Yedekleme kapalı");}
 static AuthorizationRequest request(){return AuthorizationRequest.builder().setRequestedScopes(Collections.singletonList(new Scope(SCOPE))).build();}
 static AuthorizationRequest folderRequest(String folderId){
  AuthorizationRequest.Builder builder=AuthorizationRequest.builder()
   .setRequestedScopes(Collections.singletonList(new Scope(SCOPE)))
   .setOptOutIncludingGrantedScopes(true)
   .setPrompt(AuthorizationRequest.Prompt.CONSENT|AuthorizationRequest.Prompt.SELECT_ACCOUNT)
   .addResourceParameter(AuthorizationRequest.ResourceParameter.PICKER_OAUTH_TRIGGER,"true")
   .addResourceParameter(AuthorizationRequest.ResourceParameter.PICKER_MIMETYPES,"application/vnd.google-apps.folder");
  // Folder selection was added after older SDK releases. Resolve the documented
  // enum at runtime so a missing SDK feature fails closed, without breaking APK compilation.
  try{
   builder.addResourceParameter(AuthorizationRequest.ResourceParameter.valueOf("PICKER_ALLOW_FOLDER_SELECTION"),"true");
  }catch(IllegalArgumentException ex){throw new IllegalStateException("Bu Google kütüphanesi klasör seçimini desteklemiyor.",ex);}
  if(!folderId.isEmpty())builder.addResourceParameter(AuthorizationRequest.ResourceParameter.PICKER_FILE_IDS,folderId);
  return builder.build();
 }
 static String signingSha1(Context c){
  try{
   android.content.pm.PackageInfo p=c.getPackageManager().getPackageInfo(c.getPackageName(),android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES);
   android.content.pm.Signature[] signatures=p.signingInfo.getApkContentsSigners();
   byte[] digest=java.security.MessageDigest.getInstance("SHA-1").digest(signatures[0].toByteArray());
   StringBuilder out=new StringBuilder();for(byte b:digest){if(out.length()>0)out.append(':');out.append(String.format(java.util.Locale.ROOT,"%02X",b&255));}return out.toString();
  }catch(Exception ex){return "Okunamadı";}
 }
 static void channel(Context c){
  NotificationManager n=c.getSystemService(NotificationManager.class);
  if(n!=null)n.createNotificationChannel(new NotificationChannel(CHANNEL,"Drive yedekleme",NotificationManager.IMPORTANCE_LOW));
 }
 static boolean visible(Context c){channel(c);NotificationManager n=c.getSystemService(NotificationManager.class);NotificationChannel ch=n==null?null:n.getNotificationChannel(CHANNEL);return n!=null&&n.areNotificationsEnabled()&&ch!=null&&ch.getImportance()!=NotificationManager.IMPORTANCE_NONE;}
 static void notice(Context c,String message,boolean ongoing){
  if(!visible(c))return;
  NotificationManager n=c.getSystemService(NotificationManager.class);
  PendingIntent open=PendingIntent.getActivity(c,52,new Intent(c,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
  n.notify(NOTICE,new Notification.Builder(c,CHANNEL).setSmallIcon(android.R.drawable.stat_sys_upload).setContentTitle("Cep Guvenlik • Drive yedekleme").setContentText(message).setContentIntent(open).setOnlyAlertOnce(true).setOngoing(ongoing).build());
 }
 static void disable(Context c){
  prefs(c).edit().putBoolean("enabled",false).remove("accountId").remove("email").remove("generation").putString("status","Yedekleme kapalı").commit();
  WorkManager.getInstance(c).cancelAllWorkByTag(TAG);
  NotificationManager n=c.getSystemService(NotificationManager.class);if(n!=null)n.cancel(NOTICE);
 }
 static void queue(Context c,Uri clip){
  if(!enabled(c)||!visible(c)||!MotionService.visibleNotification(c)||clip==null)return;
  String generation=prefs(c).getString("generation","");
  if(generation.isEmpty())return;
  String key=clip.toString();
  if(prefs(c).getBoolean("done:"+key,false))return;
  Data data=new Data.Builder().putString("uri",key).putString("generation",generation).build();
  OneTimeWorkRequest work=new OneTimeWorkRequest.Builder(DriveBackupWorker.class).setInputData(data).addTag(TAG)
   .setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
   .setBackoffCriteria(BackoffPolicy.EXPONENTIAL,30,java.util.concurrent.TimeUnit.SECONDS).build();
  WorkManager.getInstance(c).enqueueUniqueWork(TAG+":"+key,ExistingWorkPolicy.KEEP,work);
  prefs(c).edit().putString("status","Yeni kayıt aktarım için bekliyor").apply();
  notice(c,"Yeni kayıt aktarım için bekliyor",false);
 }
 static JSONObject json(String token,String url,String method,JSONObject body)throws Exception{
  HttpURLConnection h=(HttpURLConnection)new URL(url).openConnection();
  try{
   h.setConnectTimeout(15000);h.setReadTimeout(30000);h.setInstanceFollowRedirects(false);h.setRequestMethod(method);h.setRequestProperty("Authorization","Bearer "+token);
   if(body!=null){h.setDoOutput(true);h.setRequestProperty("Content-Type","application/json; charset=UTF-8");try(OutputStream out=h.getOutputStream()){out.write(body.toString().getBytes(StandardCharsets.UTF_8));}}
   int code=h.getResponseCode();if(code<200||code>=300)throw new HttpFailure(code);
   try(InputStream in=h.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1){out.write(buf,0,n);if(out.size()>1000000)throw new IOException("Yanıt çok büyük");}return new JSONObject(out.toString("UTF-8"));}
  }finally{h.disconnect();}
 }
 static JSONObject user(String token)throws Exception{return json(token,"https://www.googleapis.com/drive/v3/about?fields=user(permissionId,emailAddress)","GET",null).getJSONObject("user");}
 static String verifyFolder(String token,String folderId)throws Exception{
  JSONObject f=json(token,"https://www.googleapis.com/drive/v3/files/"+folderId+"?supportsAllDrives=true&fields=id,name,mimeType,trashed,capabilities(canAddChildren)","GET",null);
  if(!"application/vnd.google-apps.folder".equals(f.optString("mimeType"))||f.optBoolean("trashed")||!f.getJSONObject("capabilities").optBoolean("canAddChildren"))throw new IOException("Klasöre yazma izni yok");
  return f.optString("name",folderId);
 }
 static String createFolder(String token)throws Exception{return json(token,"https://www.googleapis.com/drive/v3/files?fields=id","POST",new JSONObject().put("name","Cep Guvenlik Yedekleri").put("mimeType","application/vnd.google-apps.folder")).getString("id");}
 static final class HttpFailure extends IOException{final int code;HttpFailure(int n){super("HTTP "+n);code=n;}}
}
