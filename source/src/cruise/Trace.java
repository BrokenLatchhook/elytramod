package cruise;
import java.util.Arrays;
import static java.lang.Math.*;
final class Trace {
    static boolean on,landing;
    static final int n=129;
    static final int[] colors={0,0xffdb6073,0xff9db7e2,0xff53e5ac,0xffff546a,0xff62ff88,0xffffcd54,0xffffffff};
    static final byte[] pads=new byte[n*n],lines=new byte[n*n];
    static double x,z,zoom,ox,oz,tx,tz;
    static int paths,spots;
    static void begin(double a,double b,double radius,boolean land){
        if(!on)return;
        x=a;z=b;zoom=63/radius;landing=land;spots=0;
        sites.clear();Arrays.fill(pads,(byte)0);clear();
    }
    static void clear(){if(on){trials.clear();chosen.clear();Arrays.fill(lines,(byte)0);paths=0;}}
    static int coord(double a){return (int)round(64+a*zoom);}
    static void dot(byte[] layer,int i,int j,int c){
        if(i>=0&&i<n&&j>=0&&j<n)layer[j*n+i]=(byte)max(layer[j*n+i],c);
    }
    static void pad(double a,double b,int c){
        if(!on)return;
        if(c==4)spots++;if(c==6){tx=a;tz=b;}
        int i=coord(a-x),j=coord(b-z);
        dot(pads,i,j,c);
        if(c==6)for(int d=-3;d<=3;d++){dot(pads,i+d,j,c);dot(pads,i,j+d,c);}
    }
    static void move(double a,double b){ox=a;oz=b;paths++;}
    static void to(double a,double b,int c){
        int i=coord(ox-x),j=coord(oz-z),u=coord(a-x),v=coord(b-z);
        int len=max(1,min(300,max(abs(i-u),abs(j-v))));
        for(int k=0;k<=len;k++)dot(lines,i+(u-i)*k/len,j+(v-j)*k/len,c);
        ox=a;oz=b;
    }
    interface Line {void put(double a,double b,double c,double x,double y,double z,int color);}
    record Segment(double a,double b,double c,double x,double y,double z,int color){}
    static final java.util.ArrayList<Segment> trials=new java.util.ArrayList<>(),chosen=new java.util.ArrayList<>();
    static final java.util.Map<Long,Segment> sites=new java.util.LinkedHashMap<>();
    static double py,baseY,px,pz,siteY;
    static int steps;
    static void origin(double a,double h,double b){
        px=a;py=h;pz=b;steps=0;
        move(a,b);
    }
    static void point(double a,double h,double b,int color,int stride,boolean end){
        to(a,b,color);
        if(++steps<stride && !end)return;
        if(color==3 || trials.size()<6000){
            var list=color==3?chosen:trials;
            if(list.size()<6500)list.add(new Segment(px,py,pz,a,h,b,colors[color]));
        }
        px=a;py=h;pz=b;steps=0;
    }
    static void site(int a,int b,int h,int color){
        pad(a,b,color);
        if(!on || h< -63 || h>320)return;
        if(color==6)siteY=h;
        long key=((long)a<<32)|(b&0xffffffffL);
        sites.put(key,new Segment(a,h+.075,b,a+1,h+.075,b+1,colors[color]));
    }
    static void draw(Line sink){
        for(var l:trials)sink.put(l.a,l.b,l.c,l.x,l.y,l.z,l.color);
        for(var l:chosen)sink.put(l.a,l.b,l.c,l.x,l.y,l.z,l.color);
        for(var l:sites.values()){
            int c=l.color;
            if(c==colors[4] && sites.size()>600){
                sink.put(l.a,l.b,l.c,l.x,l.y,l.z,c);continue;
            }
            sink.put(l.a,l.b,l.c,l.x,l.b,l.c,c);
            sink.put(l.x,l.b,l.c,l.x,l.b,l.z,c);
            sink.put(l.x,l.b,l.z,l.a,l.b,l.z,c);
            sink.put(l.a,l.b,l.z,l.a,l.b,l.c,c);
            if(c==colors[6]){
                sink.put(l.a+.5,l.b,l.c+.5,l.a+.5,l.b+18,l.c+.5,c);
                for(int i=0;i<48;i++){
                    double t=i*PI/24,u=(i+1)*PI/24;
                    sink.put(l.a+.5+2*cos(t),l.b,l.c+.5+2*sin(t),l.a+.5+2*cos(u),l.b,l.c+.5+2*sin(u),c);
                }
            }
        }
    }
    static int pixel(int i){return colors[max(pads[i],lines[i])];}
}
