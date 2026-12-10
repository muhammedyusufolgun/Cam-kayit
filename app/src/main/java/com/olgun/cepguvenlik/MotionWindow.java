package com.olgun.cepguvenlik;

/** Independent per-camera recording policy. Times are monotonic milliseconds. */
public final class MotionWindow {
 public static final int NONE=0,START=1,STOP=2;
 public static final long QUIET_MS=2000;
 private long lastMovement=-1;
 public int sample(int evidence,long now,boolean recording,boolean finalizing){
  if(evidence>0)lastMovement=now;
  if(finalizing)return NONE;
  if(recording)return lastMovement>=0&&now-lastMovement>=QUIET_MS?STOP:NONE;
  return evidence>=2?START:NONE;
 }
}
