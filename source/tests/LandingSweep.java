package cruise;

import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/**
 * Flies a simulated landing to every block within a radius of the saved world, using the mod's own
 * pad search (Pads), approach (Descent, Rules.Approach), forecast (Foresight) and retreat logic, with
 * Minecraft 1.21.4 elytra physics (Glide) against the terrain from WorldColumns.
 *
 * Each landing starts where the mod starts one: 32 blocks short of the block at cruise Y 320, flying
 * straight at it from the nearest of north, south, east or west as seen from spawn. If the logic
 * retreats, the retreat is flown too, then the next approach comes back from that side with the failed
 * pad excluded, up to the mod's limit of four failed landings.
 *
 * Terrain is 2.5D: each column is solid up to its highest collision shape, so passing under an
 * overhang is never possible here. That is stricter than the game.
 *
 * Flights run in pad-relative coordinates, so landings that start from the same relative state make
 * bit-identical calls to the flare search; those are answered from an exact memo.
 *
 * Usage: LandingSweep <columns.bin> <new|old> <stride> [radius] [out-prefix]
 */
final class LandingSweep {
    static final int SPAWN_X=-753,SPAWN_Z=-238;
    static final int SAFE=1,WATER2=2,HARM2=4,HARMTOP=8,FLUID=16,LOADED=32,LAVA=64;
    static int X0,Z0,W,H;
    static short[] floor,surf,coll;
    static byte[] flags;

    static int idx(int x,int z){x-=X0;z-=Z0;return x<0||z<0||x>=W||z>=H?-1:z*W+x;}
    static boolean loaded(int c){return c>=0 && (flags[c]&LOADED)!=0;}
    static double collTop(int x,int z){int c=idx(x,z);return loaded(c)?coll[c]/16.0:1e9;}
    static int surface(int x,int z){int c=idx(x,z);return loaded(c)?surf[c]:Integer.MAX_VALUE;}

    /** The saved world as the mod's landing logic sees it, in world coordinates. */
    static final Frame WORLD=new Frame(0,0,0);

    /** The world shifted so a chosen pad is block (0, 0) with its standing height at y 0. */
    static final class Frame implements Ground {
        final int dx,dy,dz;
        /** Set when a check reached a column with no saved terrain. */
        boolean unknown;
        Frame(int dx,int dy,int dz){this.dx=dx;this.dy=dy;this.dz=dz;}
        double coll(int a,int b){
            double t=collTop(a+dx,b+dz);
            if(t>9e8){unknown=true;return t;}
            return t-dy;
        }
        public boolean free(double x,double y,double z,double h){
            double base=y+0.001;
            for(int a=(int)Math.floor(x-.32);a<=(int)Math.floor(x+.32);a++)
                for(int b=(int)Math.floor(z-.32);b<=(int)Math.floor(z+.32);b++)
                    if(coll(a,b)>base)return false;
            return true;
        }
        public int top(int a,int b){
            int c=idx(a+dx,b+dz);
            if(!loaded(c)){unknown=true;return Integer.MAX_VALUE;}
            return floor[c]-dy;
        }
        public boolean safe(int a,int b,int y){
            if(y==Integer.MAX_VALUE)return false;
            int c=idx(a+dx,b+dz),wy=y+dy;
            return wy>=-63 && loaded(c) && floor[c]==wy && (flags[c]&SAFE)!=0;
        }
        public boolean pool(int a,int b,int y){
            if(y==Integer.MAX_VALUE)return false;
            int wy=y+dy;
            if(wy< -61 || wy>320 || top(a,b)!=y)return false;
            for(int i=-1;i<=1;i++)for(int j=-1;j<=1;j++){
                int c=idx(a+i+dx,b+j+dz);
                if(!loaded(c) || floor[c]!=wy || (flags[c]&(WATER2|HARM2))!=(WATER2|HARM2))return false;
            }
            return free(a+.5,y,b+.5,2);
        }
        public boolean soft(int a,int b,int y){
            int c=idx(a+dx,b+dz);
            return loaded(c) && (flags[c]&HARMTOP)!=0 && (flags[c]&LAVA)==0;
        }
        public boolean wet(double x,double y,double z){
            for(int a=(int)Math.floor(x-.3);a<=(int)Math.floor(x+.3-1e-9);a++)
                for(int b=(int)Math.floor(z-.3);b<=(int)Math.floor(z+.3-1e-9);b++){
                    int c=idx(a+dx,b+dz);
                    if(loaded(c) && (flags[c]&FLUID)!=0 && y<floor[c]-dy-0.12)return true;
                }
            return false;
        }
        /** Highest collision under the 0.6-wide player box. */
        double under(double x,double z){
            double m=-1e9;
            for(int a=(int)Math.floor(x-.3);a<=(int)Math.floor(x+.3-1e-9);a++)
                for(int b=(int)Math.floor(z-.3);b<=(int)Math.floor(z+.3-1e-9);b++)
                    m=Math.max(m,coll(a,b));
            return m;
        }
    }

