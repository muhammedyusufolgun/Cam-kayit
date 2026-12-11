package com.olgun.cepguvenlik;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.util.Log;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.concurrent.atomic.AtomicBoolean;

public final class CrashDiagnostics extends Application {
 private static volatile String stage="Uygulama başlatılıyor";
 private static final AtomicBoolean writing=new AtomicBoolean(false);
 public static void stage(String value){stage=value;}
 public static SharedPreferences preferences(Context c){return c.getSharedPreferences("diagnostics",MODE_PRIVATE);}
 @Override public void onCreate(){
  super.onCreate();
  // Remove obsolete cloud settings from earlier versions, not local videos.
  deleteSharedPreferences("drive_settings");
  android.app.NotificationManager notifications=getSystemService(android.app.NotificationManager.class);
  if(notifications!=null){notifications.cancel(52);notifications.deleteNotificationChannel("drive_backup_visible");}
  final Thread.UncaughtExceptionHandler previous=Thread.getDefaultUncaughtExceptionHandler();
  Thread.setDefaultUncaughtExceptionHandler((thread,error)->{
   try{
    if(writing.compareAndSet(false,true)){
     StringWriter buffer=new StringWriter();
     PrintWriter writer=new PrintWriter(buffer);
     error.printStackTrace(writer);writer.flush();
     String trace=buffer.toString();
     if(trace.length()>24000)trace=trace.substring(0,24000);
     String version="3.2";
     String report="Cep Guvenlik • Java çökmesi\nSürüm: "+version+
       "\nTarih: "+new java.util.Date()+"\nAndroid API: "+Build.VERSION.SDK_INT+
       "\nCihaz: "+Build.MANUFACTURER+" "+Build.MODEL+
       "\nSon işlem: "+stage+"\nİş parçacığı: "+thread.getName()+
       "\nHata: "+error.getClass().getName()+"\n\n"+trace;
     preferences(this).edit().putString("fullCrash",report).putLong("fullCrashTime",System.currentTimeMillis()).commit();
    }
   }catch(Throwable diagnosticError){Log.e("CepGuvenlik","Crash diagnostic could not be written",diagnosticError);}
   finally{
    if(previous!=null)previous.uncaughtException(thread,error);
    else{android.os.Process.killProcess(android.os.Process.myPid());System.exit(10);}
   }
  });
 }
}
