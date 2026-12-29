package com.arjun.shifthours;

import java.util.ArrayList;
import java.util.List;

/** Only for selecting the workplace. No cached point is fed into shift tracking. */
public final class PointChoice {
    public static final long QUICK_MS=12000L, EXTENDED_MS=45000L;
    public static final long FRESH_MS=15000L, MAX_AGE_MS=120000L;
    public static final float MAX_ERROR=200f;
    public static final class Point {
        public final double lat,lon;
        public final float error;
        public final long measured;
        public final String source;
        public Point(double lat,double lon,float error,long measured,String source){
            this.lat=lat;this.lon=lon;this.error=error;this.measured=measured;this.source=source;
        }
        public boolean usable(long now){
            return GeoFenceEngine.validCoordinates(lat,lon) && measured>0 && now>=measured
                && now-measured<=MAX_AGE_MS && error>0 && error<=MAX_ERROR;
        }
        public boolean ready(long now,int radius){
            return usable(now) && now-measured<=FRESH_MS && error<=Math.min(50,radius/2f);
        }
        private double score(long now){
            // Prefer newer positions when the phone may have moved since the last fix.
            return error+(now-measured)/1000.0;
        }
    }
    private final List<Point> offers=new ArrayList<>();
    public void offer(Point point,long now){
        if(point!=null&&point.usable(now))offers.add(point);
    }
    public Point best(long now,int radius){
        Point best=null;
        for(Point p:offers){
            if(!p.usable(now))continue;
            if(best==null || (p.ready(now,radius)&&!best.ready(now,radius))
                || (p.ready(now,radius)==best.ready(now,radius)&&p.score(now)<best.score(now)))best=p;
        }
        return best;
    }
}