    // ---- The simulated player: Entity.move against the column tops ----
    static final int NONE=0,TOUCH=1,WALL=2,WET=3,BURN=4,EDGE=5;
    /** One game tick of gliding: acceleration, the move (Y first, then the longer horizontal axis), the rocket. */
    static int step(Frame f,Glide g){
        double before=g.speed();
        g.accelerate();
        int event=NONE;
        double dy=g.vy;
        if(dy<0){
            double top=f.under(g.x,g.z);
            if(g.y+dy<=top){
                if(top>9e8)return EDGE;
                g.fall+=Math.max(0,g.y-top);g.y=top;g.vy=0;event=TOUCH;
            }else{g.fall-=dy;g.y+=dy;}
        }else g.y+=dy;
        boolean zFirst=Math.abs(g.vx)<Math.abs(g.vz),hit=false;
        for(int k=0;k<2;k++){
            boolean zAxis=(k==0)==zFirst;
            double d=zAxis?g.vz:g.vx;
            if(d==0)continue;
            double reach=f.under(zAxis?g.x:g.x+d,zAxis?g.z+d:g.z);
            if(reach>g.y+1e-7){
                if(reach>9e8)return EDGE;
                double lo=0,hi=1;
                for(int i=0;i<7;i++){double m=(lo+hi)/2;if(f.under(zAxis?g.x:g.x+d*m,zAxis?g.z+d*m:g.z)>g.y+1e-7)hi=m;else lo=m;}
                hit=true;
                if(zAxis){g.z+=d*lo;g.vz=0;}else{g.x+=d*lo;g.vx=0;}
            }else if(zAxis)g.z+=d;else g.x+=d;
        }
        if(hit && event==NONE && (before-g.speed())*10-3>0)event=WALL;
        g.rocket();
        for(int a=(int)Math.floor(g.x-.3);a<=(int)Math.floor(g.x+.3-1e-9);a++)
            for(int b=(int)Math.floor(g.z-.3);b<=(int)Math.floor(g.z+.3-1e-9);b++){
                int c=idx(a+f.dx,b+f.dz);
                if(!loaded(c))return EDGE;
                if((flags[c]&FLUID)!=0 && g.y<floor[c]-f.dy-0.12)return (flags[c]&LAVA)!=0?BURN:WET;
            }
        return event;
    }
    /** Fires a rocket as the client does: it pushes after the spawn delay for 20 to 31 ticks. */
    static void fire(Glide g,Random rng){
        int life=20+rng.nextInt(6)+rng.nextInt(7);
        if(g.boost>0 || g.delay>0)g.boost=Math.max(g.boost,life);
        else{g.delay=3;g.boost=life;}
    }
    static Foresight.Rockets rockets(Glide g,float fire){
        return new Foresight.Rockets(3,20,g.boost>0?g.boost+g.delay:0,fire);
    }

    enum Out {LANDED,LANDED_RETRY,LANDED_WATER,GROUND,WATER,HARD_LANDING,CRASH,RETREAT_TOUCHDOWN,RETREAT_CRASH,
              RETREAT_BLOCKED,GAVE_UP,NO_SITE,EDGE,TIMEOUT,NO_DATA}
    static final class Run {
        Out out;int attempts,held,retreats;
        /** The flight's checks reached terrain that was never generated. */
        boolean unknown;
        double lastX,lastZ;String why="";
    }

    static boolean verbose;
    static float away(Glide g,double destX,double destZ){
        if(Math.hypot(g.x-destX,g.z-destZ)>=0.5)return Rules.heading(g.x-destX,g.z-destZ);
        return g.yaw;
    }

