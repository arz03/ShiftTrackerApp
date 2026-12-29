package android.os;
public class Handler {
    static Runnable timer;
    static long due;
    public Handler(Looper looper){}
    public void removeCallbacks(Runnable r){if(timer==r)timer=null;}
    public boolean post(Runnable r){r.run();return true;}
    public boolean postDelayed(Runnable r,long delay){timer=r;due=SystemClock.now+delay;return true;}
    public static void advance(long ms){
        long end=SystemClock.now+ms;
        while(timer!=null&&due<=end){SystemClock.now=due;Runnable r=timer;timer=null;r.run();}
        SystemClock.now=end;
    }
}
