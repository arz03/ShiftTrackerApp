package com.arjun.shifthours;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;

import android.graphics.drawable.GradientDrawable;
import android.location.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.util.Locale;

public class GeoActivity extends Screen {
    private static final int LOC_PICK=101, LOC_ENABLE=102, NOTIFY_ENABLE=103, NOTIFY_TEST=104;
    private GeoPrefs prefs;
    private static final int MOTION_ACCESS=105,BACKGROUND_ACCESS=106,MOTION_FALLBACK=107;
    private boolean waitingBackground,playAvailable;
    private TrackingOptions options;
    void optionsChanged(){if(options!=null&&start!=null){feedback.setText("");refreshStatus();}}

    private TextView monitorStatus,lastTrigger,detail,feedback;
    private EditText coordinates,radius;
    private Button start,pause,pick;
    private LocationManager manager;
    private WorkplaceLookup picker;
    private PointChoice.Point estimate;
    private int searchRadius;
    private TextView locationNote;
    private Button useEstimate,longSearch,locationSettings;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable tick=new Runnable(){public void run(){refreshStatus();handler.postDelayed(this,1000);}};
    private TextView distance,accuracy,lastFix,notificationStatus;
    private LinearLayout measurements,events;
    private Button[] presets=new Button[3];
    private int[] radii={100,200,300};
    private String editorPoint,editorRadius;
    private long requestedAt;
    private EditText field(String hint,String value,int type){
        EditText e=new EditText(this);e.setSingleLine(true);e.setTextColor(TEXT);e.setHintTextColor(MUTED);
        e.setTextSize(15);e.setInputType(type);e.setHint(hint);e.setText(value);
        e.setPadding(dp(14),dp(13),dp(14),dp(13));e.setMinHeight(dp(50));
        e.setOnFocusChangeListener((v,focused)->{GradientDrawable g=bg(INPUT,12);g.setStroke(dp(1),focused?MINT:LINE);v.setBackground(g);});
        GradientDrawable shape=bg(INPUT,12);shape.setStroke(dp(1),LINE);e.setBackground(shape);return e;
    }
    @Override void navigate(int dest){
        if(dest==GEO)return;
        Runnable go=()->{
            startActivity(new Intent(this,MainActivity.class).putExtra(DEST,dest)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP));
            finish();
        };
        if(changed())askLeave(go);else go.run();
    }
    private boolean changed(){
        return (options!=null&&options.changed())||!coordinates.getText().toString().trim().equals(editorPoint)||!radius.getText().toString().trim().equals(editorRadius);
    }
    private void askLeave(Runnable action){
        AlertDialog d=new AlertDialog.Builder(this).setTitle("Discard unsaved changes?")
            .setMessage("Your saved workplace will stay the same.").setNegativeButton("Keep editing",null)
            .setPositiveButton("Discard",(x,w)->action.run()).show();styleDialog(d);
    }
    @Override public void onBackPressed(){if(changed())askLeave(this::finish);else finish();}
    private void showInfo(){
        AlertDialog d=new AlertDialog.Builder(this).setTitle("How auto tracking works")
            .setMessage("Stay clearly inside or outside the area for about a minute to confirm a change. A small exit buffer helps prevent false tap-outs.\n\nYou can still tap in and out manually. Pausing keeps your current shift open.\n\nBattery Saver waits for a sustained arrival and uses an exit buffer. Balanced verifies crossings for up to two minutes. High Accuracy varies the interval with distance and movement. Automatic times can be delayed. Check your timesheet.\n\nThe counters show app location requests, delivered readings and system fence signals since midnight. Android manages its own location requests.")
            .setPositiveButton("Done",null).show();styleDialog(d);
    }
    private void updatePresets(){
        String raw=radius.getText().toString().trim();
        for(int i=0;i<presets.length;i++){
            boolean selected=raw.equals(String.valueOf(radii[i]));
            presets[i].setSelected(selected);presets[i].setTextColor(selected?MINT:MUTED);
            presets[i].setBackground(surface(selected?TINT:SOFT,12));
        }
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);playAvailable=Tracking.google(this);prefs=new GeoPrefs(this);manager=GeoLocation.manager(this);GeoMonitorService.channels(this);
        shell(GEO);
        titleRow("Auto tracking",null,icon(R.drawable.i_info,"How auto tracking works",this::showInfo));
        LinearLayout stats=card();add(body,stats,18);
        LinearLayout top=row();monitorStatus=label("",16,MINT,true);lead(monitorStatus,R.drawable.i_pin,MINT);
        flex(top,monitorStatus,1,0);
        pause=link("Pause",this::pauseMonitoring);pause.setTextColor(GOLD);top.addView(pause);add(stats,top,0);
        detail=label("",14,MUTED,false);add(stats,detail,6);
        measurements=row();add(stats,measurements,15);
        LinearLayout d=metric("Distance","—",TEXT),a=metric("Accuracy","—",TEXT),f=metric("Updated","—",TEXT);
        distance=metricText(d);accuracy=metricText(a);lastFix=metricText(f);
        for(TextView t:new TextView[]{distance,accuracy,lastFix})t.setTextSize(compact()?14:16);
        flex(measurements,d,1,0);flex(measurements,a,1,4);flex(measurements,f,1,4);
        events=col();divider(events,15);add(events,small("LAST EVENT"),13);
        lastTrigger=label("",14,TEXT,false);add(events,lastTrigger,6);add(stats,events,0);
        add(body,label("Workplace",20,TEXT,true),22);
        LinearLayout config=card();add(body,config,12);
        editorPoint=prefs.configured()?formatCoords(prefs.lat(),prefs.lon()):"";editorRadius=Integer.toString(prefs.radius());
        LinearLayout pt=row();flex(pt,label("Latitude, longitude",14,MUTED,true),1,0);
        Button maps=link("Maps",this::openMap);lead(maps,R.drawable.i_map,MINT);pt.addView(maps);add(config,pt,0);
        coordinates=field("Paste coordinates",editorPoint,InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        coordinates.setId(10001);coordinates.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_NEXT);add(config,coordinates,0);
        pick=button("Use current location",LAV,this::togglePick);lead(pick,R.drawable.i_locate,MINT);pick.setGravity(Gravity.CENTER);add(config,pick,10);
        locationNote=label("",13,GOLD,false);locationNote.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        locationNote.setVisibility(View.GONE);add(config,locationNote,8);
        useEstimate=button("Review estimate",GOLD,this::reviewEstimate);useEstimate.setVisibility(View.GONE);add(config,useEstimate,8);
        longSearch=button("Try a longer search (45 s)",LAV,()->pickLocation(PointChoice.EXTENDED_MS));
        longSearch.setVisibility(View.GONE);add(config,longSearch,8);
        locationSettings=button("Open location settings",LAV,this::showLocationSettings);locationSettings.setVisibility(View.GONE);add(config,locationSettings,8);
        divider(config,18);
        LinearLayout r=row();flex(r,label("Radius in metres",15,TEXT,true),1,0);
        radius=field("200",editorRadius,InputType.TYPE_CLASS_NUMBER);radius.setId(10002);radius.setGravity(Gravity.CENTER);
        radius.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);r.addView(radius,new LinearLayout.LayoutParams(dp(94),-2));add(config,r,16);
        LinearLayout chips=row();
        for(int i=0;i<radii.length;i++){
            int val=radii[i];Button preset=button(val+" m",LAV,()->{radius.setText(Integer.toString(val));radius.setSelection(radius.length());});
            preset.setTextSize(14);preset.setPadding(dp(4),dp(6),dp(4),dp(6));presets[i]=preset;flex(chips,preset,1,i==0?0:6);
        }
        add(config,chips,10);updatePresets();
        android.text.TextWatcher editorWatcher=new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(android.text.Editable e){
                updatePresets();feedback.setText("");refreshStatus();
            }
        };
        radius.addTextChangedListener(editorWatcher);coordinates.addTextChangedListener(editorWatcher);
        add(config,label("Choose a preset or enter 50–5,000 m.",12,MUTED,false),9);
        options=new TrackingOptions(this,prefs,stats);
        feedback=label("",13,GOLD,true);feedback.setVisibility(View.GONE);
        feedback.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int i,int c,int a){}
            public void onTextChanged(CharSequence s,int i,int c,int n){feedback.setVisibility(s.length()==0?View.GONE:View.VISIBLE);}
            public void afterTextChanged(android.text.Editable s){}
        });add(body,feedback,12);
        start=button("Save & start monitoring",MINT,this::saveAndStart);add(body,start,16);
        add(body,label("Notifications & access",19,TEXT,true),22);
        LinearLayout options=card();add(body,options,10);
        notificationStatus=label("",14,MUTED,false);add(options,notificationStatus,0);
        Button test=button("Test notification",LAV,this::testNotification);lead(test,R.drawable.i_bell,MUTED);add(options,test,12);
        Button permissions=button("App permissions",LAV,this::openAppSettings);lead(permissions,R.drawable.i_options,MUTED);add(options,permissions,8);
        refreshStatus();
    }
    private String formatCoords(double lat,double lon){return String.format(Locale.US,"%.6f, %.6f",lat,lon);}
    private double[] parseCoords(){
        String raw=coordinates.getText().toString().trim();
        // Supports coordinates copied from maps, including a direct /@lat,lon,... map URL.
        int at=raw.indexOf("/@");if(at>=0)raw=raw.substring(at+2);
        String[] p=raw.split("[,\\s]+");
        if(p.length<2)throw new IllegalArgumentException("Enter latitude and longitude separated by a comma.");
        try{
            double a=Double.parseDouble(p[0]),b=Double.parseDouble(p[1]);
            if(!GeoFenceEngine.validCoordinates(a,b))throw new NumberFormatException();
            return new double[]{Math.round(a*1_000_000d)/1_000_000d,Math.round(b*1_000_000d)/1_000_000d};
        }catch(NumberFormatException ex){throw new IllegalArgumentException("Coordinates must be valid numbers: latitude −90 to 90, longitude −180 to 180.");}
    }
    private int parseRadius(){
        try{
            int v=Integer.parseInt(radius.getText().toString().trim());
            if(v<GeoFenceEngine.MIN_RADIUS||v>GeoFenceEngine.MAX_RADIUS)throw new NumberFormatException();
            return v;
        }catch(NumberFormatException ex){throw new IllegalArgumentException("Set a radius between 50 and 5,000 metres.");}
    }
    static boolean recent(GeoPrefs prefs,long now){
        long age=now-prefs.fixTime();
        return prefs.fixTime()>0&&age>=0&&age<=GeoFenceEngine.MAX_GAP_MS;
    }
    static String liveStatus(GeoPrefs prefs,long now,boolean separateDistance){
        String status=prefs.status();
        if(status.startsWith("Location is off"))return status;
        if("native".equals(prefs.state())&&prefs.fixTime()==0&&status.startsWith("Finding"))
            return "Finding your location. Shifts stay unchanged until it’s confirmed.";
        return separateDistance?status.replaceFirst(" · [0-9]+ m away$",""):status;
    }
    private void refreshStatus(){
        boolean running=Tracking.active(prefs);
        options.describe();
        long now=System.currentTimeMillis();
        boolean starting=prefs.enabled()&&!running&&requestedAt>0&&now-requestedAt<5000;
        boolean fresh=running&&recent(prefs,now);
        String state=running&&"sleep".equals(prefs.state())?"Scheduled sleep":running&&"registering".equals(prefs.state())?"Connecting…":running?"Monitoring active":starting?"Starting…":prefs.enabled()||prefs.configured()?"Monitoring paused":"Monitoring off";
        put(monitorStatus,state);monitorStatus.setTextColor(running?MINT:MUTED);
        String status;
        if(running){
            status=liveStatus(prefs,now,true);
        }else if(starting)status="Connecting to location services…";
        else if(prefs.enabled())status="error".equals(prefs.state())?prefs.status():"Monitoring was interrupted. Resume to track arrivals and departures.";
        else if(prefs.configured())status="Manual tracking is available. Your saved workplace stays on this phone.";
        else status="Set a workplace to tap in on arrival and tap out on departure.";
        put(detail,status);
        measurements.setVisibility(fresh?View.VISIBLE:View.GONE);
        if(fresh){
            put(distance,Math.round(prefs.distance())+" m");put(accuracy,"±"+Math.round(prefs.accuracy())+" m");
            put(lastFix,ShiftWidget.time(this,prefs.fixTime()));
        }
        events.setVisibility(prefs.lastEventTime()>0?View.VISIBLE:View.GONE);
        if(prefs.lastEventTime()>0){
            String when=new java.text.SimpleDateFormat("d MMM · HH:mm",Locale.getDefault()).format(new java.util.Date(prefs.lastEventTime()));
            put(lastTrigger,prefs.lastEvent().replace("Geofence entered. ","").replace("Geofence exited. ","")+"\n"+when);
        }
        put(notificationStatus,GeoMonitorService.notificationsAllowed(this)?"Arrival and departure alerts are enabled.":"Allow notifications to receive arrival and departure alerts.");
        if(picker==null){
            boolean actionable=!running||changed()||retrySystem();
            if(start.isEnabled()!=actionable){start.setEnabled(actionable);start.setAlpha(actionable?1f:.6f);}
        }
        put(start,running?(changed()?"Save changes":retrySystem()?"Enable system geofencing":"Workplace saved"):prefs.configured()&&!changed()?"Resume monitoring":"Save & start monitoring");
        pause.setVisibility(running||prefs.enabled()?View.VISIBLE:View.GONE);
    }
    private boolean retrySystem(){
        return playAvailable&&"native".equals(prefs.state())&&options.mode!=TrackingPolicy.HIGH;
    }
    private void saveAndStart(){
        View focus=getCurrentFocus();
        if(focus!=null){
            getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(focus.getWindowToken(),0);
            focus.clearFocus();
        }
        cancelPick();showPickMessage("",false);
        try{
            parseCoords();parseRadius();options.selected();feedback.setText("");
        }catch(IllegalArgumentException ex){feedback.setText(ex.getMessage());return;}
        requestEnable();
    }
    private void requestEnable(){
        if(!GeoLocation.precise(this)){requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},LOC_ENABLE);return;}
        if(!GeoLocation.enabled(this)){
            new AlertDialog.Builder(this).setTitle("Turn on location").setMessage("Location services must be enabled before automatic tracking can start.")
                .setNegativeButton("Cancel",null).setPositiveButton("Location settings",(d,w)->startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))).show();return;
        }
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},NOTIFY_ENABLE);return;
        }
        if(!GeoMonitorService.notificationsAllowed(this)){
            new AlertDialog.Builder(this).setTitle("Allow geofence notifications").setMessage("Enable Shift Hours notifications and its arrival/departure notification channel so you can receive geofence trigger alerts.")
                .setNegativeButton("Cancel",null).setPositiveButton("Notification settings",(d,w)->openNotifications()).show();return;
        }
        if(options.motion.isChecked()&&playAvailable&&!Tracking.activityAccess(this)
                &&options.mode==TrackingPolicy.HIGH){
            requestPermissions(new String[]{Manifest.permission.ACTIVITY_RECOGNITION},MOTION_ACCESS);
            return;
        }
        selectBackend();
    }
    private void selectBackend(){
        if(options.mode!=TrackingPolicy.HIGH&&!Tracking.background(this)&&Tracking.google(this)){
            AlertDialog d=new AlertDialog.Builder(this).setTitle("Allow background location?")
                .setMessage("Shift Hours uses your location even when closed to detect arrivals and departures. Choose Location → Allow all the time for system geofences, or use adaptive tracking with an ongoing notification.")
                .setNegativeButton("Cancel",null)
                .setNeutralButton("Use adaptive", (dialog,w)->activate())
                .setPositiveButton(Build.VERSION.SDK_INT==29?"Continue":"Settings",(dialog,w)->{
                    if(Build.VERSION.SDK_INT==29)requestPermissions(new String[]{Manifest.permission.ACCESS_BACKGROUND_LOCATION},BACKGROUND_ACCESS);
                    else{waitingBackground=true;openAppSettings();}
                }).show();styleDialog(d);return;
        }
        activate();
    }
    private void activate(){
        if(options.motion.isChecked()&&playAvailable&&!Tracking.activityAccess(this)&&!Tracking.background(this)){
            requestPermissions(new String[]{Manifest.permission.ACTIVITY_RECOGNITION},MOTION_FALLBACK);
            return;
        }
        if(!GeoLocation.precise(this)||!GeoLocation.enabled(this)||!GeoMonitorService.notificationsAllowed(this)){
            feedback.setText("Check precise location, phone location and notification access, then try again.");return;
        }
        try{
            double[] point=parseCoords();int r=parseRadius();
            TrackingPolicy policy=options.selected();
            if(!prefs.same(point[0],point[1],r))prefs.configure(point[0],point[1],r);
            prefs.policy(policy);
            editorPoint=coordinates.getText().toString().trim();editorRadius=radius.getText().toString().trim();
            prefs.setEnabled(true);requestedAt=System.currentTimeMillis();
            if(policy.mode!=TrackingPolicy.HIGH&&(!Tracking.google(this)||!Tracking.background(this)))
                Toast.makeText(this,"Using adaptive tracking with an ongoing notification",Toast.LENGTH_LONG).show();
            Tracking.reconcile(this,true);
            feedback.setText("");scroll.smoothScrollTo(0,0);
        }catch(IllegalArgumentException ex){feedback.setText(ex.getMessage());}
        refreshStatus();
    }
    private void pauseMonitoring(){
        Tracking.pause(this);
        feedback.setText("");Toast.makeText(this,"Monitoring paused. Shift unchanged.",Toast.LENGTH_SHORT).show();refreshStatus();
    }
    private void testNotification(){
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},NOTIFY_TEST);return;
        }
        if(GeoMonitorService.testNotification(this))Toast.makeText(this,"Test notification sent. No shift changed.",Toast.LENGTH_SHORT).show();
        else new AlertDialog.Builder(this).setTitle("Notifications are blocked").setMessage("Allow Shift Hours notifications and its geofence alerts.")
            .setNegativeButton("Cancel",null).setPositiveButton("Notification settings",(d,w)->openNotifications()).show();
    }
    private void openNotifications(){
        Intent i=new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName());startActivity(i);
    }
    private void openAppSettings(){startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));}
    private void openMap(){
        if(picker!=null){cancelPick();showPickMessage("Search cancelled. Coordinates unchanged.",false);}
        try{
            double[] p=parseCoords();String point=formatCoords(p[0],p[1]).replace(" ","");
            startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("geo:"+point+"?q="+Uri.encode(point+" (Workplace)"))));
        }catch(IllegalArgumentException e){feedback.setText(e.getMessage());}
        catch(ActivityNotFoundException ex){feedback.setText("No map application is available.");}
    }
    private long pendingDuration=PointChoice.QUICK_MS;
    private boolean waitingForSettings;
    private void showPickMessage(String text,boolean good){
        locationNote.setText(text);locationNote.setTextColor(good?MINT:GOLD);
        locationNote.setVisibility(text.isEmpty()?View.GONE:View.VISIBLE);
    }
    private void togglePick(){
        if(picker!=null){
            cancelPick();showPickMessage("Search cancelled. Coordinates unchanged.",false);
        }else pickLocation(PointChoice.QUICK_MS);
    }
    private void showLocationSettings(){
        waitingForSettings=true;
        try{startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));}
        catch(ActivityNotFoundException ex){waitingForSettings=false;showPickMessage("Enable Location in your phone settings and retry.",false);}
    }
    private void pickLocation(long duration){
        pendingDuration=duration;
        cancelPick();feedback.setText("");
        if(!GeoLocation.precise(this)){
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},LOC_PICK);return;
        }
        if(!GeoLocation.enabled(this)){
            showPickMessage("Phone location is off.",false);
            locationSettings.setVisibility(View.VISIBLE);return;
        }
        try{searchRadius=parseRadius();}catch(IllegalArgumentException ex){searchRadius=GeoFenceEngine.DEFAULT_RADIUS;}
        coordinates.clearFocus();radius.clearFocus();
        coordinates.setEnabled(false);radius.setEnabled(false);start.setEnabled(false);start.setAlpha(.45f);for(Button b:presets)b.setEnabled(false);
        pick.setText("Cancel search");
        showPickMessage("Checking recent locations…",false);
        picker=new WorkplaceLookup(manager,searchRadius,this::locationUpdate);
        picker.start(duration);
    }
    private String describe(PointChoice.Point point){
        long age=Math.max(0,(SystemClock.elapsedRealtime()-point.measured)/1000);
        return point.source+" · ±"+(int)Math.ceil(point.error)+" m · "+(age==0?"just now":age+" s ago");
    }
    private void locationUpdate(WorkplaceLookup request,PointChoice.Point best,long seconds,boolean done){
        if(request!=picker)return;
        long now=SystemClock.elapsedRealtime();
        if(done){
            picker=null;resetControls();
            if(best!=null&&best.ready(now,searchRadius)){selectPoint(best,false);return;}
            longSearch.setVisibility(View.VISIBLE);
        }
        estimate=best;
        useEstimate.setVisibility(best==null?View.GONE:View.VISIBLE);
        if(best!=null){
            useEstimate.setText("Review estimate (±"+(int)Math.ceil(best.error)+" m)");
            showPickMessage(describe(best)+(done?"\nCheck this estimate before using it.":"\nLooking for a better fix · "+seconds+" s left"),false);
        }else if(done){
            showPickMessage(request.reason()+" Try near a window or paste coordinates from Maps.",false);
            locationSettings.setVisibility(View.VISIBLE);
        }else{
            showPickMessage("Searching · "+seconds+" s left\n"+request.sources(),false);
        }
    }
    private void reviewEstimate(){
        PointChoice.Point point=estimate;
        if(point==null)return;
        cancelPick();
        if(!point.usable(SystemClock.elapsedRealtime())){showPickMessage("This estimate expired. Search again.",false);return;}
        showPickMessage("Coordinates unchanged. You can retry the search.",false);
        String warning=point.error>=searchRadius?"The accuracy range is as large as your geofence or larger. ":"";
        new AlertDialog.Builder(this).setTitle("Use this estimate?")
            .setMessage(formatCoords(point.lat,point.lon)+"\n"+describe(point)+"\n\n"+warning+
                "This point may be less accurate or from an earlier reading. Verify it in Maps before saving.")
            .setNegativeButton("Cancel",null)
            .setPositiveButton("Use estimate",(d,w)->selectPoint(point,true)).show();
    }
    private void selectPoint(PointChoice.Point point,boolean estimated){
        cancelPick();
        if(!point.usable(SystemClock.elapsedRealtime())){showPickMessage("This position expired. Search again.",false);return;}
        coordinates.setText(formatCoords(point.lat,point.lon));
        showPickMessage(describe(point)+(estimated?"\nEstimate selected. Check in Maps before saving.":"\nPoint selected. Save to apply."),!estimated);
    }
    private void resetControls(){
        coordinates.setEnabled(true);radius.setEnabled(true);start.setEnabled(true);start.setAlpha(1f);for(Button b:presets)b.setEnabled(true);
        pick.setText("Use current location");refreshStatus();
    }
    private void cancelPick(){
        if(picker!=null){picker.cancel();picker=null;}
        resetControls();estimate=null;
        useEstimate.setVisibility(View.GONE);longSearch.setVisibility(View.GONE);locationSettings.setVisibility(View.GONE);
    }
    @Override public void onRequestPermissionsResult(int req,String[] permissions,int[] results){
        super.onRequestPermissionsResult(req,permissions,results);
        if(req==MOTION_ACCESS||req==MOTION_FALLBACK){
            if(!Tracking.activityAccess(this)){
                options.motion.setChecked(false);
                Toast.makeText(this,"Continuing without motion detection",Toast.LENGTH_SHORT).show();
            }
            if(req==MOTION_FALLBACK)activate();else selectBackend();
        }else if(req==BACKGROUND_ACCESS){
            activate();
        }else if(req==LOC_PICK||req==LOC_ENABLE){
            if(GeoLocation.precise(this)){if(req==LOC_PICK)pickLocation(pendingDuration);else requestEnable();}
            else if(req==LOC_PICK){
                showPickMessage("Allow precise location while using the app, then retry.",false);
                new AlertDialog.Builder(this).setTitle("Allow precise location")
                    .setMessage("In Permissions → Location, select While using the app and switch on precise location.")
                    .setNegativeButton("Cancel",null).setPositiveButton("App settings",(d,w)->{waitingForSettings=true;openAppSettings();}).show();
            }else feedback.setText("Precise location is required. Select Precise and While using the app in permission settings.");
        }else if(req==NOTIFY_TEST){
            if(GeoMonitorService.notificationsAllowed(this))testNotification();
            else feedback.setText("Notification permission was not granted.");
        }else if(req==NOTIFY_ENABLE){
            if(GeoMonitorService.notificationsAllowed(this))requestEnable();
            else feedback.setText("Notification permission is required for automatic tracking alerts. Allow it in app settings.");
        }
    }
    @Override protected void onResume(){
        super.onResume();handler.removeCallbacks(tick);handler.post(tick);
        playAvailable=Tracking.google(this);
        if(waitingBackground){
            waitingBackground=false;
            if(Tracking.background(this))activate();
            else feedback.setText("Background access is off. Save again and choose Use adaptive to continue.");
        }else Tracking.checkOnOpen(this);
        if(waitingForSettings){
            waitingForSettings=false;
            if(GeoLocation.precise(this)&&GeoLocation.enabled(this))pickLocation(pendingDuration);
        }
    }
    @Override protected void onPause(){
        handler.removeCallbacks(tick);
        if(picker!=null){cancelPick();showPickMessage("Search stopped. Tap Use current location to retry.",false);}
        super.onPause();
    }
    @Override protected void onDestroy(){if(picker!=null)picker.cancel();super.onDestroy();}
}
