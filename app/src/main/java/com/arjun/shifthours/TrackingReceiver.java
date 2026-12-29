package com.arjun.shifthours;

import android.content.*;
import android.location.Location;
import android.os.*;
import com.google.android.gms.location.*;
import com.google.android.gms.tasks.Task;

/** Explicit mutable PendingIntents point only to this non-exported receiver. */
public final class TrackingReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c,Intent intent){
        GeoPrefs prefs=new GeoPrefs(c);
        if(!prefs.enabled())return;
        String action=intent.getAction();
        if(Tracking.FENCE.equals(action)||Tracking.MOTION.equals(action)){
            if(intent.getIntExtra("generation",-1)!=prefs.generation())return;
            if(!Tracking.awake(c,prefs)){Tracking.reconcile(c,false);return;}
            if(Tracking.MOTION.equals(action))movement(c,prefs,intent);
            else boundary(c,prefs,intent);
            return;
        }
        if(!Tracking.CHANGE.equals(action)&&!Intent.ACTION_BOOT_COMPLETED.equals(action)&&
           !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)&&!Intent.ACTION_TIME_CHANGED.equals(action)&&
           !Intent.ACTION_TIMEZONE_CHANGED.equals(action)&&!android.location.LocationManager.MODE_CHANGED_ACTION.equals(action))return;
        Task<Void> registration=Tracking.reconcile(c,false);
        if(registration!=null){
            PendingResult pending=goAsync();
            Handler handler=new Handler(Looper.getMainLooper());
            Runnable finish=new Runnable(){
                boolean finished;
                public void run(){if(!finished){finished=true;pending.finish();}}
            };
            handler.postDelayed(finish,8000);
            registration.addOnCompleteListener(done->{handler.removeCallbacks(finish);finish.run();});
        }
    }

    private void movement(Context c,GeoPrefs p,Intent intent){
        if(!p.policy().motion||!Tracking.activityAccess(c))return;
        ActivityTransitionResult r=ActivityTransitionResult.extractResult(intent);
        if(r==null)return;
        for(ActivityTransitionEvent e:r.getTransitionEvents()){
            if(e.getTransitionType()!=ActivityTransition.ACTIVITY_TRANSITION_ENTER)continue;
            long time=e.getElapsedRealTimeNanos()/1_000_000;
            if(time<=p.p.getLong("motionTime",0)||SystemClock.elapsedRealtime()-time>300_000)continue;
            int motion;
            switch(e.getActivityType()){
                case DetectedActivity.STILL:motion=TrackingPolicy.STILL;break;
                case DetectedActivity.RUNNING:case DetectedActivity.WALKING:motion=TrackingPolicy.WALK;break;
                case DetectedActivity.ON_BICYCLE:motion=TrackingPolicy.BIKE;break;
                case DetectedActivity.IN_VEHICLE:motion=TrackingPolicy.DRIVE;break;
                default:continue;
            }
            p.p.edit().putInt("movement",motion).putLong("motionTime",time).apply();
        }
        GeoMonitorService.motionChanged();
    }

    private void boundary(Context c,GeoPrefs p,Intent intent){
        if(!"fenced".equals(p.state())&&!"registering".equals(p.state()))return;
        GeofencingEvent event=GeofencingEvent.fromIntent(intent);
        if(event==null||!GeoLocation.precise(c)||!Tracking.background(c))return;
        if(event.hasError()){
            Tracking.nativeFallback(c,p,false);
            return;
        }
        int transition=event.getGeofenceTransition();
        boolean outside=transition==Geofence.GEOFENCE_TRANSITION_EXIT;
        if(!outside&&transition!=Geofence.GEOFENCE_TRANSITION_ENTER&&transition!=Geofence.GEOFENCE_TRANSITION_DWELL)return;
        if(event.getTriggeringGeofences()==null)return;
        String wanted=(outside?"out-":"in-")+p.generation();
        boolean matched=false;
        for(Geofence fence:event.getTriggeringGeofences())if(wanted.equals(fence.getRequestId()))matched=true;
        if(!matched)return;
        Location fix=event.getTriggeringLocation();
        long now=System.currentTimeMillis();
        long time=fix==null?now:GeoLocation.wall(fix);
        if(!TrackingPolicy.acceptEvent(p.enabled(),Tracking.awake(c,p),p.generation(),intent.getIntExtra("generation",-1),
                time,p.p.getLong("since",0),p.p.getLong("lastSignal",0),now))return;
        int region=outside?GeoFenceEngine.OUTSIDE:GeoFenceEngine.INSIDE;
        boolean saver=p.policy().mode==TrackingPolicy.SAVER;
        if(saver&&transition==Geofence.GEOFENCE_TRANSITION_ENTER)return;
        p.count("signals");
        p.p.edit().putLong("lastSignal",time).apply();
        if("registering".equals(p.state()))p.state("fenced","Watching workplace");
        if(fix!=null&&fix.hasAccuracy()){
            double d=GeoFenceEngine.distance(p.lat(),p.lon(),fix.getLatitude(),fix.getLongitude());
            p.diagnostic(d,fix.getAccuracy(),time,p.status());
        }
        if(region==p.stable()){
            GeoMonitorService.cancelOpposite(region);
            p.status(outside?"Outside workplace":"Inside workplace");
            return;
        }
        // Establishing an outside baseline must never end an existing manual shift.
        if(outside&&p.stable()==GeoFenceEngine.UNKNOWN){
            p.stable(region);p.status("Outside workplace");
            GeoMonitorService.cancelOpposite(region);
            return;
        }
        if(saver){
            GeoMonitorService.confirm(c,p,new GeoFenceEngine.Event(p.stable(),region,time));
        }else if(!GeoMonitorService.verifying(region)){
            p.status(outside?"Verifying departure…":"Verifying arrival…");
            Tracking.foreground(c,p,region,time);
        }
    }
}
