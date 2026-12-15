package cruise;
import static java.lang.Math.*;
class ShowTest {
    static void fly(int heading,int duration){
        var show=new Rules.Show(0,0,0);
        double x=0,z=0,y=170,vx=0,vz=1.3,vy=0,maxR=0,minY=999,maxY=0,average=0;
        float yaw=heading,pitch=0,yr=0,pr=0;
        int rocket=0,cool=0,charge=0,shots=0;
        var seen=new java.util.HashSet<String>();
        for(int t=0;t<6400;t++){
            if(t==2150){x+=18;vy=-1.5;y-=28;}
            show.guide(x,y,z,vx,vy,vz,0);
            seen.add(show.label);
            float diff=(float)IEEEremainder(show.yaw-yaw,360);
            yr=Rules.flightTurn(diff,yr,show.returning?10:7);
            pr=Rules.flightTurn(show.pitch-pitch,pr,show.recovery>0?8:5);
            yaw+=yr;pitch+=pr;
            double h=hypot(vx,vz);
            if(show.recovery>0 && vy<0)cool=0;
            if(charge>0){
                if(abs(diff)>(show.recovery>0?180:12)||abs(pitch-show.pitch)>6)charge=0;
                else if(--charge==0){rocket=duration;cool=32;shots++;}
            }else if(show.pitch<=12 && !(show.returning && abs(diff)>35) && --cool<=0 && abs(diff)<=(show.recovery>0?180:12)&&abs(pitch-show.pitch)<=6 && (show.recovery>0 || h<=1.2 || y<=164))charge=3;
            double a=toRadians(pitch),dx=-sin(toRadians(yaw)),dz=cos(toRadians(yaw)),lift=cos(a)*cos(a);
            vy+=-.08+.06*lift;
            if(vy<0){double q=-vy*.1*lift;vy+=q;vx+=dx*q;vz+=dz*q;}
            if(a<0){double q=h*-sin(a)*.04;vy+=q*3.2;vx-=dx*q;vz-=dz*q;}
            vx=(vx+(dx*h-vx)*.1)*.99;vz=(vz+(dz*h-vz)*.1)*.99;vy*=.98;
            if(rocket-->0){vx=.5*vx+.85*dx*cos(a);vz=.5*vz+.85*dz*cos(a);vy=.5*vy-.85*sin(a);}
            x+=vx;z+=vz;y+=vy;
            maxR=max(maxR,hypot(x,z));minY=min(minY,y);maxY=max(maxY,y);average+=y;
        }
        System.out.printf("heading %d boost %d radius %.1f altitude %.1f-%.1f avg %.1f rockets %d modes %d%n",heading,duration,maxR,minY,maxY,average/6400,shots,seen.size());
        assert maxR<100 && abs(average/6400-170)<5 && minY>110;
        assert seen.contains("Pull-up");
        for(String name:Rules.Show.NAMES)assert seen.contains(name);
    }
    public static void main(String[] args){
        for(int d:new int[]{12,24,40})for(int yaw=0;yaw<360;yaw+=90)fly(yaw,d);
    }
}
