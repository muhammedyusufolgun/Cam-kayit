package com.olgun.cepguvenlik;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.Insets;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.*;
import android.widget.*;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.common.PlaybackException;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;
import java.util.Locale;

public class PlayerActivity extends Activity {
 private PlayerView video;
 private ExoPlayer player;
 private Button playButton;
 private SeekBar progress;
 private TextView elapsed;
 private boolean play=true,dragging=false,foreground=false,failed=false,authorized=false,authPending=false;
 private android.os.CancellationSignal authentication;
 private LinearLayout playerRoot;
 private long position;
 private final Handler handler=new Handler(Looper.getMainLooper());
 private final Runnable ticker=new Runnable(){public void run(){
  if(!foreground||failed)return;
  if(player!=null)try{updateControls();}catch(RuntimeException ex){playbackFailed("Oynatma işlemi başarısız",ex);}
  if(foreground&&!failed)handler.postDelayed(this,250);
 }};
 public static String formatDuration(long ms){
  long seconds=Math.max(0,ms)/1000;
  return String.format(Locale.ROOT,"%02d:%02d",seconds/60,seconds%60);
 }
 private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
 private TextView label(String text,int size,int color,boolean bold){
  TextView t=new TextView(this);t.setText(text);t.setTextSize(size);t.setTextColor(color);
  if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;
 }
 @Override public void onCreate(Bundle state){
  super.onCreate(state);
  CrashDiagnostics.stage("Video oynatma ekranı açılıyor");
  if(getIntent().getData()==null){finish();return;}
  if(MotionService.running){Toast.makeText(this,"Video oynatmadan önce kamera izlemeyi durdurun.",Toast.LENGTH_LONG).show();finish();return;}
  getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON|WindowManager.LayoutParams.FLAG_SECURE);
  getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
  getWindow().setStatusBarColor(Color.WHITE);
  getWindow().setNavigationBarColor(Color.WHITE);
  // Create the decor before changing window configuration. Never query
  // PhoneWindow.getInsetsController() before the content view is attached.
  getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
  if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
  else getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR|View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
  LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(Color.WHITE);
  root.setOnApplyWindowInsetsListener((v,insets)->{
   int left,top,right,bottom;
   if(Build.VERSION.SDK_INT>=30){
    Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
    left=bars.left;top=bars.top;right=bars.right;bottom=bars.bottom;
   }else {left=insets.getSystemWindowInsetLeft();top=insets.getSystemWindowInsetTop();right=insets.getSystemWindowInsetRight();bottom=insets.getSystemWindowInsetBottom();}
   v.setPadding(left,top,right,bottom+dp(24));
   return insets;
  });
  LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);header.setBackgroundColor(Color.BLACK);
  TextView back=label("‹",30,Color.WHITE,true);back.setGravity(Gravity.CENTER);back.setContentDescription("Geri");back.setOnClickListener(v->finish());header.addView(back,new LinearLayout.LayoutParams(dp(44),dp(48)));
  TextView title=label("Cep Güvenlik Kaydı",18,Color.WHITE,true);title.setGravity(Gravity.CENTER);header.addView(title,new LinearLayout.LayoutParams(0,dp(48),1));
  Space end=new Space(this);header.addView(end,new LinearLayout.LayoutParams(dp(44),1));
  root.addView(header,new LinearLayout.LayoutParams(-1,dp(48)));
  String name=getIntent().getStringExtra("title");
  if(name!=null&&!name.isEmpty()){
   TextView file=label(name,13,Color.BLACK,true);file.setGravity(Gravity.CENTER);file.setPadding(dp(8),dp(6),dp(8),dp(6));root.addView(file,new LinearLayout.LayoutParams(-1,-2));
  }
  FrameLayout frame=new FrameLayout(this);frame.setBackgroundColor(Color.BLACK);
  LinearLayout.LayoutParams area=new LinearLayout.LayoutParams(-1,0,1);area.setMargins(dp(8),dp(4),dp(8),dp(4));root.addView(frame,area);

  video=new PlayerView(this);video.setUseController(false);frame.addView(video,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
  LinearLayout controls=new LinearLayout(this);controls.setGravity(Gravity.CENTER_VERTICAL);controls.setPadding(dp(8),0,dp(8),0);
  playButton=new Button(this);playButton.setAllCaps(false);playButton.setText("Oynat");playButton.setEnabled(false);
  controls.addView(playButton,new LinearLayout.LayoutParams(-2,dp(44)));
  progress=new SeekBar(this);progress.setEnabled(false);controls.addView(progress,new LinearLayout.LayoutParams(0,dp(44),1));
  elapsed=label("00:00 / 00:00",12,Color.BLACK,true);elapsed.setSingleLine(true);controls.addView(elapsed,new LinearLayout.LayoutParams(-2,-2));
  root.addView(controls,new LinearLayout.LayoutParams(-1,dp(48)));
  playerRoot=root;
  if(ArchiveGuard.enabled(this))root.setVisibility(View.INVISIBLE);
  setContentView(root);
  root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
   @Override public void onViewAttachedToWindow(View v){v.post(()->showSystemBars(v));}
   @Override public void onViewDetachedFromWindow(View v){}
  });
  root.post(()->showSystemBars(root));
  if(state!=null){position=state.getLong("position",0);play=state.getBoolean("play",true);}
  playButton.setOnClickListener(v->{
   if(player==null||failed)return;
   try{if(player.getPlayWhenReady()&&player.getPlaybackState()!=Player.STATE_ENDED){player.pause();}
   else{if(player.getPlaybackState()==Player.STATE_ENDED)player.seekTo(0);player.play();}updateControls();}
   catch(RuntimeException ex){playbackFailed("Oynatma işlemi başarısız",ex);}
  });
  progress.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
   public void onStartTrackingTouch(SeekBar s){dragging=true;}
   public void onProgressChanged(SeekBar s,int value,boolean user){if(user&&player!=null)elapsed.setText(formatDuration(value)+" / "+formatDuration(player.getDuration()));}
   public void onStopTrackingTouch(SeekBar s){dragging=false;if(player!=null)try{player.seekTo(s.getProgress());}catch(RuntimeException ex){playbackFailed("Video konumu değiştirilemedi",ex);}}
  });
 }
 private void showSystemBars(View attached){
  if(isFinishing()||isDestroyed()||!attached.isAttachedToWindow())return;
  try{
   if(Build.VERSION.SDK_INT>=30){
    // View-based lookup is safe once attached and can legitimately be null.
    WindowInsetsController controller=attached.getWindowInsetsController();
    if(controller!=null){
     controller.show(WindowInsets.Type.systemBars());
     int appearance=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
     controller.setSystemBarsAppearance(appearance,appearance);
    }
   }
   attached.requestApplyInsets();
  }catch(RuntimeException ex){Log.w("CepGuvenlik","System bars configuration unavailable",ex);}
 }
 @Override public void onWindowFocusChanged(boolean focus){
  super.onWindowFocusChanged(focus);
  if(focus){View decor=getWindow().getDecorView();if(decor!=null)showSystemBars(decor);}
 }
 private void initialize(){
  if(player!=null||failed||isFinishing()||video==null||(ArchiveGuard.enabled(this)&&!authorized))return;
  try{
   CrashDiagnostics.stage("Media3 oynatıcı hazırlanıyor");
   player=new ExoPlayer.Builder(this).build();
   player.addListener(new Player.Listener(){
    @Override public void onPlayerError(PlaybackException error){playbackFailed("Video açılamadı: "+error.getErrorCodeName(),error);}
   });
   video.setPlayer(player);
   player.setMediaItem(MediaItem.fromUri(getIntent().getData()));
   player.seekTo(position);player.setPlayWhenReady(play);player.prepare();CrashDiagnostics.stage("Video oynatılıyor");
  }catch(RuntimeException | LinkageError ex){playbackFailed("Video oynatıcı başlatılamadı",ex);}
 }
 private void updateControls(){
  if(player==null)return;
  long total=player.getDuration(),current=player.getCurrentPosition();
  boolean ready=total!=C.TIME_UNSET&&total>=0;
  progress.setEnabled(ready);
  if(!dragging){progress.setMax(ready?(int)Math.min(Integer.MAX_VALUE,total):0);progress.setProgress((int)Math.min(Integer.MAX_VALUE,Math.max(0,current)));elapsed.setText(formatDuration(current)+" / "+formatDuration(ready?total:0));}
  playButton.setEnabled(player.getPlaybackState()!=Player.STATE_IDLE);
  playButton.setText(player.getPlayWhenReady()&&player.getPlaybackState()!=Player.STATE_ENDED?"Duraklat":"Oynat");
 }
 private void playbackFailed(String message,Throwable error){
  if(failed)return;
  failed=true;Log.e("CepGuvenlik",message,error);handler.removeCallbacks(ticker);
  if(!isFinishing()){Toast.makeText(this,message,Toast.LENGTH_LONG).show();finish();}
 }
 private void releasePlayer(){
  ExoPlayer old=player;player=null;
  if(old==null)return;
  try{position=old.getCurrentPosition();play=old.getPlayWhenReady()&&old.getPlaybackState()!=Player.STATE_ENDED;}catch(RuntimeException ex){Log.w("CepGuvenlik","Read playback state",ex);}
  try{video.setPlayer(null);}catch(RuntimeException ex){Log.w("CepGuvenlik","Detach player",ex);}
  try{old.release();}catch(RuntimeException ex){Log.w("CepGuvenlik","Release player",ex);}
 }
 @Override protected void onStart(){super.onStart();if(!ArchiveGuard.enabled(this))initialize();}
 @Override protected void onResume(){super.onResume();foreground=true;if(ArchiveGuard.enabled(this)&&!authorized&&!authPending){authPending=true;authentication=ArchiveGuard.authenticate(this,()->{authPending=false;authorized=true;playerRoot.setVisibility(View.VISIBLE);initialize();},()->{authPending=false;finish();});}handler.removeCallbacks(ticker);handler.post(ticker);}
 @Override protected void onPause(){foreground=false;handler.removeCallbacks(ticker);if(player!=null){play=player.getPlayWhenReady();player.pause();}super.onPause();}
 @Override protected void onStop(){boolean resume=play;releasePlayer();play=resume;authorized=false;if(ArchiveGuard.enabled(this)&&playerRoot!=null)playerRoot.setVisibility(View.INVISIBLE);super.onStop();}
 @Override protected void onDestroy(){if(authentication!=null)authentication.cancel();handler.removeCallbacks(ticker);releasePlayer();super.onDestroy();}
 @Override protected void onSaveInstanceState(Bundle state){state.putLong("position",player!=null?player.getCurrentPosition():position);state.putBoolean("play",play);super.onSaveInstanceState(state);}
}