    /** Lands at block (tx, tz) the way the mod would, arriving along (dirX, dirZ). */
    static Run fly(int tx,int tz,boolean foresight,Random rng,double dirX,double dirZ){
        var run=new Run();
        var rejected=new ArrayList<Rules.Exclusion>();
        int destX=tx,destZ=tz,failed=0,redirects=0;
        double y=320;
        if(Math.hypot(dirX,dirZ)<1e-9){dirX=0;dirZ=1;}
        while(true){
            var site=Pads.find(WORLD,destX,destZ,y,false,rejected);
            if(site==null){
                int top=surface(destX,destZ);
                if(y<510 && top!=Integer.MAX_VALUE && top>y-184){
                    y=Math.min(511,top+190);
                    site=Pads.find(WORLD,destX,destZ,y,false,rejected);
                }
            }
            if(site==null){
                int[] next=redirects<2?Pads.redirect(WORLD,destX,destZ,rejected):null;
                if(next!=null){destX=next[0];destZ=next[1];redirects++;continue;}
                run.out=failed==0?Out.NO_SITE:Out.GAVE_UP;return run;
            }
            run.attempts++;
            var f=new Frame(site.x(),site.y(),site.z());
            if(verbose)System.out.println("approach "+run.attempts+" to pad "+site+" from Y "+y+" along "+dirX+","+dirZ);
            double len=Math.hypot(dirX,dirZ),ux=dirX/len,uz=dirZ/len;
            int rdx=destX-f.dx,rdz=destZ-f.dz;
            var g=new Glide(rdx-32*ux,y-f.dy,rdz-32*uz,1.5*ux,0,1.5*uz,Rules.heading(ux,uz),0);
            var d=new Descent();
            d.foresight=foresight;
            d.padX=0;d.padZ=0;d.padY=0;d.splash=site.water();
            d.destX=rdx;d.destZ=rdz;
            var local=new ArrayList<Rules.Exclusion>();
            for(var e:rejected)local.add(new Rules.Exclusion(e.x()-f.dx,e.z()-f.dz,e.radius()));
            d.rejected=local;
            d.begin(g.y);
            boolean onGround=false,wet=false;
            float yr=0,pr=0;
            Descent.Step stepped=null;
            try{
            for(int t=0;t<3200;t++){
                d.yawRate=yr;d.pitchRate=pr;
                stepped=d.tick(f,g,onGround,true,wet,null,false,away(g,rdx,rdz),rockets(g,Foresight.FIRE));
                if(stepped!=Descent.Step.FLY)break;
                yr=d.yawRate;pr=d.pitchRate;
                if(verbose)System.out.printf("t%-4d %s alt %6.2f rel %6.2f %6.2f v %5.2f %5.2f %5.2f pitch %5.1f fall %.2f ahead %s@%d %.2f held %d repaired %d%n",
                    t,d.path.flare?"pull  ":"dive  ",g.y,g.x-.5,g.z-.5,g.vx,g.vy,g.vz,g.pitch,g.fall,d.ahead==null?"-":d.ahead.fate(),d.ahead==null?0:d.ahead.tick(),d.ahead==null?0:d.ahead.impact(),d.held,d.repaired);
                g.turn(yr,pr);
                int ev=step(f,g);
                run.lastX=g.x+f.dx;run.lastZ=g.z+f.dz;
                if(ev==TOUCH){
                    if(g.fall>3 || !f.soft((int)Math.floor(g.x),(int)Math.floor(g.z),(int)Math.floor(g.y+0.01))){
                        run.out=Out.HARD_LANDING;run.held+=d.held;return run;
                    }
                    onGround=true;
                }else if(ev==WALL || ev==BURN){run.out=Out.CRASH;run.held+=d.held;return run;}
                else if(ev==EDGE){run.out=Out.EDGE;return run;}
                else if(ev==WET){
                    if(d.splash)wet=true;
                    else{run.out=Out.WATER;run.held+=d.held;return run;}
                }
            }
            }finally{run.unknown|=f.unknown;}
            run.held+=d.held;
            if(stepped==Descent.Step.LANDED){run.out=failed==0?Out.LANDED:Out.LANDED_RETRY;return run;}
            if(stepped==Descent.Step.WATER){run.out=Out.LANDED_WATER;return run;}
            if(stepped==Descent.Step.GROUND){run.out=Out.GROUND;return run;}
            if(stepped!=Descent.Step.ESCAPE){run.out=Out.TIMEOUT;return run;}
            run.retreats++;
            run.why=d.reason+(d.path.flare?" in pull-out":" in dive")+(d.retreat==null?"":d.retreat.safe()?", clear retreat":", no clear retreat");
            double ox=g.x+f.dx,oz=g.z+f.dz;
            float awayYaw=away(g,rdx,rdz);
            Out bad=retreat(f,g,d.retreat,foresight,yr,pr,awayYaw,rng,run);
            run.unknown|=f.unknown;
            if(bad!=null){run.out=bad;return run;}
            failed++;
            rejected.add(new Rules.Exclusion(d.padX+f.dx+0.5,d.padZ+f.dz+0.5,d.exclusion()));
            if(failed>3){run.out=Out.GAVE_UP;return run;}
            // Fly clear 50 blocks, then come back toward the destination from that side.
            double ax=-Glide.sin(awayYaw*0.017453292F),az=Glide.cos(awayYaw*0.017453292F);
            dirX=destX-(ox+50*ax);dirZ=destZ-(oz+50*az);
            if(Math.hypot(dirX,dirZ)<1){dirX=-ax;dirZ=-az;}
            y=Math.max(336,g.y+f.dy);
        }
    }

