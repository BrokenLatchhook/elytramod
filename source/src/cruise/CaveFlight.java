package cruise;

import java.util.*;

/**
 * Flies through the caves under the Nether roof, from standing on the ground to standing on the ground. Every tick it
 * flies a handful of maneuvers ahead with the game's own flight model, for the shortest and the longest a rocket may
 * burn, and takes the first that stays clear with the most room; the way itself comes from CavePath, a few times a
 * second, on another thread. Places not seen yet count as walls when they are near. Free of game types.
 */
final class CaveFlight {
    /** Looks for ways, on its own time. */
    interface Planner {
        void ask(CavePath.Task task);
        boolean busy();
        /** The way found since the last call, or null. */
        CavePath.Way poll();
    }
    enum Phase {LIFT,FLY,LAND,DONE,FAILED}
    /** What to do this tick: turn by these rates, and press these keys. */
    record Step(float yawRate,float pitchRate,boolean fire,boolean jump){}

    /** Ticks flown ahead, ticks after which unexplored places may come, and the room to keep, best first. */
    static final int HORIZON=60,SIGHT=38;
    static final double[] PADS={1.1,0.6,0.25};
    /** What hitting lava or fire is worth, and the ticks a maneuver has to get away from a wall it starts at. */
    static final int LAVA=-40,FREED=25;

    final CaveMap.Eye eye;Planner planner;
    double toX,toZ;
    /** Land at the target, or only pass it. */
    boolean land=true;
    /** Land only where a new takeoff is possible: for pitstops. */
    boolean again;
    /** Comes down with this many rockets left: one to land on, and some to leave again. */
    int reserve=4;
    /** Ticks between two plans. */
    int every=10;
    boolean turbo;
    Phase phase=Phase.LIFT;
    /** Why the flight can't go on, for the player. */
    String trouble="";
    CavePath.Way way,next;int at;
    private int nextAge,asked=-1000,clock,stuck,vain,stranded,unfit,lift;
    private double least=Double.MAX_VALUE;
    final List<int[]> refused=new ArrayList<>();
    /** Set when the flight should come down at the nearest good ground instead of the target. */
    boolean anywhere;
    /** The target is passed: within reach of it, when not landing there. */
    boolean passed;
    /** Room kept by the last choice (index in PADS; more means tighter), and flights simulated. */
    int tier,runs;

    /** Forecasts and time a tick may take: a weak computer must not stutter just when it gets tight. */
    int mostRuns=2500;long patience=Long.MAX_VALUE;
    private long began;
    private int looked;private boolean spent;
    private boolean over(){
        if(!spent && runs-looked>=8){looked=runs;spent=System.nanoTime()-began>patience;}
        return spent || runs>=mostRuns;
    }

    // Rockets: the shortest burn and how much longer one may last, and what is known of the one burning.
    int life=20;static final int SPARE=12;
    /** How much longer than life rockets push here, at most: on a slow server they burn longer. Learned in flight. */
    int spare=SPARE;private final ArrayDeque<Integer> burns=new ArrayDeque<>();
    /** Ticks from click to push, at least and at most: learned from the last rockets, as it depends on the connection. */
    int soon=2,late=6;
    private final ArrayDeque<Integer> delays=new ArrayDeque<>();
    /** The click still waited for, the last click at all, the first tick of the push, rockets in a row without one. */
    private int firedAt=-1000,shotAt=-1000,pushFrom=-1,unpushed;int duds;boolean pushing;
    /** The longest delay lately, but not one that stands alone: a hiccup must not shape every flight after it. */
    private int latest(){
        var all=delays.stream().sorted().toList();int n=all.size();
        return n>=3?Math.min(all.get(n-1),all.get(n-2)+3):n>0?Math.min(all.get(n-1),12):4;
    }
    /** The last rocket was fired in lava, where its push can't be seen. */
    private boolean swam;
    private int patienceTicks(){return Math.max(12,late+6);}
    private boolean waiting(){return !pushing && clock-firedAt<=patienceTicks();}
    /** Set when a rocket is needed at once, even if the player is using something else. */
    boolean needs;
    private Glide before;
    private Move last;private Land plan;private int planAge;
    private final Random dice=new Random(7);

    CaveFlight(CaveMap map,Planner planner,double toX,double toZ){eye=map.new Eye();this.planner=planner;this.toX=toX;this.toZ=toZ;}

    /**
     * A maneuver: follow a way (looking this far ahead), hold a heading and pitch, or circle (look: degrees a tick)
     * at a pitch, from a heading on if there is one; with new rockets or without.
     */
    record Move(CavePath.Way way,double look,float yaw,float pitch,int rate,boolean rockets){}
    /** A landing: at the spot with pitch a, then b for some ticks, then c until the ground. */
    record Land(double x,double z,int first,float a,int second,float b,float c){}
    /**
     * How a maneuver goes: for each room in PADS the ticks it stays clear, what the first hit is like (LAVA or fire,
     * 10 a hard wall, 25 a ceiling, floor or slow wall), and what to do in the first tick.
     */
    record Run(int[] clear,int mercy,boolean fire,float yr,float pr){
        /** The most room it keeps to the end (index in PADS), or PADS.length for none. */
        int tier(){for(int i=0;i<clear.length;i++)if(clear[i]>=HORIZON)return i;return clear.length;}
        int ticks(){return clear[clear.length-1];}
        /**
         * Of maneuvers without room to the end: later is better, but a hair's breadth is soon gone, so the time with
         * some room counts as much; and nearly anything is better than lava.
         */
        int worth(){return (clear[1]+ticks())/2+(tier()<clear.length?33:mercy);}
        /** Good enough not to look for something better. */
        boolean fine(){return tier()<=1 || clear[1]>=25 && ticks()>=40;}
    }

