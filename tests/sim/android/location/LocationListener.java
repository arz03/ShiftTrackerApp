package android.location;
public interface LocationListener {
    void onLocationChanged(Location l);
    void onProviderEnabled(String s);
    void onProviderDisabled(String s);
    void onStatusChanged(String p,int status,android.os.Bundle b);
}
