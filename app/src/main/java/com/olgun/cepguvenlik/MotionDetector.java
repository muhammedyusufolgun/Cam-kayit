package com.olgun.cepguvenlik;

/** Low-resolution luminance comparison, with a fresh baseline during camera warmup. */
public final class MotionDetector {
 private int[] previous;
 private int hits;
 private final int pixelThreshold;
 private final double changedFraction;
 public MotionDetector(){this(1);}
 public MotionDetector(int sensitivity){pixelThreshold=sensitivity==0?30:sensitivity==2?15:22;changedFraction=sensitivity==0?0.12:sensitivity==2?0.04:0.07;}
 public void baseline(int[] frame){previous=frame.clone();hits=0;}
 /** 0: still; 1: motion evidence; 2: confirmed movement across successive samples. */
 public int update(int[] frame){
  if(previous==null||previous.length!=frame.length){baseline(frame);return 0;}
  int sum=0;
  for(int i=0;i<frame.length;i++)sum+=frame[i]-previous[i];
  int shift=sum/frame.length,changed=0;
  for(int i=0;i<frame.length;i++)if(Math.abs(frame[i]-previous[i]-shift)>=pixelThreshold)changed++;
  previous=frame.clone();
  boolean moving=changed>=frame.length*changedFraction;
  hits=moving?Math.min(3,hits+1):0;
  return moving?(hits>=2?2:1):0;
 }
}