    float wantYaw,wantPitch;boolean wantFire;int wantAt;
    /** Where a maneuver steers from this state. Fills wantYaw, wantPitch, wantFire and wantAt. */
    private void aim(Move m,Glide g,int from,boolean burning){
        double speed=Math.sqrt(g.vx*g.vx+g.vy*g.vy+g.vz*g.vz);
        if(m.way==null){
            // Circling from almost a standstill: first turn to the open side and let the rocket take hold.
            wantYaw=m.look!=0 && (Float.isNaN(m.yaw) || burning || speed>=0.6)?g.yaw+(float)m.look:m.yaw;wantPitch=m.pitch;wantAt=from;
            if(!burning && speed<0.7 && wantPitch<-8 && !m.rockets)wantPitch=-4;
            wantFire=m.rockets && !burning && speed<1.1;
            return;
        }
        var w=m.way;
        wantAt=w.near(g.x,g.y+0.3,g.z,from,14);
        int i=Math.min(w.size()-1,wantAt+Math.max(1,(int)Math.round(m.look/2)));
        double dx=w.x()[i]-g.x,dy=w.y()[i]-g.y-0.3,dz=w.z()[i]-g.z,flat=Math.hypot(dx,dz);
        // At an unexplored end: straight on.
        if(i==w.size()-1 && w.size()>1 && w.end()==CavePath.End.EDGE && flat<6){
            dx=w.x()[i]-w.x()[i-1];dz=w.z()[i]-w.z()[i-1];dy=0;flat=Math.hypot(dx,dz);
        }
        wantYaw=flat<0.5?g.yaw:Rules.heading(dx,dz);
        double up=Math.toDegrees(Math.atan2(dy,Math.max(1,flat)));
        if(burning)wantPitch=(float)-up;
        else{
            double now=Math.toDegrees(Math.atan2(g.vy,Math.max(0.05,g.speed())));
            wantPitch=(float)(-up-0.6*(up-now)-2);
            if(speed<0.75)wantPitch=Math.max(-6,wantPitch);
            wantPitch=Math.max(-40,Math.min(55,wantPitch));
        }
        double slow=land && w.end()==CavePath.End.LANDING && (w.size()-1-wantAt)*2<50?0.55:turbo?1.35:0.95;
        wantFire=m.rockets && !burning && (speed<slow || up>14 && speed<1.35);
        // Nose toward where to go before a rocket goes off.
        if(wantFire)wantPitch=(float)Math.max(-75,-up-(speed<0.5?8:0));
    }
    /** Flies a maneuver ahead. due, burn: ticks until the clicked rocket pushes, and for how long; wait, burnNew: for new ones. */
    private Run run(Move m,Glide now,float yr,float pr,int due,int burn,int wait,int burnNew){
        runs++;
        var g=now.copy();g.delay=due;g.boost=burn;
        int from=at;if(m.way!=way)from=m.way==null?0:m.way.near(g.x,g.y,g.z,0,m.way.size());
        boolean fire=false;float y0=0,p0=0;
        int[] clear={HORIZON,HORIZON,HORIZON};int k=0,mercy=25;
        // Against a wall already, every maneuver would count as blocked: the bare hitbox decides until there is room again.
        boolean close=!eye.free(g.x,g.y-PADS[2],g.z,Glide.HALF+PADS[2],Glide.HEIGHT+2*PADS[2]),pressed=close;
        for(int t=0;t<HORIZON;t++){
            boolean burning=g.boost>0;
            aim(m,g,from,burning);from=wantAt;
            yr=Foresight.steer(Foresight.wrap(wantYaw-g.yaw),yr,m.rate,true);
            pr=Foresight.steer(wantPitch-g.pitch,pr,m.rate,false);
            boolean shot=wantFire && between(g.yaw+yr,g.pitch+pr,wantYaw,wantPitch)<17;
            if(t==0){fire=shot;y0=yr;p0=pr;}
            g.turn(yr,pr);
            if(shot){g.delay=wait;g.boost=burnNew;}
            double x=g.x,y=g.y,z=g.z;
            g.settle();
            // The server flies on straight for a tick before it hears of a turn, and what it hits there hurts too.
            double ox=x+g.vx,oy=y+g.vy,oz=z+g.vz;
            g.accelerate();g.drift();g.rocket();
            // A ceiling only stops the climb: no harm done, and the flight goes on along it. Lava up there stops nothing.
            if(g.y>y && !eye.free(x,g.y,z,Glide.HALF,Glide.HEIGHT) && !eye.burns(x,g.y,z,Glide.HALF+0.1)){g.y=y;g.vy=0;close=true;}
            if(oy>y && !eye.free(x,oy,z,Glide.HALF,Glide.HEIGHT) && !eye.burns(x,oy,z,Glide.HALF+0.1))oy=y;
            int n=Math.max(1,(int)Math.ceil(Math.sqrt(sq(g.x-x)+sq(g.y-y)+sq(g.z-z))/0.8));
            for(int i=1;i<=n;i++){
                double s=(double)i/n,a=x+(g.x-x)*s,b=y+(g.y-y)*s,c=z+(g.z-z)*s;
                while(!eye.free(a,b-PADS[k],c,Glide.HALF+PADS[k],Glide.HEIGHT+2*PADS[k])){
                    // Not seen yet, and far enough off to turn round before it.
                    if(t>=SIGHT && unseen(a,c,PADS[k]+0.4))return new Run(clear,mercy,fire,y0,p0);
                    if(k==2 && close && eye.free(a,b+0.01,c,Glide.HALF-0.01,Glide.HEIGHT-0.02))break;
                    clear[k]=t;
                    if(k<2 && m.way==way && from>choke)choke=from;
                    if(++k==PADS.length)return new Run(clear,mercy(x,y,z,g,a,b,c),fire,y0,p0);
                }
            }
            if(close && eye.free(g.x,g.y-PADS[2],g.z,Glide.HALF+PADS[2],Glide.HEIGHT+2*PADS[2]))close=false;
            // Getting away from the wall it started at is what counts, so the room is measured from there on.
            if(pressed && !close && k==2 && t<FREED && eye.free(g.x,g.y-PADS[1],g.z,Glide.HALF+PADS[1],Glide.HEIGHT+2*PADS[1])){k=1;clear[1]=HORIZON;pressed=false;}
            if((k>0 && !eye.moves(x,y,z,g.x,g.y,g.z,close?-0.01:0.1)) || !eye.moves(x,y,z,ox,oy,oz,close?-0.01:0.05)){
                if(t<SIGHT || !unseen(g.x,g.z,2))for(;k<PADS.length;k++)clear[k]=t;
                return new Run(clear,mercy(x,y,z,g,g.x,g.y,g.z),fire,y0,p0);
            }
        }
        return new Run(clear,mercy,fire,y0,p0);
    }
    private int mercy(double x,double y,double z,Glide g,double a,double b,double c){
        // Not just the last choice: sinking slowly into lava must not win over a climb that soon bumps into a ceiling.
        if(eye.burns(a,b,c,Glide.HALF+0.35))return LAVA;
        return g.speed()<0.6 || eye.moves(x,y,z,g.x,y,g.z,0)?25:10;
    }
    /** Degrees between two looks: nearly straight up, the heading hardly matters. */
    private static double between(float yaw,float pitch,float yaw2,float pitch2){
        double a=Math.toRadians(pitch),b=Math.toRadians(pitch2);
        return Math.toDegrees(Math.acos(Math.max(-1,Math.min(1,Math.sin(a)*Math.sin(b)+Math.cos(a)*Math.cos(b)*Math.cos(Math.toRadians(yaw-yaw2))))));
    }
    private boolean unseen(double x,double z,double r){
        int x0=(int)Math.floor(x-r),x1=(int)Math.floor(x+r),z0=(int)Math.floor(z-r),z1=(int)Math.floor(z+r);
        return !eye.known(x0,z0) || !eye.known(x1,z0) || !eye.known(x0,z1) || !eye.known(x1,z1);
    }
    private static double sq(double v){return v*v;}
    /** The block the feet are in. Soul sand is an eighth of a block lower than it looks on the map. */
    private static int feet(double y){return (int)Math.floor(y+0.13);}
    /** The worse of a short, early burn and a long, late one. */
    private Run worst(Move m,Glide now,float yr,float pr){
        int age=clock-pushFrom,ago=clock-firedAt;
        Run a,b;
        if(waiting()){
            // Clicked, but not pushing yet. Overdue, it may never push.
            a=ago>late?run(m,now,yr,pr,0,0,soon,life):run(m,now,yr,pr,Math.max(0,soon-ago),life,soon,life);
            b=run(m,now,yr,pr,Math.max(1,late-ago),life+spare,late,life+spare);
        }else{
            // Past its shortest burn it may be spent any moment, or already is.
            a=run(m,now,yr,pr,0,pushing && unpushed==0?Math.max(0,life-age):0,soon,life);
            b=run(m,now,yr,pr,0,pushing?Math.max(life+spare>age?1:10,life+spare-age):0,late,life+spare);
        }
        int[] c=new int[PADS.length];
        for(int i=0;i<c.length;i++)c[i]=Math.min(a.clear[i],b.clear[i]);
        return new Run(c,a.ticks()<=b.ticks()?a.mercy:b.mercy,a.fire,a.yr,a.pr);
    }

