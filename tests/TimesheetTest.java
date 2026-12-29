import com.arjun.shifthours.*;
import java.time.*;
import java.util.*;
public class TimesheetTest {
 static final ZoneId Z=ZoneId.of("Asia/Kolkata");
 static long at(String s){return LocalDateTime.parse(s).atZone(Z).toInstant().toEpochMilli();}
 static ShiftMath.Interval shift(String a,String b){return new ShiftMath.Interval(at(a),at(b));}
 static void check(boolean value,String problem){if(!value)throw new AssertionError(problem);}
 public static void main(String[] args){
  long now=at("2026-12-29T15:00:00"),h=ShiftMath.HOUR;
  List<ShiftMath.Interval> shifts=new ArrayList<>(Arrays.asList(
      shift("2026-12-28T09:00","2026-12-28T18:00"),
      shift("2026-12-26T23:00","2026-12-27T02:00"),
      shift("2026-12-27T09:00","2026-12-27T18:00")));
  long active=at("2026-12-29T09:00");
  check(ShiftMath.validate(shifts,-1,active,at("2026-12-25T09:00"),at("2026-12-25T18:00"),now)==null,"backdated addition");
  check(ShiftMath.validate(shifts,-1,active,at("2026-12-28T10:00"),at("2026-12-28T11:00"),now)!=null,"reject overlap");
  check(ShiftMath.validate(shifts,0,active,at("2026-12-28T08:00"),at("2026-12-28T18:00"),now)==null,"edit ignores original");
  check(ShiftMath.validate(shifts,-1,active,at("2026-12-29T10:00"),at("2026-12-29T11:00"),now)!=null,"reject active overlap");
  check(ShiftMath.validate(shifts,-1,active,at("2026-12-29T14:00"),at("2026-12-29T18:00"),now)!=null,"reject future");
  check(ShiftMath.validate(shifts,-1,0,now,now-1,now)!=null,"reject inverted interval");
  check(ShiftMath.validate(shifts,-1,0,at("2026-12-28T18:00"),at("2026-12-28T19:00"),now)==null,"adjacent non-overlapping");
  check(ShiftMath.validateActive(shifts,at("2026-12-29T08:30"),now)==null,"active correction");
  check(ShiftMath.validateActive(shifts,at("2026-12-28T17:00"),now)!=null,"active conflicts with saved shift");
  TimesheetData report=new TimesheetData(shifts,active,now,LocalDate.parse("2026-12-27"),LocalDate.parse("2026-12-29"),Z);
  check(report.rows.size()==3,"range selection");
  check(report.rows.get(0).start==at("2026-12-27T00:00"),"clip overnight to midnight");
  check(report.total==20*h,"sum completed rows");
  check(report.activeExcluded,"ongoing shift warning");
  check(report.rows.get(1).start<report.rows.get(2).start,"chronological order");
  TimesheetData empty=new TimesheetData(shifts,0,now,LocalDate.parse("2026-12-25"),LocalDate.parse("2026-12-25"),Z);
  check(empty.total==0 && empty.rows.isEmpty(),"empty timesheet");
  check(!empty.activeExcluded,"no active shift");
  System.out.println("All session validation and PDF report-data tests passed.");
 }
}
