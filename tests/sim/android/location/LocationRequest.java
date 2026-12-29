package android.location;
public class LocationRequest {
    public static final int QUALITY_HIGH_ACCURACY=100;
    public static class Builder {
        public Builder(long interval){}
        public Builder setQuality(int q){return this;}
        public Builder setDurationMillis(long d){return this;}
        public LocationRequest build(){return new LocationRequest();}
    }
}
