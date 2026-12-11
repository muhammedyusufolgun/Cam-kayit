import com.olgun.cepguvenlik.MotionDetector;
import com.olgun.cepguvenlik.MotionWindow;
import java.util.Arrays;
public class MotionPolicyTest {
 private static void eq(int expected,int actual){if(expected!=actual)throw new AssertionError(expected+" != "+actual);}
 public static void main(String[] args){
  MotionDetector d=new MotionDetector(); int[] a=new int[768], b=new int[768], c=new int[768];
  Arrays.fill(b,0,100,100);Arrays.fill(c,100,200,100);
  d.baseline(a);eq(0,d.update(a));eq(1,d.update(b));eq(2,d.update(c));eq(0,d.update(c));
  MotionWindow front=new MotionWindow(),back=new MotionWindow();
  eq(0,front.sample(0,1000,false,false));eq(0,front.sample(1,1200,false,false));
  eq(1,front.sample(2,1400,false,false));eq(0,back.sample(0,1400,false,false));
  eq(0,front.sample(0,2000,true,false));eq(0,front.sample(1,3000,true,false));
  eq(0,front.sample(0,4999,true,false));eq(2,front.sample(0,5000,true,false));
  eq(0,front.sample(2,5100,true,true));eq(1,front.sample(2,5300,false,false));
  eq(1,back.sample(2,5300,false,false));
  int[] subtle=new int[768];Arrays.fill(subtle,0,45,20);
  MotionDetector low=new MotionDetector(0),high=new MotionDetector(2);
  low.baseline(a);high.baseline(a);eq(0,low.update(subtle));eq(1,high.update(subtle));
  System.out.println("Motion policy tests passed");
 }
}
