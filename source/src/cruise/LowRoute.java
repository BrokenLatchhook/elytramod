package cruise;
import static java.lang.Math.*;

final class LowRoute {
    private final int altitude;
    LowRoute(int altitude){this.altitude=altitude;}
    private int side;
    int desiredY;
    boolean avoiding;
    private int hold,forwardTop;
    void restart(){turning=detour=0;}
    // Check both current momentum and the outbound track. Retain clearance until the tail clears.
    int clearance(Corridor.Surface world,double x,double z,float yaw,float target,double speed){
        int peak=max(altitude-12,forwardTop);
        for(int ray=0;ray<2;ray++){
            double angle=toRadians(ray==0?yaw:target),u=cos(angle),v=sin(angle);
            int range=ray==0?(int)max(24,speed*14):(int)max(56,speed*25);
            for(int i=-5;i<=range;i++)for(int j=-4;j<=4;j++){
                int h=world.top((int)floor(x-v*i+u*j),(int)floor(z+u*i+v*j));
                if(h==Integer.MAX_VALUE)return 332;
                peak=max(peak,h);
            }
        }
        return min(332,max(altitude,peak+12));
    }
    int updateHeight(int need){
        if(need>=desiredY){desiredY=need;hold=3;}
        else if(hold>0)hold--;
        else desiredY=max(need,desiredY-3);
        return desiredY;
    }
    private int detour,turning;
    float choose(Corridor.Surface terrain,double x,double y,double z,double speed,float yaw,float target){
        Trace.begin(x,z,124,false);
        avoiding=true;forwardTop=altitude-12;
        desiredY=max(altitude,desiredY);
        if(abs(IEEEremainder(target-yaw,360))>65)turning++;else turning=max(0,turning-1);
        if(turning>15)return Float.NaN;
        if(speed>3.4 || y<altitude-13)return Float.NaN;
        double look=max(64,speed*35);
        int sign=side==0?1:side;
        for(int i=0;i<=12;i++){
            int offset=(i%2==0?-1:1)*sign*((i+1)/2)*10;
            float aim=target+offset;
            double angle=yaw,a=x,b=z;
            double[] line=Trace.on?new double[2*(int)look]:null;
            boolean clear=true;if(Trace.on)Trace.origin(x,y,z);
            for(int step=1;step<=look && clear;step++){
                double delta=IEEEremainder(aim-angle,360);
                angle+=max(-4,min(4,delta/7))/max(1,speed)*min(1,step/10.0);
                double u=cos(toRadians(angle)),v=sin(toRadians(angle));
                a-=v;b+=u;
                if(Trace.on){line[2*step-2]=a;line[2*step-1]=b;Trace.point(a,y,b,1,1,true);}
                int width=min(5,1+step/12);
                for(int j=-width;j<=width;j++){
                    int top=terrain.top((int)floor(a+j*u),(int)floor(b+j*v));
                    if(top>=min(desiredY,y)-10){
                        if(i==0)forwardTop=min(320,top);
                        clear=false;break;
                    }
                }
            }
            if(clear){
                if(offset!=0){
                    side=Integer.signum(offset);
                    if(++detour>35)return Float.NaN;
                }else detour=max(0,detour-2);
                if(line!=null){
                    Trace.origin(x,y,z);Trace.paths--;
                    for(int j=0;j<line.length;j+=2)Trace.point(line[j],y,line[j+1],3,2,j==line.length-2);
                }
                avoiding=offset!=0;
                Trace.pad(a,b,6);return aim;
            }
        }
        return Float.NaN;
    }
}
