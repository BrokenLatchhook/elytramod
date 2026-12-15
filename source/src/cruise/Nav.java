package cruise;
import static java.lang.Math.*;

record Nav(double x,double z,double rise){
    interface Space {boolean free(double x,double y,double z,double height);}
    static boolean sweep(Space world,double x,double y,double z,double dx,double dy,double dz){
        int steps=(int)ceil(max(abs(dy),hypot(dx,dz))*3);
        for(int i=1;i<=steps;i++){
            double t=(double)i/steps;
            if(!world.free(x+t*dx,y+t*dy,z+t*dz,.72))return false;
        }
        return true;
    }
    // Search a fan of ramps to the nearest open shaft, accounting for initial drift.
    static Nav climb(Space w,double x,double y,double z,double vx,double vz,double yaw){
        if(w.free(x,y,z,34) && (hypot(vx,vz)<.04 || sweep(w,x,y,z,vx*2,4,vz*2)
                && w.free(x+vx*2,y+4,z+vz*2,29)))return new Nav(0,0,34);
        double roof=1;
        while(roof<34 && w.free(x,y,z,roof+1))roof++;
        double rise=max(1,roof-1.5);
        for(double r=.65;r<=min(12,rise*1.35);r+=.5){
            for(int i=0;i<24;i++){
                double a=toRadians(yaw+(i%2==0?i/2:-(i+1)/2)*15);
                double dx=-sin(a)*r,dz=cos(a)*r;
                if(Trace.on){Trace.origin(x,y,z);Trace.point(x+dx,y+rise,z+dz,1,1,true);}
                if(!w.free(x+dx,y+rise,z+dz,20))continue;
                if(sweep(w,x,y,z,dx,rise,dz)){if(Trace.on){Trace.origin(x,y,z);Trace.point(x+dx,y+rise,z+dz,3,1,true);}return new Nav(dx,dz,rise);}
            }
        }
        return null;
    }
    static double dodge(Space w,double x,double y,double z,double vx,double vy,double vz,double floor){
        double h=hypot(vx,vz);
        if(h<.03)return 0;
        for(int i=0;i<=12;i++){
            double offset=(i%2==0?i/2:-(i+1)/2)*.6;
            boolean ok=true;if(Trace.on)Trace.origin(x,y,z);
            for(int j=1;j<=24;j++){
                double t=j*.5,s=offset*pow(t/12,2);
                if(Trace.on)Trace.point(x+vx*t-vz/h*s,max(floor,y+vy*t),z+vz*t+vx/h*s,2,2,j==24);
                if(!w.free(x+vx*t-vz/h*s,max(floor,y+vy*t),z+vz*t+vx/h*s,.72)){ok=false;break;}
            }
            if(ok)return offset;
        }
        return Double.NaN;
    }
}
