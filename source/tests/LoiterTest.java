package cruise;

import java.util.*;
import static java.lang.Math.*;

/**
 * Flies holds with Minecraft 1.21.4 elytra physics (Glide) and the same steering, rocket and altitude rules
 * as Cruise.tick: entering from any direction and speed, or starting on top of the point after a takeoff.
 *
 * Usage: see main   (offline: java -ea -cp classes:tests cruise.LoiterTest open 320)
 */
final class LoiterTest {
    static int shots,climbs;
    static double minY,maxY,worst,average,slowest;
    static double eyeX,eyeZ;
    static String where;
    /** Lowest gap between the player and the terrain under them. */
    static double clearance;

    /** Returns degrees flown in the last four minutes; fills the statistics from the same span. */
    static double fly(int radius,int life,boolean turbo,int cruiseY,double px,double pz,double y,double vx,double vz,float yaw,long seed,Corridor.Surface world){
        var rng=new Random(seed);
        var g=new Glide(px,y,pz,vx,0,vz,yaw,-2);
        Loiter loiter=null;
        boolean low=cruiseY<320;
        var terrain=new LowRoute(cruiseY);
        float yr=0,pr=0,terrainYaw=Float.NaN;
        int cool=0,prepare=0,verify=0,settle=20*60,total=settle+20*240,boostWait=0;
        double height=cruiseY,returnY=cruiseY,sum=0,before=0;
        boolean climb=false,leveling=false,obstacle=false;
        // Starting at the point: the takeoff already climbed over everything that could be seen.
        if(low && Loiter.reached(hypot(px,pz),radius)){
            eyeX=px;eyeZ=pz;
            var start=new Loiter(0,0,radius,px,pz,vx,vz);start.survey(world);
            g.y=max(g.y,start.floor(cruiseY)+2);
        }
        shots=climbs=0;clearance=9999;
        for(int t=0;t<total;t++){
            if(t==settle){shots=climbs=0;minY=9999;maxY=-9999;worst=0;slowest=9;sum=0;before=loiter==null?0:loiter.turned;}
            eyeX=g.x;eyeZ=g.z;
            double d=hypot(g.x,g.z);
            if(loiter==null && Loiter.reached(d,radius)){loiter=new Loiter(0,0,radius,g.x,g.z,g.vx,g.vz);if(low)loiter.survey(world);}
            float want=loiter==null?Rules.heading(-g.x,-g.z):loiter.heading(g.x,g.z,g.vx,g.vz);
            boolean fire=false;
            boolean ring=false;
            if(!climb && low && loiter!=null){
                if(t%4==0)loiter.refresh(world);
                int need=loiter.floor(cruiseY);
                ring=loiter.covered(g.x,g.z);
                if(need>g.y+1 && need>height+3){
                    terrain.restart();height=returnY=terrain.updateHeight(need);terrainYaw=Float.NaN;
                    climb=obstacle=true;leveling=false;climbs++;boostWait=prepare=0;
                }else if(ring){height=need;terrainYaw=want;}
            }
            if(!climb && low && !ring && (t%3==0 || !Float.isFinite(terrainYaw))){
                terrainYaw=terrain.choose(world,g.x,g.y,g.z,g.speed(),g.yaw,want);
                boolean blocked=!Float.isFinite(terrainYaw);
                if(blocked || terrain.desiredY>cruiseY){
                    int need=terrain.clearance(world,g.x,g.z,g.yaw,want,g.speed());
                    if(need>g.y+1 && (blocked || need>height+3)){
                        terrain.restart();height=returnY=terrain.updateHeight(need);terrainYaw=Float.NaN;
                        climb=obstacle=true;leveling=false;climbs++;boostWait=prepare=0;
                    }else{height=terrain.updateHeight(need);if(blocked){terrain.restart();terrainYaw=want;}}
                }
            }
            if(!climb && (low?g.y<(ring?height:cruiseY)-8:g.y<320 || g.y<height-10)){climb=true;leveling=false;climbs++;boostWait=prepare=0;returnY=low?(ring?height:cruiseY):max(320,height);}
            if(climb){
                if(g.y>=returnY)leveling=true;
                // As Cruise.vertical flies it, with its search for a clear ramp (Nav).
                if(low && obstacle && g.y+max(0,g.vy)*5>=returnY)leveling=true;
                float desired=leveling?0:low && obstacle && returnY-g.y<20?-58:-88;
                Nav ramp=leveling?null:Nav.climb((a,b,c,h)->{
                    for(int i=(int)floor(a-.32);i<=(int)floor(a+.32);i++)for(int j=(int)floor(c-.32);j<=(int)floor(c+.32);j++)if(world.top(i,j)>b+.001)return false;
                    return true;
                },g.x,g.y,g.z,g.vx,g.vz,g.yaw);
                if(ramp==null && !leveling){where=String.format(Locale.ROOT,"tick %d y %.0f",t,g.y);return -3;}
                boolean divert=ramp!=null && (ramp.x()!=0 || ramp.z()!=0);
                float heading=divert?Rules.heading(ramp.x(),ramp.z()):g.yaw;
                if(divert)desired=(float)-max(32,toDegrees(atan2(ramp.rise(),hypot(ramp.x(),ramp.z())*1.5)));
                yr=Rules.flightTurn((float)IEEEremainder(heading-g.yaw,360),yr,divert?12:5);
                pr=Rules.flightTurn(desired-g.pitch,pr,low && obstacle?10:5);
                g.turn(yr,pr);
                if(leveling){if(abs(g.pitch)<=3){climb=obstacle=false;cool=15;}}
                else if(g.pitch<=(low && obstacle?-32:divert?-35:-62) && !(--boostWait>0 && (g.vy>0.25 || boostWait>10))){fire=true;boostWait=Rules.interval(true);}
            }else{
                boolean circling=loiter!=null;
                float yawTo=low?terrainYaw:want;
                float pitch=circling?loiter.pitch(g.y,g.vy,height):Rules.flightPitch(g.y,height,false);
                float diff=(float)IEEEremainder(yawTo-g.yaw,360);
                yr=Rules.flightTurn(diff,yr,circling?7:4);pr=Rules.flightTurn(pitch-g.pitch,pr,circling?5:3);
                g.turn(yr,pr);
                double speed=g.speed();
                float slack=circling?30:12;
                if(prepare>0){
                    if(abs(diff)>slack || abs(g.pitch-pitch)>6)prepare=0;
                    else if(--prepare==0){fire=true;verify=3;cool=Rules.interval(turbo);if(circling)loiter.fired();}
                }else if(verify>0){verify--;if(cool>0)cool--;}
                else if(!(--cool>0 || abs(diff)>slack || abs(g.pitch-pitch)>6) &&
                    (circling?loiter.wantsRocket(g.vy):!(speed>Rules.coastSpeed(turbo) && (g.y>height-5 || speed>2.5))))prepare=3;
            }
            g.accelerate();g.drift();
            if(fire){shots++;g.delay=2;g.boost=life+rng.nextInt(12);}
            g.rocket();
            for(int i=-1;i<=1;i++)for(int j=-1;j<=1;j++)
                clearance=min(clearance,g.y-world.top((int)floor(g.x+i*0.3),(int)floor(g.z+j*0.3)));
            if(clearance<=0){
                where=String.format(Locale.ROOT,"tick %d r %.0f of %d y %.0f height %.0f climb %s ring %s",t,hypot(g.x,g.z),radius,g.y,height,climb,ring);
                return loiter==null?-2:-1;
            }
            minY=min(minY,g.y);maxY=max(maxY,g.y);slowest=min(slowest,g.speed());
            if(t>=settle){double off=hypot(g.x,g.z)-radius;worst=max(worst,abs(off));sum+=abs(off);}
        }
        average=sum/(total-settle);
        return loiter==null?0:loiter.turned-before;
    }
    /** Holds on open ground at one height: every radius, rocket, direction and entry speed. */
    static void open(int cruiseY){
        Corridor.Surface flat=(x,z)->64;
        for(int radius:new int[]{Loiter.MIN,Loiter.USUAL,128,Loiter.MAX}){
            double off=0,mean=0,lo=9999,hi=0,rockets=0,ups=0,least=1e9,slow=9;int runs=0;
            for(int life:new int[]{20,30,40})for(int a=0;a<360;a+=45)for(double v:new double[]{0,1.3,2.4}){
                // v 0: just climbed out near the point. Otherwise arriving on a straight cruise, off-centre too.
                double r=v==0?a/45.0:radius+60,h=toRadians(a);
                float yaw=v==0?a:Rules.heading(-cos(h),-sin(h));
                double swing=toRadians(v>2?25:0),dx=-cos(h+swing),dz=-sin(h+swing);
                double turned=fly(radius,life,(a/45)%2==1,cruiseY,r*cos(h),r*sin(h),cruiseY+2,v*dx,v*dz,yaw,a*31+(long)(v*10),flat);
                off=max(off,worst);mean+=average;lo=min(lo,minY);hi=max(hi,maxY);rockets+=shots/4.0;ups+=climbs/4.0;least=min(least,turned);slow=min(slow,slowest);runs++;
            }
            System.out.printf(Locale.ROOT,"Y %d radius %3d  off circle max %.1f avg %.1f  Y %.0f to %.0f  slowest %.2f  rockets/min %.1f  recoveries/min %.1f  laps in 4 min >= %.1f%n",
                cruiseY,radius,off,mean/runs,lo,hi,slow,rockets/runs,ups/runs,least/360);
            assert off<12 && lo>cruiseY-8 && hi<cruiseY+70 && rockets/runs<5 && least>360 && slow>0.3;
        }
    }
    /** Low holds over obstacles: towers, walls and hills on and around the circle, some near the top of the world. */
    static void obstacles(int from,int to){
        int clear=0,early=0,hit=0,gaveUp=0;double nearest=9999,used=0,ups=0;
        for(int seed=from;seed<to;seed++){
            var rng=new Random(seed);
            int n=1+rng.nextInt(14),radius=Loiter.MIN+rng.nextInt(Loiter.MAX-Loiter.MIN+1),cruiseY=100+rng.nextInt(160);
            // The world as a height map, with only the chunks near the player loaded.
            int half=560,wide=2*half;short[] map=new short[wide*wide];Arrays.fill(map,(short)64);
            for(int i=0;i<n;i++){
                double h=rng.nextDouble()*2*PI,r=radius+(rng.nextGaussian()*40);
                int bx=(int)(r*cos(h)),bz=(int)(r*sin(h)),w=1+rng.nextInt(24),l=1+rng.nextInt(24);short tall=(short)(90+rng.nextInt(200));
                for(int x=bx-w;x<=bx+w;x++)for(int z=bz-l;z<=bz+l;z++){int k=(x+half)+(z+half)*wide;if(k>=0 && k<map.length && map[k]<tall)map[k]=tall;}
            }
            double view=rng.nextInt(3)==0?96:rng.nextInt(2)==0?160:999;
            Corridor.Surface world=(x,z)->abs(x-eyeX)>view || abs(z-eyeZ)>view?Integer.MAX_VALUE:abs(x)>=half || abs(z)>=half?64:map[(x+half)+(z+half)*wide];
            double yaw=rng.nextDouble()*360,vx=-sin(toRadians(yaw)),vz=cos(toRadians(yaw));
            // Arrive above everything, as after the takeoff climb.
            double back=radius+200,y=300,speed=1.3;
            if(seed%2==1){
                // Hold right here, just out of the takeoff climb: over the point, at the cruise height.
                back=0;speed=0.1;y=cruiseY+2;
                for(int x=-9;x<=9;x++)for(int z=-9;z<=9;z++)y=max(y,map[(x+half)+(z+half)*wide]+6);
            }
            double turned=fly(radius,20+10*rng.nextInt(3),false,cruiseY,-back*vx,-back*vz,y,vx*speed,vz*speed,(float)yaw,seed,world);
            if(turned==-2){early++;System.out.println("hit before the hold began, seed "+seed);}
            else if(turned==-3)gaveUp++;
            else if(turned<0){hit++;System.out.println("hit while holding, seed "+seed+" "+where);}
            else{clear++;nearest=min(nearest,clearance);used+=shots/4.0;ups+=climbs/4.0;assert turned>360:seed+" "+turned;}
        }
        System.out.printf(Locale.ROOT,"Low holds among obstacles, seeds %d-%d: clear %d, handed back for a blocked climb %d, hit before the hold %d, hit while holding %d, closest %.1f blocks above terrain, rockets/min %.1f, climbs/min %.1f%n",
            from,to-1,clear,gaveUp,early,hit,nearest,used/max(1,clear),ups/max(1,clear));
        assert hit==0;
    }
    /** Usage: LoiterTest open Y | obstacles FROM TO | rules (parts are independent, so run them side by side). */
    public static void main(String[] args){
        switch(args.length==0?"rules":args[0]){
            case "open" -> open(Integer.parseInt(args[1]));
            case "obstacles" -> obstacles(Integer.parseInt(args[1]),Integer.parseInt(args[2]));
            default -> rules();
        }
    }
    static void rules(){
        assert Loiter.reached(104,80) && !Loiter.reached(105,80);
        assert Loiter.reserve(320,64)==27 && Loiter.reserve(320,-64)==33 && Loiter.reserve(700,64)==41;
        assert new Loiter(0,0,5,0,0,0,0).radius==Loiter.MIN && new Loiter(0,0,900,0,0,0,0).radius==Loiter.MAX;
        // Joins in the direction the flight already bends toward.
        assert new Loiter(0,0,80,80,0,0,1).side==1 && new Loiter(0,0,80,80,0,0,-1).side==-1;
        assert Float.isFinite(new Loiter(0,0,80,0,0,0,0).heading(0,0,0,0));
        System.out.println("Hold entry, reserve and radius checks passed");
    }
}
