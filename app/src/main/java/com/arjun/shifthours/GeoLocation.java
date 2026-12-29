package com.arjun.shifthours;
import android.Manifest;
import android.content.*;
import android.content.pm.PackageManager;
import android.location.*;
import android.os.*;


final class GeoLocation {
    static boolean precise(Context c){return c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED;}
    static LocationManager manager(Context c){return (LocationManager)c.getSystemService(Context.LOCATION_SERVICE);}
    static boolean enabled(Context c){
        LocationManager m=manager(c);
        return m!=null&&(Build.VERSION.SDK_INT>=28?m.isLocationEnabled():
            m.isProviderEnabled(LocationManager.GPS_PROVIDER)||m.isProviderEnabled(LocationManager.NETWORK_PROVIDER));
    }
    /** Pick a single provider. Only ask for GPS during close approaches and confirmation. */
    static boolean subscribe(LocationManager m,LocationListener listener,int seconds){
        boolean precise=seconds<=20;
        String[] names=precise?new String[]{"fused","gps","network"}:new String[]{"fused","network","gps"};
        m.removeUpdates(listener);
        for(String name:names){
            try{
                if(!m.isProviderEnabled(name))continue;
                if(Build.VERSION.SDK_INT>=31){
                    LocationRequest request=new LocationRequest.Builder(seconds*1000L)
                        .setMinUpdateIntervalMillis(seconds*1000L)
                        .setQuality(precise?LocationRequest.QUALITY_HIGH_ACCURACY:LocationRequest.QUALITY_BALANCED_POWER_ACCURACY)
                        .build();
                    m.requestLocationUpdates(name,request,new Handler(Looper.getMainLooper())::post,listener);
                }else m.requestLocationUpdates(name,seconds*1000L,0f,listener,Looper.getMainLooper());
                return true;
            }catch(IllegalArgumentException|SecurityException ignored){}
        }
        return false;
    }
    static long elapsed(Location fix){return fix.getElapsedRealtimeNanos()/1_000_000L;}
    static long age(Location fix){return SystemClock.elapsedRealtime()-elapsed(fix);}
    static long wall(Location fix){return System.currentTimeMillis()-Math.max(0,age(fix));}
}
