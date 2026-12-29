import com.arjun.shifthours.ShiftMath;
import java.util.*;
import java.time.*;
public class ShiftMathTest {
 static long at(String s){return ZonedDateTime.parse(s+"+05:30[Asia/Kolkata]").toInstant().toEpochMilli();}
 static void eq(long a,long b){if(a!=b)throw new AssertionError(a+" != "+b);}
 public static void main(String[] args){
  long h=ShiftMath.HOUR, now=at("2026-12-17T13:30:00"), start=at("2026-12-17T09:00:00");
  ZoneId zone=ZoneId.of("Asia/Kolkata");
  List<ShiftMath.Interval> history=Arrays.asList(new ShiftMath.Interval(at("2026-12-14T09:00:00"),at("2026-12-14T18:00:00")),new ShiftMath.Interval(at("2026-12-16T09:00:00"),at("2026-12-16T18:00:00")));
  eq(start+9*h,at("2026-12-17T18:00:00"));
  eq(ShiftMath.startOfWeek(now,zone),at("2026-12-14T00:00:00"));
  eq(ShiftMath.total(history,start,now,ShiftMath.startOfDay(now,zone),now),4*h+h/2);
  eq(ShiftMath.total(history,start,now,ShiftMath.startOfWeek(now,zone),now),22*h+h/2);
  eq(ShiftMath.progress(4*h+h/2,9*h),500);
  eq(ShiftMath.progress(22*h+h/2,45*h),500);
  eq(ShiftMath.progress(10*h,9*h),1000);
  long monday=at("2026-12-21T01:00:00"),sunday=at("2026-12-20T23:00:00");
  eq(ShiftMath.total(Collections.emptyList(),sunday,monday,ShiftMath.startOfWeek(monday,zone),monday),h);
  eq(ShiftMath.total(history,0,monday,ShiftMath.startOfWeek(monday,zone),monday),0);
  eq(ShiftMath.overlap(new ShiftMath.Interval(start,start-h),start,now),0);
  if(!ShiftMath.duration(22*h+h/2).equals("22h 30m"))throw new AssertionError();
  System.out.println("All shift calculation tests passed.");
 }
}
