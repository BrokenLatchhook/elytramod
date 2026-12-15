package cruise;

/**
 * Looks ahead with the game's own flight model every tick: where the landing is going,
 * and which retreat (heading, pitch, how hard to pull) gets clear without touching anything.
 */
final class Foresight {
    enum Fate {AIR, PAD, GROUND, CRASH}
    /** What happens within the look-ahead: the first contact (or none), when, where and how hard. */
    record Outlook(Fate fate,int tick,double x,double y,double z,double impact){
        boolean contact(){return fate!=Fate.AIR;}
    }
    /** Two seconds of look-ahead, re-run every tick. */
    static final int HORIZON=40;
    /** A touchdown at or below this sink rate, without fall damage, is soft. */
    static final double SOFT=0.65;
    /** Pitch at or above which (nose up) a retreat fires its rocket, as Cruise.vertical does. */
    static final float FIRE=-22;
    /** How hard a maneuver turns: cruise and climb smoothing, a quicker pull, or an immediate snap. */
    static final int CRUISE=0,NORMAL=1,QUICK=2,SNAP=3;
    /**
     * Rocket model: ticks between the click and the push, ticks one rocket pushes,
     * ticks left on a rocket already attached, and the pitch that allows firing.
     */
    record Rockets(int delay,int ticks,int active,float fire){}
    record Maneuver(float yaw,float pitch,int rate,boolean safe,Outlook outlook){}

    static float wrap(float degrees){
        float f=degrees%360;
        if(f>=180)f-=360;
        if(f<-180)f+=360;
        return f;
    }
    static float steer(float error,float rate,int level,boolean yaw){
        return switch(level){
            case CRUISE -> Rules.flightTurn(error,rate,yaw?6:4);
            case NORMAL -> Rules.flightTurn(error,rate,yaw?12:9);
            case QUICK -> Rules.flightTurn(error,rate,24);
            default -> Math.max(-35,Math.min(35,error));
        };
    }

    /**
     * Checks a move the way Entity.move collides: vertical first, then the longer horizontal axis,
     * then the other, each swept in half-block steps. Null means nothing was touched.
     */
    static Outlook touch(Ground w,Glide g,double x0,double y0,double z0,int t,double padX,double padY,double padZ,boolean splash){
        int n=Math.max(1,(int)Math.ceil(Math.abs(g.y-y0)/0.5));
        double last=y0;
        for(int i=1;i<=n;i++){
            double y=y0+(g.y-y0)*i/n;
            if(!w.free(x0,y,z0,Glide.HEIGHT))return g.y<y0?touchdown(w,g,x0,last,y,z0,t,padX,padY,padZ):new Outlook(Fate.CRASH,t,x0,y,z0,g.vy);
            last=y;
        }
        boolean zFirst=Math.abs(g.x-x0)<Math.abs(g.z-z0);
        double ax=x0,az=z0;
        for(int k=0;k<2;k++){
            boolean zAxis=(k==0)==zFirst;
            double from=zAxis?az:ax,to=zAxis?g.z:g.x;
            int m=Math.max(1,(int)Math.ceil(Math.abs(to-from)/0.5));
            for(int i=1;i<=m;i++){
                double v=from+(to-from)*i/m;
                if(!(zAxis?w.free(ax,g.y,v,Glide.HEIGHT):w.free(v,g.y,az,Glide.HEIGHT))){
                    // A wall costs health when the glide loses more than 0.3 blocks per tick.
                    if(Math.abs(zAxis?g.vz:g.vx)>0.3)return new Outlook(Fate.CRASH,t,zAxis?ax:v,g.y,zAxis?v:az,g.speed());
                    to=from+(to-from)*(i-1)/m;
                    break;
                }
            }
            if(zAxis)az=to;else ax=to;
        }
        // Water ends a glide: fine on a water pad, a failed approach or retreat anywhere else.
        if(w.wet(ax,g.y,az)){
            boolean near=Math.hypot(ax-padX,az-padZ)<=5 && Math.abs(g.y-padY)<=1.5;
            return new Outlook(splash && near?Fate.PAD:Fate.GROUND,t,ax,g.y,az,-g.vy);
        }
        return null;
    }
    /** Contact from above between a clear height and a blocked one: find the surface and judge the landing. */
    static Outlook touchdown(Ground w,Glide g,double x,double hi,double lo,double z,int t,double padX,double padY,double padZ){
        for(int i=0;i<8;i++){double m=(lo+hi)/2;if(w.free(x,m,z,Glide.HEIGHT))hi=m;else lo=m;}
        double impact=-g.vy,fall=g.fall-(hi-g.y);
        // Coming in fast, the floor must be under the player and not just the leading edge of a step,
        // or the real hitbox (a little narrower than the check box) hits the side of the block instead.
        double sp=Math.hypot(g.vx,g.vz);
        if(sp>0.3 && w.free(x-g.vx/sp*0.1,hi-0.05,z-g.vz/sp*0.1,Glide.HEIGHT))return new Outlook(Fate.CRASH,t,x,hi,z,sp);
        boolean soft=impact<=SOFT && fall<=3 && w.soft((int)Math.floor(x),(int)Math.floor(z),(int)Math.floor(hi+0.01));
        // The pad, not a roof or ledge beside it: close in height as well as across.
        boolean near=Math.hypot(x-padX,z-padZ)<=5 && Math.abs(hi-padY)<=1.5;
        return new Outlook(!soft?Fate.CRASH:near?Fate.PAD:Fate.GROUND,t,x,hi,z,impact);
    }

