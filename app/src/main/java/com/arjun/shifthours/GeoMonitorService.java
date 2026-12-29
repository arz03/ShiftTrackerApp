package com.arjun.shifthours;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.location.*;
import android.os.*;

public class GeoMonitorService extends Service implements LocationListener {
    public static final String MONITOR_CHANNEL="geo_monitor", EVENT_CHANNEL="geo_events";
    public static final String ACTION_START="com.arjun.shifthours.GEO_START", ACTION_STOP="com.arjun.shifthours.GEO_STOP";
    private static final int MONITOR_ID=8100;
    private static volatile boolean running=false;
    private GeoPrefs prefs;
    private LocationManager location;
    private GeoFenceEngine engine;
    private double workLat,workLon;private int workRadius;
    private long lastElapsed=-1,lastFixWall=0,lastNotificationAt=0,monitorStartElapsed=0;
    private boolean subscribed;
    private final Handler handler=new Handler(Looper.getMainLooper());
    public static boolean isRunning(){return running;}
    static void channels(Context c){
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        NotificationChannel monitor=new NotificationChannel(MONITOR_CHANNEL,"Location monitoring",NotificationManager.IMPORTANCE_LOW);
        monitor.setDescription("Shows when Shift Hours is watching your workplace geofence.");
        monitor.setShowBadge(false);
        NotificationChannel events=new NotificationChannel(EVENT_CHANNEL,"Geofence arrival and departure",NotificationManager.IMPORTANCE_HIGH);
        events.setDescription("Alerts when you enter or leave the workplace and when a shift is changed.");
        nm.createNotificationChannel(monitor);nm.createNotificationChannel(events);
    }
    static boolean notificationsAllowed(Context c){
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        if(Build.VERSION.SDK_INT>=33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return false;
        NotificationChannel channel=nm.getNotificationChannel(EVENT_CHANNEL);
        return nm.areNotificationsEnabled()&&(channel==null||channel.getImportance()!=NotificationManager.IMPORTANCE_NONE);
    }
    static boolean testNotification(Context c){
        channels(c);
        if(!notificationsAllowed(c))return false;
        PendingIntent open=PendingIntent.getActivity(c,4,new Intent(c,GeoActivity.class),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification n=new Notification.Builder(c,EVENT_CHANNEL).setSmallIcon(R.drawable.ic_geo_notification)
            .setContentTitle("Shift Hours · Test notification").setContentText("Arrival and departure alerts will appear here. No shift changed.")
            .setStyle(new Notification.BigTextStyle().bigText("Arrival and departure alerts will appear here. No shift changed."))
            .setAutoCancel(true).setContentIntent(open).build();
        try{c.getSystemService(NotificationManager.class).notify(8101,n);return true;}catch(SecurityException ex){return false;}
    }
    private PendingIntent open(Class<?> activity,int id){
        return PendingIntent.getActivity(this,id,new Intent(this,activity).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }
    private Notification monitoring(String text){
        Intent pause=new Intent(this,GeoMonitorService.class).setAction(ACTION_STOP);
        PendingIntent pausePi=PendingIntent.getService(this,2,pause,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this,MONITOR_CHANNEL).setSmallIcon(R.drawable.ic_geo_notification)
            .setContentTitle("Shift Hours · Auto tracking").setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text))
            .setContentIntent(open(GeoActivity.class,1)).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false)
            .setVisibility(Notification.VISIBILITY_PRIVATE).addAction(new Notification.Action.Builder(null,"Pause",pausePi).build()).build();
    }
    private void updateMonitoring(String text,boolean force){
        prefs.status(text);long now=SystemClock.elapsedRealtime();
        if(force||now-lastNotificationAt>=15_000){
            lastNotificationAt=now;
            try{getSystemService(NotificationManager.class).notify(MONITOR_ID,monitoring(text));}catch(SecurityException ignored){}
        }
    }
    private void eventNotification(String title,String text,long occurred){
        prefs.event(title+" · "+text,occurred);
        if(!notificationsAllowed(this))return;
        Notification n=new Notification.Builder(this,EVENT_CHANNEL).setSmallIcon(R.drawable.ic_geo_notification)
            .setContentTitle(title).setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text))
            .setWhen(occurred).setShowWhen(true).setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE)
            .setContentIntent(open(MainActivity.class,3)).build();
        int id=9000+(int)((System.currentTimeMillis()/1000)%1_000_000_000L);
        try{getSystemService(NotificationManager.class).notify(id,n);}catch(SecurityException ignored){}
    }
    @Override public void onCreate(){super.onCreate();prefs=new GeoPrefs(this);location=GeoLocation.manager(this);channels(this);}
    @Override public IBinder onBind(Intent intent){return null;}
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent!=null&&ACTION_STOP.equals(intent.getAction())){
            prefs.setEnabled(false);stopSelf();return START_NOT_STICKY;
        }
        // Sticky restarts are permitted when Android allows location service access. Never start from a boot receiver.
        if(!prefs.enabled()||!prefs.configured()||!GeoLocation.precise(this)||!GeoLocation.enabled(this)){
            prefs.status("Monitoring paused. Open Auto tracking, enable precise location, and resume.");stopSelf();return START_NOT_STICKY;
        }
        try{
            Notification n=monitoring("Waiting for an accurate location…");
            if(Build.VERSION.SDK_INT>=29)startForeground(MONITOR_ID,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
            else startForeground(MONITOR_ID,n);
            if(subscribed)location.removeUpdates(this);
            subscribed=false;
            workLat=prefs.lat();workLon=prefs.lon();workRadius=prefs.radius();
            engine=new GeoFenceEngine(workRadius,prefs.stable());
            lastElapsed=-1;lastFixWall=0;monitorStartElapsed=SystemClock.elapsedRealtime();
            if(GeoLocation.subscribe(location,this,20_000)==0)throw new IllegalStateException("No location provider");
            subscribed=true;running=true;updateMonitoring("Waiting for an accurate location…",true);
            handler.removeCallbacks(watchdog);handler.postDelayed(watchdog,30_000);
            return START_STICKY;
        }catch(RuntimeException ex){
            running=false;prefs.status("Unable to monitor location. Open Auto tracking and try again.");stopSelf();return START_NOT_STICKY;
        }
    }
    private final Runnable watchdog=new Runnable(){public void run(){
        if(!running)return;
        if(!prefs.enabled()){stopSelf();return;}
        if(!GeoLocation.precise(GeoMonitorService.this)){
            prefs.status("Precise-location permission was revoked. Resume in the app.");stopSelf();return;
        }
        if(!GeoLocation.enabled(GeoMonitorService.this)){
            engine.resetCandidate();updateMonitoring("Location is off. Turn on location services.",true);
        }else if(lastFixWall==0||System.currentTimeMillis()-lastFixWall>GeoFenceEngine.MAX_GAP_MS){
            engine.resetCandidate();updateMonitoring("Waiting for a fresh GPS fix. No shift changes without a fix.",true);
        }
        handler.postDelayed(this,30_000);
    }};
    @Override public void onLocationChanged(Location fix){
        if(!running||engine==null||!prefs.enabled()||!prefs.same(workLat,workLon,workRadius)||!fix.hasAccuracy())return;
        long elapsed=GeoLocation.elapsed(fix),age=GeoLocation.age(fix);
        if(age<0||age>GeoFenceEngine.MAX_FIX_AGE_MS||elapsed<monitorStartElapsed||elapsed<=lastElapsed)return;
        if(!GeoFenceEngine.validCoordinates(fix.getLatitude(),fix.getLongitude()))return;
        lastElapsed=elapsed;long wall=GeoLocation.wall(fix);lastFixWall=wall;
        double distance=GeoFenceEngine.distance(workLat,workLon,fix.getLatitude(),fix.getLongitude());
        float accuracy=fix.getAccuracy();
        GeoFenceEngine.Event event=engine.observe(distance,accuracy,elapsed,wall);
        if(event!=null){
            if(event.shouldTrigger())trigger(event);
            prefs.stable(engine.stable());
        }
        String text;
        if(!engine.adequateAccuracy(accuracy))text="Waiting for better location accuracy";
        else if(engine.candidate()!=GeoFenceEngine.UNKNOWN)text=(engine.candidate()==GeoFenceEngine.INSIDE?"Confirming arrival":engine.stable()==GeoFenceEngine.UNKNOWN?"Checking outside position":"Confirming departure")+" · "+((engine.candidateRemaining(elapsed)+999)/1000)+"s";
        else if(engine.classify(distance,accuracy)==GeoFenceEngine.UNKNOWN)text="Near boundary · holding last confirmed state";
        else text=engine.stable()==GeoFenceEngine.INSIDE?"Inside workplace":engine.stable()==GeoFenceEngine.OUTSIDE?"Outside workplace":"Checking location";
        String details=text+" · "+Math.round(distance)+" m away";
        prefs.diagnostic(distance,accuracy,wall,details);
        updateMonitoring(details,event!=null);
    }
    private void trigger(GeoFenceEngine.Event event){
        ShiftStore shifts=new ShiftStore(this);long now=System.currentTimeMillis(),time=Math.min(now,event.firstWall);
        String title=event.region==GeoFenceEngine.INSIDE?"Workplace arrival":"Workplace departure",message;
        if(time<=shifts.lastManualAction())message="Geofence triggered. Your recent manual shift action was kept.";
        else if(event.region==GeoFenceEngine.INSIDE){
            if(shifts.active()>0)message="Geofence entered. Shift already active.";
            else if(shifts.autoStart(time,now))message="Automatically tapped in at "+ShiftWidget.time(this,time)+". Target: "+ShiftWidget.time(this,time+ShiftMath.DAY_GOAL)+".";
            else message="Geofence entered, but tap-in conflicts with a saved shift. Check the app.";
        }else{
            if(shifts.active()==0)message="Geofence exited. No active shift.";
            else if(shifts.autoStop(time,now))message="Automatically tapped out at "+ShiftWidget.time(this,time)+".";
            else message="Geofence exited, but the shift was changed manually. Check the app.";
        }
        eventNotification(title,message,time);ShiftWidget.updateAll(this);
    }
    @Override public void onProviderEnabled(String provider){}
    @Override public void onProviderDisabled(String provider){if(engine!=null)engine.resetCandidate();}
    @Override public void onStatusChanged(String provider,int status,Bundle extras){}
    @Override public void onDestroy(){
        running=false;handler.removeCallbacksAndMessages(null);
        if(location!=null)try{location.removeUpdates(this);}catch(RuntimeException ignored){}
        stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();
    }
}
