package cruise;
import java.util.Random;
import static java.lang.Math.*;

final class MouseAim {
    private final Random random;
    private int remaining,pause;
    private double dx,dy;
    double x,y;
    MouseAim(Random random){this.random=random;}
    void reset(){remaining=pause=0;x=y=0;}
    void step(double yaw,double pitch,double sensitivity){
        double unit=1.2*pow(.2+.6*sensitivity,3);
        x=y=0;
        if(pause>0){pause--;return;}
        if(remaining==0){
            double span=max(abs(yaw),abs(pitch));
            if(span<max(.28,unit*.65)){pause=random.nextInt(3);return;}
            remaining=2+random.nextInt(4);
            double gain=.83+.24*random.nextDouble();
            dx=limit(yaw*gain,remaining*4.7);
            dy=limit(pitch*gain,remaining*3.2);
        }
        double part=(.82+.36*random.nextDouble())/remaining;
        x=counts(dx*part,yaw,unit,6);
        y=counts(dy*part,pitch,unit,4);
        dx-=x;dy-=y;
        if(--remaining==0)pause=random.nextInt(3);
    }
    static double limit(double v,double m){return max(-m,min(m,v));}
    static double counts(double delta,double error,double unit,double max){
        if(error*delta<=0)return 0;
        return rint(limit(delta,min(abs(error)*1.08,max))/unit)*unit;
    }
}