    static final double[] LOOKS={14,22,9,32,6};
    static final int[] TURNS={0,25,-25,50,-50,80,-80,115,-115,150,-150,180};
    static final int[] PITCHES={0,-25,20,-50,45,-75};
    private Run pickRun;private Move pickMove;
    /** Keeps the maneuver when it has more room than the best so far, or lasts longer. True when it has all the room. */
    private boolean tries(Move m,Glide now,float yr,float pr){
        var r=worst(m,now,yr,pr);
        int t=Math.min(2,r.tier()),u=pickRun==null?PADS.length:Math.min(2,pickRun.tier());
        if(t<u || t==u && t==2 && r.worth()>pickRun.worth()+1){pickRun=r;pickMove=m;}
        return t==0;
    }
    static final int[] SPINS={18,-18,28,-28,11,-11};
    /** The first maneuver that stays clear, with the most room there is; otherwise about the one clear longest. */
    private Move pick(Glide now,float yr,float pr,boolean rockets){
        pickRun=null;pickMove=null;choke=0;
        // Almost still, a glide touches nothing for a while, but it only sinks. Right before a landing that is fine.
        boolean hangs=rockets && duds==0 && now.speed()<0.6 && !(land && way!=null && way.end()==CavePath.End.LANDING && (way.size()-1-at)*2<24);
        // Over lava there is less to lose by a tight start.
        int will=hangs && overLava(now)?2:1;
        // Once begun, the start out of there goes on: turning takes a few ticks before the rocket is set off.
        if(hangs && last!=null && last.way==null && last.rockets && last.look!=0 && !Float.isNaN(last.yaw)){
            tries(last,now,yr,pr);
            if(pickRun.tier()<=will)return pickMove;
        }
        var ways=next!=null?new CavePath.Way[]{next,way}:new CavePath.Way[]{way};
        for(var w:ways){
            if(w==null || w.size()<2)continue;
            if(last!=null && last.way==w && tries(new Move(w,last.look,0,0,last.rate,last.rockets && rockets),now,yr,pr) && (!hangs || pickMove.rockets))return pickMove;
            for(int fire=rockets?1:0;fire>=0;fire--)for(int rate=Foresight.NORMAL;rate<=Foresight.QUICK;rate++)for(double look:LOOKS)
                if(tries(new Move(w,look,0,0,rate,fire==1),now,yr,pr) && (!hangs || pickMove.rockets))return pickMove;
        }
        if(pickRun!=null && pickRun.tier()<=1 && (!hangs || pickMove.rockets))return pickMove;
        // No way is clear: anything that keeps flying, nearest to the course first.
        if(!hangs && last!=null && last.way==null && tries(last,now,yr,pr))return pickMove;
        float base=now.speed()>0.2?now.course():now.yaw;
        if(hangs){
            // Off to an open side with a rocket, and round in circles from there.
            var run=pickRun;var move=pickMove;pickRun=null;
            for(int pitch:new int[]{-5,-25})for(int spin:new int[]{28,-28,18,-18})for(int turn=0;turn<360;turn+=45)
                if(tries(new Move(null,spin,now.yaw+turn,pitch,Foresight.SNAP,true),now,yr,pr) || pickRun.tier()<=1)return pickMove;
            if(pickRun.tier()<=will)return pickMove;
            if(run!=null && (run.tier()<pickRun.tier() || run.tier()==pickRun.tier() && run.worth()>=pickRun.worth())){pickRun=run;pickMove=move;}
            if(pickRun.tier()<=1 || last!=null && last.way==null && tries(last,now,yr,pr))return pickMove;
        }
        for(int fire=rockets?1:0;fire>=0;fire--)for(int pitch:PITCHES)for(int turn:TURNS)
            if(tries(new Move(null,0,base+turn,pitch,Foresight.QUICK,fire==1),now,yr,pr) || pickRun.tier()<=1 || over())return pickMove;
        for(int fire=rockets?1:0;fire>=0;fire--)for(int pitch:new int[]{-12,-30,5,-50})for(int spin:SPINS)
            if(tries(new Move(null,spin,Float.NaN,pitch,Foresight.SNAP,fire==1),now,yr,pr) || pickRun.tier()<=1 || over())return pickMove;
        if(pickRun.fine())return pickMove;
        // Trapped: hard turns every way, then whatever touches last. Out of time, the next tick goes on from there.
        int all=(rockets?2:1)*12*18;
        for(int i=0;i<all && !over();i++){
            int n=(sweep=(sweep+1)%all),pitch=-85+n/18%12*15,turn=n%18*20;
            tries(new Move(null,0,now.yaw+turn,pitch,Foresight.SNAP,rockets && n<216),now,yr,pr);
            if(pickRun.fine())break;
        }
        return pickMove;
    }
    private int sweep;
    private boolean overLava(Glide g){
        int x=(int)Math.floor(g.x),y=(int)Math.floor(g.y),z=(int)Math.floor(g.z);
        while(y>0 && !eye.shut(x,y,z))y--;
        return eye.burns(g.x,y+0.5,g.z,0);
    }

