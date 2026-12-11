package com.olgun.cepguvenlik;
import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Context;
import android.hardware.biometrics.BiometricPrompt;
import android.hardware.biometrics.BiometricManager;
import android.os.Build;
import android.os.CancellationSignal;
import android.widget.Toast;

final class ArchiveGuard {
 static boolean enabled(Context c){return c.getSharedPreferences("security_options",0).getBoolean("archive_lock",false);}
 static void setEnabled(Context c,boolean value){c.getSharedPreferences("security_options",0).edit().putBoolean("archive_lock",value).apply();}
 static int sensitivity(Context c){return Math.max(0,Math.min(2,c.getSharedPreferences("security_options",0).getInt("sensitivity",1)));}
 static void setSensitivity(Context c,int value){c.getSharedPreferences("security_options",0).edit().putInt("sensitivity",value).apply();}
 static final String[] LEVELS={"Düşük","Orta","Yüksek"};
 static CancellationSignal authenticate(Activity a,Runnable success,Runnable failure){
  KeyguardManager km=a.getSystemService(KeyguardManager.class);
  if(km==null||!km.isDeviceSecure()){
   Toast.makeText(a,"Önce telefonunuzda güvenli ekran kilidi oluşturun.",Toast.LENGTH_LONG).show();failure.run();return null;
  }
  CancellationSignal cancel=new CancellationSignal();
  try{
   BiometricPrompt.Builder builder=new BiometricPrompt.Builder(a).setTitle("Cep Güvenlik • Kimlik doğrulama").setSubtitle("Parmak izi veya cihaz ekran kilidi");
   if(Build.VERSION.SDK_INT>=30)builder.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG|BiometricManager.Authenticators.DEVICE_CREDENTIAL);
   else builder.setDeviceCredentialAllowed(true);
   builder.build().authenticate(cancel,a.getMainExecutor(),new BiometricPrompt.AuthenticationCallback(){
    @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result){if(!a.isFinishing()&&!a.isDestroyed())success.run();}
    @Override public void onAuthenticationError(int code,CharSequence msg){if(!a.isFinishing()&&!a.isDestroyed())failure.run();}
   });
   return cancel;
  }catch(RuntimeException ex){Toast.makeText(a,"Kimlik doğrulama açılamadı.",Toast.LENGTH_SHORT).show();failure.run();return null;}
 }
}
