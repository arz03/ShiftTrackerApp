import com.arjun.shifthours.PointChoice;
import com.arjun.shifthours.PointChoice.Point;
public class PointChoiceTest {
    static final long NOW=1_000_000;
    static void check(boolean v,String msg){if(!v)throw new AssertionError(msg);}
    static Point fix(float error,long age){return new Point(0.0,0.0,error,NOW-age,"GPS");}
    public static void main(String[] args){
        PointChoice choices=new PointChoice();
        check(choices.best(NOW,200)==null,"empty results");
        Point old=fix(5,119000);
        choices.offer(old,NOW);
        check(choices.best(NOW,200)==old&&!old.ready(NOW,200),"old cache requires review");
        check(choices.best(NOW+1001,200)==null,"expired during selection");
        check(!fix(10,120001).usable(NOW)&&!fix(10,-100).usable(NOW),"stale/future fixes");
        check(!fix(Float.NaN,0).usable(NOW)&&!fix(0,0).usable(NOW)&&!fix(201,0).usable(NOW),"invalid accuracy");
        check(!new Point(93,0,10,NOW,"GPS").usable(NOW),"bad latitude");
        Point network=fix(80,1000);
        choices.offer(network,NOW);
        check(choices.best(NOW,200)==network && !network.ready(NOW,200),"weak indoor location for review");
        Point fresh=fix(36,12000);
        choices.offer(fresh,NOW);
        check(choices.best(NOW,200)==fresh&&fresh.ready(NOW,200),"good recent reading wins");
        check(!fresh.ready(NOW,50),"tight radius needs better precision");
        check(!fresh.ready(NOW+3001,200),"recent becomes review only");
        check(fix(25,15000).ready(NOW,50),"small radius");
        Point better=fix(8,0);choices.offer(better,NOW);
        check(choices.best(NOW,50)==better,"better reading replaces estimate");
        System.out.println("Point selection tests passed.");
    }
}
