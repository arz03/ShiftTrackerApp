package com.arjun.shifthours;

import android.location.*;
import android.os.*;
import java.util.*;

/** Short-lived foreground picker. All callbacks run on the activity's main thread. */
final class WorkplaceLookup implements LocationListener {
    interface Callback {
        void onUpdate(WorkplaceLookup request,PointChoice.Point best,long seconds,boolean done);
    }
    private final LocationManager manager;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Callback callback;
    private final PointChoice choices=new PointChoice();
    private final int radius;
    private final ArrayList<String> active=new ArrayList<>();
    private long deadline;
    private boolean stopped;
    private int rejectedAccuracy;
    private boolean stale;
    private final Runnable timer=()->publish();

    WorkplaceLookup(LocationManager manager,int radius,Callback callback){
        this.manager=manager;this.radius=radius;this.callback=callback;
    }
    void start(long duration){
        deadline=SystemClock.elapsedRealtime()+duration;
        List<String> sources=Arrays.asList("fused",LocationManager.NETWORK_PROVIDER,LocationManager.GPS_PROVIDER);
        // Read all caches before deciding which point is best. Passive can contain a fix
        // from another app, but is never the only source of live updates.
        for(String source:Arrays.asList("fused",LocationManager.NETWORK_PROVIDER,LocationManager.GPS_PROVIDER,LocationManager.PASSIVE_PROVIDER)){
            try{consider(manager.getLastKnownLocation(source));}
            catch(IllegalArgumentException|SecurityException ignored){}
        }
        long now=SystemClock.elapsedRealtime();
        PointChoice.Point point=choices.best(now,radius);
        if(point==null||!point.ready(now,radius)){
            for(String source:sources){
                try{
                    if(!manager.isProviderEnabled(source))continue;
                    if(Build.VERSION.SDK_INT>=31){
                        LocationRequest request=new LocationRequest.Builder(1000L)
                            .setQuality(LocationRequest.QUALITY_HIGH_ACCURACY)
                            .setDurationMillis(duration).build();
                        manager.requestLocationUpdates(source,request,handler::post,this);
                    }else{
                        manager.requestLocationUpdates(source,1000L,0f,this,Looper.getMainLooper());
                    }
                    active.add(source);
                }catch(IllegalArgumentException|SecurityException ignored){}
            }
        }
        publish();
    }
    private void consider(Location fix){
        if(fix==null||!fix.hasAccuracy())return;
        long now=SystemClock.elapsedRealtime(),measured=GeoLocation.elapsed(fix);
        if(now-measured>PointChoice.MAX_AGE_MS){stale=true;return;}
        if(fix.getAccuracy()>PointChoice.MAX_ERROR){
            int a=Math.round(fix.getAccuracy());
            if(rejectedAccuracy==0||a<rejectedAccuracy)rejectedAccuracy=a;
        }
        String source=fix.getProvider();
        if("gps".equals(source))source="GPS";
        else if("network".equals(source))source="Network";
        else if("fused".equals(source))source="Fused";
        else source="Device";
        choices.offer(new PointChoice.Point(fix.getLatitude(),fix.getLongitude(),fix.getAccuracy(),measured,source),now);
    }
    String sources(){
        return String.join(", ",active).replace("gps","GPS");
    }
    String reason(){
        if(active.isEmpty())return "No location provider responded. Check precise location access and phone location settings.";
        if(rejectedAccuracy>0)return "Best accuracy was ±"+rejectedAccuracy+" m. That is too broad to place the workplace.";
        if(stale)return "Only an old location was available.";
        return "No recent position received.";
    }
    private void publish(){
        if(stopped)return;
        handler.removeCallbacks(timer);
        long now=SystemClock.elapsedRealtime();
        PointChoice.Point best=choices.best(now,radius);
        boolean done=active.isEmpty()||now>=deadline||(best!=null&&best.ready(now,radius));
        if(done)cancel();
        else handler.postDelayed(timer,Math.min(1000,deadline-now));
        callback.onUpdate(this,best,Math.max(0,(deadline-now+999)/1000),done);
    }
    void cancel(){
        if(stopped)return;
        stopped=true;handler.removeCallbacks(timer);
        if(!active.isEmpty())try{manager.removeUpdates(this);}catch(IllegalArgumentException|SecurityException ignored){}
    }
    @Override public void onLocationChanged(Location fix){
        if(stopped)return;
        consider(fix);publish();
    }
    @Override public void onProviderEnabled(String provider){}
    @Override public void onProviderDisabled(String provider){if(!stopped){active.remove(provider);if(active.isEmpty()){
        try{manager.removeUpdates(this);}catch(IllegalArgumentException|SecurityException ignored){}
        publish();
    }}}
    @Override public void onStatusChanged(String provider,int status,Bundle extras){}
}