    /** Flies a landing ahead from its tick on; the touchdown, or null when it isn't good. */
    private Foresight.Outlook touchdown(Land l,int from,Glide now,float yr,float pr){
        var o=touchdown(eye,l,from,now,yr,pr);
        return o==null?null:touchdown(eye.exact,l,from,now,yr,pr);
    }
    private Foresight.Outlook touchdown(Ground world,Land l,int from,Glide now,float yr,float pr){
        runs++;
        var g=now.copy();g.delay=0;g.boost=0;
        for(int t=from;t<from+110;t++){
            float[] r=landTurn(l,t,g,yr,pr);yr=r[0];pr=r[1];
            g.turn(yr,pr);
            double x=g.x,y=g.y,z=g.z;
            g.settle();g.accelerate();g.drift();
            // A slow wall is nothing to fear, but a wall of lava is.
            if(eye.burns(g.x,g.y,g.z,Glide.HALF+0.1))return null;
            var hit=Foresight.touch(world,g,x,y,z,t,Double.NaN,Double.NaN,Double.NaN,false);
            if(hit!=null){
                if(hit.fate()!=Foresight.Fate.GROUND || hit.impact()>0.5 || g.speed()>0.75)return null;
                if(perch)return holds(hit,g)?hit:null;
                int fx=(int)Math.floor(hit.x()),fy=feet(hit.y()),fz=(int)Math.floor(hit.z());
                if(!eye.calm(fx,fy,fz) || !eye.calm((int)Math.floor(hit.x()+g.vx*1.6),fy,(int)Math.floor(hit.z()+g.vz*1.6)))return null;
                return anywhere || way==null || Math.hypot(hit.x()-way.x()[way.size()-1],hit.z()-way.z()[way.size()-1])<=14?hit:null;
            }
        }
        return null;
    }
    /** The landing under way is only a rest in a tight place, on any harmless block, to take off again from. */
    private boolean perch;
    /** How often in a row it came back to about the same place to rest. */
    private int hops;private double perchX,perchZ;
    private boolean holds(Foresight.Outlook hit,Glide g){
        int y=feet(hit.y()),x=(int)Math.floor(hit.x()+g.vx*1.6),z=(int)Math.floor(hit.z()+g.vz*1.6);
        int under=eye.ground(x,y+1,z,3);
        return under>=y-1 && !eye.burns(hit.x(),y+0.01,hit.z(),Glide.HALF+0.3) && !eye.burns(hit.x()+g.vx*1.6,y+0.01,hit.z()+g.vz*1.6,Glide.HALF+0.3) && eye.floor(x,under-1,z) && eye.open((int)Math.floor(hit.x()),y,(int)Math.floor(hit.z()),(int)Math.floor(hit.x()),y+1,(int)Math.floor(hit.z()));
    }
    /** Whether a start works from a place on the ground; leaves the flight as it was. */
    private boolean starts(double x,double y,double z,float yaw){
        if(way==null)return true;
        int keep=at,when=pushFrom,shot=firedAt,tries=tried;boolean push=pushing;
        tried=0;boolean out=start(new Glide(x,y,z,0,0,0,yaw,0));
        at=keep;pushFrom=when;firedAt=shot;pushing=push;tried=tries;
        return out;
    }
    private static float[] landTurn(Land l,int t,Glide g,float yr,float pr){
        double dx=l.x-g.x,dz=l.z-g.z;
        float yaw=t<l.first && dx*dx+dz*dz>4?Rules.heading(dx,dz):g.yaw;
        float pitch=t<l.first?l.a:t<l.first+l.second?l.b:l.c;
        return new float[]{Foresight.steer(Foresight.wrap(yaw-g.yaw),yr,Foresight.QUICK,true),Foresight.steer(pitch-g.pitch,pr,Foresight.QUICK,false)};
    }
    /** Tries some landings on a spot; the first good one is taken. */
    private boolean search(double x,double z,Glide now,float yr,float pr,int tries){
        perch=false;
        double d=Math.hypot(x-now.x,z-now.z),v=Math.max(0.4,now.speed());
        for(int i=0;i<tries && !over();i++){
            int first=(int)Math.max(0,d/v*(0.3+dice.nextDouble()*1.1));
            var l=new Land(x+dice.nextGaussian()*1.5,z+dice.nextGaussian()*1.5,Math.min(80,first),-25+dice.nextInt(85),dice.nextInt(26),-88+dice.nextInt(80),-45+dice.nextInt(60));
            var hit=touchdown(l,0,now,yr,pr);
            if(hit==null)continue;
            if(again && !starts(hit.x(),hit.y(),hit.z(),now.yaw)){
                if(++stranded>=8){
                    // After a few places without one it is better to be down than to fly on for good.
                    stranded=0;refuse();unfitWay=way;if(++unfit>=8)again=false;
                }
                return false;
            }
            plan=l;planAge=0;return true;
        }
        return false;
    }
    /** A way to a place with no way out again: on to the next one. */
    private CavePath.Way unfitWay;
    /** Look for another landing than the one this way leads to. */
    private void refuse(){
        int e=way.size()-1,x=(int)Math.floor(way.x()[e]),y=(int)Math.floor(way.y()[e]),z=(int)Math.floor(way.z()[e]);
        var spot=CavePath.landing(eye,x,y,z,List.of());
        refused.add(spot!=null?spot:new int[]{x,y,z});vain=0;asked=-1000;
        if(refused.size()>40)refused.remove(0);
    }

