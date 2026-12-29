package com.arjun.shifthours;

import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.os.SystemClock;
import android.widget.RemoteViews;
import android.text.format.DateFormat;
import java.time.ZoneId;
import java.util.Date;

public class ShiftWidget extends AppWidgetProvider {
    // Keep the original receiver for installed widgets and all shared actions.
    public static final class Focus extends ShiftWidget {}
    public static final class TwinRings extends ShiftWidget {}
    public static final class TimeCard extends ShiftWidget {}
    public static final class Compact extends ShiftWidget {}

    enum Style {
        CLASSIC("Classic",ShiftWidget.class,R.layout.shift_widget),
        FOCUS("Focus",Focus.class,R.layout.widget_focus),
        RINGS("Twin Rings",TwinRings.class,R.layout.widget_twin_rings),
        CARD("Time Card",TimeCard.class,R.layout.widget_time_card),
        COMPACT("Compact",Compact.class,R.layout.widget_compact);

        final String title;
        final Class<? extends ShiftWidget> provider;
        final int layout;
        Style(String title,Class<? extends ShiftWidget> provider,int layout){
            this.title=title;
            this.provider=provider;
            this.layout=layout;
        }
        ComponentName component(Context c){return new ComponentName(c,provider);}
    }

    static final String START="com.arjun.shifthours.START", STOP="com.arjun.shifthours.STOP",
        REFRESH="com.arjun.shifthours.REFRESH", TICK="com.arjun.shifthours.TICK";

