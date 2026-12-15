package cruise;

import java.util.*;

/**
 * Retreats started low and fast with a tree (or a roof edge) ahead, flown with the old ramp logic and
 * with the forecast planner, using the same physics as the landing sweep.
 */
final class RetreatTest {
    static void world(int size){
        LandingSweep.X0=-size/2;LandingSweep.Z0=-size/2;LandingSweep.W=LandingSweep.H=size;
        int n=size*size;
        LandingSweep.floor=new short[n];LandingSweep.surf=new short[n];LandingSweep.coll=new short[n];LandingSweep.flags=new byte[n];
        for(int i=0;i<n;i++)set(i,64);
    }
    static void set(int c,int top){
        LandingSweep.floor[c]=(short)top;LandingSweep.surf[c]=(short)top;LandingSweep.coll[c]=(short)(top*16);
        LandingSweep.flags[c]=(byte)(LandingSweep.LOADED|LandingSweep.SAFE|LandingSweep.HARMTOP|LandingSweep.HARM2);
    }
    /** A tree: a canopy box of leaves (not a safe floor) on a trunk. */
    static void tree(int x,int z,int radius,int top){
        for(int a=-radius;a<=radius;a++)for(int b=-radius;b<=radius;b++){
            int c=LandingSweep.idx(x+a,z+b);
            set(c,top);
            LandingSweep.flags[c]&=~LandingSweep.SAFE;
        }
    }
    public static void main(String[] args){
        int[][] totals=new int[2][LandingSweep.Out.values().length+1];
        var rng=new Random(7);
        int cases=0;
        for(int distance=3;distance<=12;distance+=3)
        for(int height:new int[]{2,4,7})
        for(int tall:new int[]{5,8,12})
        for(int radius:new int[]{1,2,3})
        for(double speed:new double[]{1.0,1.6,2.2})
        for(float dive:new float[]{10,35}){
            world(160);
            tree(0,distance+radius,radius,64+tall);
            cases++;
            for(int mode=0;mode<2;mode++){
                var g=new Glide(0.5,64+height,0.5,0,-speed*Math.sin(Math.toRadians(dive))*0.6,speed,0,dive);
                var run=new LandingSweep.Run();
                float away=180;
                Foresight.Maneuver plan=mode==1?Foresight.escape(LandingSweep.WORLD,g,0,0,away,LandingSweep.rockets(g,Foresight.FIRE),null,Double.NaN,Double.NaN):null;
                var out=LandingSweep.retreat(LandingSweep.WORLD,g,plan,mode==1,0,0,away,rng,run);
                totals[mode][out==null?LandingSweep.Out.values().length:out.ordinal()]++;
            }
        }
        for(int mode=0;mode<2;mode++){
            var line=new StringBuilder(mode==0?"Old ramp retreat:   ":"Forecast retreat:   ");
            line.append("clear ").append(totals[mode][LandingSweep.Out.values().length]).append('/').append(cases);
            for(var o:LandingSweep.Out.values())if(totals[mode][o.ordinal()]>0)line.append(", ").append(o).append(' ').append(totals[mode][o.ordinal()]);
            System.out.println(line);
        }
        assert totals[1][LandingSweep.Out.values().length]>totals[0][LandingSweep.Out.values().length];
    }
}
