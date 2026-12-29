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
    static final int MONITOR_ID=8100;
    private static volatile boolean running=false;
    private GeoPrefs prefs;
    private LocationManager location;
    private GeoFenceEngine engine;
    private long lastNotificationAt;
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
    private static PendingIntent open(Context context,Class<?> activity,int id){
        return PendingIntent.getActivity(context,id,new Intent(context,activity).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }
    private Notification monitoring(String text){
        Intent pause=new Intent(this,GeoMonitorService.class).setAction(ACTION_STOP);
        PendingIntent pausePi=PendingIntent.getService(this,2,pause,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this,MONITOR_CHANNEL).setSmallIcon(R.drawable.ic_geo_notification)
            .setContentTitle("Shift Hours · Auto tracking").setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text))
            .setContentIntent(open(this,GeoActivity.class,1)).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false)
            .setVisibility(Notification.VISIBILITY_PRIVATE).addAction(new Notification.Action.Builder(null,"Pause",pausePi).build()).build();
    }
    private void updateMonitoring(String text,boolean force){
        prefs.status(text);long now=SystemClock.elapsedRealtime();
        if(force||now-lastNotificationAt>=120_000){
            lastNotificationAt=now;
            try{getSystemService(NotificationManager.class).notify(MONITOR_ID,monitoring(text));}catch(SecurityException ignored){}
        }
    }
    private static void eventNotification(Context c,GeoPrefs prefs,String title,String text,long occurred){
        channels(c);
        prefs.event(title+" · "+text,occurred);
        if(!notificationsAllowed(c))return;
        Notification n=new Notification.Builder(c,EVENT_CHANNEL).setSmallIcon(R.drawable.ic_geo_notification)
            .setContentTitle(title).setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text))
            .setWhen(occurred).setShowWhen(true).setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE)
            .setContentIntent(open(c,MainActivity.class,3)).build();
        int id=9000+(int)((System.currentTimeMillis()/1000)%1_000_000_000L);
        try{c.getSystemService(NotificationManager.class).notify(id,n);}catch(SecurityException ignored){}
    }
    private static GeoMonitorService instance;
    private int generation,verify,interval;
    private long signalTime,started,lastElapsed,deadline,weakSince;
    private double distance=-1;
    private float uncertainty;
    private final Handler handler=new Handler(Looper.getMainLooper());

    static boolean verifying(int region){
        return instance!=null&&instance.current()&&instance.verify==region&&running;
    }
    static void cancelOpposite(int region){
        if(instance!=null&&instance.verify!=0&&instance.verify!=region)instance.finishBurst(null);
    }
    static void motionChanged(){
        if(instance!=null&&instance.current()&&running)instance.adjust();
    }
    private boolean current(){
        return prefs.enabled()&&generation==prefs.generation();
    }
    @Override public void onCreate(){
        super.onCreate();instance=this;prefs=new GeoPrefs(this);location=GeoLocation.manager(this);channels(this);
    }
    @Override public IBinder onBind(Intent intent){return null;}
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent!=null&&ACTION_STOP.equals(intent.getAction())){
            Tracking.pause(this);stopSelf();return START_NOT_STICKY;
        }
        if(intent!=null&&intent.getIntExtra("generation",-1)!=prefs.generation()){
            if(!running)stopSelf(startId);
            return START_NOT_STICKY;
        }
        if(intent==null&&!"native".equals(prefs.state())&&!"sleep".equals(prefs.state())){
            stopSelf();return START_NOT_STICKY;
        }
        generation=prefs.generation();
        verify=intent==null?0:intent.getIntExtra("verify",0);
        signalTime=intent==null?0:intent.getLongExtra("signalTime",0);
        if(!current()||!prefs.configured()||!GeoLocation.precise(this)||!GeoLocation.enabled(this)){
            if(current())prefs.state("error","Allow precise location and turn on location services.");
            stopSelf();return START_NOT_STICKY;
        }
        try{
            handler.removeCallbacksAndMessages(null);
            running=true;interval=0;started=SystemClock.elapsedRealtime();lastElapsed=-1;distance=-1;weakSince=0;
            deadline=started+115000;
            location.removeUpdates(this);
            engine=new GeoFenceEngine(prefs.radius(),prefs.stable());
            boolean asleep=!Tracking.awake(this,prefs);
            String status=asleep?"Outside work hours · Location checks suspended":
                verify==0?"Finding your location…":verify==GeoFenceEngine.INSIDE?"Verifying arrival…":"Verifying departure…";
            Notification n=monitoring(status);
            if(Build.VERSION.SDK_INT>=29)startForeground(MONITOR_ID,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
            else startForeground(MONITOR_ID,n);
            if(asleep){
                prefs.state("sleep",status);
                if(verify!=0)stopSelf();
                return verify==0?START_STICKY:START_NOT_STICKY;
            }
            if(verify==0)prefs.state("native",status);
            adjust();
            if(verify!=0)handler.postDelayed(()->finishBurst("Location uncertain. Check your shift."),115000);
            return verify==0?START_STICKY:START_NOT_STICKY;
        }catch(RuntimeException ex){
            failed();return START_NOT_STICKY;
        }
    }
    private void failed(){
        running=false;
        if(current()){
            if(verify==0)prefs.state("error","Unable to start location checks. Resume in Auto tracking.");
            else uncertain(this,prefs,"Unable to verify your location. Check your shift.");
        }
        stopSelf();
    }
    static void uncertain(Context c,GeoPrefs prefs,String reason){
        prefs.status(reason);
        long now=System.currentTimeMillis();
        long last=prefs.p.getLong("lastWarning",0);
        if(now-last<300_000)return;
        prefs.p.edit().putLong("lastWarning",now).apply();
        eventNotification(c,prefs,"Workplace crossing unconfirmed",reason,now);
    }
    private void finishBurst(String reason){
        if(current()&&reason!=null)uncertain(this,prefs,reason);
        running=false;handler.removeCallbacksAndMessages(null);
        stopSelf();
    }
    private final Runnable watchdog=()->{
        if(!current()||!running)return;
        if(!GeoLocation.precise(this)||!GeoLocation.enabled(this)){failed();return;}
        if(!Tracking.awake(this,prefs)){Tracking.reconcile(this,false);return;}
        engine.resetCandidate();
        if(verify==0){
            updateMonitoring("Waiting for a location update. Your shift is unchanged.",true);
            // Avoid leaving high accuracy on indefinitely indoors.
            if(interval<=20&&weakSince==0)weakSince=SystemClock.elapsedRealtime()-120001;
            interval=0;adjust();
        }
    };
    private void adjust(){
        if(!current()||!running||"sleep".equals(prefs.state()))return;
        long now=SystemClock.elapsedRealtime();
        int motion=prefs.movement();
        boolean justMoved=motion>=TrackingPolicy.WALK&&now-prefs.p.getLong("motionTime",0)<120000;
        int seconds=TrackingPolicy.seconds(distance,uncertainty,prefs.radius(),verify!=0||engine.candidate()!=0,
            motion,justMoved,prefs.policy().quiet(java.time.ZonedDateTime.now()));
        if(verify==0&&weakSince!=0&&now-weakSince>120000)seconds=Math.max(120,seconds);
        if(interval!=seconds){
            try{
                if(!GeoLocation.subscribe(location,this,seconds)){failed();return;}
            }catch(SecurityException denied){failed();return;}
            prefs.count("requests");interval=seconds;
            prefs.p.edit().putInt("interval",seconds).apply();
        }
        handler.removeCallbacks(watchdog);
        if(verify==0)handler.postDelayed(watchdog,Math.max(120_000L,seconds*1500L));
    }
    @Override public void onLocationChanged(Location fix){
        if(!running||!current()||!fix.hasAccuracy()||interval==0)return;
        if(!Tracking.awake(this,prefs)){Tracking.reconcile(this,false);return;}
        if(verify!=0&&SystemClock.elapsedRealtime()>deadline){finishBurst("Location uncertain. Check your shift.");return;}
        long elapsed=GeoLocation.elapsed(fix),age=GeoLocation.age(fix);
        if(age<0||age>GeoFenceEngine.MAX_FIX_AGE_MS||elapsed<started||elapsed<=lastElapsed)return;
        if(!GeoFenceEngine.validCoordinates(fix.getLatitude(),fix.getLongitude()))return;
        lastElapsed=elapsed;
        long wall=GeoLocation.wall(fix);
        distance=GeoFenceEngine.distance(prefs.lat(),prefs.lon(),fix.getLatitude(),fix.getLongitude());
        uncertainty=fix.getAccuracy();
        prefs.count("fixes");
        int region=engine.classify(distance,uncertainty);
        if(verify!=0&&region!=0&&region!=verify){
            finishBurst("Crossing not confirmed. Your shift is unchanged.");return;
        }
        GeoFenceEngine.Event event=engine.observe(distance,uncertainty,elapsed,wall);
        if(region==GeoFenceEngine.UNKNOWN){
            if(weakSince==0)weakSince=elapsed;
        }else weakSince=0;
        String text;
        if(!engine.adequateAccuracy(uncertainty))text="Waiting for better location accuracy";
        else if(engine.candidate()!=GeoFenceEngine.UNKNOWN)
            text=(engine.candidate()==GeoFenceEngine.INSIDE?"Confirming arrival":engine.stable()==0?"Checking outside position":"Confirming departure")
                +" · "+((engine.candidateRemaining(elapsed)+999)/1000)+"s";
        else if(region==0)text="Near the boundary. Holding last confirmed state";
        else text=region==GeoFenceEngine.INSIDE?"Inside workplace":"Outside workplace";
        String details=text+" · "+Math.round(distance)+" m away";
        prefs.diagnostic(distance,uncertainty,wall,details);
        if(event!=null){
            if(verify!=0)event=new GeoFenceEngine.Event(event.previous,event.region,signalTime);
            confirm(this,prefs,event);
            if(verify!=0){finishBurst(null);return;}
            if(!current())return;
        }
        updateMonitoring(details,event!=null);
        adjust();
    }
    static void confirm(Context c,GeoPrefs prefs,GeoFenceEngine.Event event){
        if(!prefs.enabled()||prefs.stable()!=event.previous||prefs.stable()==event.region||!Tracking.awake(c,prefs))return;
        prefs.stable(event.region);
        prefs.status(event.region==GeoFenceEngine.INSIDE?"Inside workplace":"Outside workplace");
        if(!event.shouldTrigger())return;
        ShiftStore shifts=new ShiftStore(c);long now=System.currentTimeMillis(),time=Math.min(now,event.firstWall);
        String title=event.region==GeoFenceEngine.INSIDE?"Workplace arrival":"Workplace departure",message;
        if(time<=shifts.lastManualAction())message="Geofence triggered. Your recent manual shift action was kept.";
        else if(event.region==GeoFenceEngine.INSIDE){
            if(shifts.active()>0)message="Geofence entered. Shift already active.";
            else if(shifts.autoStart(time,now))message="Automatically tapped in at "+ShiftWidget.time(c,time)+". Target: "+ShiftWidget.time(c,time+ShiftMath.DAY_GOAL)+".";
            else message="Geofence entered, but tap-in conflicts with a saved shift. Check the app.";
        }else{
            if(shifts.active()==0)message="Geofence exited. No active shift.";
            else if(shifts.autoStop(time,now))message="Automatically tapped out at "+ShiftWidget.time(c,time)+".";
            else message="Geofence exited, but the shift was changed manually. Check the app.";
        }
        eventNotification(c,prefs,title,message,time);ShiftWidget.updateAll(c);Tracking.shiftChanged(c);
    }
    @Override public void onProviderEnabled(String provider){}
    @Override public void onProviderDisabled(String provider){if(engine!=null)engine.resetCandidate();}
    @Override public void onStatusChanged(String provider,int status,Bundle extras){}
    @Override public void onDestroy(){
        if(instance==this)instance=null;
        if(current())prefs.p.edit().remove("interval").apply();
        running=false;handler.removeCallbacksAndMessages(null);
        if(location!=null)try{location.removeUpdates(this);}catch(RuntimeException ignored){}
        stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();
    }
}