    static String time(Context c,long timestamp){
        return timestamp==0?"—":DateFormat.getTimeFormat(c).format(new Date(timestamp));
    }
    static PendingIntent action(Context c,String action){
        Intent i=new Intent(c,ShiftWidget.class).setAction(action);
        return PendingIntent.getBroadcast(c,0,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }
    public static void updateAll(Context c){update(c,false);}

    private static void update(Context c,boolean ticking){
        AppWidgetManager manager=AppWidgetManager.getInstance(c);
        long now=System.currentTimeMillis();
        ShiftStore.Snapshot s=new ShiftStore(c).snapshot(now);
        boolean installed=false;
        for(Style style:Style.values()){
            int[] ids=manager.getAppWidgetIds(style.component(c));
            if(ids.length==0)continue;
            installed=true;
            if(style==Style.CLASSIC){
                for(int id:ids){
                    int height=manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,150);
                    manager.updateAppWidget(id,views(c,style,s,now,height,false));
                }
            }else{
                manager.updateAppWidget(ids,views(c,style,s,now,0,false));
            }
        }
        // One shared inexact alarm, independent of the number of styles or copies.
        boolean needed=installed&&s.active>0;
        if(ticking&&needed)return;
        AlarmManager alarms=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);
        PendingIntent tick=action(c,TICK);
        alarms.cancel(tick);
        if(needed){
            alarms.setInexactRepeating(AlarmManager.ELAPSED_REALTIME,SystemClock.elapsedRealtime()+60000,60000,tick);
        }else if(installed&&s.weekly>0){
            // Clear stale totals after midnight without waking the phone to poll.
            java.time.LocalDate day=java.time.LocalDate.now();
            java.time.LocalDate reset=s.daily>0?day.plusDays(1):day.plusDays(8-day.getDayOfWeek().getValue());
            alarms.set(AlarmManager.RTC,reset.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(),tick);
        }
    }

    static RemoteViews views(Context c,Style style,ShiftStore.Snapshot s,long now,int height,boolean preview){
        RemoteViews v=new RemoteViews(c.getPackageName(),style.layout);
        boolean active=s.active>0, classic=style==Style.CLASSIC, compact=style==Style.COMPACT;
        String start=time(c,s.start),target=time(c,s.target());
        ZoneId zone=ZoneId.systemDefault();
        if(s.start>0&&ShiftMath.startOfDay(s.start,zone)!=ShiftMath.startOfDay(s.target(),zone))target+=" +1";
        String goal=ShiftMath.goalLabel(s.goal);
        String day=ShiftMath.duration(s.daily)+" / "+goal,week=ShiftMath.duration(s.weekly)+" / 45h";
        int dailyProgress=ShiftMath.progress(s.daily,s.goal),weeklyProgress=ShiftMath.progress(s.weekly,ShiftMath.WEEK_GOAL);
        String left=now>=s.target()?"Target reached":ShiftMath.duration(s.target()-now+59999)+" left";
        if(!compact&&!classic)v.setTextViewText(R.id.status,active?"On shift":"Off shift");
        if(!classic)v.setTextViewText(R.id.remaining,active?left:compact?"Off shift":goal+" shift");
        if(style==Style.RINGS){
            v.setImageViewBitmap(R.id.rings,WidgetGraphics.rings(dailyProgress,weeklyProgress));
            v.setTextViewText(R.id.range,s.start>0?start+" → "+target:"No shift today");
        }else{
            v.setTextViewText(R.id.target_time,compact&&s.start==0?goal:target);
            boolean inline=style==Style.FOCUS||compact;
            v.setTextViewText(R.id.start_time,inline?(s.start>0?"In at "+start:"Ready to start"):start);
            if(!classic)v.setTextViewText(R.id.target_caption,compact?(active?"TAP OUT AT":s.start>0?"LAST TARGET":"SHIFT LENGTH"):
                (!active&&s.start>0?"Last target":"Target tap out"));
            v.setProgressBar(R.id.weekly_bar,1000,weeklyProgress,false);
            if(style==Style.CARD)v.setImageViewBitmap(R.id.ticks,WidgetGraphics.ticks(dailyProgress));
            else v.setProgressBar(R.id.daily_bar,1000,dailyProgress,false);
        }
        v.setTextViewText(R.id.daily_label,compact?"Today  "+day:day);
        v.setTextViewText(R.id.weekly_label,compact?"Week  "+week:style==Style.CARD?"This week  "+week:week);
        if(classic){
            sizeClassic(v,height);
            v.setTextViewText(R.id.status,active?(s.daily>=s.goal?"GOAL MET":"ON SHIFT"):(s.daily>0?"OFF SHIFT":"READY"));
            v.setViewVisibility(R.id.action,active?android.view.View.GONE:android.view.View.VISIBLE);
            v.setViewVisibility(R.id.action_stop,active?android.view.View.VISIBLE:android.view.View.GONE);
        }else v.setTextViewText(R.id.action,active?"Tap out":"Tap in");
        if(!preview){
            v.setOnClickPendingIntent(R.id.action,action(c,active&&!classic?STOP:START));
            if(classic){
                v.setOnClickPendingIntent(R.id.action_stop,action(c,STOP));
                v.setOnClickPendingIntent(R.id.refresh,action(c,REFRESH));
            }
            Intent open=new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            v.setOnClickPendingIntent(R.id.widget_root,PendingIntent.getActivity(c,0,open,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));
        }
        return v;
    }

    private static void sizeClassic(RemoteViews v,int height){
        int labelSize=height>=300?16:height>=230?14:12;
        int titleSize=height>=300?15:height>=230?13:12;
        for(int view:new int[]{R.id.start_caption,R.id.target_caption,R.id.daily_caption,R.id.weekly_caption,R.id.daily_label,R.id.weekly_label})
            v.setTextViewTextSize(view,android.util.TypedValue.COMPLEX_UNIT_SP,labelSize);
        for(int view:new int[]{R.id.open_app,R.id.status,R.id.action,R.id.action_stop})
            v.setTextViewTextSize(view,android.util.TypedValue.COMPLEX_UNIT_SP,titleSize);
    }

    @Override public void onUpdate(Context c,AppWidgetManager m,int[] ids){updateAll(c);}
    @Override public void onAppWidgetOptionsChanged(Context c,AppWidgetManager m,int id,android.os.Bundle options){updateAll(c);}
    @Override public void onDisabled(Context c){updateAll(c);}
    @Override public void onReceive(Context c,Intent intent){
        super.onReceive(c,intent);
        String a=intent.getAction();
        if(TICK.equals(a)){update(c,true);return;}
        if(START.equals(a)||STOP.equals(a)){
            ShiftStore store=new ShiftStore(c);
            if(START.equals(a))store.start(System.currentTimeMillis());
            else store.stop(System.currentTimeMillis());
            Tracking.shiftChanged(c);
        }else if(!REFRESH.equals(a)&&!Intent.ACTION_BOOT_COMPLETED.equals(a)&&!Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)&&!Intent.ACTION_TIME_CHANGED.equals(a)&&!Intent.ACTION_TIMEZONE_CHANGED.equals(a))return;
        updateAll(c);
    }
}
