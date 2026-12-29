package android.location;
import java.util.*;
import java.util.concurrent.Executor;
import android.os.Looper;
public class LocationManager {
    public static final String GPS_PROVIDER="gps",NETWORK_PROVIDER="network",PASSIVE_PROVIDER="passive";
    public Map<String,Location> cache=new HashMap<>();
    public Set<String> listeners=new HashSet<>();
    public boolean failFused=false,legacy=false;
    public Location getLastKnownLocation(String s){return cache.get(s);}
    public boolean isProviderEnabled(String s){return true;}
    public void requestLocationUpdates(String s,LocationRequest req,Executor executor,LocationListener l){
        if(failFused&&s.equals("fused"))throw new IllegalArgumentException();
        listeners.add(s);
    }
    public void requestLocationUpdates(String s,long millis,float meters,LocationListener l,Looper loop){
        legacy=true;listeners.add(s);
    }
    public void removeUpdates(LocationListener l){listeners.clear();}
}
