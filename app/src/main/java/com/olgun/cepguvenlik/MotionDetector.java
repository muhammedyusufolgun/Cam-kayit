package com.olgun.cepguvenlik;

/** Low-resolution luminance comparison, with a fresh baseline during camera warmup. */
public final class MotionDetector {
 private int[] previous;
 private int hits;
 public void baseline(int[] frame){previous=frame.clone();hits=0;}
 /** 0: still; 1: motion evidence; 2: confirmed movement across successive samples. */
 public int update(int[] frame){
  if(previous==null||previous.length!=frame.length){baseline(frame);return 0;}
  int sum=0;
  for(int i=0;i<frame.length;i++)sum+=frame[i]-previous[i];
  int shift=sum/frame.length,changed=0;
  for(int i=0;i<frame.length;i++)if(Math.abs(frame[i]-previous[i]-shift)>=22)changed++;
  previous=frame.clone();
  boolean moving=changed>=frame.length*0.07;
  hits=moving?Math.min(3,hits+1):0;
  return moving?(hits>=2?2:1):0;
 }
}
