package com.arjun.shifthours;

import android.app.TimePickerDialog;
import android.view.*;
import android.widget.*;
import java.time.DayOfWeek;
import java.time.format.TextStyle;
import java.util.Locale;
import static com.arjun.shifthours.Screen.*;

final class TrackingOptions {
    final GeoActivity host;
    final GeoPrefs prefs;
    final Button[] modes=new Button[3], days=new Button[7];
    final TextView hint,diagnostics;
    final Switch schedule,motion;
    final LinearLayout window;
    final Button start,end;
    int mode,mask,from,to;

    TrackingOptions(GeoActivity h,GeoPrefs p,LinearLayout stats){
        host=h;prefs=p;
        TrackingPolicy initial=p.policy();
        mode=initial.mode;mask=initial.days;from=initial.start;to=initial.end;
        diagnostics=h.label("",13,MUTED,false);
        h.add(stats,diagnostics,12);
        h.add(h.body,h.label("Battery & tracking",20,TEXT,true),22);
        LinearLayout card=h.card();h.add(h.body,card,10);
        LinearLayout buttons=h.row();
        for(int i=0;i<3;i++){
            final int index=i;
            Button b=h.button(TrackingPolicy.MODES[i],LAV,()->{mode=index;redraw();});
            b.setTextSize(13);b.setPadding(h.dp(3),h.dp(7),h.dp(3),h.dp(7));
            b.setMinHeight(h.dp(54));modes[i]=b;h.flex(buttons,b,1,i==0?0:5);
        }
        h.add(card,buttons,0);
        hint=h.label("",14,MUTED,false);h.add(card,hint,12);
        h.divider(card,16);
        motion=toggle("Motion detection",initial.motion);h.add(card,motion,4);
        h.add(card,h.label("High Accuracy and adaptive fallback can use physical activity to check less often while still and speed up when you move.",13,MUTED,false),0);
        h.divider(card,16);
        schedule=toggle("Work schedule",initial.schedule);h.add(card,schedule,4);
        h.add(card,h.label("Only monitor on selected days and times. An open shift always keeps tracking awake.",13,MUTED,false),0);
        window=h.col();h.add(card,window,14);
        LinearLayout week=h.row();
        for(int i=0;i<7;i++){
            final int index=i;
            DayOfWeek d=DayOfWeek.of(i+1);
            Button day=h.button(d.getDisplayName(TextStyle.NARROW,Locale.getDefault()),LAV,
                ()->{mask^=1<<index;redraw();});
            day.setContentDescription(d.getDisplayName(TextStyle.FULL,Locale.getDefault()));
            day.setTextSize(14);day.setPadding(0,0,0,0);days[i]=day;h.flex(week,day,1,i==0?0:4);
        }
        h.add(window,week,0);
        LinearLayout times=h.row();
        start=h.button("",LAV,()->pick(true));end=h.button("",LAV,()->pick(false));
        h.flex(times,start,1,0);h.flex(times,end,1,8);h.add(window,times,12);
        h.add(window,h.label("Overnight hours count toward the day you start. Android may delay a scheduled wake-up.",12,MUTED,false),10);
        schedule.setOnCheckedChangeListener((button,on)->redraw());
        motion.setOnCheckedChangeListener((button,on)->redraw());
        redraw();
    }
    private Switch toggle(String title,boolean on){
        Switch s=new Switch(host);s.setText(title);s.setChecked(on);s.setTextColor(TEXT);
        s.setTextSize(15);s.setMinHeight(host.dp(48));s.setSwitchPadding(host.dp(10));return s;
    }
    private void pick(boolean first){
        int t=first?from:to;
        new TimePickerDialog(host,(view,h,m)->{if(first)from=h*60+m;else to=h*60+m;redraw();},
            t/60,t%60,true).show();
    }
    private void highlight(Button b,boolean selected){
        b.setSelected(selected);b.setBackground(host.surface(selected?TINT:SOFT,11));
        b.setTextColor(selected?MINT:MUTED);
    }
    private void redraw(){
        for(int i=0;i<3;i++)highlight(modes[i],mode==i);
        for(int i=0;i<7;i++)highlight(days[i],(mask&(1<<i))!=0);
        window.setVisibility(schedule.isChecked()?View.VISIBLE:View.GONE);
        start.setText(String.format(Locale.US,"From %02d:%02d",from/60,from%60));
        end.setText(String.format(Locale.US,"Until %02d:%02d",to/60,to%60));
        String text=mode==0?"Uses system geofences only. Alerts can take several minutes.":
            mode==1?"Uses system geofences and briefly checks location to confirm a crossing.":
            "Adaptive location checks with an ongoing notification. Uses more battery near the boundary.";
        if(mode!=2)text+=" Requires Google Play services and background location. Adaptive tracking is available as a fallback.";
        hint.setText(text);
        host.optionsChanged();
    }
    TrackingPolicy selected(){
        if(schedule.isChecked()&&(mask==0||from==to))throw new IllegalArgumentException("Choose at least one workday and different start and end times.");
        return new TrackingPolicy(mode,schedule.isChecked(),mask,from,to,motion.isChecked());
    }
    boolean changed(){
        TrackingPolicy p=prefs.policy();
        return mode!=p.mode||schedule.isChecked()!=p.schedule||mask!=p.days||
               from!=p.start||to!=p.end||motion.isChecked()!=p.motion;
    }
    void describe(){
        int seconds=prefs.p.getInt("interval",0);
        String method;
        if(!prefs.enabled())method="Paused";
        else if("native".equals(prefs.state()))method=prefs.policy().mode==2?"Adaptive GPS":"Adaptive fallback";
        else if("sleep".equals(prefs.state()))method="Scheduled sleep";
        else method=TrackingPolicy.MODES[prefs.policy().mode];
        if(seconds>0)method+=" · "+(seconds%60==0?seconds/60+" min":seconds+" s")+" interval";
        if(prefs.policy().motion&&prefs.enabled()&&"native".equals(prefs.state())){
            method+="\nMotion · "+(prefs.p.getBoolean("motionOn",false)&&Tracking.activityAccess(host)?
                    TrackingPolicy.MOTIONS[prefs.movement()]:"Unavailable");
        }
        if(prefs.enabled()||prefs.tally("requests")>0||prefs.tally("signals")>0){
            method+="\nToday · "+prefs.tally("requests")+" location requests · "+prefs.tally("fixes")+
                    " readings · "+prefs.tally("signals")+" fence signals";
            host.put(diagnostics,method);diagnostics.setVisibility(View.VISIBLE);
        }else diagnostics.setVisibility(View.GONE);
    }
}
