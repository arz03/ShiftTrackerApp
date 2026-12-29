import java.time.*;
import com.arjun.shifthours.TrackingPolicy;
import static com.arjun.shifthours.TrackingPolicy.*;

public class TrackingPolicyTest {
    static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    static void interval(int seconds,int metres,int motion,boolean moved){
        check(seconds==seconds(metres,20,200,false,motion,moved,false),"unexpected tier at "+metres);
    }
    public static void main(String[] args){
        TrackingPolicy p=new TrackingPolicy(BALANCED,true,31,480,1260,true);
        ZonedDateTime monday=ZonedDateTime.parse("2026-12-28T08:00:00+05:30[Asia/Kolkata]");
        check(!p.awake(monday.minusMinutes(1),false)&&p.awake(monday,false),"open time");
        check(p.nextChange(monday)==monday.plusHours(13).toInstant().toEpochMilli(),"next closing");
        check(!p.awake(monday.plusHours(13),false)&&p.awake(monday.plusHours(13),true),"overtime");
        check(!p.quiet(monday.plusHours(2))&&p.quiet(monday.plusHours(3))&&!p.quiet(monday.plusHours(9)),"peak windows");
        check(!p.awake(monday.plusDays(5),false)&&p.awake(monday.plusDays(6),true),"weekend");
        check(p.nextChange(monday.plusDays(5))==monday.plusWeeks(1).toInstant().toEpochMilli(),"skip weekend");
        TrackingPolicy night=new TrackingPolicy(HIGH,true,16,1320,360,false);
        ZonedDateTime fri=monday.plusDays(4).withHour(22);
        check(night.awake(fri,false)&&night.awake(fri.plusHours(7),false)&&!night.awake(fri.plusHours(8),false),"Friday overnight");
        check(night.nextChange(fri.plusHours(3))==fri.plusHours(8).toInstant().toEpochMilli(),"overnight close");
        TrackingPolicy always=new TrackingPolicy(SAVER,false,0,0,0,false);
        check(always.awake(fri,false)&&always.nextChange(fri)==0,"schedule disabled");
        ZonedDateTime dst=ZonedDateTime.parse("2026-03-07T22:00:00-05:00[America/New_York]");
        TrackingPolicy overnight=new TrackingPolicy(HIGH,true,32,1320,360,false);
        check(overnight.nextChange(dst)==dst.plusHours(7).toInstant().toEpochMilli(),"spring transition");
        interval(900,5500,UNKNOWN,false);interval(300,1700,UNKNOWN,false);interval(60,600,UNKNOWN,false);
        interval(15,215,STILL,false);interval(600,45,STILL,false);interval(20,45,WALK,true);
        interval(20,9000,DRIVE,true);interval(60,2200,BIKE,false);
        check(seconds(5500,30,200,true,STILL,false,true)==10,"confirmation before distance");
        check(seconds(50,30,200,false,UNKNOWN,false,true)==600,"mid-shift savings");
        check(seconds(5001,20,5000,false,UNKNOWN,false,false)==15,"large radius");
        check(acceptEvent(true,true,2,2,300,100,200,400),"valid event");
        check(!acceptEvent(false,true,2,2,300,100,200,400),"paused");
        check(!acceptEvent(true,false,2,2,300,100,200,400),"asleep");
        check(!acceptEvent(true,true,2,1,300,100,200,400),"old registration");
        check(!acceptEvent(true,true,2,2,200,100,200,400),"duplicate");
        check(!acceptEvent(true,true,2,2,300,100,200,900000),"stale trigger");
        System.out.println("Adaptive timing, schedules, motion, overnight, DST and event tests passed.");
    }
}