    /** The climb out after an abort, until the mod would level off at its return height. */
    static Out retreat(Frame f,Glide g,Foresight.Maneuver plan,boolean foresight,float yr,float pr,float awayYaw,Random rng,Run run){
        double returnY=Math.max(336,Math.min(426,g.y+f.dy+48))-f.dy;
        int lastShot=-1000;
        for(int t=0;t<1200;t++){
            if(g.y>=returnY)return null;
            if(foresight){
                plan=Foresight.escape(f,g,yr,pr,awayYaw,rockets(g,Foresight.FIRE),plan,Double.NaN,Double.NaN);
                yr=Foresight.steer(Foresight.wrap(plan.yaw()-g.yaw),yr,plan.rate(),true);
                pr=Foresight.steer(plan.pitch()-g.pitch,pr,plan.rate(),false);
            }else{
                var ramp=Nav.climb(f,g.x,g.y,g.z,g.vx,g.vz,g.yaw);
                if(ramp==null)return Out.RETREAT_BLOCKED;
                boolean divert=ramp.x()!=0 || ramp.z()!=0;
                float heading=divert?Rules.heading(ramp.x(),ramp.z()):g.yaw;
                float desired=divert?(float)-Math.max(32,Math.toDegrees(Math.atan2(ramp.rise(),Math.hypot(ramp.x(),ramp.z())*1.5))):-88;
                yr=Rules.flightTurn(Foresight.wrap(heading-g.yaw),yr,divert?12:5);
                pr=Rules.flightTurn(desired-g.pitch,pr,9);
            }
            g.turn(yr,pr);
            if(g.pitch<=Foresight.FIRE && t-lastShot>=18){lastShot=t;fire(g,rng);}
            int ev=step(f,g);
            run.lastX=g.x+f.dx;run.lastZ=g.z+f.dz;
            if(ev==TOUCH)return Out.RETREAT_TOUCHDOWN;
            if(ev==WALL || ev==BURN || ev==WET)return Out.RETREAT_CRASH;
            if(ev==EDGE)return Out.EDGE;
        }
        return Out.TIMEOUT;
    }

