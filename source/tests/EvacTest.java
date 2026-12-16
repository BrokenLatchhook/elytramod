package cruise;

import java.util.*;

/**
 * Flies the evacuation pilot (Evac) out of random crystal-PvP arenas with Minecraft 1.21.4 elytra physics
 * (Glide): obsidian pillars, floating lone blocks, end crystals on obsidian, respawn anchors, roofs and walls.
 * Starts on the ground (just after the jump that opens the elytra), gliding slowly or fast in any direction,
 * and flying straight at a wall. A run passes when it gets 150 blocks out and above everything without
 * touching a block; it also counts close passes by explosive hazards.
 *
 * Usage: EvacTest [runs] [seed]   (offline: java -ea -cp classes:tests cruise.EvacTest)
 */
final class EvacTest {
    static final int GROUND=64;
    /** Solid blocks keyed by packed position; everything at or below GROUND is solid too. */
    static final class Arena implements Ground, Evac.Room {
        final HashSet<Long> solid=new HashSet<>();
        final List<Evac.Hazard> hazards=new ArrayList<>();
        int highest=GROUND;
        static long key(int x,int y,int z){return ((long)(x+30000)<<40)|((long)(y+512)<<20)|(z+30000);}
        void put(int x,int y,int z){if(y>GROUND){solid.add(key(x,y,z));highest=Math.max(highest,y);}}
        boolean block(int x,int y,int z){return y<=GROUND || solid.contains(key(x,y,z));}
        public boolean free(double x,double y,double z,double half,double h){
            for(int a=(int)Math.floor(x-half);a<=(int)Math.floor(x+half-1e-9);a++)
                for(int b=(int)Math.floor(z-half);b<=(int)Math.floor(z+half-1e-9);b++)
                    for(int c=(int)Math.floor(y+0.001);c<=(int)Math.floor(y+h-1e-9);c++)
                        if(block(a,c,b))return false;
            return true;
        }
        public boolean free(double x,double y,double z,double h){return free(x,y,z,0.32,h);}
        public int top(int x,int z){
            for(int y=highest;y>GROUND;y--)if(solid.contains(key(x,y,z)))return y+1;
            return GROUND+1;
        }
        public boolean safe(int x,int z,int y){return top(x,z)==y;}
        public boolean pool(int x,int z,int y){return false;}
        public boolean soft(int x,int z,int y){return true;}
        public boolean wet(double x,double y,double z){return false;}
    }

    static Arena arena(Random rng){
        var w=new Arena();
        // Obsidian pillars, some topped with a crystal, around a 3x3 clear spot.
        int pillars=10+rng.nextInt(40);
        for(int i=0;i<pillars;i++){
            int x=rng.nextInt(49)-24,z=rng.nextInt(49)-24;
            if(Math.abs(x)<=1 && Math.abs(z)<=1)continue;
            int tall=1+rng.nextInt(rng.nextInt(4)==0?30:10);
            for(int y=1;y<=tall;y++)w.put(x,GROUND+y,z);
            if(rng.nextInt(3)==0)w.hazards.add(Evac.entity("end_crystal",x+0.5,GROUND+tall+1,z+0.5));
        }
        // Lone blocks hanging in the air: obsidian, and respawn anchors that can be detonated.
        int lone=40+rng.nextInt(260);
        for(int i=0;i<lone;i++){
            int x=rng.nextInt(81)-40,y=GROUND+3+rng.nextInt(55),z=rng.nextInt(81)-40;
            if(Math.abs(x)<=1 && Math.abs(z)<=1 && y<GROUND+4)continue;
            w.put(x,y,z);
            if(rng.nextInt(5)==0)w.hazards.add(Evac.anchor(x,y,z));
        }
        // Crystals floating on lone obsidian and on the ground.
        for(int i=rng.nextInt(12);i>0;i--)
            w.hazards.add(Evac.entity("end_crystal",rng.nextInt(41)-20+0.5,GROUND+1+rng.nextInt(20),rng.nextInt(41)-20+0.5));
        // Sometimes a roof close overhead or a wall beside the start.
        if(rng.nextInt(4)==0){
            int y=GROUND+4+rng.nextInt(4),r=1+rng.nextInt(3);
            for(int a=-r;a<=r;a++)for(int b=-r;b<=r;b++)w.put(a,y,b);
        }
        if(rng.nextInt(3)==0){
            int d=3+rng.nextInt(8);
            for(int a=-6;a<=6;a++)for(int y=1;y<=4+rng.nextInt(14);y++)w.put(a,GROUND+y,d);
        }
        return w;
    }