    /** Looks for harmless ground close by to rest on, where a new start is possible; any will do when it is urgent. */
    private boolean rest(Glide now,float yr,float pr,boolean urgent){
        perch=true;int checked=0;Land any=null;
        // Its own share of the time: the maneuvers have used theirs up.
        long since=System.nanoTime();
        for(int i=0;i<90 && System.nanoTime()-since<patience;i++){
            double a=dice.nextDouble()*Math.PI*2,d=dice.nextDouble()*16;
            var l=new Land(now.x+Math.cos(a)*d,now.z+Math.sin(a)*d,dice.nextInt(45),-30+dice.nextInt(85),dice.nextInt(20),-88+dice.nextInt(80),-45+dice.nextInt(60));
            var hit=touchdown(l,0,now,yr,pr);
            if(hit==null)continue;
            if(any==null)any=l;
            if(way==null || checked++>=3)break;
            if(starts(hit.x(),hit.y(),hit.z(),now.yaw)){plan=l;planAge=0;return true;}
        }
        if(any!=null && urgent){plan=any;planAge=0;return true;}
        perch=false;
        return false;
    }
    /** Times the flight set down in a tight place. */
    int rests;
    /** Whether the rocket pushes, told from how the glider moved since the last tick. */
    private void observe(Glide now){
        if(before!=null){
            var a=before.copy();a.yaw=now.yaw;a.pitch=now.pitch;a.boost=0;a.delay=0;a.settle();a.accelerate();
            var b=a.copy();b.boost=1;b.rocket();
            double off=sq(now.vx-a.vx)+sq(now.vy-a.vy)+sq(now.vz-a.vz),on=sq(now.vx-b.vx)+sq(now.vy-b.vy)+sq(now.vz-b.vz);
            // Near 1.7 blocks a tick a rocket adds next to nothing: then nothing can be told, and what was known still holds.
            boolean told=sq(b.vx-a.vx)+sq(b.vy-a.vy)+sq(b.vz-a.vz)>4e-4;
            // Also a rocket the player set off: no hit or turn looks so exactly like a push.
            boolean mine=pushing || clock-shotAt<=late+life+spare+20,push=told?on<off && (mine || on<1e-4 && off>1e-3):pushing && clock-pushFrom<=life+spare;
            if(push && !pushing){
                pushFrom=clock-1;duds=0;
                int d=pushFrom-shotAt;
                if(d<=60)shotAt=-1000-late-life;
                // A single freeze says nothing about the next rocket.
                if(d>=0 && d<=24 && !swam){
                    if(delays.size()==8)delays.poll();
                    delays.add(d);
                    soon=Math.max(0,Collections.min(delays)-1);late=latest()+2;
                }
            }
            // A hit changes the speed too: only two ticks without a push mean the rocket is spent.
            if(push)unpushed=0;else if(pushing && ++unpushed<2)return;
            if(pushing && !push){
                firedAt=-1000;
                if(told){
                    if(burns.size()==4)burns.poll();
                    burns.add(clock-2-pushFrom-life);
                    spare=Math.max(SPARE,Math.min(60,Collections.max(burns)+1));
                }
            }
            pushing=push;
        }
        if(!pushing && firedAt>0 && clock-firedAt>patienceTicks()){firedAt=-1000;duds++;}
    }
    /** The server moved the player: what was planned no longer holds. */
    void corrected(){
        forget();
        moved.add(clock);while(moved.peek()<clock-100)moved.poll();
        if(moved.size()>=5)comeDown("The server keeps moving you back");
    }
    /** Plans afresh from the next tick on. */
    void forget(){before=null;plan=null;last=null;next=null;asked=-1000;if(phase==Phase.LAND)phase=Phase.FLY;}
    /** When the server moved the player lately. */
    final ArrayDeque<Integer> moved=new ArrayDeque<>();
    /** The way at the last change of target, and how many there were: what led to the old one says nothing about the new. */
    private CavePath.Way stale;private int goal,askedGoal;
    void retarget(double x,double z,boolean landing){stale=way;goal++;toX=x;toZ=z;land=landing || anywhere;passed=false;next=null;asked=-1000;least=Double.MAX_VALUE;stuck=0;}
    /** Come down at the nearest good ground. */
    void comeDown(String why){if(!anywhere){anywhere=true;land=true;wide=false;trouble=why;next=null;asked=-1000;stuck=0;}}
    /** In lava with the wings open a rocket still pulls: straight up and out. */
    Step swim(Glide now,boolean gliding,boolean ready){
        clock++;before=null;plan=null;last=null;pushing=false;
        boolean fire=gliding && ready && now.pitch<-60 && clock-shotAt>Math.max(4,late);
        if(fire){firedAt=shotAt=clock;swam=true;}
        if(phase!=Phase.LIFT)phase=Phase.FLY;
        return new Step(0,-89.5f-now.pitch,fire,true);
    }

