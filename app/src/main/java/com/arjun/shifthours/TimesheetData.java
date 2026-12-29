package com.arjun.shifthours;

import java.time.*;
import java.util.*;

/** Report rows use completed intervals clipped to the selected calendar-day range. */
public final class TimesheetData {
    public final LocalDate from,to;
    public final ZoneId zone;
    public final List<ShiftMath.Interval> rows;
    // Parallel to rows so editing a clipped range always opens the original session.
    public final List<Integer> sourceIndices;
    public final long total;
    public final boolean activeExcluded;
    public TimesheetData(List<ShiftMath.Interval> shifts,long active,long now,LocalDate from,LocalDate to,ZoneId zone){
        if(to.isBefore(from))throw new IllegalArgumentException("End date must be on or after start date.");
        this.from=from;this.to=to;this.zone=zone;
        long start=from.atStartOfDay(zone).toInstant().toEpochMilli();
        long end=to.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
        ArrayList<ShiftMath.Interval> selected=new ArrayList<>();
        IdentityHashMap<ShiftMath.Interval,Integer> origins=new IdentityHashMap<>();
        long sum=0;
        for(int index=0;index<shifts.size();index++){
            ShiftMath.Interval shift=shifts.get(index);
            long a=Math.max(start,shift.start),b=Math.min(end,shift.end);
            // Keep zero-minute historical tap-outs if they fall within the range.
            if(b>a || (shift.start==shift.end && shift.start>=start && shift.start<end)){
                ShiftMath.Interval row=new ShiftMath.Interval(a,b);
                selected.add(row);origins.put(row,index);sum+=b-a;
            }
        }
        selected.sort(Comparator.comparingLong(i->i.start));
        ArrayList<Integer> indices=new ArrayList<>();
        for(ShiftMath.Interval row:selected)indices.add(origins.get(row));
        sourceIndices=Collections.unmodifiableList(indices);
        rows=Collections.unmodifiableList(selected);total=sum;
        activeExcluded=active>0 && active<end && now>start;
    }
}
