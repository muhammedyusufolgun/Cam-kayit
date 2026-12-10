package com.olgun.cepguvenlik;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import androidx.work.*;
import com.google.android.gms.auth.api.identity.*;
import com.google.android.gms.tasks.Tasks;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.json.*;

public class DriveBackupWorker extends Worker {
 private volatile HttpURLConnection active;
 public DriveBackupWorker(Context c,WorkerParameters p){super(c,p);}
 private boolean allowed(){
  Context c=getApplicationContext();
  return !isStopped()&&DriveBackup.enabled(c)&&DriveBackup.visible(c)&&MotionService.visibleNotification(c)&&getInputData().getString("generation")!=null&&getInputData().getString("generation").equals(DriveBackup.prefs(c).getString("generation",""));
 }
 private Result stop(String message){Context c=getApplicationContext();if(allowed()){DriveBackup.prefs(c).edit().putString("status",message).apply();DriveBackup.notice(c,message,false);}return Result.failure();}
 @Override public Result doWork(){
  Context c=getApplicationContext();SharedPreferences prefs=DriveBackup.prefs(c);
  String key=getInputData().getString("uri");
  if(key==null||!allowed())return Result.failure();
  if(prefs.getBoolean("done:"+key,false))return Result.success();
  Uri uri=Uri.parse(key);
  try{
   AuthorizationResult auth=Tasks.await(Identity.getAuthorizationClient(c).authorize(DriveBackup.request()),30,TimeUnit.SECONDS);
   if(auth.hasResolution()||auth.getAccessToken()==null)return stop("Google yetkisini Drive ayarından yenileyin");
   String token=auth.getAccessToken(),folder=DriveBackup.id(DriveBackup.folder(c));
   if(folder.isEmpty()||!allowed())return Result.failure();
   if(!prefs.getString("accountId","").equals(DriveBackup.user(token).optString("permissionId")))return stop("Google hesabı değişti; yeniden yetkilendirin");
   DriveBackup.verifyFolder(token,folder);
   String name=null;long size=-1;
   try(Cursor row=c.getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE},null,null,null)){
    if(row!=null&&row.moveToFirst()){name=row.getString(0);size=row.getLong(1);}
   }
   if(name==null||size<=0)return stop("Yerel kayıt bulunamadı");
   if(!allowed())return Result.failure();
   String remoteKey="remote:"+key,remote=prefs.getString(remoteKey,"");
   if(remote.isEmpty()){
    remote=DriveBackup.json(token,"https://www.googleapis.com/drive/v3/files/generateIds?count=1&space=drive","GET",null).getJSONArray("ids").getString(0);
    if(!prefs.edit().putString(remoteKey,remote).commit())return stop("Aktarım kimliği kaydedilemedi");
   }
   if(!allowed())return Result.failure();
   DriveBackup.prefs(c).edit().putString("status","Aktarılıyor: "+name).apply();DriveBackup.notice(c,"Video Drive'a aktarılıyor",true);
   String boundary="cep-"+UUID.randomUUID();
   JSONObject metadata=new JSONObject().put("id",remote).put("name",name).put("parents",new JSONArray().put(folder));
   byte[] prefix=("--"+boundary+"\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n"+metadata+"\r\n--"+boundary+"\r\nContent-Type: video/mp4\r\n\r\n").getBytes(StandardCharsets.UTF_8);
   byte[] suffix=("\r\n--"+boundary+"--\r\n").getBytes(StandardCharsets.UTF_8);
   HttpURLConnection h=(HttpURLConnection)new URL("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&supportsAllDrives=true&fields=id,size,parents").openConnection();active=h;
   int code;
   try{
    h.setConnectTimeout(20000);h.setReadTimeout(60000);h.setInstanceFollowRedirects(false);h.setRequestMethod("POST");h.setDoOutput(true);
    h.setRequestProperty("Authorization","Bearer "+token);h.setRequestProperty("Content-Type","multipart/related; boundary="+boundary);h.setFixedLengthStreamingMode(size+prefix.length+suffix.length);
    try(InputStream in=c.getContentResolver().openInputStream(uri);OutputStream out=h.getOutputStream()){
     if(in==null)throw new FileNotFoundException();
     out.write(prefix);byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1){if(!allowed())throw new InterruptedIOException("Yedekleme durduruldu");out.write(buf,0,n);}
     if(!allowed())throw new InterruptedIOException("Yedekleme durduruldu");out.write(suffix);
    }
    code=h.getResponseCode();
   }finally{active=null;h.disconnect();}
   if(code==409||(code>=200&&code<300)){
    JSONObject check=DriveBackup.json(token,"https://www.googleapis.com/drive/v3/files/"+remote+"?supportsAllDrives=true&fields=id,size,parents,trashed","GET",null);
    if(check.optBoolean("trashed")||check.optLong("size",-1)!=size||!check.getJSONArray("parents").toString().contains("\""+folder+"\""))return stop("Aktarım doğrulanamadı");
    prefs.edit().putBoolean("done:"+key,true).commit();
    if(allowed()){prefs.edit().putString("status","Son başarılı aktarım: "+name).apply();DriveBackup.notice(c,"Drive aktarımı tamamlandı",false);}
    return Result.success();
   }
   if(code==408||code==429||code>=500)throw new IOException("Geçici aktarım hatası");
   return stop("Drive aktarım hatası: HTTP "+code);
  }catch(Exception ex){
   if(!allowed())return Result.failure();
   if(ex instanceof DriveBackup.HttpFailure){int code=((DriveBackup.HttpFailure)ex).code;if(code==401||code==403||code==404)return stop("Drive yetkisi veya klasör erişimi gerekli (HTTP "+code+")");}
   if(getRunAttemptCount()>=4)return stop("Aktarım başarısız; Drive ayarlarını kontrol edin");
   prefs.edit().putString("status","Aktarım bekliyor; yeniden denenecek").apply();DriveBackup.notice(c,"Aktarım bekliyor; yeniden denenecek",false);return Result.retry();
  }
 }
 @Override public void onStopped(){HttpURLConnection h=active;if(h!=null)h.disconnect();super.onStopped();}
}
