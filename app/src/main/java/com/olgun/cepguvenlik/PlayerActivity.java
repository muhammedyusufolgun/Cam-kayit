package com.olgun.cepguvenlik;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.*;
import android.widget.*;

public class PlayerActivity extends Activity {
 private VideoView video;
 private int position;
 private boolean play=true;
 @Override public void onCreate(Bundle state){
  super.onCreate(state);
  getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  FrameLayout frame=new FrameLayout(this);frame.setBackgroundColor(Color.BLACK);
  video=new VideoView(this);FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER);frame.addView(video,p);
  setContentView(frame);immersive();
  if(state!=null){position=state.getInt("position");play=state.getBoolean("play",true);}
  if(getIntent().getData()==null){finish();return;}
  MediaController controller=new MediaController(this);controller.setAnchorView(video);video.setMediaController(controller);
  video.setOnPreparedListener(mp->{video.seekTo(position);if(play)video.start();});
  video.setOnErrorListener((mp,a,b)->{Toast.makeText(this,"Video oynatılamadı.",Toast.LENGTH_SHORT).show();finish();return true;});
  video.setVideoURI(getIntent().getData());
 }
 private void immersive(){getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);}
 @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(focus)immersive();}
 @Override protected void onPause(){position=video.getCurrentPosition();play=video.isPlaying();video.pause();super.onPause();}
 @Override protected void onResume(){super.onResume();if(video!=null&&position>0){video.seekTo(position);if(play)video.start();}}
 @Override protected void onSaveInstanceState(Bundle state){state.putInt("position",video.getCurrentPosition());state.putBoolean("play",video.isPlaying());super.onSaveInstanceState(state);}
}
