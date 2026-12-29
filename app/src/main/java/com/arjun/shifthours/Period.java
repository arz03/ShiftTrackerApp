package com.arjun.shifthours;
import java.time.*;
import java.util.*;

public final class Period {
    public static final int WEEK=0, MONTH=1, ALL=2;
    public final LocalDate from,to;
    public final int kind;
    public Period(int kind,LocalDate anchor,LocalDate today,List<ShiftMath.Interval> list,ZoneId zone){
        this.kind=kind;
        LocalDate date=anchor.isAfter(today)?today:anchor;
        if(kind==WEEK){from=date.minusDays(date.getDayOfWeek().getValue()-1);to=from.plusDays(6);}
        else if(kind==MONTH){from=date.withDayOfMonth(1);to=date.withDayOfMonth(date.lengthOfMonth());}
        else{
            LocalDate first=today;
            for(ShiftMath.Interval i:list){
                LocalDate d=Instant.ofEpochMilli(i.start).atZone(zone).toLocalDate();
                if(d.isBefore(first))first=d;
            }
            from=first;to=today;
        }
    }
    public LocalDate move(int dir){return kind==MONTH?from.plusMonths(dir):from.plusWeeks(dir);}
    public static long[] week(List<ShiftMath.Interval> list,long active,long now,ZoneId zone){
        LocalDate d=Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
        LocalDate monday=d.minusDays(d.getDayOfWeek().getValue()-1);
        long[] result=new long[7];
        for(int i=0;i<7;i++){
            long a=monday.plusDays(i).atStartOfDay(zone).toInstant().toEpochMilli();
            long b=monday.plusDays(i+1).atStartOfDay(zone).toInstant().toEpochMilli();
            result[i]=ShiftMath.total(list,active,now,a,Math.min(now,b));
        }
        return result;
    }
}
