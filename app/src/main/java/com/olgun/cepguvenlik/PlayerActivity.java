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
import java.util.Locale;

public class PlayerActivity extends Activity {
 private VideoView video;
 private Button playButton;
 private SeekBar progress;
 private TextView elapsed;
 private boolean prepared=false,foreground=false,play=true,dragging=false;
 private int position;
 private final Handler handler=new Handler(Looper.getMainLooper());
 private final Runnable ticker=new Runnable(){public void run(){
  if(!foreground)return;
  try{
   if(prepared&&!dragging){
    progress.setProgress(video.getCurrentPosition());
    elapsed.setText(formatDuration(video.getCurrentPosition())+" / "+formatDuration(video.getDuration()));
   }
   updateButton();
  }catch(RuntimeException ex){playbackFailed(ex);return;}
  handler.postDelayed(this,250);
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
  getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
  getWindow().setStatusBarColor(Color.WHITE);
  getWindow().setNavigationBarColor(Color.WHITE);
  if(Build.VERSION.SDK_INT>=30){
   getWindow().setDecorFitsSystemWindows(false);
   WindowInsetsController controller=getWindow().getInsetsController();
   if(controller!=null){
    controller.show(WindowInsets.Type.systemBars());
    controller.setSystemBarsAppearance(WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
   }
  }else getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR|View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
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
  video=new VideoView(this);frame.addView(video,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
  LinearLayout controls=new LinearLayout(this);controls.setGravity(Gravity.CENTER_VERTICAL);controls.setPadding(dp(8),0,dp(8),0);
  playButton=new Button(this);playButton.setAllCaps(false);playButton.setText("Duraklat");playButton.setEnabled(false);
  controls.addView(playButton,new LinearLayout.LayoutParams(-2,dp(44)));
  progress=new SeekBar(this);progress.setEnabled(false);controls.addView(progress,new LinearLayout.LayoutParams(0,dp(44),1));
  elapsed=label("00:00 / 00:00",12,Color.BLACK,true);elapsed.setSingleLine(true);controls.addView(elapsed,new LinearLayout.LayoutParams(-2,-2));
  root.addView(controls,new LinearLayout.LayoutParams(-1,dp(48)));
  setContentView(root);root.requestApplyInsets();
  if(state!=null){position=state.getInt("position");play=state.getBoolean("play",true);}
  if(getIntent().getData()==null){finish();return;}
  playButton.setOnClickListener(v->{
   if(!prepared)return;
   if(video.isPlaying()){video.pause();play=false;}
   else{if(video.getCurrentPosition()>=video.getDuration()-250)video.seekTo(0);play=true;video.start();}
   updateButton();
  });
  progress.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
   public void onStartTrackingTouch(SeekBar s){dragging=true;}
   public void onProgressChanged(SeekBar s,int value,boolean user){if(user)elapsed.setText(formatDuration(value)+" / "+formatDuration(video.getDuration()));}
   public void onStopTrackingTouch(SeekBar s){video.seekTo(s.getProgress());dragging=false;}
  });
  video.setOnPreparedListener(mp->{prepared=true;progress.setMax(Math.max(0,video.getDuration()));progress.setEnabled(true);playButton.setEnabled(true);video.seekTo(position);if(play&&foreground)video.start();updateButton();});
  video.setOnCompletionListener(mp->{play=false;position=video.getDuration();updateButton();});
  video.setOnErrorListener((mp,a,b)->{Toast.makeText(this,"Video oynatılamadı.",Toast.LENGTH_SHORT).show();finish();return true;});
  try{video.setVideoURI(getIntent().getData());}catch(RuntimeException ex){playbackFailed(ex);}
 }
 private void playbackFailed(RuntimeException ex){
  Log.e("CepGuvenlik","Playback failed",ex);prepared=false;foreground=false;handler.removeCallbacks(ticker);
  if(!isFinishing()){Toast.makeText(this,"Video açılamadı. Dosya bozuk veya erişilemiyor olabilir.",Toast.LENGTH_LONG).show();finish();}
 }
 private void updateButton(){if(prepared)playButton.setText(video.isPlaying()?"Duraklat":"Oynat");}
 @Override protected void onPause(){foreground=false;handler.removeCallbacks(ticker);if(prepared)try{position=video.getCurrentPosition();play=video.isPlaying();video.pause();}catch(RuntimeException ex){Log.w("CepGuvenlik","Pause failed",ex);}super.onPause();}
 @Override protected void onResume(){super.onResume();foreground=true;if(prepared)try{video.seekTo(position);if(play)video.start();}catch(RuntimeException ex){playbackFailed(ex);return;}handler.removeCallbacks(ticker);handler.post(ticker);}
 @Override protected void onDestroy(){handler.removeCallbacks(ticker);if(video!=null)try{video.stopPlayback();}catch(RuntimeException ex){Log.w("CepGuvenlik","Player release failed",ex);}super.onDestroy();}
 @Override protected void onSaveInstanceState(Bundle state){state.putInt("position",prepared?video.getCurrentPosition():position);state.putBoolean("play",play);super.onSaveInstanceState(state);}
}
