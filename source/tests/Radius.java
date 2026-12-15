package cruise;
import java.io.*;
import java.nio.file.*;
import java.util.*;
class Radius{
 static final int W=10301,M=W/2;
 static short[] map=new short[W*W];
 static byte[] dist=new byte[W*W];
 static int top(int x,int z){int v=map[z*W+x];return v==0?1000:Math.abs(v)%512;}
 public static void main(String[] args)throws Exception{
    int max=0,chunks=0;
    for(File f:new File("water").listFiles())if(f.getName().endsWith(".mca")){
      try(var in=new DataInputStream(new BufferedInputStream(new FileInputStream(f)))){
        while(in.available()>0){
           int x=in.readInt()+753+M,z=in.readInt()+238+M;chunks++;
           for(int j=0;j<16;j++)for(int i=0;i<16;i++){
               short v=in.readShort();max=Math.max(max,Math.abs(v)%512);
               map[(z+j)*W+x+i]=v;
           }
        }
      }
    }
    System.out.println(chunks+" chunks; max "+(max-64)+"; trace cells "+Corridor.trace.length);
    Arrays.fill(dist,(byte)127);
    int reach=0;
    for(var c:Corridor.trace)reach=Math.max(reach,Math.max(Math.abs(c.x()),Math.abs(c.z())));
    if(reach>119)throw new AssertionError();
    int[] peak=new int[330*330];
    for(int z=120;z<W-120;z+=32)for(int x=120;x<W-120;x+=32){
        int highest=0;
        for(int a=z-reach;a<=z+31+reach;a++)for(int b=x-reach;b<=x+31+reach;b++)highest=Math.max(highest,top(b,a));
        peak[((z-120)>>5)*330+((x-120)>>5)]=highest;
    }
    int pools=0;
    int[] count=new int[7];
    for(int z=120;z<W-120;z++)for(int x=120;x<W-120;x++){
        int idx=z*W+x,y=map[idx];
        boolean target=(x-M)*(x-M)+(z-M)*(z-M)<=25000000;
        if(y>512){
            int value=y;
            y-=512;
            for(int a=-1;a<=1;a++)for(int b=-1;b<=1;b++)if(map[idx+a+b*W]!=value)y=-1;
        }
        int k=y<=0?(y==0?6:5):Corridor.direction(Radius::top,x,z,y,peak[((z-120)>>5)*330+((x-120)>>5)]);
        if(k<0)k=4;
        if(target)count[k]++;
        if(k<4){dist[idx]=0;if(target && map[idx]>512)pools++;}
    }
    Files.write(Path.of("sites.bin"),dist);
    System.out.println("direct, rotated x3, obstructed, unsafe, absent "+Arrays.toString(count));
    for(int step:new int[]{1,-1})for(int i=step==1?W+1:map.length-W-2;i>W&&i<map.length-W-1;i+=step){
        int k=i-step*W;
        dist[i]=(byte)Math.min(dist[i],1+Math.min(Math.min(dist[i-step],dist[k]),Math.min(dist[k-1],dist[k+1])));
    }
    int[] hist=new int[128];
    for(int z=-5000;z<=5000;z++)for(int x=-5000;x<=5000;x++){
        int i=(z+M)*W+x+M;
        if(x*x+z*z<=25000000 && map[i]!=0)hist[dist[i]]++;
    }
    System.out.println("Deep water sites "+pools);
    int local=0,redirect=0,failed=0;
    for(int z=-5000;z<=5000;z++)outer:for(int x=-5000;x<=5000;x++){
        int i=(z+M)*W+x+M;
        if(x*x+z*z>25000000 || map[i]==0)continue;
        if(dist[i]<=22){local++;continue;}
        if(dist[i]<=32)for(int a=-32;a<=32;a++)for(int b=-32;b<=32;b++)
            if(a*a+b*b<=1024 && dist[i+a+b*W]==0){local++;continue outer;}
        for(int r=33;r<=159;r+=3)for(int a=-r;a<=r;a+=3)for(int b=-r;b<=r;b+=Math.abs(a)==r?3:2*r){
            if(Math.max(Math.abs(a),Math.abs(b))!=r)continue;
            int idx=i+a+b*W;
            if(idx>=0 && idx<dist.length && dist[idx]==0){redirect++;continue outer;}
        }
        if(failed%500==0)System.out.println("no site "+(x-753)+" "+(z-238)+" y "+map[i]+" dist "+dist[i]);
        failed++;
    }
    System.out.printf("local %d redirected %d unresolved %d%n",local,redirect,failed);
 }
}
