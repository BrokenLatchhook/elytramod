package cruise;

import java.util.*;

/**
 * Landings on small flat roof pads ringed by stairs (solid, but not a safe floor), from 16 directions,
 * flown with the 1.0.21 logic and with the forecast.
 */
final class RoofTest {
    public static void main(String[] args){
        int[][] totals=new int[2][LandingSweep.Out.values().length];
        int cases=0;
        for(int flat=0;flat<=1;flat++)
        for(int roof=4;roof<=16;roof+=4)
        for(int dir=0;dir<16;dir++){
            RetreatTest.world(400);
            // A 9 x 9 house: stairs all round, a flat (1 x 1 or 3 x 3) block pad in the middle, ridge one higher.
            for(int a=-4;a<=4;a++)for(int b=-4;b<=4;b++){
                int c=LandingSweep.idx(a,b);
                boolean pad=Math.abs(a)<=flat && Math.abs(b)<=flat;
                int ring=Math.max(Math.abs(a),Math.abs(b));
                RetreatTest.set(c,64+roof+(pad?0:ring>=3?0:1));
                if(!pad)LandingSweep.flags[c]&=~LandingSweep.SAFE;
            }
            cases++;
            double angle=Math.toRadians(dir*22.5);
            for(int mode=0;mode<2;mode++){
                var run=LandingSweep.fly(0,0,mode==1,new Random(dir),Math.sin(angle),Math.cos(angle));
                totals[mode][run.out.ordinal()]++;
            }
        }
        for(int mode=0;mode<2;mode++){
            var line=new StringBuilder(mode==0?"1.0.21 roof landings:   ":"Forecast roof landings: ");
            for(var o:LandingSweep.Out.values())if(totals[mode][o.ordinal()]>0)line.append(o).append(' ').append(totals[mode][o.ordinal()]).append("  ");
            System.out.println(line+"of "+cases);
        }
    }
}
