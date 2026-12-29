package com.arjun.shifthours;
import android.content.*;

final class GeoPrefs {
    final SharedPreferences p;
    GeoPrefs(Context c){p=c.getSharedPreferences("geofence",Context.MODE_PRIVATE);}
    boolean configured(){return p.getBoolean("configured",false);}
    boolean enabled(){return p.getBoolean("enabled",false);}
    double lat(){return Double.longBitsToDouble(p.getLong("lat",0));}
    double lon(){return Double.longBitsToDouble(p.getLong("lon",0));}
    int radius(){return p.getInt("radius",GeoFenceEngine.DEFAULT_RADIUS);}
    int stable(){return p.getInt("stable",GeoFenceEngine.UNKNOWN);}
    String status(){return p.getString("status","Monitoring is off.");}
    String lastEvent(){return p.getString("lastEvent","No geofence triggers yet.");}
    long lastEventTime(){return p.getLong("lastEventTime",0);}
    long fixTime(){return p.getLong("fixTime",0);}
    float distance(){return p.getFloat("distance",-1);}
    float accuracy(){return p.getFloat("accuracy",-1);}
    boolean same(double lat,double lon,int radius){
        return configured()&&Double.compare(lat,lat())==0&&Double.compare(lon,lon())==0&&radius==radius();
    }
    void configure(double lat,double lon,int radius){
        if(same(lat,lon,radius))return;
        p.edit().putBoolean("configured",true).putLong("lat",Double.doubleToLongBits(lat))
            .putLong("lon",Double.doubleToLongBits(lon)).putInt("radius",radius)
            .putInt("stable",GeoFenceEngine.UNKNOWN).remove("fixTime").remove("distance").remove("accuracy")
            .putString("status","Location saved. Waiting for monitoring.").commit();
    }
    void setEnabled(boolean enabled){
        SharedPreferences.Editor ed=p.edit().putBoolean("enabled",enabled);
        if(!enabled)ed.putInt("stable",GeoFenceEngine.UNKNOWN).putString("status","Monitoring is paused. Manual tracking still works.");
        ed.commit();
    }
    void stable(int v){p.edit().putInt("stable",v).commit();}
    void status(String value){p.edit().putString("status",value).apply();}
    void diagnostic(double distance,float accuracy,long time,String status){
        p.edit().putFloat("distance",(float)distance).putFloat("accuracy",accuracy).putLong("fixTime",time).putString("status",status).apply();
    }
    void event(String message,long time){
        p.edit().putString("lastEvent",message).putLong("lastEventTime",time).commit();
    }

    TrackingPolicy policy(){
        return new TrackingPolicy(p.getInt("mode",TrackingPolicy.BALANCED),p.getBoolean("schedule",false),
            p.getInt("days",31),p.getInt("start",480),p.getInt("end",1260),p.getBoolean("motion",false));
    }
    void policy(TrackingPolicy t){
        p.edit().putInt("mode",t.mode).putBoolean("schedule",t.schedule).putInt("days",t.days)
            .putInt("start",t.start).putInt("end",t.end).putBoolean("motion",t.motion).apply();
    }
    String state(){return p.getString("state","off");}
    void state(String value,String text){
        p.edit().putString("state",value).putString("status",text).putInt("interval",0).apply();
    }
    int generation(){return p.getInt("generation",0);}
    int invalidate(){
        int next=generation()+1;
        p.edit().putInt("generation",next).putLong("since",System.currentTimeMillis())
            .remove("lastSignal").remove("motionTime").remove("movement").remove("motionOn")
            .remove("fixTime").remove("interval").apply();
        return next;
    }
    int movement(){
        long age=android.os.SystemClock.elapsedRealtime()-p.getLong("motionTime",-1);
        return age<0||age>3_600_000?0:p.getInt("movement",0);
    }
    void count(String metric){
        String today=java.time.LocalDate.now().toString();
        SharedPreferences.Editor e=p.edit();
        if(!today.equals(p.getString("countDay",""))){
            e.putString("countDay",today).putInt("fixes",0).putInt("requests",0).putInt("signals",0);
        }
        e.putInt(metric,tally(metric)+1).apply();
    }
    int tally(String metric){
        return java.time.LocalDate.now().toString().equals(p.getString("countDay",""))?p.getInt(metric,0):0;
    }
}
