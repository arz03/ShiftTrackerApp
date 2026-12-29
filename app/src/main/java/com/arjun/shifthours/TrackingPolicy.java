package com.arjun.shifthours;

import java.time.*;

/** Local calendar rules. Monday is bit zero. Overnight windows belong to their start day. */
public final class TrackingPolicy {
    public static final int SAVER=0, BALANCED=1, HIGH=2;
    public static final int UNKNOWN=0, STILL=1, WALK=2, BIKE=3, DRIVE=4;
    public static final String[] MODES={"Battery Saver","Balanced","High Accuracy"};
    public static final String[] MOTIONS={"Unknown","Still","Walking or running","Cycling","In vehicle"};
    public final int mode,days,start,end;
    public final boolean schedule,motion;

    public TrackingPolicy(int mode,boolean schedule,int days,int start,int end,boolean motion){
        this.mode=mode;this.schedule=schedule;this.days=days;
        this.start=start;this.end=end;this.motion=motion;
    }
    private boolean selected(LocalDate d){return (days & (1<<(d.getDayOfWeek().getValue()-1)))!=0;}
    private ZonedDateTime boundary(LocalDate d,int minute,ZoneId z){
        return d.atTime(minute/60,minute%60).atZone(z);
    }
    private ZonedDateTime close(LocalDate day,ZoneId zone){
        return boundary(end<=start?day.plusDays(1):day,end,zone);
    }
    private LocalDate window(ZonedDateTime now){
        for(int i=0;i<=1;i++){
            LocalDate day=now.toLocalDate().minusDays(i);
            if(selected(day)&&!now.isBefore(boundary(day,start,now.getZone()))&&now.isBefore(close(day,now.getZone())))return day;
        }
        return null;
    }
    public boolean awake(ZonedDateTime now,boolean active){
        return active||!schedule||window(now)!=null;
    }
    public boolean quiet(ZonedDateTime now){
        if(!schedule)return false;
        LocalDate day=window(now);
        return day!=null && !now.isBefore(boundary(day,start,now.getZone()).plusHours(3))
            &&now.isBefore(close(day,now.getZone()).minusHours(4));
    }
    public long nextChange(ZonedDateTime now){
        if(!schedule)return 0;
        LocalDate current=window(now);
        if(current!=null)return close(current,now.getZone()).toInstant().toEpochMilli();
        for(int i=0;i<=7;i++){
            LocalDate d=now.toLocalDate().plusDays(i);
            ZonedDateTime opening=boundary(d,start,now.getZone());
            if(selected(d)&&opening.isAfter(now))return opening.toInstant().toEpochMilli();
        }
        return 0;
    }
    /** The distance tiers start at the fence edge, including for large workplaces. */
    public static int seconds(double distance,double accuracy,int radius,boolean confirming,
                              int motion,boolean justMoved,boolean quiet) {
        if(confirming)return 10;
        if(distance<0||!Double.isFinite(distance))return 20;
        double edge=distance-radius;
        if(Math.abs(edge)<=Math.max(50,Math.min(accuracy,100)))return 15;
        if(justMoved)return 20;
        boolean moving=motion>=WALK;
        if(edge<0){
            if(moving)return 20;
            return motion==STILL||quiet?600:120;
        }
        if(moving)return edge<1000?20:edge<5000?60:180;
        if(edge<1000)return 60;
        if(edge<=5000)return 300;
        return 900;
    }
    public static boolean acceptEvent(boolean enabled,boolean awake,int generation,int received,
                                      long at,long started,long previous,long now){
        return enabled&&awake&&generation==received&&at>=started&&at>previous&&at<=now&&now-at<=600_000;
    }
}
