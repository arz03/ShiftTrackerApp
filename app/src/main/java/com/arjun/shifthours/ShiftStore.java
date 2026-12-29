package com.arjun.shifthours;
import android.content.*;
import org.json.*;
import java.util.*;
import java.time.*;
public final class ShiftStore {
    private final SharedPreferences prefs;
    public ShiftStore(Context c){prefs=c.getSharedPreferences("shifts",Context.MODE_PRIVATE);}
    public long goal(){
        return 60000L*prefs.getInt("goal_minutes",(int)(ShiftMath.DAY_GOAL/60000));
    }
    public boolean setGoal(int hours,int minutes){
        if(hours<0||hours>24||minutes<0||minutes>=60)return false;
        int total=hours*60+minutes;
        return total>=1&&total<=1440&&prefs.edit().putInt("goal_minutes",total).commit();
    }
    public long active(){return prefs.getLong("active",0);}
    public List<ShiftMath.Interval> history(){
        List<ShiftMath.Interval> list=new ArrayList<>();
        try{
            JSONArray a=new JSONArray(prefs.getString("history","[]"));
            for(int i=0;i<a.length();i++){
                JSONArray pair=a.getJSONArray(i);
                list.add(new ShiftMath.Interval(pair.getLong(0),pair.getLong(1)));
            }
        }catch(JSONException e){throw new IllegalStateException("Cannot read saved shifts",e);}
        return list;
    }
    public long lastManualAction(){return prefs.getLong("manual_action",0);}
    public void start(long now){if(active()==0) prefs.edit().putLong("active",now).putLong("manual_action",now).commit();}
    public void stop(long now){
        long start=active(); if(start==0)return;
        List<ShiftMath.Interval> list=history(); list.add(new ShiftMath.Interval(start,now));
        save(list,0,now);
    }
    public void discardActive(){prefs.edit().remove("active").putLong("manual_action",System.currentTimeMillis()).commit();}
    public boolean autoStart(long time,long now){
        if(active()!=0 || time<lastManualAction() || ShiftMath.validateActive(history(),time,now)!=null)return false;
        return prefs.edit().putLong("active",time).commit();
    }
    public boolean autoStop(long time,long now){
        long start=active();
        if(start==0||time<start||time>now||time<lastManualAction())return false;
        List<ShiftMath.Interval> list=history();
        list.add(new ShiftMath.Interval(start,time));
        return save(list,0);
    }
    public void removeLast(){
        List<ShiftMath.Interval> list=history();if(!list.isEmpty()){list.remove(list.size()-1);save(list,active());}
    }
    public String addShift(long start,long end,long now){
        List<ShiftMath.Interval> list=history();
        String error=ShiftMath.validate(list,-1,active(),start,end,now);
        if(error!=null)return error;
        list.add(new ShiftMath.Interval(start,end));
        return save(list,active())?null:"Unable to save this session.";
    }
    private boolean matches(List<ShiftMath.Interval> list,int i,ShiftMath.Interval original){
        return i>=0 && i<list.size() && list.get(i).start==original.start && list.get(i).end==original.end;
    }
    public String editShift(int i,ShiftMath.Interval original,long start,long end,long now){
        List<ShiftMath.Interval> list=history();
        if(!matches(list,i,original))return "This session changed. Close and reopen the editor.";
        String error=ShiftMath.validate(list,i,active(),start,end,now);
        if(error!=null)return error;
        list.set(i,new ShiftMath.Interval(start,end));
        return save(list,active())?null:"Unable to save changes.";
    }
    public String deleteShift(int i,ShiftMath.Interval original){
        List<ShiftMath.Interval> list=history();
        if(!matches(list,i,original))return "This session changed. Please reload.";
        list.remove(i);
        return save(list,active())?null:"Unable to delete this session.";
    }
    public String editActive(long original,long start,long now){
        if(original==0 || active()!=original)return "The active session changed. Close and reopen the editor.";
        String error=ShiftMath.validateActive(history(),start,now);
        if(error!=null)return error;
        return prefs.edit().putLong("active",start).commit()?null:"Unable to save changes.";
    }
    private boolean save(List<ShiftMath.Interval> list,long active){return save(list,active,0);}
    private boolean save(List<ShiftMath.Interval> list,long active,long manualTime){
        JSONArray a=new JSONArray();
        for(ShiftMath.Interval i:list){JSONArray pair=new JSONArray();pair.put(i.start);pair.put(i.end);a.put(pair);}
        SharedPreferences.Editor ed=prefs.edit().putString("history",a.toString()).putLong("active",active);
        if(manualTime>0)ed.putLong("manual_action",manualTime);
        return ed.commit();
    }
    public Snapshot snapshot(long now){
        List<ShiftMath.Interval> list=history();long active=active();
        ZoneId zone=ZoneId.systemDefault();
        long day=ShiftMath.startOfDay(now,zone),week=ShiftMath.startOfWeek(now,zone);
        long daily=ShiftMath.total(list,active,now,day,now),weekly=ShiftMath.total(list,active,now,week,now);
        long shown=active;
        if(shown==0&&!list.isEmpty()){
            for(ShiftMath.Interval shift:list)
                if(shift.start>=day && shift.start<=now && shift.start>shown)shown=shift.start;
        }
        return new Snapshot(active,shown,daily,weekly,goal());
    }
    public static final class Snapshot {
        public final long active,start,daily,weekly,goal;
        Snapshot(long active,long start,long daily,long weekly,long goal){this.goal=goal;this.active=active;this.start=start;this.daily=daily;this.weekly=weekly;}
        public long target(){return start>0?start+goal:0;}
    }
}