    /** The current maneuver in short, for traces. */
    String told(){return last==null || pickRun==null?"-":(last.way==null?(last.look!=0?"spin "+last.look+" ":"hold "+Math.round(last.yaw))+"/"+Math.round(last.pitch):"way "+last.look)+" r"+last.rate+(last.rockets?" rockets":" glide")+" clear "+Arrays.toString(pickRun.clear);}
    private void ask(Glide from){
        asked=clock;askedGoal=goal;
        // Start a little further along: the answer takes a moment.
        double x=from.x,y=from.y+(phase==Phase.LIFT?1.2:0),z=from.z;
        if(phase!=Phase.LIFT && way!=null && last!=null && last.way==way){int i=Math.min(way.size()-1,at+4);if(Math.hypot(way.x()[i]-x,way.z()[i]-z)<14){x=way.x()[i];y=way.y()[i];z=way.z()[i];}}
        boolean seen=anywhere && !wide;
        planner.ask(new CavePath.Task(x,y,z,anywhere?x:toX,anywhere?z:toZ,land,way,List.copyOf(refused),seen,Set.copyOf(never.keySet()),List.copyOf(hard)));
    }

    /** ready: whether a rocket could be fired this very tick. */
    Step tick(Glide now,boolean ground,boolean gliding,float yawRate,float pitchRate,int rockets,boolean ready){
        clock++;runs=looked=0;spent=false;began=System.nanoTime();needs=false;eye.fresh();
        if(phase==Phase.DONE || phase==Phase.FAILED)return new Step(0,0,false,false);
        if(ground && phase!=Phase.LIFT){
            // Down: done if this is where it should be, otherwise off again.
            if(land && (plan!=null && !perch && steady(now) || (anywhere || Math.hypot(now.x-toX,now.z-toZ)<40) && eye.calm((int)Math.floor(now.x),feet(now.y),(int)Math.floor(now.z)))){phase=Phase.DONE;return new Step(0,0,false,false);}
            if(perch){
                hops=Math.hypot(now.x-perchX,now.z-perchZ)<12?hops+1:1;perchX=now.x;perchZ=now.z;
                if(hops>=8){stay("No room to take off here",now);return new Step(0,0,false,false);}
            }
            phase=Phase.LIFT;lift=0;plan=null;before=null;last=null;asked=-1000;
        }
        if(clock%20==0)missing(now);
        // Fetch and ask for ways.
        var got=planner.poll();
        if(got!=null && askedGoal==goal)take(got,now);
        if(!planner.busy() && phase!=Phase.LAND && clock-asked>=(phase==Phase.LIFT && way!=null?40:every))ask(now);
        if(phase==Phase.LIFT)return liftOff(now,ground,gliding,yawRate,pitchRate,rockets,ready);
        flown=true;observe(now);
        if(!gliding){
            // The glide broke off in the air: open the wings again.
            before=null;plan=null;phase=Phase.FLY;
            return new Step(0,0,false,clock%3==0);
        }
        if(phase==Phase.LAND){
            if(plan!=null && touchdown(plan,planAge,now,yawRate,pitchRate)!=null){
                float[] r=landTurn(plan,planAge++,now,yawRate,pitchRate);
                before=now.copy();
                return new Step(r[0],r[1],false,false);
            }
            plan=null;phase=Phase.FLY;
        }
        if(way!=null)at=way.near(now.x,now.y+0.3,now.z,at,14);
        if(!land && (Math.hypot(now.x-toX,now.z-toZ)<=28 || way!=null && way!=stale && way.end()==CavePath.End.TARGET && at>=way.size()-4))passed=true;
        watch(now,rockets);
        // Near the end of a way to good ground: look for a landing.
        if(way!=null && way.end()==CavePath.End.LANDING && land && way!=unfitWay && !pushing && !waiting() && (way.size()-1-at)*2<70){
            int e=way.size()-1;
            if(search(way.x()[e],way.z()[e],now,yawRate,pitchRate,40)){
                phase=Phase.LAND;
                float[] r=landTurn(plan,planAge++,now,yawRate,pitchRate);
                before=now.copy();last=null;
                return new Step(r[0],r[1],false,false);
            }
            if((e-at)*2<14 && ++vain>90)refuse();
        }
        // Rockets that don't push are no use, but one is tried now and then.
        boolean usable=rockets>0 && (duds<2 || clock-shotAt>60);
        var m=pick(now,yawRate,pitchRate,usable && ready);
        if(usable && !ready && pickRun.tier()==PADS.length){needs=true;m=pick(now,yawRate,pitchRate,true);}
        if(next!=null){
            if(m.way==next){way=next;at=way.near(now.x,now.y,now.z,0,way.size());next=null;}
            else if(++nextAge>8 || Math.hypot(next.x()[0]-now.x,next.z()[0]-now.z)>24 && next.near(now.x,now.y,now.z,0,next.size())==0)next=null;
        }
        tier=pickRun.tier();
        if(tier==PADS.length && pickRun.ticks()<30 && !pushing && !waiting() && rest(now,yawRate,pitchRate,pickRun.ticks()<14)){
            rests++;phase=Phase.LAND;
            float[] r=landTurn(plan,planAge++,now,yawRate,pitchRate);
            before=now.copy();last=null;
            return new Step(r[0],r[1],false,false);
        }
        last=m;before=now.copy();
        boolean fire=pickRun.fire && ready && !pushing && !waiting();
        if(fire){firedAt=shotAt=clock;swam=false;}
        return new Step(pickRun.yr,pickRun.pr,fire,false);
    }
    /** Chunks close by that don't load, with the tick they were given up; and looks at them without success so far. */
    private final Map<Long,Integer> never=new HashMap<>(),waited=new HashMap<>();private int nowhere;
    /** Coming down, but there is no good ground in what was seen so far: look beyond it until there is. */
    private boolean wide;
    /** A chunk that stays missing for five seconds while the player is near counts as a wall for a minute. */
    private void missing(Glide now){
        int cx=(int)Math.floor(now.x)>>4,cz=(int)Math.floor(now.z)>>4;
        never.entrySet().removeIf(e->clock-e.getValue()>1200);
        for(int a=-4;a<=4;a++)for(int b=-4;b<=4;b++){
            long k=CaveMap.key(cx+a,cz+b);
            if(eye.known(cx+a<<4,cz+b<<4)){waited.remove(k);never.remove(k);}
            else if(waited.merge(k,1,Integer::sum)>=5){waited.remove(k);never.put(k,clock);}
        }
        if(waited.size()>400)waited.clear();
    }
    private void take(CavePath.Way got,Glide now){
        nowhere=got.end()==CavePath.End.NOWHERE?nowhere+1:0;
        if(nowhere>=3)wide=true;else if(got.end()==CavePath.End.LANDING)wide=false;
        if(got.size()<2)return;
        // On the way down with no good ground in sight: on along the way instead of round in circles.
        if(anywhere && phase!=Phase.LIFT && got.end()==CavePath.End.NOWHERE && way!=null && way.end()!=CavePath.End.NOWHERE && at<way.size()-3)return;
        if(way==null || phase==Phase.LIFT){way=got;at=0;next=null;}else{next=got;nextAge=0;}
    }
    /** Standing on harmless ground, with no lava beside it. */
    private boolean steady(Glide now){
        int x=(int)Math.floor(now.x),y=feet(now.y),z=(int)Math.floor(now.z);
        return !eye.burns(now.x,now.y,now.z,1.3) && (eye.floor(x,y-1,z) || eye.ground(x,y,z,1)>=0);
    }
    /** Where on the way the maneuvers of this tick ran into something, and the places that kept the flight up. */
    private int choke;private final List<double[]> hard=new ArrayList<>();
    private double wasX,wasZ,wasLeft;private int wasAt;
    /** Notices when the flight gets nowhere, or the rockets run low. */
    private void watch(Glide now,int rockets){
        // No nearer in five seconds: the next part of the way is too much for a glider, so make it dearer.
        if(way!=null && clock-wasAt>=100){
            double left=way.cost()-at*2;
            if(wasAt>0 && left>wasLeft-25 && Math.hypot(now.x-wasX,now.z-wasZ)<45){
                int i=Math.min(way.size()-1,Math.max(at+2,choke));
                hard.add(new double[]{way.x()[i],way.y()[i],way.z()[i]});
                if(hard.size()>60)hard.remove(0);
                asked=-1000;
            }
            wasAt=clock;wasLeft=left;wasX=now.x;wasZ=now.z;
        }
        if(way!=null){
            double left=way.cost()-at*2;
            if(left<least-6){least=left;stuck=0;}else stuck++;
        }else stuck++;
        if(stuck>2400 || nowhere>=12)comeDown("No way on");
        if(rockets<=reserve)comeDown("Rockets low");
        if(duds>=2)comeDown("Rockets don't work here");
    }