    enum Out {CLEAR,CRASH,TOUCHDOWN,TIMEOUT,UNAVOIDABLE}
    /** Does any held heading and pitch, snapped to at once, with or without rockets, stay clear for 3 seconds? */
    static boolean avoidable(Arena w,Glide g){
        for(int rocket=0;rocket<2;rocket++)
            for(int yaw=-180;yaw<180;yaw+=10)
                for(int pitch=-89;pitch<=89;pitch+=8){
                    var rk=new Foresight.Rockets(3,20,g.boost+g.delay,rocket==0?-100:100);
                    if(!Foresight.fly(w,g,g.yaw+yaw,pitch,Foresight.SNAP,0,0,rk,60,Double.NaN,Double.NaN).contact())return true;
                }
        return false;
    }
    record Result(Out out,int ticks,int nearHazard,int maxFlights,long nanos){}

    static boolean TRACE;
    static Result fly(Arena w,Glide g,float away,Random rng){
        var pilot=new Evac.Pilot();
        var worlds=Evac.tiers(w,w,w.hazards);
        float yr=0,pr=0;
        double target=GROUND+100,sx=g.x,sz=g.z;
        int near=0,most=0;long nanos=0;
        boolean[] brushed=new boolean[w.hazards.size()];
        for(int t=0;t<600;t++){
            if(Math.hypot(g.x-sx,g.z-sz)>=150 && g.y>w.highest+8)return new Result(Out.CLEAR,t,near,most,nanos);
            float want=Evac.pitch(g.y,target,t);
            var rk=new Foresight.Rockets(3,20,g.boost+g.delay,89);
            boolean need=g.y<target-8 || g.speed()<1.3;
            long t0=System.nanoTime();
            var s=pilot.step(worlds,g,yr,pr,away,want,rk,need);
            nanos+=System.nanoTime()-t0;
            most=Math.max(most,pilot.flights);
            yr=Foresight.steer(Foresight.wrap(s.yaw()-g.yaw),yr,s.rate(),true);
            pr=Foresight.steer(s.pitch()-g.pitch,pr,s.rate(),false);
            g.turn(yr,pr);
            if(s.fire())LandingSweep.fire(g,rng);
            double x0=g.x,y0=g.y,z0=g.z;
            g.accelerate();g.drift();g.rocket();
            var hit=Foresight.touch(w,g,x0,y0,z0,t,Double.NaN,Double.NaN,Double.NaN,false);
            if(TRACE)System.out.printf("t%d pos %.1f %.1f %.1f v %.2f %.2f %.2f yaw %.0f pitch %.0f -> plan %.0f/%.0f r%d tier %d safe %b fire %b boost %d%n",t,g.x,g.y,g.z,g.vx,g.vy,g.vz,g.yaw,g.pitch,s.yaw(),s.pitch(),s.rate(),s.tier(),s.safe(),s.fire(),g.boost);
            if(hit!=null)return new Result(hit.y()<y0?Out.TOUCHDOWN:Out.CRASH,t,near,most,nanos);
            for(int i=0;i<brushed.length;i++){
                var k=w.hazards.get(i);
                if(!brushed[i] && Math.sqrt(Math.pow(g.x-k.x(),2)+Math.pow(g.y+0.3-k.y(),2)+Math.pow(g.z-k.z(),2))<k.r()+1.5){brushed[i]=true;near++;}
            }
        }
        return new Result(Out.TIMEOUT,600,near,most,nanos);
    }

