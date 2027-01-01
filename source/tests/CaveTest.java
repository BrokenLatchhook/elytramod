package cruise;

import java.nio.file.*;import java.util.*;import java.util.concurrent.*;

/** Flies Nether mode through natural Nether terrain saved from the game, with the game's flight model. */
class CaveTest {
    static final int MAX=20*60*6;
    enum Result {LANDED,CRASHED,LAVA,FAILED,TIMEOUT}
    record Outcome(Result result,int ticks,double way,double off,int rockets,int bumps,int tight,String note,long worst,int most,long spent,long runs,double straight){}

    /** Plans on the spot but answers some ticks later, as the thread in the game does. */
    static final class Late implements CaveFlight.Planner {
        final CavePath path=new CavePath();final CaveMap.Eye eye;final Random rng;CavePath.Way way;int left=-1;
        Late(CaveMap map,Random rng){eye=map.new Eye();this.rng=rng;}
        long took;
        public void ask(CavePath.Task t){long n=System.nanoTime();way=path.find(eye,t);took+=System.nanoTime()-n;left=1+rng.nextInt(6)+path.settled/12000;}
        public boolean busy(){return left>=0;}
        public CavePath.Way poll(){if(left<0 || left-->0)return null;left=-1;var w=way;way=null;return w;}
    }
    static final class Truth implements Ground {
        final CaveMap.Eye eye,soul;Truth(NetherWorld w){eye=w.map.new Eye();soul=w.soul.new Eye();}
        boolean sand(int x,int y,int z){return soul.known(x,z) && soul.shut(x,y,z);}
        public boolean free(double x,double y,double z,double h){
            if(eye.free(x,y,z,Glide.HALF,h))return true;
            // Soul sand ends an eighth of a block lower.
            for(int a=(int)Math.floor(x-.3);a<=(int)Math.floor(x+.3-1e-9);a++)for(int c=(int)Math.floor(z-.3);c<=(int)Math.floor(z+.3-1e-9);c++)
                for(int b=(int)Math.floor(y+1e-3);b<=(int)Math.floor(y+h-1e-9);b++)if(eye.shut(a,b,c) && !(sand(a,b,c) && y>=b+0.875-1e-3))return false;
            return true;
        }
        /** The height to stand at where the full block would end. */
        double down(double x,double y,double z){return sand((int)Math.floor(x),(int)Math.round(y)-1,(int)Math.floor(z)) && free(x,y-.125,z,.6)?y-.125:y;}
        public int top(int x,int z){return 0;}public boolean safe(int x,int z,int y){return false;}
        public boolean pool(int x,int z,int y){return false;}
        public boolean soft(int x,int z,int y){return eye.floor(x,y-1,z);}
        public boolean wet(double x,double y,double z){return false;}
    }
    /**
     * What goes wrong: 1 rockets push 6 to 10 ticks after the click, 2 after 10 to 16, 3 not at all after the fourth,
     * 4 one in ten after 40 to 100; 5 the server moves the player back now and then; 6 knocks as from ghasts;
     * 7 a chunk every 5 ticks, 8 every 12; 9 only 4 rockets; 10 land and start again;
     * 11 a slow server, where rockets burn twice as long; 12 a route of five points, none of which may be skipped;
     * 13 starts right beside a wall.
     */
    static final int TROUBLE=Integer.getInteger("trouble",0);
    static final java.util.concurrent.atomic.AtomicIntegerArray TIMES=new java.util.concurrent.atomic.AtomicIntegerArray(200);
    static final ThreadLocal<double[]> AT=ThreadLocal.withInitial(()->new double[5]);
    /** Harmless ground right beside a wall at least two high, with open cave on its other side. */
    static boolean beside(CaveMap.Eye e,int x,int y,int z){
        if(!e.floor(x,y-1,z) || !e.open(x,y,z,x,y+4,z))return false;
        int[] wall=null;int walls=0;
        for(int[] d:new int[][]{{1,0},{-1,0},{0,1},{0,-1}})if(e.shut(x+d[0],y,z+d[1]) && e.shut(x+d[0],y+1,z+d[1])){wall=d;walls++;}
        if(walls!=1)return false;
        int a=x-wall[0]*3,c=z-wall[1]*3,i=Math.abs(wall[1]),k=Math.abs(wall[0]);
        return e.open(Math.min(a-1,x-i),y,Math.min(c-1,z-k),Math.max(a+1,x+i),y+4,Math.max(c+1,z+k));
    }
    private static Outcome end(Result r,int t,CaveFlight f,String note,Glide g,double tx,double tz,double way,int used,double scraped,int tight,long worst,int most,long spent,long runs){
        var p=AT.get();
        return new Outcome(r,t,way,Math.hypot(g.x-tx,g.z-tz),used,(int)Math.round(scraped),tight,note,worst,most,spent,runs,Math.hypot(p[0]-tx,p[2]-tz));
    }
    static Outcome fly(NetherWorld w,long seed,boolean trace){
        var rng=new Random(seed);
        var truth=new Truth(w);var pain=w.pain.new Eye();
        int x,y,z;double tx,tz;
        do{
            x=w.min()+48+rng.nextInt(w.max()-w.min()-96);z=w.min()+48+rng.nextInt(w.max()-w.min()-96);y=32+rng.nextInt(80);
            double a=rng.nextDouble()*Math.PI*2,d=300+rng.nextInt(500);
            tx=x+Math.cos(a)*d;tz=z+Math.sin(a)*d;
        }while((TROUBLE==13?!beside(truth.eye,x,y,z):!truth.eye.calm(x,y,z) || !truth.eye.open(x-1,y,z-1,x+1,y+4,z+1)) || tx<w.min()+72 || tz<w.min()+72 || tx>w.max()-72 || tz>w.max()-72);
        final double[] START=AT.get();START[0]=x;START[1]=y;START[2]=z;START[3]=tx;START[4]=tz;
        // What the player has seen: chunks near them, a few more each tick.
        int view=TROUBLE==7 || TROUBLE==8?5:5+rng.nextInt(6),each=TROUBLE==7?5:TROUBLE==8?12:1;
        var map=new CaveMap();
        var planner=new Late(map,rng);var f=new CaveFlight(map,planner,tx,tz);f.mostRuns=Integer.getInteger("runs",500);
        int duration=1+rng.nextInt(3);f.life=Glide.rocketTicks(duration);
        var g=new Glide(x+.5,truth.down(x+.5,y,z+.5),z+.5,0,0,0,rng.nextInt(360),0);
        boolean ground=true,gliding=false;int have=TROUBLE==9?4:64,used=0,bumps=0,tight=0;double way=0;float yr=0,pr=0;long worst=0,spent=0,runs=0;int most=0;
        boolean relaunched=false;f.again=TROUBLE==10;
        double health=20,scraped=0;int hurtUntil=0;
        // A route, as Cruise.caveTick flies it.
        double[][] legs=new double[5][2];int leg=0,passed=-1000;
        if(TROUBLE==12){
            double lx=x,lz=z;
            for(var l:legs){double a=rng.nextDouble()*Math.PI*2,d=150+rng.nextInt(150);l[0]=lx=Math.max(w.min()+72,Math.min(w.max()-72,lx+Math.cos(a)*d));l[1]=lz=Math.max(w.min()+72,Math.min(w.max()-72,lz+Math.sin(a)*d));}
            f.retarget(legs[0][0],legs[0][1],false);tx=legs[4][0];tz=legs[4][1];
        }
        var trail=new Glide[8];int pushAt=-1,pushEnd=-1;boolean held=false;
        for(int t=0;t<MAX;t++){
            int cx=(int)Math.floor(g.x)>>4,cz=(int)Math.floor(g.z)>>4,new_=0;
            if(t==0 || t%each==0)for(int r=0;r<=view && new_<(t==0?81:each>1?1:3);r++)for(int a=-r;a<=r && new_<(t==0?81:each>1?1:3);a++)for(int b=-r;b<=r;b++)
                if(Math.max(Math.abs(a),Math.abs(b))==r && !map.known(cx+a,cz+b)){var p=w.piece(cx+a,cz+b);if(p!=null){map.put(cx+a,cz+b,p);if(++new_>=(t==0?81:each>1?1:3))break;}}
            long n0=System.nanoTime();
            var s=f.tick(g.copy(),ground,gliding,yr,pr,have,have>0);
            {long d=System.nanoTime()-n0-planner.took;planner.took=0;int ms=(int)Math.min(199,d/1000000);if(f.phase!=CaveFlight.Phase.LIFT)TIMES.incrementAndGet(ms);if(t>200)worst=Math.max(worst,d);spent+=d;runs+=f.runs;most=Math.max(most,f.runs);}
            if(trace && (t%10==0 || f.tier>1))System.out.printf("target %.0f %.0f duds %d any %b refused %d cost %.0f | ",tx,tz,f.duds,f.anywhere,f.refused.size(),f.way==null?0:f.way.cost());if(trace && (t%10==0 || f.tier>1))System.out.printf("t%d %s %.1f %.1f %.1f v %.2f/%.2f yaw %.0f pitch %.0f tier %d runs %d way %s at %d/%d push %b fire %b move %s%n",t,f.phase,g.x,g.y,g.z,g.speed(),g.vy,g.yaw,g.pitch,f.tier,f.runs,f.way==null?"-":f.way.end(),f.at,f.way==null?0:f.way.size(),f.pushing,s.fire(),f.told());
            if(TROUBLE==12 && f.passed && leg<4){
                double off=Math.hypot(g.x-legs[leg][0],g.z-legs[leg][1]);
                if(t-passed<20 && off>60)return end(Result.FAILED,t,f,"skipped a route point",g,tx,tz,way,used,scraped,tight,worst,most,spent,runs);
                passed=t;leg++;f.retarget(legs[leg][0],legs[leg][1],leg==4);
            }
            if(f.phase==CaveFlight.Phase.DONE && TROUBLE==10 && !relaunched){
                // On again to a new target from exactly there.
                relaunched=true;double a=rng.nextDouble()*Math.PI*2;
                tx=Math.max(w.min()+72,Math.min(w.max()-72,g.x+Math.cos(a)*300));tz=Math.max(w.min()+72,Math.min(w.max()-72,g.z+Math.sin(a)*300));
                planner=new Late(map,rng);f=new CaveFlight(map,planner,tx,tz);f.mostRuns=500;f.life=Glide.rocketTicks(duration);
                yr=pr=0;continue;
            }
            if(f.phase==CaveFlight.Phase.DONE)return new Outcome(Result.LANDED,t,way,Math.hypot(g.x-tx,g.z-tz),used,(int)Math.round(scraped),tight,f.trouble,worst,most,spent,runs,Math.hypot(START[0]-tx,START[2]-tz));
            if(f.phase==CaveFlight.Phase.FAILED)return new Outcome(Result.FAILED,t,way,Math.hypot(g.x-tx,g.z-tz),used,bumps,tight,f.trouble+" (rockets "+duration+", rests "+f.rests+")",worst,most,spent,runs,Math.hypot(START[0]-tx,START[2]-tz));
            if(f.phase==CaveFlight.Phase.FLY && f.tier>=2)tight++;
            yr=s.yawRate();pr=s.pitchRate();float oldYaw=g.yaw,oldPitch=g.pitch;
            health=Math.min(20,health+0.0125);
            if(s.fire() && have>0){have--;used++;if(gliding && !(TROUBLE==3 && used>4)){pushAt=t+(TROUBLE==1?6+rng.nextInt(5):TROUBLE==2?10+rng.nextInt(7):TROUBLE==4 && rng.nextInt(10)==0?40+rng.nextInt(61):1+rng.nextInt(4));pushEnd=pushAt+(TROUBLE==11?2:1)*(f.life+1+rng.nextInt(6)+rng.nextInt(7));}}
            boolean press=s.jump() && !held;held=s.jump();
            if(ground){
                g.turn(yr,pr);
                if(press){g.vy=0.42;ground=false;}else{g.vx*=0.546;g.vz*=0.546;continue;}
            }else if(!gliding){g.turn(yr,pr);if(press)gliding=true;}
            else g.turn(yr,pr);
            if(TROUBLE==5){trail[t%8]=g.copy();if(gliding && t%170==169 && trail[(t+3)%8]!=null){var b=trail[(t+3)%8];g.x=b.x;g.y=b.y;g.z=b.z;g.vx=g.vy=g.vz=0;f.corrected();}}
            if(TROUBLE==6 && gliding && t%100==99){double a=rng.nextDouble()*Math.PI*2;g.vx+=Math.cos(a)*0.9;g.vz+=Math.sin(a)*0.9;g.vy+=0.4;}
            double px=g.x,py=g.y,pz=g.z;
            if(gliding){
                // The server's own step, with the look it knows of: a wall it hits costs health.
                g.settle();
                var ghost=g.copy();ghost.yaw=oldYaw;ghost.pitch=oldPitch;ghost.accelerate();ghost.drift();
                if(!truth.eye.moves(px,py,pz,ghost.x,ghost.y,ghost.z,0)){
                    double lost=0;
                    if(!truth.eye.moves(px,py,pz,ghost.x,py,pz,0))lost=Math.max(lost,Math.abs(ghost.vx));
                    if(!truth.eye.moves(px,py,pz,px,py,ghost.z,0))lost=Math.max(lost,Math.abs(ghost.vz));
                    double hurt=lost*10-3;
                    if(hurt>0 && t>=hurtUntil){scraped+=hurt;hurtUntil=t+10;if((health-=hurt)<=0)return new Outcome(Result.CRASHED,t,way,Math.hypot(g.x-tx,g.z-tz),used,bumps,tight,"killed by scraping walls",worst,most,spent,runs,Math.hypot(START[0]-tx,START[2]-tz));}
                }
                g.accelerate();g.drift();
                if(t>=pushAt && t<pushEnd){g.delay=0;g.boost=1;g.rocket();}
                way+=Math.sqrt((g.x-px)*(g.x-px)+(g.y-py)*(g.y-py)+(g.z-pz)*(g.z-pz));
                // Entity.move: up or down first, then the longer side, then the other, each up to what is in the way.
                double wx=g.x,wy=g.y,wz=g.z;boolean zFirst=Math.abs(wx-px)<Math.abs(wz-pz);boolean below=false,burnt=false;double lost=0;
                g.x=px;g.y=py;g.z=pz;
                for(int k=0;k<3;k++){
                    int axis=k==0?1:(k==1)==zFirst?2:0;
                    double from=axis==0?px:axis==1?py:pz,to=axis==0?wx:axis==1?wy:wz;
                    int n=Math.max(1,(int)Math.ceil(Math.abs(to-from)/0.05));
                    for(int i=1;i<=n;i++){
                        double v=from+(to-from)*i/n,a=axis==0?v:g.x,b=axis==1?v:g.y,c=axis==2?v:g.z;
                        if(truth.free(a,b,c,Glide.HEIGHT)){g.x=a;g.y=b;g.z=c;continue;}
                        burnt|=pain.known((int)Math.floor(a),(int)Math.floor(c)) && !pain.open((int)Math.floor(a-0.299),(int)Math.floor(b+1e-3),(int)Math.floor(c-0.299),(int)Math.floor(a+0.299),(int)Math.floor(b+0.599),(int)Math.floor(c+0.299));
                        if(axis==1){below=g.vy<0;}else lost=Math.max(lost,Math.abs(axis==0?g.vx:g.vz));
                        if(axis==0)g.vx=0;else if(axis==2)g.vz=0;
                        break;
                    }
                }
                if(burnt)return end(Result.LAVA,t,f,String.format("%s at %.1f %.1f %.1f tier %d",f.phase,g.x,g.y,g.z,f.tier),g,tx,tz,way,used,scraped,tight,worst,most,spent,runs);
                double hurt=Math.max(0,lost*10-3)+(below && g.fall>3?Math.ceil(g.fall-3):0);
                if(lost>0 || below)bumps++;
                if(hurt>0){scraped+=hurt;health-=hurt;if(health<=0)return end(Result.CRASHED,t,f,String.format("%s at %.1f %.1f %.1f tier %d",f.phase,g.x,g.y,g.z,f.tier),g,tx,tz,way,used,scraped,tight,worst,most,spent,runs);}
                if(below){g.y=truth.down(g.x,Math.round(g.y),g.z);ground=true;gliding=false;g.vy=0;g.fall=1;}
                else if(Math.abs(g.y-wy)>1e-9)g.vy=0;
            }else{
                // A jump.
                g.y+=g.vy;g.vy=(g.vy-0.08)*0.98;
                if(!truth.free(g.x,g.y,g.z,1.8)){if(g.vy>0){g.y=py;g.vy=0;}else{g.y=truth.down(g.x,Math.floor(g.y)+1,g.z);ground=true;g.vy=0;}}
            }
        }
        return new Outcome(Result.TIMEOUT,MAX,way,Math.hypot(g.x-tx,g.z-tz),used,bumps,tight,f.phase+" "+f.trouble,worst,most,spent,runs,Math.hypot(START[0]-tx,START[2]-tz));
    }
    public static void main(String[] a)throws Exception{
        if(a[0].equals("starts")){
            // Start and target of each flight, for flying the same ones in the game.
            var w=new NetherWorld(Path.of(a[1]));
            for(int i=0;i<Integer.parseInt(a[2]);i++){var o=fly(w,w.seed*31+i,false);var p=AT.get();System.out.printf(Locale.ROOT,"%.0f %.0f %.0f %.0f %.0f %s %d%n",p[0],p[1],p[2],p[3],p[4],o.result,o.ticks);}
            return;
        }
        if(a[0].equals("spot")){
            var w=new NetherWorld(Path.of(a[1]));var e=w.map.new Eye();
            for(int i=2;i<a.length;i++){
                var o=fly(w,Long.parseLong(a[i]),false);System.out.println(a[i]+" "+o);
                var START=AT.get();int x=(int)Math.floor(START[0]),y=(int)START[1],z=(int)Math.floor(START[2]);
                for(int v=y+9;v>=y-1;v--){var b=new StringBuilder(String.format("y%+d ",v-y));for(int c=-3;c<=3;c+=3){for(int d=-9;d<=9;d++)b.append(e.shut(x+d,v,z+c)?'#':d==0&&c==0?'o':'.');b.append("  ");}for(int d=-9;d<=9;d++)b.append(e.shut(x,v,z+d)?'#':d==0?'o':'.');System.out.println(b);}
            }
            return;
        }
        if(a[0].equals("trace")){fly(new NetherWorld(Path.of(a[1])),Long.parseLong(a[2]),true);return;}
        int flights=Integer.parseInt(a[0]);
        var pool=Executors.newFixedThreadPool(Integer.getInteger("threads",4));
        int bad=0,total=0;var sum=new EnumMap<Result,Integer>(Result.class);
        for(int k=1;k<a.length;k++){
            var w=new NetherWorld(Path.of(a[k]));
            var list=new ArrayList<Future<Outcome>>();
            int first=Integer.getInteger("first",0);for(int i=0;i<flights;i++){long s=w.seed*31+first+i;list.add(pool.submit(()->fly(w,s,false)));}
            var count=new EnumMap<Result,Integer>(Result.class);double way=0,off=0;int rockets=0,bumps=0,tight=0,ticks=0,most=0;long worst=0,spent=0,runs=0;
            for(int i=0;i<flights;i++){
                var o=list.get(i).get();count.merge(o.result,1,Integer::sum);sum.merge(o.result,1,Integer::sum);total++;
                way+=o.way;off+=o.off;rockets+=o.rockets;bumps+=o.bumps;tight+=o.tight;ticks+=o.ticks;worst=Math.max(worst,o.worst);most=Math.max(most,o.most);spent+=o.spent;runs+=o.runs;
                if(Boolean.getBoolean("all"))System.out.printf("   flight %d %s: %d ticks, %.0f blocks for %.0f, %.0f off, %d rockets%n",i,o.result,o.ticks,o.way,o.straight,o.off,o.rockets);
                if(o.result!=Result.LANDED){bad++;System.out.printf("   %s flight %d (seed %d): %s after %d ticks, %.0f blocks, %s%n",w.name,i,w.seed*31+first+i,o.result,o.ticks,o.way,o.note);}
            }
            System.out.printf("%s seed %d: %s, %.0f blocks, %.0f off, %.1f blocks/s, %.0f per rocket, %d damage, %d tight ticks; tick %.2f ms (slowest %.0f), %.0f forecasts (most %d)%n",
                w.name,w.seed,count,way/flights,off/flights,way/ticks*20,way/Math.max(1,rockets),bumps,tight,spent/1e6/ticks,worst/1e6,(double)runs/ticks,most);
        }
        pool.shutdown();
        long n=0,all=0;var line=new StringBuilder("ticks in the air");for(int i=0;i<200;i++)all+=TIMES.get(i);
        for(int i=0;i<200;i++){n+=TIMES.get(i);for(double q:new double[]{0.5,0.99,0.999,0.9999,1})if(n>=all*q && n-TIMES.get(i)<all*q)line.append(String.format(" • %.2f%% within %d ms",q*100,i+1));}
        System.out.println(line);
        System.out.println("TOTAL "+total+" flights: "+sum);
        if(bad>0)System.exit(1);
    }
}
