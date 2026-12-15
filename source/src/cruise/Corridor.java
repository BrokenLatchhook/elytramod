package cruise;
import static java.lang.Math.*;
record Corridor(int x,int z,int height){
 static final java.util.List<double[]> flight=new java.util.ArrayList<>();
 static final Corridor[] trace=compute();
 static Corridor[] compute(){
    var cells=new java.util.HashMap<Long,Integer>();
    double alt=180,x=32,vx=-1.5,vz=0,yaw=90;
    var path=new Rules.Approach();path.debug=false;double spin=0;double z=0,vy=0;float yawRate=0,pitchRate=0,angle=0;
    for(int t=0;t<2400;t++){
        double r=hypot(x,z);
        if(alt<=0){
            if(r>.5 || vy<=-.65)throw new IllegalStateException("Unsafe reference");
            return cells.entrySet().stream().map(e->new Corridor((int)(e.getKey()>>32),e.getKey().intValue(),e.getValue())).sorted(java.util.Comparator.comparingInt(Corridor::height)).toArray(Corridor[]::new);
        }
        flight.add(new double[]{x,z,alt});
        yawRate=path.guide(x,z,alt,vx,vz,vy,yaw,yawRate,angle,pitchRate);
        spin+=abs(yawRate);yaw+=yawRate;
        pitchRate=Rules.turn(path.desiredPitch-angle,pitchRate,path.flare&&alt>9?8:4);
        angle=max(-89.5f,min(89.5f,angle+pitchRate));
        double pitch=toRadians(angle);
        double dx=-sin(toRadians(yaw)),dz=cos(toRadians(yaw)),h=hypot(vx,vz),lift=pow(cos(pitch),2);
        vy+=-.08+.06*lift;
        if(vy<0){double q=-vy*.1*lift;vy+=q;vx+=dx*q;vz+=dz*q;}
        if(pitch<0){double q=h*-sin(pitch)*.04;vy+=q*3.2;vx-=dx*q;vz-=dz*q;}
        vx=(vx+(dx*h-vx)*.1)*.99;vz=(vz+(dz*h-vz)*.1)*.99;vy*=.98;
        for(int q=1;q<=6;q++){
            double a=x+.5+vx*q/6,b=z+.5+vz*q/6;
            int low=(int)max(0,floor(alt+vy*q/6));
            for(int i=(int)floor(a-.31);i<=floor(a+.31);i++)
                for(int j=(int)floor(b-.31);j<=floor(b+.31);j++)
                    cells.merge(((long)i<<32)|(j&0xffffffffL),low,Math::min);
        }
        x+=vx;z+=vz;alt+=vy;
    }
    throw new IllegalStateException("Approach timeout");
 }
 interface Surface{int top(int x,int z);}
 static int direction(Surface w,int x,int z,int y,int maxHeight){
    for(int k=0;k<4;k++){
        boolean ok=true;
        for(Corridor c:trace){
            if(c.height>=maxHeight-y)break;
            int a=k%2==0?c.x:-c.z,b=k%2==0?c.z:c.x;
            if(w.top(x+(k<2?a:-a),z+(k<2?b:-b))>y+c.height){ok=false;break;}
        }
        if(Trace.on){
            boolean first=true;
            for(var point:flight){
                double a=k%2==0?point[0]:-point[1],b=k%2==0?point[1]:point[0];
                double u=x+(k<2?a:-a),v=z+(k<2?b:-b);
                if(first)Trace.origin(u+.5,y+point[2],v+.5);else Trace.point(u+.5,y+point[2],v+.5,ok?3:1,5,point[2]<1);
                first=false;
            }
        }
        if(ok)return k;
    }
    return -1;
 }
}
