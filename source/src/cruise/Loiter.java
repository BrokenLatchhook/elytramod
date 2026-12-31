package cruise;

/**
 * Circles a point: guidance for holding. Free of game types, so tests fly it with the real glide physics.
 *
 * The heading follows the circle's tangent, bent toward the circle by how far off it the player is, and
 * leads the turn a little because an elytra's velocity trails where the player looks by about half a second.
 */
final class Loiter {
    static final int MIN=48,MAX=200,USUAL=80;
    /** Spare rockets a hold keeps on top of what an automatic landing asks for. */
    static final int SPARE=6;
    /**
     * Holding saves rockets: one rocket on a shallow climb, then a long glide back down to the hold height.
     * About 3 rockets a minute at 20 blocks a second, up to 50 blocks above the hold height.
     */
    static final float CLIMB=-25,GLIDE=-2;
    static final double BAND=28;

    final double x,z;
    final int radius;
    /** 1 turns right (clockwise seen from above), -1 turns left. */
    final int side;
    /** Degrees flown around the point so far. */
    double turned;
    private double bearing=Double.NaN;

    /** Picks the turn direction that needs the least turning from the current motion. */
    Loiter(double x,double z,int radius,double px,double pz,double vx,double vz){
        this.x=x;this.z=z;this.radius=Math.max(MIN,Math.min(MAX,radius));
        side=(px-x)*vz-(pz-z)*vx>=0?1:-1;
        disc=Math.hypot(px-x,pz-z)<this.radius-HALF_WIDTH+4;
    }
    /** Close enough to start circling instead of flying straight at the point. */
    static boolean reached(double distance,int radius){return distance<=radius+24;}
    /** The heading to steer for now. Call once per tick. */
    float heading(double px,double pz,double vx,double vz){
        double rx=px-x,rz=pz-z,r=Math.hypot(rx,rz),speed=Math.hypot(vx,vz);
        // Right on top of the point any way out is as good: keep going the way the flight already goes.
        if(r<1){
            if(speed<0.05){rx=1;rz=0;}else{rx=vx;rz=vz;}
            bearing=Double.NaN;
        }else{
            double now=Math.toDegrees(Math.atan2(rz,rx));
            if(!Double.isNaN(bearing))turned+=side*Math.IEEEremainder(now-bearing,360);
            bearing=now;
        }
        double off=Math.toDegrees(Math.atan((r-radius)/(radius*0.45)));
        // Only a flight that is on the circle needs to lead its curve.
        double lead=Math.min(30,Math.toDegrees(speed/radius)*15)*Math.max(0,1-Math.abs(r-radius)/(radius*0.6));
        double tangent=Rules.heading(-side*rz,side*rx);
        return (float)Math.IEEEremainder(tangent+side*(off+lead),360);
    }
    /** Set on the first circling tick; until then the flight is still taking off or on its way. */
    boolean begun;
    /**
     * Tallest column in each slice of the ring the circle is flown in, or of the whole disc while the flight is
     * still inside it on its way out. MIN_VALUE until a slice has been fully loaded once.
     */
    static final int SLICES=24,HALF_WIDTH=14;
    private final int[] tops=new int[SLICES];
    private int slice;
    private boolean disc;
    { java.util.Arrays.fill(tops,Integer.MIN_VALUE); }
    /** Looks at every slice once; {@link #refresh} then keeps it current, one slice a call. */
    void survey(Corridor.Surface world){for(int i=0;i<SLICES;i++)refresh(world);}
    void refresh(Corridor.Surface world){
        double from=2*Math.PI*slice/SLICES,to=2*Math.PI*(slice+1)/SLICES;
        int top=Integer.MIN_VALUE;
        // Steps under a block apart both ways, so no column is missed.
        scan:
        for(double r=radius+HALF_WIDTH,inner=disc?0.5:radius-HALF_WIDTH;r>=inner;r-=0.7){
            double step=0.7/r;
            for(double a=from;a<=to+step;a+=step){
                int h=world.top((int)Math.floor(x+r*Math.cos(a)),(int)Math.floor(z+r*Math.sin(a)));
                // Not loaded: keep what is known from an earlier pass.
                if(h==Integer.MAX_VALUE){top=tops[slice];break scan;}
                top=Math.max(top,h);
            }
        }
        tops[slice]=top;
        slice=(slice+1)%SLICES;
    }
    /** Every slice has been seen. */
    boolean surveyed(){
        for(int t:tops)if(t==Integer.MIN_VALUE)return false;
        return true;
    }
    /** The lowest height to hold at: the wanted one, or 12 blocks over the tallest thing seen where the hold flies. */
    int floor(int wanted){
        int top=wanted-12;
        for(int t:tops)top=Math.max(top,t);
        return top+12;
    }
    /** Over surveyed ground, where everything is known to be clear at {@link #floor}. Call once per tick. */
    boolean covered(double px,double pz){
        double off=Math.hypot(px-x,pz-z)-radius;
        boolean ring=Math.abs(off)<=HALF_WIDTH-4;
        // On the circle for good: from now on only the ring matters.
        if(ring)disc=false;
        return surveyed() && (ring || disc && off<0);
    }
    boolean climbing;
    private boolean fired;
    /** The pitch to steer for now, staying above floor. Call once per tick, before {@link #wantsRocket}. */
    float pitch(double y,double vy,double floor){
        if(!climbing && y+Math.min(0,vy)*10<floor+4){climbing=true;fired=false;}
        if(climbing && y+vy*10>=floor+4+BAND)climbing=false;
        return climbing?CLIMB:GLIDE;
    }
    /** Whether the climb needs a rocket: its first one, or another when the last ran out too low. */
    boolean wantsRocket(double vy){
        if(fired && vy<0.1)fired=false;
        return climbing && !fired;
    }
    void fired(){fired=true;}
    int laps(){return (int)(Math.max(0,turned)/360);}
    /** Rockets an automatic landing from height y needs in reserve, plus the hold's spare ones. */
    static int reserve(double y,int ground){
        return (int)Math.max(4,Math.ceil((Math.max(426,y)+48-ground)/20))+SPARE;
    }
}
