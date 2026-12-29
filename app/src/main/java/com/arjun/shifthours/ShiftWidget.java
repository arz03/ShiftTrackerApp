package com.arjun.shifthours;
import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.os.SystemClock;
import android.widget.RemoteViews;
import android.text.format.DateFormat;
import java.util.Date;
public class ShiftWidget extends AppWidgetProvider {
    static final String START="com.arjun.shifthours.START", STOP="com.arjun.shifthours.STOP", REFRESH="com.arjun.shifthours.REFRESH", TICK="com.arjun.shifthours.TICK";
    static String time(Context c,long timestamp){return timestamp==0?"—":DateFormat.getTimeFormat(c).format(new Date(timestamp));}
    static PendingIntent action(Context c,String action){
        Intent i=new Intent(c,ShiftWidget.class).setAction(action);
        return PendingIntent.getBroadcast(c,0,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }
    static ComponentName component(Context c){return new ComponentName(c,ShiftWidget.class);}
    public static void updateAll(Context c){
        AppWidgetManager m=AppWidgetManager.getInstance(c);
        int[] ids=m.getAppWidgetIds(component(c));
        ShiftStore.Snapshot s=new ShiftStore(c).snapshot(System.currentTimeMillis());
        for(int id:ids)render(c,m,id,s);
        AlarmManager alarms=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);
        PendingIntent tick=action(c,TICK);
        alarms.cancel(tick);
        if(ids.length>0 && s.active>0){
            alarms.setInexactRepeating(AlarmManager.ELAPSED_REALTIME,SystemClock.elapsedRealtime()+60000,60000,tick);
        }
    }
    private static void render(Context c,AppWidgetManager m,int id,ShiftStore.Snapshot s){
        RemoteViews v=new RemoteViews(c.getPackageName(),R.layout.shift_widget);
        int height=m.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,150);
        // Scale larger widgets rather than leaving their content clustered at the top.
        {
            int timeSize=height>=300?32:height>=230?27:22;
            int labelSize=height>=300?16:height>=230?14:12;
            int titleSize=height>=300?15:height>=230?13:12;
            for(int view:new int[]{R.id.start_time,R.id.target_time})
                v.setTextViewTextSize(view,android.util.TypedValue.COMPLEX_UNIT_SP,timeSize);
            for(int view:new int[]{R.id.start_caption,R.id.target_caption,R.id.daily_caption,R.id.weekly_caption,R.id.daily_label,R.id.weekly_label})
                v.setTextViewTextSize(view,android.util.TypedValue.COMPLEX_UNIT_SP,labelSize);
            for(int view:new int[]{R.id.open_app,R.id.status,R.id.action,R.id.action_stop})
                v.setTextViewTextSize(view,android.util.TypedValue.COMPLEX_UNIT_SP,titleSize);
        }
        v.setTextViewText(R.id.status,s.active>0?(s.daily>=ShiftMath.DAY_GOAL?"GOAL MET":"ON SHIFT"):(s.daily>0?"OFF SHIFT":"READY"));
        v.setTextViewText(R.id.start_time,time(c,s.start));
        v.setTextViewText(R.id.target_time,time(c,s.target()));
        v.setTextViewText(R.id.daily_label,ShiftMath.duration(s.daily)+" / 9h");
        v.setTextViewText(R.id.weekly_label,ShiftMath.duration(s.weekly)+" / 45h");
        v.setProgressBar(R.id.daily_bar,1000,ShiftMath.progress(s.daily,ShiftMath.DAY_GOAL),false);
        v.setProgressBar(R.id.weekly_bar,1000,ShiftMath.progress(s.weekly,ShiftMath.WEEK_GOAL),false);
        v.setViewVisibility(R.id.action,s.active>0?android.view.View.GONE:android.view.View.VISIBLE);
        v.setViewVisibility(R.id.action_stop,s.active>0?android.view.View.VISIBLE:android.view.View.GONE);
        v.setOnClickPendingIntent(R.id.action,action(c,START));
        v.setOnClickPendingIntent(R.id.action_stop,action(c,STOP));
        v.setOnClickPendingIntent(R.id.refresh,action(c,REFRESH));
        Intent open=new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        v.setOnClickPendingIntent(R.id.open_app,PendingIntent.getActivity(c,0,open,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));
        m.updateAppWidget(id,v);
    }
    @Override public void onUpdate(Context c,AppWidgetManager m,int[] ids){updateAll(c);}
    @Override public void onAppWidgetOptionsChanged(Context c,AppWidgetManager m,int id,android.os.Bundle options){updateAll(c);}
    @Override public void onDisabled(Context c){((AlarmManager)c.getSystemService(Context.ALARM_SERVICE)).cancel(action(c,TICK));}
    @Override public void onReceive(Context c,Intent intent){
        super.onReceive(c,intent);
        String a=intent.getAction(); if(a==null)return;
        ShiftStore store=new ShiftStore(c);
        long now=System.currentTimeMillis();
        if(START.equals(a))store.start(now);
        else if(STOP.equals(a))store.stop(now);
        else if(TICK.equals(a)){
            // A repeating alarm already exists: do not reset its schedule on every tick.
            AppWidgetManager m=AppWidgetManager.getInstance(c);
            ShiftStore.Snapshot s=store.snapshot(now);
            for(int id:m.getAppWidgetIds(component(c)))render(c,m,id,s);
            return;
        }else if(!REFRESH.equals(a)&&!Intent.ACTION_BOOT_COMPLETED.equals(a)&&!Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)&&!Intent.ACTION_TIME_CHANGED.equals(a)&&!Intent.ACTION_TIMEZONE_CHANGED.equals(a))return;
        if(START.equals(a)||STOP.equals(a))Tracking.shiftChanged(c);
        updateAll(c);
    }
}
