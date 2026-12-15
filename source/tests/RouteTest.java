package cruise;
import java.util.*;
import static java.lang.Math.*;
class RouteTest{
 static int run(Corridor.Surface world,double x,double z,float yaw,double speed){
    double a=x,b=z;float rate=0,goal=yaw,desired=yaw;
    double tx=a-240*sin(toRadians(goal)),tz=b+240*cos(toRadians(goal));
    LowRoute planner=new LowRoute(200);
    for(int tick=0;tick<260;tick++){
        if(tick%3==0){
            desired=planner.choose(world,x,200,z,speed,yaw,Rules.heading(tx-x,tz-z));
            if(!Float.isFinite(desired))return 1;
        }
        rate=Rules.flightTurn((float)IEEEremainder(desired-yaw,360),rate,4);
        yaw+=rate;
        for(int j=0;j<6;j++){
            x-=speed*sin(toRadians(yaw))/6;z+=speed*cos(toRadians(yaw))/6;
            if(world.top((int)floor(x),(int)floor(z))>=200)return 2;
        }
        if(hypot(x-tx,z-tz)<=16)return 0;
    }
    return 3;
 }
 public static void main(String[] args)throws Exception{
    int[] results=new int[4];
    for(double v:new double[]{1.5,2.2,3.2})for(int w=1;w<=36;w++)for(int d=30;d<=128;d+=2){
        int r=w,c=d;
        results[run((x,z)->abs(x)<r && abs(z-c)<=r?256:65,0,0,0,v)]++;
    }
    System.out.println("Synthetic clear, climb, collision, stalled "+Arrays.toString(results));
    short[] area=new short[1024*1024];
    for(String f:args)try(var stream=new java.io.DataInputStream(new java.io.BufferedInputStream(new java.io.FileInputStream(f)))){
        while(stream.available()>0){
            int x=stream.readInt(),z=stream.readInt();
            for(int j=0;j<16;j++)for(int i=0;i<16;i++)area[(x+i+1024)+(z+j+1024)*1024]=(short)(abs(stream.readShort())%512-64);
        }
    }
    Corridor.Surface terrain=(x,z)->x>=0||z>=0||x< -1024||z< -1024?1000:area[x+1024+(z+1024)*1024];
    results=new int[4];
    for(int x=-980;x<-600;x+=8)for(int z=-960;z< -130;z+=12)for(int dir=0;dir<360;dir+=45){
        if(terrain.top(x,z)<180)results[run(terrain,x,z,dir,2.2)]++;
    }
    System.out.println("Perrito clear, climb, collision, stalled "+Arrays.toString(results));
 }
}
