package android.location;
public class Location {
    public long measured;String provider;float accuracy;
    public Location(String p,float a,long t){provider=p;accuracy=a;measured=t;}
    public String getProvider(){return provider;}
    public float getAccuracy(){return accuracy;}
    public boolean hasAccuracy(){return true;}
    public double getLatitude(){return 0.0;}
    public double getLongitude(){return 0.0;}
}
