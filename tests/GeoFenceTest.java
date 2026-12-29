import com.arjun.shifthours.GeoFenceEngine;
import static com.arjun.shifthours.GeoFenceEngine.*;
public class GeoFenceTest {
 static final long WALL=1_800_000_000_000L;
 static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
 static GeoFenceEngine.Event sample(GeoFenceEngine e,double d,double a,long seconds){
   return e.observe(d,a,seconds*1000,WALL+seconds*1000);
 }
 static void none(GeoFenceEngine e,double d,double a,long seconds,String reason){check(sample(e,d,a,seconds)==null,reason);}
 public static void main(String[] args){
  check(validCoordinates(0.0,0.0),"valid coordinates");
  check(!validCoordinates(91,0.0)&&!validCoordinates(0,181)&&!validCoordinates(Double.NaN,0),"invalid coordinates");
  check(Math.abs(distance(0,0,0.001,0)-111.195)<0.5,"great-circle distance");
  check(distance(0.0,0.0,0.0,0.0)==0,"same location");
  GeoFenceEngine e=new GeoFenceEngine(200,UNKNOWN);
  check(e.classify(180,10)==INSIDE,"confident inside");
  check(e.classify(195,20)==UNKNOWN,"accuracy margin");
  check(e.classify(225,10)==UNKNOWN,"exit hysteresis");
  check(e.classify(260,10)==OUTSIDE,"confident outside");
  check(e.classify(0,115)==UNKNOWN,"reject weak GPS");
  none(e,500,10,0,"initial outside sample");
  none(e,500,10,30,"initial outside dwell");
  GeoFenceEngine.Event baseline=sample(e,500,10,60);
  check(baseline!=null&&baseline.region==OUTSIDE&&!baseline.shouldTrigger(),"initial outside must never tap out");
  none(e,100,10,90,"entry candidate");
  none(e,195,20,120,"near boundary cancels candidate");
  none(e,100,10,150,"new entry");
  none(e,100,10,180,"partial entry");
  GeoFenceEngine.Event arrival=sample(e,100,10,210);
  check(arrival!=null&&arrival.region==INSIDE&&arrival.shouldTrigger()&&arrival.firstWall==WALL+150_000,"arrival confirmed and timestamped at first reliable reading");
  none(e,100,10,240,"no duplicate arrival even after manual tap-out");
  none(e,100,10,300,"still no duplicate");
  none(e,270,10,330,"exit candidate");
  none(e,225,10,360,"buffer cancels exit");
  none(e,270,10,390,"new exit candidate");
  none(e,270,10,420,"partial exit");
  GeoFenceEngine.Event departure=sample(e,300,10,450);
  check(departure!=null&&departure.previous==INSIDE&&departure.region==OUTSIDE&&departure.shouldTrigger(),"confirmed departure");
  none(e,350,10,500,"no duplicate departure");
  none(e,30,10,520,"candidate after departure");
  none(e,30,10,700,"too much gap resets dwell");
  none(e,30,10,730,"new dwell");
  GeoFenceEngine.Event reentry=sample(e,30,10,760);
  check(reentry!=null&&reentry.region==INSIDE,"reentry");
  GeoFenceEngine restore=new GeoFenceEngine(200,INSIDE);
  none(restore,10,10,0,"restored inside not duplicate");
  none(restore,400,10,30,"restored exit candidate");
  none(restore,400,10,20,"ignore out-of-order fix");
  GeoFenceEngine.Event restoredExit=sample(restore,400,10,90);
  check(restoredExit!=null&&restoredExit.shouldTrigger(),"exit survives saved region restoration");
  GeoFenceEngine weak=new GeoFenceEngine(50,UNKNOWN);
  none(weak,0,60,0,"reject weak fix at small radius");
  none(weak,0,60,120,"weak fix does not trigger");
  none(weak,0,10,150,"strong fix starts dwell");
  check(sample(weak,0,10,210)!=null,"small zone valid");
  System.out.println("All geofence validation, boundary, dwell, duplicate, restart and weak-fix tests passed.");
 }
}
