package com.arjun.shifthours;
import android.location.*;
import android.os.*;
public class LookupTest implements WorkplaceLookup.Callback {
    int updates=0;boolean done;PointChoice.Point best;long seconds;
    public void onUpdate(WorkplaceLookup req,PointChoice.Point point,long remaining,boolean complete){
        updates++;done=complete;best=point;seconds=remaining;
    }
    static void check(boolean v,String msg){if(!v)throw new AssertionError(msg);}
    public static void main(String[] args){
        LocationManager m=new LocationManager();LookupTest output=new LookupTest();
        m.cache.put("passive",new Location("passive",18,SystemClock.now-2100));
        new WorkplaceLookup(m,200,output).start(PointChoice.QUICK_MS);
        check(output.done&&output.best.error==18&&m.listeners.isEmpty(),"instant recent cache");
        m.cache.clear();output=new LookupTest();
        WorkplaceLookup lookup=new WorkplaceLookup(m,200,output);
        lookup.start(PointChoice.QUICK_MS);
        check(m.listeners.size()==3&&m.listeners.contains("network"),"all providers requested");
        Handler.advance(3000);
        lookup.onLocationChanged(new Location("network",85,SystemClock.now));
        check(!output.done&&output.best.error==85&&output.seconds==9,"early estimate with countdown");
        Handler.advance(3000);
        lookup.onLocationChanged(new Location("gps",12,SystemClock.now));
        check(output.done&&output.best.error==12&&m.listeners.isEmpty(),"refined reading and cleanup");
        int count=output.updates;
        lookup.onLocationChanged(new Location("gps",3,SystemClock.now));
        Handler.advance(20000);check(output.updates==count,"late callback ignored");
        m.failFused=true;output=new LookupTest();
        lookup=new WorkplaceLookup(m,200,output);lookup.start(PointChoice.QUICK_MS);
        check(m.listeners.size()==2&&m.listeners.contains("network"),"fused failure isolation");
        Handler.advance(11999);check(!output.done,"timeout not early");
        Handler.advance(1);check(output.done&&output.best==null&&m.listeners.isEmpty(),"12 second timeout");
        Build.VERSION.SDK_INT=26;output=new LookupTest();
        lookup=new WorkplaceLookup(m,200,output);lookup.start(PointChoice.EXTENDED_MS);
        check(m.legacy,"old API path");Handler.advance(14000);check(!output.done,"long search opt-in");
        lookup.cancel();count=output.updates;Handler.advance(50000);
        check(output.updates==count&&m.listeners.isEmpty(),"cancel cleanup");
        System.out.println("Simulated provider callbacks, timeout, cancellation and compatibility tests passed.");
    }
}