    // ---- Exact memo of the flare search ----
    record Key(double x,double z,double h,double vx,double vz,double vy,double yaw,float rate,float pitch,float tilt,
               int step,int duration,int lead,int tail,int left){}
    record Val(float out,int duration,int lead,int tail,int left,double missX,double missZ,double miss,double impact,
               int first,int next,int change,int at,int ranked,float searchRate,int[] ints,double[] doubles){}
    static final ConcurrentHashMap<Key,Val> memo=new ConcurrentHashMap<>();
    static final int MEMO_LIMIT=4_000_000;
    static final LongAdder hits=new LongAdder(),misses=new LongAdder();
    /** The same search, looked up when an identical state was searched before. */
    static final class Memo extends Rules.Approach {
        Memo(){debug=false;}
        @Override float finalTurn(double x,double z,double h,double vx,double vz,double vy,double yaw,float rate,float pitch,float tilt){
            var k=new Key(x,z,h,vx,vz,vy,yaw,rate,pitch,tilt,step,duration,lead,tail,left);
            var v=memo.get(k);
            if(v!=null){
                hits.increment();
                duration=v.duration();lead=v.lead();tail=v.tail();left=v.left();
                missX=v.missX();missZ=v.missZ();predictedMiss=v.miss();impactSpeed=v.impact();
                planFirst=v.first();planNext=v.next();planChange=v.change();planStep=v.at();
                ranked=v.ranked();searchRate=v.searchRate();
                int n=RANKED;
                System.arraycopy(v.ints(),0,rankFirst,0,n);System.arraycopy(v.ints(),n,rankNext,0,n);
                System.arraycopy(v.ints(),2*n,rankChange,0,n);System.arraycopy(v.ints(),3*n,rankDuration,0,n);
                System.arraycopy(v.doubles(),0,rankScore,0,n);System.arraycopy(v.doubles(),n,rankMissX,0,n);
                System.arraycopy(v.doubles(),2*n,rankMissZ,0,n);System.arraycopy(v.doubles(),3*n,rankImpact,0,n);
                return v.out();
            }
            misses.increment();
            float out=super.finalTurn(x,z,h,vx,vz,vy,yaw,rate,pitch,tilt);
            if(memo.size()<MEMO_LIMIT){
                int n=RANKED;
                int[] ints=new int[4*n];double[] doubles=new double[4*n];
                System.arraycopy(rankFirst,0,ints,0,n);System.arraycopy(rankNext,0,ints,n,n);
                System.arraycopy(rankChange,0,ints,2*n,n);System.arraycopy(rankDuration,0,ints,3*n,n);
                System.arraycopy(rankScore,0,doubles,0,n);System.arraycopy(rankMissX,0,doubles,n,n);
                System.arraycopy(rankMissZ,0,doubles,2*n,n);System.arraycopy(rankImpact,0,doubles,3*n,n);
                memo.put(k,new Val(out,duration,lead,tail,left,missX,missZ,predictedMiss,impactSpeed,planFirst,planNext,planChange,planStep,ranked,searchRate,ints,doubles));
            }
            return out;
        }
    }

