package cruise;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import static java.lang.Math.*;
class TerrainTest{
 static byte[][][][] blocks=new byte[32][64][24][];
 static boolean free(double x,double y,double z,double h){
    for(int a=(int)floor(x-.32);a<=floor(x+.32);a++)
    for(int b=(int)floor(z-.32);b<=floor(z+.32);b++){
        if(a< -1024 || a>=-512 || b< -1024 || b>=0)return false;
        for(int c=(int)floor(y+.001);c<y+h && c<320;c++){
            var sec=blocks[(a+1024)>>4][(b+1024)>>4][(c+64)>>4];
            if(sec!=null && sec[((c&15)<<8)+((b&15)<<4)+(a&15)]!=0)return false;
        }
    }
    return true;
 }
 static boolean fly(double x,double y,double z){
    double yaw=0,vx=0,vz=0;
    for(int tick=0;tick<90;tick++){
        Nav n=Nav.climb(TerrainTest::free,x,y,z,vx,vz,yaw);
        if(n==null)return false;
        if(n.x()==0 && n.z()==0 && free(x,y,z,321-y))return true;
        double d=hypot(n.x(),n.z());
        if(d>0){
            double aim=toDegrees(atan2(-n.x(),n.z()));
            yaw+=tick==0?aim:max(-12,min(12,IEEEremainder(aim-yaw,360)));
        }
        double pitch=max(32,toDegrees(atan2(n.rise(),1.5*d)));
        vx=.45*vx-.9*sin(toRadians(yaw))*cos(toRadians(pitch));
        vz=.45*vz+.9*cos(toRadians(yaw))*cos(toRadians(pitch));
        double vy=1.6*sin(toRadians(pitch));
        if(!Nav.sweep(TerrainTest::free,x,y,z,vx,vy,vz))return false;
        x+=vx;y+=vy;z+=vz;
    }
    return false;
 }
 public static void main(String[] args)throws Exception{
    for(String name:args)try(var in=new DataInputStream(new BufferedInputStream(new FileInputStream(name)))){
        while(in.available()>0){
            int a=in.readInt(),c=in.readInt(),b=in.readInt();
            var s=in.readNBytes(4096);
            if(c>=-64 && c<320)blocks[(a+1024)>>4][(b+1024)>>4][(c+64)>>4]=s;
        }
    }
    int high=0,hx=0,hz=0;
    for(int a=-1010;a< -526;a+=2)for(int b=-1010;b< -14;b+=2)
    for(int c=319;c>high;c--)if(!free(a+.5,c,b+.5,.8)){high=c;hx=a;hz=b;break;}
    System.out.println("High point "+hx+" "+high+" "+hz);
    for(int[] center:new int[][]{{-903,-308},{hx,hz},{-768,-768}}){
        int blocked=0,planned=0,completed=0,sides=0;
        for(int a=max(-1010,center[0]-48);a<center[0]+48 && a< -526;a+=2)
        for(int b=max(-1010,center[1]-48);b<center[1]+48 && b< -14;b+=2){
            double x=a+.5,z=b+.5;
            for(int y=high;y>=45;y--){
                if(free(x,y-1,z,.8)||!free(x,y,z,4))continue;
                double s=Nav.dodge(TerrainTest::free,x,y+3,z,1,-.15,0,y);
                if(Double.isFinite(s)&&s!=0)sides++;
                if(free(x,y,z,34))continue;
                blocked++;
                if(Nav.climb(TerrainTest::free,x,y,z,0,0,0)!=null){
                    planned++;if(fly(x,y,z))completed++;
                }
            }
        }
        System.out.printf("%s overhead=%d ramps=%d clear exits=%d lateral options=%d%n",Arrays.toString(center),blocked,planned,completed,sides);
    }
    Plans p=new Plans(Files.createTempDirectory("cruise"));
    var file=p.save(List.of("-903,-308","-768,-768"));
    assert p.list().getFirst().equals(file)&&p.read(file).getLast()[0]==-768;
    assert Nav.climb((x,y,z,h)->y+h<5,0,0,0,0,0,0)==null;
 }
}
