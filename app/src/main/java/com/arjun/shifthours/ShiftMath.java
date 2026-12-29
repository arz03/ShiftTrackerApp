package com.arjun.shifthours;
import java.time.*;
import java.util.*;
public final class ShiftMath {
    public static final long HOUR=3600000L, DAY_GOAL=9*HOUR, WEEK_GOAL=45*HOUR;
    public static class Interval {
        public final long start,end;
        public Interval(long start,long end){this.start=start;this.end=Math.max(start,end);}
    }
    public static long overlap(Interval i,long from,long to){
        return Math.max(0,Math.min(i.end,to)-Math.max(i.start,from));
    }
    public static long total(List<Interval> shifts,long active,long now,long from,long to){
        long result=0;
        for(Interval i:shifts)result+=overlap(i,from,to);
        if(active>0)result+=overlap(new Interval(active,now),from,to);
        return result;
    }
    public static long startOfDay(long now,ZoneId zone){
        return Instant.ofEpochMilli(now).atZone(zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli();
    }
    public static long startOfWeek(long now,ZoneId zone){
        LocalDate date=Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
        return date.minusDays(date.getDayOfWeek().getValue()-1).atStartOfDay(zone).toInstant().toEpochMilli();
    }
    public static String validate(List<Interval> shifts,int ignored,long active,long start,long end,long now){
        if(start<=0 || end<=start) return "Tap-out must be after tap-in.";
        if(start>now || end>now) return "Shift times cannot be in the future.";
        for(int i=0;i<shifts.size();i++){
            Interval shift=shifts.get(i);
            if(i!=ignored && start<shift.end && end>shift.start) return "This session overlaps another saved shift.";
        }
        if(active>0 && start<now && end>active) return "This session overlaps your active shift.";
        return null;
    }
    public static String validateActive(List<Interval> shifts,long start,long now){
        if(start<=0 || start>now) return "Tap-in cannot be in the future.";
        for(Interval shift:shifts)
            if(start<shift.end && now>shift.start) return "This start time overlaps a saved shift.";
        return null;
    }
    public static int progress(long actual,long goal){return (int)Math.min(1000,Math.max(0,actual*1000/goal));}
    public static String duration(long ms){long mins=Math.max(0,ms/60000); return (mins/60)+"h "+String.format(Locale.US,"%02d",mins%60)+"m";}
    public static String goalLabel(long ms){
        long minutes=ms/60000;
        if(minutes<60)return minutes+"m";
        return minutes%60==0?minutes/60+"h":duration(ms);
    }
    private ShiftMath(){}
}
