package com.arjun.shifthours;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import com.google.android.gms.common.*;
import com.google.android.gms.location.*;
import com.google.android.gms.tasks.Task;
import java.time.ZonedDateTime;
import java.util.*;

/** Owns registration, scheduled sleep and the lifetime of all location subscriptions. */
final class Tracking {
    static final String FENCE="workplace.fence", MOTION="workplace.motion", CHANGE="workplace.schedule";
    static boolean background(Context c){
        return Build.VERSION.SDK_INT<29||c.checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION)==PackageManager.PERMISSION_GRANTED;
    }
    static boolean activityAccess(Context c){
        return Build.VERSION.SDK_INT<29||c.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION)==PackageManager.PERMISSION_GRANTED;
    }
    static boolean google(Context c){
        return GoogleApiAvailabilityLight.getInstance().isGooglePlayServicesAvailable(c)==ConnectionResult.SUCCESS;
    }
    static boolean awake(Context c,GeoPrefs p){
        return p.policy().awake(ZonedDateTime.now(),new ShiftStore(c).active()>0);
    }
    static boolean active(GeoPrefs p){
        if(!p.enabled())return false;
        switch(p.state()){
            case "fenced": case "sleep": case "registering": return true;
            case "native": return GeoMonitorService.isRunning();
            default:return false;
        }
    }
    static PendingIntent callback(Context c,String action,int generation){
        Intent i=new Intent(c,TrackingReceiver.class).setAction(action).putExtra("generation",generation);
        int flags=CHANGE.equals(action)?PendingIntent.FLAG_IMMUTABLE:
            (Build.VERSION.SDK_INT>=31?PendingIntent.FLAG_MUTABLE:0);
        return PendingIntent.getBroadcast(c,generation,i,flags|PendingIntent.FLAG_UPDATE_CURRENT);
    }
    private static void schedule(Context c,GeoPrefs p){
        AlarmManager alarms=c.getSystemService(AlarmManager.class);
        PendingIntent pi=callback(c,CHANGE,0);
        alarms.cancel(pi);
        if(!p.enabled())return;
        long next=p.policy().nextChange(ZonedDateTime.now());
        if(next>0)alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,next,pi);
    }
    private static void clear(Context c,GeoPrefs p){
        int old=p.generation();
        p.invalidate();
        if(old==0||!google(c))return;
        PendingIntent fence=callback(c,FENCE,old),motion=callback(c,MOTION,old);
        try{LocationServices.getGeofencingClient(c).removeGeofences(fence);}catch(RuntimeException ignored){}
        try{ActivityRecognition.getClient(c).removeActivityTransitionUpdates(motion);}catch(RuntimeException ignored){}
        fence.cancel();motion.cancel();
    }
    static void pause(Context c){
        GeoPrefs p=new GeoPrefs(c);
        p.setEnabled(false);schedule(c,p);clear(c,p);
        c.stopService(new Intent(c,GeoMonitorService.class));
        p.state("off","Monitoring paused. Your shift is unchanged.");
    }
    private static void motion(Context c,GeoPrefs p){
        if(!p.policy().motion||!activityAccess(c)||!google(c))return;
        int gen=p.generation();
        List<ActivityTransition> transitions=new ArrayList<>();
        for(int type:new int[]{DetectedActivity.STILL,DetectedActivity.WALKING,DetectedActivity.RUNNING,
                DetectedActivity.ON_BICYCLE,DetectedActivity.IN_VEHICLE}){
            transitions.add(new ActivityTransition.Builder().setActivityType(type)
                .setActivityTransition(ActivityTransition.ACTIVITY_TRANSITION_ENTER).build());
        }
        try{
            ActivityRecognition.getClient(c).requestActivityTransitionUpdates(
                new ActivityTransitionRequest(transitions),callback(c,MOTION,gen)).addOnCompleteListener(result->{
                    if(gen==p.generation())p.p.edit().putBoolean("motionOn",result.isSuccessful()).apply();
                });
        }catch(RuntimeException ignored){p.p.edit().putBoolean("motionOn",false).apply();}
    }
    static void foreground(Context c,GeoPrefs p,int verification,long time){
        Intent intent=new Intent(c,GeoMonitorService.class).setAction(GeoMonitorService.ACTION_START)
            .putExtra("generation",p.generation()).putExtra("verify",verification).putExtra("signalTime",time);
        if(verification==0)p.state("native","Starting adaptive tracking…");
        try{c.startForegroundService(intent);}
        catch(RuntimeException denied){
            if(verification==0)p.state("error","Open Auto tracking and tap Resume to restart location monitoring.");
            else GeoMonitorService.uncertain(c,p,"Android blocked location verification. Check your shift.");
        }
    }
    static void nativeFallback(Context c,GeoPrefs p,boolean user){
        if(user||background(c)||GeoMonitorService.isRunning()){
            motion(c,p);
            foreground(c,p,0,0);
        }
        else p.state("error","Open Auto tracking and tap Resume to restart foreground tracking.");
    }
    // A new generation invalidates callbacks already queued for a previous workplace or schedule.
    static Task<Void> reconcile(Context context,boolean user){
        Context c=context.getApplicationContext();
        GeoPrefs p=new GeoPrefs(c);
        schedule(c,p);
        if(!p.enabled()||!p.configured())return null;
        clear(c,p);
        boolean useSystem=p.policy().mode!=TrackingPolicy.HIGH&&background(c)&&google(c);
        if(!GeoLocation.precise(c)||!GeoLocation.enabled(c)){
            c.stopService(new Intent(c,GeoMonitorService.class));
            p.state("error","Enable precise location and phone location, then resume tracking.");
            return null;
        }
        if(!awake(c,p)){
            p.stable(GeoFenceEngine.UNKNOWN);
            p.state("sleep","Outside your work schedule. A manual tap-in wakes tracking.");
            // Retain an idle foreground service only if Android cannot restart it from an alarm.
            if(!useSystem&&(user||GeoMonitorService.isRunning())){
                foreground(c,p,0,0);
                p.state("sleep","Outside your work schedule. Location checks are suspended.");
            }else c.stopService(new Intent(c,GeoMonitorService.class));
            return null;
        }
        if(!useSystem){nativeFallback(c,p,user);return null;}
        c.stopService(new Intent(c,GeoMonitorService.class));
        int gen=p.generation();
        boolean saver=p.policy().mode==TrackingPolicy.SAVER;
        int radius=p.radius();
        int response=saver?180_000:60_000;
        int entry=Geofence.GEOFENCE_TRANSITION_DWELL;
        if(!saver)entry|=Geofence.GEOFENCE_TRANSITION_ENTER;
        Geofence inner=new Geofence.Builder().setRequestId("in-"+gen)
            .setCircularRegion(p.lat(),p.lon(),radius).setTransitionTypes(entry)
            .setLoiteringDelay((int)GeoFenceEngine.DWELL_MS).setNotificationResponsiveness(response)
            .setExpirationDuration(Geofence.NEVER_EXPIRE).build();
        Geofence outer=new Geofence.Builder().setRequestId("out-"+gen)
            .setCircularRegion(p.lat(),p.lon(),radius+Math.max(30,radius*.15f))
            .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_EXIT).setNotificationResponsiveness(response)
            .setExpirationDuration(Geofence.NEVER_EXPIRE).build();
        int initial=GeofencingRequest.INITIAL_TRIGGER_DWELL|GeofencingRequest.INITIAL_TRIGGER_EXIT;
        if(!saver)initial|=GeofencingRequest.INITIAL_TRIGGER_ENTER;
        GeofencingRequest request=new GeofencingRequest.Builder().addGeofence(inner).addGeofence(outer)
            .setInitialTrigger(initial).build();
        p.state("registering","Connecting to Google Play services…");
        try{
            Task<Void> task=LocationServices.getGeofencingClient(c).addGeofences(request,callback(c,FENCE,gen));
            task.addOnCompleteListener(result->{
                if(!p.enabled()||p.generation()!=gen)return;
                if(result.isSuccessful()){
                    if("registering".equals(p.state()))p.state("fenced","Watching for workplace arrivals and departures.");
                }else nativeFallback(c,p,user);
            });
            return task;
        }catch(RuntimeException unavailable){nativeFallback(c,p,user);return null;}
    }
    private static boolean scheduleChanged(Context c,GeoPrefs p){
        if(!p.policy().schedule)return false;
        boolean sleeping="sleep".equals(p.state());
        return sleeping==awake(c,p);
    }
    static void shiftChanged(Context c){
        GeoPrefs p=new GeoPrefs(c);
        if(p.enabled()&&scheduleChanged(c,p))reconcile(c,false);
    }
    private static boolean opened;
    static void checkOnOpen(Context c){
        GeoPrefs p=new GeoPrefs(c);
        if(!p.enabled())return;
        // A force stop clears system geofences even when the saved preference survives.
        boolean restore=!opened&&"fenced".equals(p.state())&&!GeoMonitorService.isRunning();
        opened=true;
        boolean stuck="registering".equals(p.state())&&System.currentTimeMillis()-p.p.getLong("since",0)>30000;
        if(restore||stuck||("fenced".equals(p.state())&&(!background(c)||!google(c)))||
            ("native".equals(p.state())&&!GeoMonitorService.isRunning())||
            scheduleChanged(c,p))reconcile(c,true);
    }
}
