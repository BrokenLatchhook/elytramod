package cruise;

import java.util.*;

/**
 * Evacuation: an all-out escape from a fight. Every tick it picks the heading and pitch closest to
 * "away from the enemies, climbing to a safe height" whose next two seconds touch nothing. Paths are
 * judged first against the world grown by a safety margin and against explosive hazards (end
 * crystals, respawn anchors, TNT), then with tighter margins, then against the bare hitbox. It never
 * gives up: with nothing clear it flies the path that touches latest. The game and EvacTest share it.
 */
final class Evac {
    /** Is a box of any half-width and height, feet at y, free of collisions? */
    interface Room {boolean free(double x,double y,double z,double half,double height);}
    /** Something that explodes: centre and radius of its body. */
    record Hazard(double x,double y,double z,double r){}
    /** Entities to keep clear of. */
    static final Set<String> EXPLOSIVE=Set.of("end_crystal","tnt","tnt_minecart");
    /** A hazard for an explosive entity standing at x, y, z (its feet). */
    static Hazard entity(String id,double x,double y,double z){
        return switch(id){
            case "end_crystal" -> new Hazard(x,y+1,z,1.2);
            case "tnt" -> new Hazard(x,y+0.5,z,0.7);
            default -> new Hazard(x,y+0.4,z,0.8);
        };
    }
    /** A respawn anchor block: it can be blown up by anyone nearby outside the Nether. */
    static Hazard anchor(int x,int y,int z){return new Hazard(x+0.5,y+0.5,z+0.5,0.9);}

    /** Block margins tried in order: roomy, tight, then the bare hitbox. Hazards keep wider berths. */
    static final double[] PADS={1.2,0.5,0};
    static final double[] HAZARD_PADS={3.5,1.8,0.4};

    /** The world as seen with a margin: every block and hazard grown by pad. */
    static final class Padded implements Ground {
        final Ground base;final Room room;final List<Hazard> hazards;final double pad,hazardPad;
        Padded(Ground base,Room room,List<Hazard> hazards,double pad,double hazardPad){
            this.base=base;this.room=room;this.hazards=hazards;this.pad=pad;this.hazardPad=hazardPad;
        }
        public boolean free(double x,double y,double z,double h){
            if(pad<=0?!base.free(x,y,z,h):!room.free(x,y-pad*0.5,z,Glide.HALF+pad,h+pad*1.5))return false;
            for(var k:hazards){
                double dx=Math.max(0,Math.abs(x-k.x())-Glide.HALF),dz=Math.max(0,Math.abs(z-k.z())-Glide.HALF);
                double dy=k.y()<y?y-k.y():k.y()>y+h?k.y()-y-h:0;
                double r=k.r()+hazardPad;
                if(dx*dx+dy*dy+dz*dz<r*r)return false;
            }
            return true;
        }
        public int top(int x,int z){return base.top(x,z);}
        public boolean safe(int x,int z,int y){return base.safe(x,z,y);}
        public boolean pool(int x,int z,int y){return base.pool(x,z,y);}
        public boolean soft(int x,int z,int y){return base.soft(x,z,y);}
        public boolean wet(double x,double y,double z){return base.wet(x,y,z);}
    }
    /** The worlds the pilot searches, roomiest first; the last is the bare world. */
    static Ground[] tiers(Ground base,Room room,List<Hazard> hazards){
        var out=new Ground[PADS.length];
        for(int i=0;i<PADS.length;i++)out[i]=new Padded(base,room,hazards,PADS[i],HAZARD_PADS[i]);
        return out;
    }

    /** Height to climb to: above build-height clutter in the Overworld and End, under the roof in the Nether. */
    static double targetY(double y,boolean nether){
        if(nether)return y<120?118:y+16;
        return Math.max(320,Math.min(y+40,400));
    }
    /** The pitch to hold: a steep climb out first, a climb to the target, then level flight. */
    static float pitch(double y,double target,int airborne){
        if(y<target-8)return airborne<30?-70:-48;
        return (float)Math.max(-25,Math.min(18,(y-target)*2));
    }
    /** Far enough from where it started and from every enemy, and high enough, to land. */
    static boolean done(double travelled,double enemy,double mob,double y,double target,int ticks,double needed){
        return ticks>100 && travelled>=needed && enemy>=160 && mob>=40 && y>=target-20;
    }
    /** Heading away from threats: the sum of unit vectors from each threat, weighted by closeness. */
    static final class Away {
        double x,z;
        void add(double fromX,double fromZ,double toX,double toZ,double weight){
            double dx=toX-fromX,dz=toZ-fromZ,d=Math.hypot(dx,dz);
            if(d<0.1)return;
            double w=weight/Math.max(4,d);
            x+=dx/d*w;z+=dz/d*w;
        }
        boolean any(){return Math.hypot(x,z)>1e-9;}
        float yaw(){return Rules.heading(x,z);}
    }
    /** Turns the held escape heading toward a new one: at once when a threat is close, gradually otherwise. */
    static float follow(float held,float wanted,double nearest){
        float diff=Foresight.wrap(wanted-held);
        float limit=nearest<40?180:nearest<100?45:15;
        return held+Math.max(-limit,Math.min(limit,diff));
    }

    /** Nothing along the view for this many blocks. */
    static boolean ahead(Ground w,Glide g,double blocks){
        float f=g.pitch*0.017453292F,h=-g.yaw*0.017453292F;
        double lx=Math.sin(h)*Math.cos(f),ly=-Math.sin(f),lz=Math.cos(h)*Math.cos(f);
        for(double d=0.5;d<=blocks;d+=0.5)if(!w.free(g.x+lx*d,g.y+ly*d,g.z+lz*d,Glide.HEIGHT))return false;
        return true;
    }
    /** One tick's choice. */
    record Step(float yaw,float pitch,int rate,boolean fire,boolean safe,int tier,Foresight.Outlook outlook){}