    private float liftYaw,liftPitch;private int lifted=-1000,tried;
    /** Ticks a takeoff must be clear for; from then on the flight has every other maneuver too. */
    static final int LIFT=34;
    /** Flies starts ahead from where the wings open, a block up and almost still, and keeps the best. */
    private boolean start(Glide now){
        var g=new Glide(now.x,now.y+1.1,now.z,0,0.05,0,now.yaw,now.pitch);
        at=0;pushing=false;firedAt=-1000;
        int i=Math.min(way.size()-1,4),most=LIFT-1;
        float base=Rules.heading(way.x()[i]-now.x,way.z()[i]-now.z);
        float up=(float)-Math.toDegrees(Math.atan2(way.y()[i]-g.y,Math.max(1,Math.hypot(way.x()[i]-now.x,way.z()[i]-now.z))));
        // The usual starts first, then others at random.
        int best=PADS.length+1;boolean usual=tried++%40==0;
        for(int j=0;j<(usual?60:30) && !(j>0 && over());j++){
            g.yaw=base+(usual?TURNS[j%12]:dice.nextInt(360));
            g.pitch=usual?new float[]{Math.max(-70,Math.min(-15,up-10)),-35,-60,-20,-80}[j/12]:-85+dice.nextInt(95);
            for(int k=0;k<(usual?3:4);k++){
                int rate=usual?Foresight.QUICK:Foresight.NORMAL+dice.nextInt(3);
                var r=worst(k==3?new Move(way,5+dice.nextInt(20),0,0,rate,false):k==0?new Move(way,usual?14:5+dice.nextInt(30),0,0,rate,true):k==1?new Move(null,0,g.yaw,g.pitch,rate,true):new Move(null,SPINS[j%SPINS.length],Float.NaN,g.pitch,Foresight.SNAP,true),g,0,0);
                int t=r.tier();
                if(t<best || t==best && t==PADS.length && r.ticks()>most){best=t;most=Math.max(most,r.ticks());liftYaw=g.yaw;liftPitch=g.pitch;}
                if(best<=1)return true;
            }
        }
        // Less room will do when nothing better turns up for a while.
        return tried>80 && best<PADS.length || tried>160 && most>=45;
    }
    /** A place nearby to take off from when there is no room here: {x, y, z}. */
    int[] better;
    private int[] better(Glide now){
        for(int i=0;i<12;i++){
            int x=(int)Math.floor(now.x)+dice.nextInt(81)-40,z=(int)Math.floor(now.z)+dice.nextInt(81)-40;
            int y=eye.ground(x,(int)now.y+dice.nextInt(29)-14,z,20);
            if(y>0 && eye.calm(x,y,z) && eye.open(x-1,y,z-1,x+1,y+4,z+1))return starts(x+.5,y,z+.5,now.yaw)?new int[]{x,y,z}:null;
        }
        return null;
    }
    /** Can't leave this place: close to the target, or on the way down anyway, that is a landing after all. */
    private void stay(String why,Glide now){
        if(flown && land && (anywhere || Math.hypot(now.x-toX,now.z-toZ)<=64)){phase=Phase.DONE;return;}
        phase=Phase.FAILED;trouble=why;
    }
    private boolean flown;
    private Step liftOff(Glide now,boolean ground,boolean gliding,float yr,float pr,int rockets,boolean ready){
        if(gliding){phase=Phase.FLY;lift=0;before=null;tried=0;better=null;clock--;return tick(now,false,true,yr,pr,rockets,ready);}
        if(rockets<=0){stay("Out of rockets",now);return new Step(0,0,false,false);}
        if(ground){
            // A rocket set off before the touchdown still hangs on, and would push as soon as the wings open.
            if(clock-shotAt<=late+life+spare || pushFrom>=0 && clock-pushFrom<=life+spare)return new Step(0,0,false,false);
            if(way==null || way.size()<2 || way.end()==CavePath.End.NOWHERE){
                // Counted in answers, not in time: a busy computer may take a while for the first one.
                if(nowhere>=20 || ++lift>1200)stay("No way out of here",now);
                return new Step(0,0,false,false);
            }
            // A start stays good for a moment: turn to it, then jump. Otherwise look at some more starts each tick.
            if(clock-lifted>12){
                if(!start(now)){
                    if(++lift>300)stay("No room to take off here"+(better==null?"":" • try X "+better[0]+" Z "+better[2]),now);
                    else if(lift>60 && better==null)better=better(now);
                    return new Step(0,0,false,false);
                }
                lifted=clock;
            }
            float a=Foresight.wrap(liftYaw-now.yaw),b=liftPitch-now.pitch;
            boolean aimed=Math.abs(a)<2 && Math.abs(b)<2;
            if(++lift>400)stay("Takeoff failed",now);
            return new Step(Foresight.steer(a,yr,Foresight.SNAP,true),Foresight.steer(b,pr,Foresight.SNAP,false),false,aimed && lift%2==0);
        }
        // In the air: let go and press again to open the wings.
        lift++;
        return new Step(Foresight.wrap(liftYaw-now.yaw),liftPitch-now.pitch,false,lift%3==0);
    }
}