    public static void main(String[] args){
        int runs=args.length>0?Integer.parseInt(args[0]):600;
        long seed=args.length>1?Long.parseLong(args[1]):11;
        var rng=new Random(seed);
        String[] kinds={"takeoff","slow glide","fast glide","at a wall"};
        int[][] counts=new int[kinds.length][Out.values().length];
        int near=0,most=0;long ticks=0,nanos=0,steps=0;
        for(int run=0;run<runs;run++){
            var w=arena(rng);
            int kind=run%kinds.length;
            float yaw=rng.nextFloat()*360-180,away=rng.nextFloat()*360-180;
            Glide g;
            switch(kind){
                // The game aims away and up while still standing, then jumps and opens the elytra.
                case 0 -> g=new Glide(0.5,GROUND+2.2,0.5,0,0,0,away,-70);
                case 1 -> {
                    double sp=0.3+rng.nextDouble()*0.7;
                    g=new Glide(0.5,GROUND+3+rng.nextInt(30),0.5,-Math.sin(Math.toRadians(yaw))*sp,-0.2,Math.cos(Math.toRadians(yaw))*sp,yaw,rng.nextFloat()*40-20);
                }
                case 2 -> {
                    double sp=1.2+rng.nextDouble()*1.2;
                    g=new Glide(0.5,GROUND+4+rng.nextInt(40),0.5,-Math.sin(Math.toRadians(yaw))*sp,-0.3,Math.cos(Math.toRadians(yaw))*sp,yaw,rng.nextFloat()*30-10);
                }
                default -> {
                    // A solid 9-wide obsidian wall 5 to 12 blocks ahead, flying straight at it.
                    int d=5+rng.nextInt(8),h=GROUND+3+rng.nextInt(20);
                    for(int a=-4;a<=4;a++)for(int y=-4;y<=4;y++)w.put(a,h+y,d);
                    double sp=0.8+rng.nextDouble()*1.4;
                    g=new Glide(0.5,h,0.5,0,0,sp,0,0);
                    away=0;
                }
            }
            if(!w.free(g.x,g.y,g.z,0.6)){run--;continue;}
            TRACE=Integer.getInteger("trace",-1)==run;
            var r=fly(w,g.copy(),away,rng);
            if(r.out()!=Out.CLEAR && System.getProperty("list")!=null)System.out.println("fail run "+run+" "+kinds[kind]+" "+r.out());
            if(r.out()!=Out.CLEAR && !avoidable(w,g))r=new Result(Out.UNAVOIDABLE,r.ticks(),r.nearHazard(),r.maxFlights(),r.nanos());
            counts[kind][r.out().ordinal()]++;
            near+=r.nearHazard();most=Math.max(most,r.maxFlights());ticks+=r.ticks();nanos+=r.nanos();steps+=Math.max(1,r.ticks());
        }
        int clear=0;
        for(int k=0;k<kinds.length;k++){
            var line=new StringBuilder(String.format("%-11s",kinds[k]));
            for(var o:Out.values())line.append(String.format("  %s %d",o,counts[k][o.ordinal()]));
            System.out.println(line);
            clear+=counts[k][Out.CLEAR.ordinal()]+counts[k][Out.UNAVOIDABLE.ordinal()];
        }
        System.out.printf("clear or unavoidable %d/%d  hazard close passes %d  most flights in one tick %d  avg %.2f ms/tick  avg %.0f ticks%n",
            clear,runs,near,most,nanos/1e6/steps,ticks/(double)runs);
        // Over 99% must get out clean or be beyond any held maneuver; the live mode relaunches after the rest.
        if(args.length<3)assert clear>=runs*0.99 : "evacuation touched a block too often";
        checks();
    }
    static void checks(){
        assert Evac.targetY(70,false)==320 && Evac.targetY(390,false)==400 && Evac.targetY(40,true)==118;
        assert Evac.pitch(70,320,5)==-70 && Evac.pitch(70,320,60)==-48 && Evac.pitch(320,320,60)==0 && Evac.pitch(330,320,60)>0;
        assert !Evac.done(500,1e9,1e9,320,320,50,400) && Evac.done(500,1e9,1e9,320,320,200,400);
        assert !Evac.done(500,120,1e9,320,320,200,400) && !Evac.done(300,1e9,1e9,320,320,200,400);
        assert Evac.follow(0,90,10)==90 && Evac.follow(0,90,500)==15;
        var away=new Evac.Away();away.add(0,-10,0,0,1);
        assert Math.abs(away.yaw())<1e-3;
        var w=new Arena();
        var crystal=List.of(Evac.entity("end_crystal",10.5,70,0.5));
        var padded=new Evac.Padded(w,w,crystal,0,3.5);
        assert !padded.free(10.5,72,4.5,0.6) && padded.free(10.5,72,6.5,0.6) && w.free(10.5,72,0.5,0.6);
        System.out.println("Evacuation height, pitch, finish, heading and hazard margin checks passed");
    }
}