    /**
     * Continues the landing: the nosedive until the pull-out (where the controller searches again),
     * then the plan the flare search chose. The first tick applies this tick's yaw and pitch rates.
     */
    static Outlook landing(Ground w,Glide now,Rules.Approach path,float yawRate,float pitchRate,
                           double padX,double padY,double padZ,boolean splash,int horizon){
        var g=now.copy();
        float yr=yawRate,pr=pitchRate;
        int flareFrom=-1;
        for(int t=0;t<horizon;t++){
            if(t>0){
                double rx=g.x-padX,rz=g.z-padZ,h=g.y-padY;
                if(!path.flare && flareFrom<0 && Rules.Approach.flareAt(h,g.vy))flareFrom=t;
                if(flareFrom>=0){
                    // Past the flare start the controller searches again; follow its pull-up and ease the turn.
                    yr*=0.9f;
                    pr=Rules.turn((t-flareFrom+1<path.duration?-80:4)-g.pitch,pr,h>9?8:4);
                }else if(!path.flare){
                    yr=path.diveTurn(rx,rz,h,g.vy,g.yaw,yr);
                    pr=Rules.turn(path.divePitch(rx,rz,g.vx,g.vz)-g.pitch,pr,4);
                }else{
                    yr=path.planTurn(t,yr);
                    pr=Rules.turn(path.aimPitch(path.planStep+t,h,g.vy)-g.pitch,pr,h>9?8:4);
                }
            }
            g.turn(yr,pr);
            double x0=g.x,y0=g.y,z0=g.z;
            g.accelerate();g.drift();g.rocket();
            var hit=touch(w,g,x0,y0,z0,t,padX,padY,padZ,splash);
            if(hit!=null)return hit;
        }
        return new Outlook(Fate.AIR,horizon,g.x,g.y,g.z,0);
    }

    /** Flies one maneuver: steer to a heading and pitch, firing rockets as the retreat does. */
    static Outlook fly(Ground w,Glide now,float yaw,float pitch,int rate,float yawRate,float pitchRate,
                       Rockets r,int horizon,double padX,double padZ){
        var g=now.copy();
        float yr=yawRate,pr=pitchRate;
        boolean fired=r.active()>0;
        if(fired){g.delay=0;g.boost=r.active()+horizon;}
        for(int t=0;t<horizon;t++){
            yr=steer(wrap(yaw-g.yaw),yr,rate,true);
            pr=steer(pitch-g.pitch,pr,rate,false);
            g.turn(yr,pr);
            if(!fired && g.pitch<=r.fire() && Math.abs(wrap(yaw-g.yaw))<(r.fire()>=89?12:180)){
                fired=true;g.delay=r.delay();g.boost=horizon;
            }
            double x0=g.x,y0=g.y,z0=g.z;
            g.accelerate();g.drift();g.rocket();
            var hit=touch(w,g,x0,y0,z0,t,padX,Double.NaN,padZ,false);
            if(hit!=null)return hit;
        }
        return new Outlook(Fate.AIR,horizon,g.x,g.y,g.z,0);
    }

