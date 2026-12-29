package com.arjun.shifthours;

/** Pure transition logic. Only a sustained, confident change produces a transition. */
public final class GeoFenceEngine {
    public static final int UNKNOWN=0, INSIDE=1, OUTSIDE=2;
    public static final long DWELL_MS=60_000, MAX_GAP_MS=120_000, MAX_FIX_AGE_MS=90_000;
    public static final int MIN_RADIUS=50, MAX_RADIUS=5000, DEFAULT_RADIUS=200;
    private final int radius;
    private int stable, candidate=UNKNOWN;
    private long firstElapsed,firstWall,lastCandidateElapsed,lastSample=-1;
    public GeoFenceEngine(int radius,int stable){
        if(radius<MIN_RADIUS||radius>MAX_RADIUS)throw new IllegalArgumentException("Invalid radius");
        this.radius=radius;this.stable=stable==INSIDE||stable==OUTSIDE?stable:UNKNOWN;
    }
    public static boolean validCoordinates(double lat,double lon){
        return Double.isFinite(lat)&&Double.isFinite(lon)&&lat>=-90&&lat<=90&&lon>=-180&&lon<=180;
    }
    public static double distance(double a,double b,double c,double d){
        double lat1=Math.toRadians(a),lat2=Math.toRadians(c);
        double deltaLat=lat2-lat1,deltaLon=Math.toRadians(d-b);
        double x=Math.sin(deltaLat/2)*Math.sin(deltaLat/2)+Math.cos(lat1)*Math.cos(lat2)*Math.sin(deltaLon/2)*Math.sin(deltaLon/2);
        return 6371000d*2*Math.asin(Math.sqrt(Math.min(1,Math.max(0,x))));
    }
    public static final class Event {
        public final int previous,region;
        public final long firstWall;
        Event(int previous,int region,long firstWall){this.previous=previous;this.region=region;this.firstWall=firstWall;}
        public boolean shouldTrigger(){return region==INSIDE || previous==INSIDE&&region==OUTSIDE;}
    }
    public int stable(){return stable;}
    public int candidate(){return candidate;}
    public long candidateRemaining(long elapsed){return candidate==UNKNOWN?0:Math.max(0,DWELL_MS-(elapsed-firstElapsed));}
    public void resetCandidate(){candidate=UNKNOWN;}
    public boolean adequateAccuracy(double accuracy){
        return Double.isFinite(accuracy)&&accuracy>0&&accuracy<=Math.min(100,Math.max(25,radius/2.0));
    }
    public int classify(double distance,double accuracy){
        if(!Double.isFinite(distance)||distance<0||!adequateAccuracy(accuracy))return UNKNOWN;
        if(distance+accuracy<=radius)return INSIDE;
        if(distance-accuracy>=radius+Math.max(30,radius*0.15))return OUTSIDE;
        return UNKNOWN; // Accuracy margin and exit buffer prevent bouncing around the boundary.
    }
    public Event observe(double distance,double accuracy,long elapsed,long wall){
        if(elapsed<=lastSample)return null;
        lastSample=elapsed;
        if(!adequateAccuracy(accuracy)){
            if(candidate!=UNKNOWN&&elapsed-lastCandidateElapsed>MAX_GAP_MS)resetCandidate();
            return null;
        }
        int region=classify(distance,accuracy);
        if(region==UNKNOWN||region==stable){resetCandidate();return null;}
        if(candidate!=region||elapsed-lastCandidateElapsed>MAX_GAP_MS){
            candidate=region;firstElapsed=elapsed;firstWall=wall;lastCandidateElapsed=elapsed;return null;
        }
        lastCandidateElapsed=elapsed;
        if(elapsed-firstElapsed<DWELL_MS)return null;
        Event event=new Event(stable,region,firstWall);
        stable=region;resetCandidate();return event;
    }
}