    static void load(Path file)throws IOException{
        try(var ch=FileChannel.open(file)){
            var head=ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN);
            ch.read(head);head.flip();
            if(head.getInt()!=0x315a5243)throw new IOException("Not a columns file");
            X0=head.getInt();Z0=head.getInt();W=head.getInt();H=head.getInt();
            int n=W*H;
            floor=new short[n];surf=new short[n];coll=new short[n];flags=new byte[n];
            for(short[] a:new short[][]{floor,surf,coll}){
                var b=ByteBuffer.allocate(n*2).order(ByteOrder.LITTLE_ENDIAN);
                while(b.hasRemaining() && ch.read(b)>0){}
                b.flip();b.asShortBuffer().get(a);
            }
            var b=ByteBuffer.wrap(flags);
            while(b.hasRemaining() && ch.read(b)>0){}
        }
    }

    public static void main(String[] args)throws Exception{
        load(Path.of(args[0]));
        if(args[1].equals("trace")){
            verbose=true;Descent.controllers=Memo::new;
            int tx=Integer.parseInt(args[2]),tz=Integer.parseInt(args[3]),dx=tx-SPAWN_X,dz=tz-SPAWN_Z;
            int ax=Math.abs(dx)>=Math.abs(dz)?Integer.signum(dx):0,az=ax==0?(dz>=0?1:-1):0;
            var rng=new Random(tx*31L+tz);
            var run=fly(tx,tz,args.length<5 || !args[4].equals("old"),rng,ax,az);
            System.out.println(run.out+" "+run.why);
            return;
        }
        boolean foresight=!args[1].equals("old");
        int stride=Integer.parseInt(args[2]);
        int radius=args.length>3?Integer.parseInt(args[3]):5000;
        String prefix=args.length>4?args[4]:"sweep-"+args[1];
        Descent.controllers=Memo::new;
        int cells=2*(radius/stride)+1;
        byte[] map=new byte[cells*cells];
        Arrays.fill(map,(byte)Out.NO_DATA.ordinal());
        var counts=new LongAdder[Out.values().length];
        for(int i=0;i<counts.length;i++)counts[i]=new LongAdder();
        var attempts=new LongAdder();var retreats=new LongAdder();var held=new LongAdder();var heldLanded=new LongAdder();
        var reasons=new ConcurrentHashMap<String,LongAdder>();
        var examples=new ConcurrentHashMap<Out,List<String>>();
        var row=new AtomicInteger();
        var tested=new AtomicLong();
        long start=System.nanoTime();
        int threads=Runtime.getRuntime().availableProcessors();
        var pool=Executors.newFixedThreadPool(threads);
        for(int k=0;k<threads;k++)pool.submit(()->{
            var rng=new Random(1);
            try{
                for(int r;(r=row.getAndIncrement())<cells;){
                    int dz=(r-cells/2)*stride;
                    for(int q=0;q<cells;q++){
                        int dx=(q-cells/2)*stride;
                        if((long)dx*dx+(long)dz*dz>(long)radius*radius)continue;
                        int tx=SPAWN_X+dx,tz=SPAWN_Z+dz;
                        Out out;
                        if(!loaded(idx(tx,tz)))out=Out.NO_DATA;
                        else{
                            rng.setSeed(tx*31L+tz);
                            // Arrive from the nearest compass direction as seen from spawn.
                            int ax=Math.abs(dx)>=Math.abs(dz)?Integer.signum(dx):0,az=ax==0?(dz>=0?1:-1):0;
                            var run=fly(tx,tz,foresight,rng,ax,az);
                            // A failure that depended on never-generated terrain says nothing about the logic.
                            if(run.unknown && run.out.ordinal()>=Out.GROUND.ordinal())run.out=Out.EDGE;
                            out=run.out;
                            attempts.add(run.attempts);retreats.add(run.retreats);
                            if(run.held>0){held.increment();if(out==Out.LANDED || out==Out.LANDED_RETRY)heldLanded.increment();}
                            if(run.retreats>0)reasons.computeIfAbsent(String.format("%-17s %s",out,run.why),x->new LongAdder()).increment();
                            var list=examples.computeIfAbsent(out,x->Collections.synchronizedList(new ArrayList<>()));
                            if(list.size()<12)list.add(tx+","+tz+" (ended near "+Math.round(run.lastX)+","+Math.round(run.lastZ)+")");
                            long n=tested.incrementAndGet();
                            if(n%500000==0)System.err.printf("%,d landings flown, %.0fs, memo %,d (hits %.1f%%)%n",n,(System.nanoTime()-start)/1e9,memo.size(),100.0*hits.sum()/Math.max(1,hits.sum()+misses.sum()));
                        }
                        counts[out.ordinal()].increment();
                        map[r*cells+q]=(byte)out.ordinal();
                    }
                }
            }catch(Throwable e){e.printStackTrace();System.exit(1);}
        });
        pool.shutdown();
        pool.awaitTermination(7,TimeUnit.DAYS);
        double secs=(System.nanoTime()-start)/1e9;
        var report=new StringBuilder();
        report.append(String.format("mode=%s stride=%d radius=%d center=%d,%d seconds=%.0f%n",args[1],stride,radius,SPAWN_X,SPAWN_Z,secs));
        long flown=tested.get();
        for(var o:Out.values())report.append(String.format("%-18s %,12d  %7.3f%%%n",o,counts[o.ordinal()].sum(),o==Out.NO_DATA?0:100.0*counts[o.ordinal()].sum()/Math.max(1,flown)));
        report.append(String.format("flare searches %,d, answered from the exact memo %,d%n",hits.sum()+misses.sum(),hits.sum()));
        report.append(String.format("flown %,d  approaches %,d  retreats %,d  landings that held through a trigger %,d (of which landed %,d)%n",flown,attempts.sum(),retreats.sum(),held.sum(),heldLanded.sum()));
        report.append("last retreat reason per landing:\n");
        reasons.entrySet().stream().sorted((a,b)->Long.compare(b.getValue().sum(),a.getValue().sum()))
            .forEach(e->report.append(String.format("  %-75s %,d%n",e.getKey(),e.getValue().sum())));
        report.append("examples (target, and where the flight ended):\n");
        for(var o:Out.values()){
            var list=examples.get(o);
            if(list!=null && o!=Out.LANDED)report.append("  "+o+": "+String.join("; ",list)+"\n");
        }
        System.out.print(report);
        Files.writeString(Path.of(prefix+".txt"),report);
        try(var out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(prefix+".map")))){
            out.writeInt(cells);out.writeInt(stride);out.writeInt(radius);out.write(map);
        }
    }
}
