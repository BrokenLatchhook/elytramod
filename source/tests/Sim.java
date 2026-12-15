package cruise;
import static java.lang.Math.*;
class Sim {
 static double totalTime,totalTurn,maxTurn;
 static boolean run(double alt,double x,double vx,double vz,double yaw){
    var path=new Rules.Approach();double spin=0;double z=0,vy=0;float yawRate=0,pitchRate=0,angle=0;
    for(int t=0;t<2400;t++){
        double r=hypot(x,z);
        if(alt<=0){totalTime+=t;totalTurn+=spin;maxTurn=max(maxTurn,spin);System.out.printf("%.2f %.2f %.2f %d %.0f%n",r,vy,hypot(vx,vz),t,spin);return r<=0.5 && vy> -0.65;}
        if((alt<30&&r>55)||(alt<4&&r>20)||(alt<12&&vy< -1.8)){System.out.println("abort "+alt+" "+r+" "+vy);return false;}
        yawRate=path.guide(x,z,alt,vx,vz,vy,yaw,yawRate,angle,pitchRate);
        if(alt<4 && (path.predictedMiss>.65 || path.impactSpeed>.65)){System.out.println("miss "+alt+" "+path.predictedMiss);return false;}
        spin+=abs(yawRate);yaw+=yawRate;
        pitchRate=Rules.turn(path.desiredPitch-angle,pitchRate,path.flare&&alt>9?8:4);
        angle=max(-89.5f,min(89.5f,angle+pitchRate));
        double pitch=toRadians(angle);
        double dx=-sin(toRadians(yaw)),dz=cos(toRadians(yaw)),h=hypot(vx,vz),lift=pow(cos(pitch),2);
        vy+=-.08+.06*lift;
        if(vy<0){double q=-vy*.1*lift;vy+=q;vx+=dx*q;vz+=dz*q;}
        if(pitch<0){double q=h*-sin(pitch)*.04;vy+=q*3.2;vx-=dx*q;vz-=dz*q;}
        vx=(vx+(dx*h-vx)*.1)*.99;vz=(vz+(dz*h-vz)*.1)*.99;vy*=.98;
        x+=vx;z+=vz;alt+=vy;
    }
    return false;
 }
 public static void main(String[] args){
    for(int alt:new int[]{180,200,230,260,330}){
        int n=0,total=0;
        for(double speed:new double[]{0.7,1.5,2.5,4.5})for(int angle=0;angle<360;angle+=30)for(int x:new int[]{10,32,48,64}){
            if(run(alt,x,-speed*cos(toRadians(angle)),speed*sin(toRadians(angle)),90-angle))n++;
            total++;
        }
        assert n==total;System.err.println(alt+"m: "+n+"/"+total+" avg "+totalTime/total+" turn "+totalTurn/total+" max "+maxTurn);totalTime=totalTurn=maxTurn=0;
    }
 }
}