    static final float[] TURNS={0,20,-20,40,-40,65,-65,90,-90,120,-120,150,-150,180};
    static final float[] PITCHES={-75,-45,-20,0,25};
    /** Last resort: straight up, a dive, straight down; each also without a new rocket. */
    static final float[] HARD={-89,50,89};
    /** Flights per tier before settling for what was found, to keep a tick cheap. */
    static final int BUDGET=90,LAST=260;

    static final class Pilot {
        float yaw=Float.NaN,pitch;int rate=Foresight.NORMAL,kept;boolean rocket=true;
        /** The world a straight-line check uses (the tight margin). */
        Ground look;
        float yawRate,pitchRate;
        /** Flights simulated in the last step (for tests and tuning). */
        int flights;
        Foresight.Outlook best;float by,bp;int br;boolean bk;
        void reset(){yaw=Float.NaN;kept=0;rocket=true;}
        static Foresight.Rockets hold(Foresight.Rockets r){return new Foresight.Rockets(r.delay(),r.ticks(),r.active(),-100);}
        Foresight.Outlook fly(Ground w,Glide now,float y,float p,int r,boolean k,Foresight.Rockets rk){
            flights++;
            return Foresight.fly(w,now,y,p,r,yawRate,pitchRate,k?rk:hold(rk),Foresight.HORIZON,Double.NaN,Double.NaN);
        }
        /** Tries one maneuver; true when it is clear. Remembers the latest-touching one on the bare world. */
        boolean tries(Ground w,boolean last,Glide now,float y,float p,int r,boolean k,Foresight.Rockets rk){
            var o=fly(w,now,y,p,r,k,rk);
            if(!o.contact()){best=o;by=y;bp=p;br=r;bk=k;return true;}
            if(last && Foresight.better(o,best==null||!best.contact()?null:best)){best=o;by=y;bp=p;br=r;bk=k;}
            return false;
        }
        Step pick(boolean safe,int tier,Glide now,boolean need,Foresight.Rockets rk){
            float y=by,p=bp;int r=br;
            if(Float.isFinite(yaw) && yaw==y && pitch==p && rocket==bk)kept++;else kept=0;
            yaw=y;pitch=p;rate=r;rocket=bk;
            // The rocket goes off after this tick's turn, as the forecast assumes: fire when aligned along
            // a clear path (or one that touches nothing for a while).
            float next=now.yaw+Foresight.steer(Foresight.wrap(y-now.yaw),yawRate,r,true);
            boolean aligned=Math.abs(Foresight.wrap(y-next))<12;
            // Slow and nose high (just after takeoff): fire at once if the line along the view is open.
            boolean steep=now.speed()<0.6 && now.pitch<=-40 && ahead(look,now,10);
            boolean fire=need && bk && rk.active()==0 && (aligned && (safe || best.tick()>=12) || steep);
            return new Step(y,p,r,fire,safe,tier,best);
        }
        /**
         * worlds: roomiest first, bare last. away: the escape heading. want: the pitch to hold.
         * need: whether a rocket is wanted now (climbing, slow, or chased).
         */
        Step step(Ground[] worlds,Glide now,float yawRate,float pitchRate,float away,float want,Foresight.Rockets rk,boolean need){
            flights=0;this.yawRate=yawRate;this.pitchRate=pitchRate;look=worlds[Math.min(1,worlds.length-1)];
            best=null;
            for(int k=0;k<worlds.length;k++){
                var w=worlds[k];
                boolean last=k==worlds.length-1;
                int start=flights;
                // A choice is kept for a few ticks while it stays clear, so the flight does not weave.
                boolean prev=Float.isFinite(yaw);
                if(prev && kept<8 && tries(w,last,now,yaw,pitch,rate,rocket,rk))return pick(true,k,now,need,rk);
                if(tries(w,last,now,away,want,Foresight.NORMAL,true,rk))return pick(true,k,now,need,rk);
                if(prev && kept>=8 && tries(w,last,now,yaw,pitch,rate,rocket,rk))return pick(true,k,now,need,rk);
                int budget=last?LAST:BUDGET;
                for(int rate=Foresight.QUICK;rate<=(last?Foresight.SNAP:Foresight.QUICK);rate++)
                    for(float turn:TURNS)
                        for(int i=-1;i<PITCHES.length;i++){
                            if(flights-start>=budget)break;
                            float p=i<0?want:PITCHES[i];
                            if(i>=0 && Math.abs(p-want)<8)continue;
                            if(tries(w,last,now,away+turn,p,rate,true,rk))return pick(true,k,now,need,rk);
                        }
                if(last)
                    for(int fire=0;fire<2;fire++)
                        for(float turn:TURNS)
                            for(float p:HARD){
                                if(flights-start>=budget+120)break;
                                if(tries(w,true,now,away+turn,p,Foresight.SNAP,fire==0,rk))return pick(true,k,now,need,rk);
                            }
            }
            // Trapped: a fine sweep of every heading and pitch against the bare hitbox before settling.
            var bare=worlds[worlds.length-1];
            for(int turn=0;turn<360;turn+=10)
                for(int p=-89;p<=89;p+=12)
                    if(tries(bare,true,now,away+turn,p,Foresight.SNAP,true,rk))return pick(true,worlds.length-1,now,need,rk);
            // Nothing is clear even against the bare hitbox: fly the path that touches latest.
            return pick(false,worlds.length,now,need,rk);
        }
    }
}
