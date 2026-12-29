import com.arjun.shifthours.Period;
import com.arjun.shifthours.ShiftMath;
import com.arjun.shifthours.ShiftMath.Interval;
import com.arjun.shifthours.TimesheetData;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;

public class PeriodTest {
    static void require(boolean test,String message){if(!test)throw new AssertionError(message);}
    public static void main(String[] args){
        ZoneId zone=ZoneId.of("Asia/Kolkata");
        LocalDate monday=LocalDate.of(2026,12,28),today=monday.plusDays(1);
        long midnight=monday.atStartOfDay(zone).toInstant().toEpochMilli(),h=ShiftMath.HOUR;
        long active=midnight+23*h,now=midnight+27*h;
        List<Interval> rows=Arrays.asList(new Interval(midnight+10*h,midnight+18*h),
            new Interval(midnight-h,midnight+2*h),new Interval(midnight-3*h,midnight-h));
        Period week=new Period(Period.WEEK,today,today,rows,zone);
        require(week.from.equals(monday)&&week.to.equals(LocalDate.of(2027,1,3)),"cross-year week");
        require(week.move(-1).equals(monday.minusWeeks(1)),"previous week");
        require(Arrays.equals(Period.week(rows,active,now,zone),new long[]{11*h,3*h,0,0,0,0,0}),"daily bars with overnight work");
        TimesheetData report=new TimesheetData(rows,active,now,week.from,week.to,zone);
        require(report.activeExcluded&&report.total==10*h&&report.rows.size()==2,"completed total");
        require(report.rows.get(0).start==midnight&&report.sourceIndices.equals(Arrays.asList(1,0)),"editor opens original shifts");
        require(rows.get(report.sourceIndices.get(0)).start==midnight-h,"original start intact");
        Period all=new Period(Period.ALL,today,today,rows,zone);
        require(all.from.equals(monday.minusDays(1))&&all.to.equals(today),"all records");
        LocalDate feb=LocalDate.of(2024,2,18);
        Period month=new Period(Period.MONTH,feb,today,rows,zone);
        require(month.to.getDayOfMonth()==29&&month.move(1).equals(LocalDate.of(2024,3,1)),"leap month");
        require(new Period(Period.WEEK,today.plusWeeks(7),today,rows,zone).from.equals(monday),"future navigation");
        System.out.println("Period tests passed");
    }
}
