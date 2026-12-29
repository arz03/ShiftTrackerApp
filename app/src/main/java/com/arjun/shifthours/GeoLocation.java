package com.arjun.shifthours;
import android.Manifest;
import android.content.*;
import android.content.pm.PackageManager;
import android.location.*;
import android.os.*;
import java.util.*;

final class GeoLocation {
    static boolean precise(Context c){return c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED;}
    static LocationManager manager(Context c){return (LocationManager)c.getSystemService(Context.LOCATION_SERVICE);}
    static boolean enabled(Context c){
        LocationManager m=manager(c);
        return m!=null&&(Build.VERSION.SDK_INT>=28?m.isLocationEnabled():
            m.isProviderEnabled(LocationManager.GPS_PROVIDER)||m.isProviderEnabled(LocationManager.NETWORK_PROVIDER));
    }
    /** Use native fused where available, otherwise GPS/network. No external SDK or server. */
    static int subscribe(LocationManager m,LocationListener listener,long interval){
        List<String> providers=m.getProviders(true);int count=0;
        List<String> choices=providers.contains("fused")?Arrays.asList("fused",LocationManager.GPS_PROVIDER):
            Arrays.asList(LocationManager.GPS_PROVIDER,LocationManager.NETWORK_PROVIDER);
        for(String provider:choices){
            if(!providers.contains(provider))continue;
            try{m.requestLocationUpdates(provider,interval,0f,listener,Looper.getMainLooper());count++;}
            catch(IllegalArgumentException | SecurityException ignored){}
        }
        return count;
    }
    static long elapsed(Location fix){return fix.getElapsedRealtimeNanos()/1_000_000L;}
    static long age(Location fix){return SystemClock.elapsedRealtime()-elapsed(fix);}
    static long wall(Location fix){return System.currentTimeMillis()-Math.max(0,age(fix));}
}