    static final float[] TURNS={0,25,-25,50,-50,80,-80,120,-120,180};
    static final float[] PITCHES={-88,-60,-35};
    /** A retreat counts as clear when nothing is touched and it has gained height. */
    static boolean clear(Outlook o,double startY){return o.fate()==Fate.AIR && o.y()-startY>=4;}
    static boolean better(Outlook a,Outlook b){
        if(b==null)return true;
        if(a.contact()!=b.contact())return !a.contact();
        if(!a.contact())return a.y()>b.y();
        if(a.tick()!=b.tick())return a.tick()>b.tick();
        return a.fate()!=Fate.CRASH && b.fate()==Fate.CRASH;
    }
    /**
     * Picks a retreat. The previous choice is kept while it stays clear. Otherwise it tries the
     * current course, the away heading, then wider turns, each straight up first, gentle rates
     * before quick ones. If nothing is clear it returns the one that touches latest.
     */
    static Maneuver escape(Ground w,Glide now,float yawRate,float pitchRate,float away,Rockets r,
                           Maneuver previous,double padX,double padZ){
        Maneuver best=null;
        if(previous!=null){
            var o=fly(w,now,previous.yaw(),previous.pitch(),previous.rate(),yawRate,pitchRate,r,HORIZON,padX,padZ);
            if(clear(o,now.y))return new Maneuver(previous.yaw(),previous.pitch(),previous.rate(),true,o);
            best=new Maneuver(previous.yaw(),previous.pitch(),previous.rate(),false,o);
        }
        float base=now.course();
        for(int rate=NORMAL;rate<=SNAP;rate++){
            for(int i=-1;i<TURNS.length;i++){
                float yaw=i<0?base:i==0?away:base+TURNS[i];
                for(float pitch:PITCHES){
                    var o=fly(w,now,yaw,pitch,rate,yawRate,pitchRate,r,HORIZON,padX,padZ);
                    if(clear(o,now.y))return new Maneuver(yaw,pitch,rate,true,o);
                    if(best==null || better(o,best.outlook()))best=new Maneuver(yaw,pitch,rate,false,o);
                }
            }
        }
        // Nothing usual is clear: sweep every 20 degrees and shallower pulls before settling.
        for(int rate=QUICK;rate<=SNAP;rate++)
            for(int turn=-160;turn<=180;turn+=20)
                for(float pitch:WIDE){
                    float yaw=base+turn;
                    var o=fly(w,now,yaw,pitch,rate,yawRate,pitchRate,r,HORIZON,padX,padZ);
                    if(clear(o,now.y))return new Maneuver(yaw,pitch,rate,true,o);
                    if(better(o,best.outlook()))best=new Maneuver(yaw,pitch,rate,false,o);
                }
        return best;
    }
    static final float[] WIDE={-80,-55,-30,-5};

    static final float[] SWINGS={0,20,-20,40,-40,70,-70,100,-100,140,-140};
    /**
     * Picks a clear heading for flying away at cruise rates, as near the wanted one as possible.
     * Returns NaN when every heading touches something within the look-ahead.
     */
    static float course(Ground w,Glide now,float wanted,float pitch,float yawRate,float pitchRate,Rockets r,int horizon){
        for(float swing:SWINGS){
            float yaw=wanted+swing;
            var o=fly(w,now,yaw,pitch,CRUISE,yawRate,pitchRate,r,horizon,Double.NaN,Double.NaN);
            if(!o.contact())return yaw;
        }
        return Float.NaN;
    }
}
