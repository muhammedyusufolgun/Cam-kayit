package com.olgun.cepguvenlik;

/** Low-resolution luminance comparison. Uniform light changes are discounted. */
public final class MotionDetector {
 private int[] previous;
 private int hits;
 public boolean update(int[] frame){
  if(previous==null||previous.length!=frame.length){previous=frame.clone();return false;}
  int sum=0;
  for(int i=0;i<frame.length;i++)sum+=frame[i]-previous[i];
  int shift=sum/frame.length,changed=0;
  for(int i=0;i<frame.length;i++)if(Math.abs(frame[i]-previous[i]-shift)>=22)changed++;
  previous=frame.clone();
  if(changed>=frame.length*0.07)hits=Math.min(3,hits+1);else hits=Math.max(0,hits-1);
  return hits>=2;
 }
}
