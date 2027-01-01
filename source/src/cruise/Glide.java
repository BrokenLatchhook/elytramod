package cruise;

/**
 * Elytra motion as Minecraft 1.21.4 computes it (LivingEntity.calcGlidingVelocity,
 * FireworkRocketEntity.tick). The predictor and the offline landing tests both use it.
 */
final class Glide {
    private static final float[] SINE=new float[65536];
    static{for(int i=0;i<SINE.length;i++)SINE[i]=(float)Math.sin(i*Math.PI*2/65536);}
    /** MathHelper.sin and MathHelper.cos use the same lookup table. */
    static float sin(float radians){return SINE[(int)(radians*10430.378F)&65535];}
    static float cos(float radians){return SINE[(int)(radians*10430.378F+16384.0F)&65535];}
    /** Gliding hitbox: 0.6 wide, 0.6 tall. */
    static final double HALF=0.3,HEIGHT=0.6;

    double x,y,z,vx,vy,vz;
    float yaw,pitch;
    /** Fall distance as the game tracks it while gliding; landing hurts above 3. */
    double fall=1;
    /** Ticks before an attached rocket pushes, then ticks it keeps pushing. */
    int delay,boost;

    Glide(){}
    Glide(double x,double y,double z,double vx,double vy,double vz,float yaw,float pitch){
        this.x=x;this.y=y;this.z=z;this.vx=vx;this.vy=vy;this.vz=vz;this.yaw=yaw;this.pitch=pitch;
    }
    Glide copy(){
        var g=new Glide(x,y,z,vx,vy,vz,yaw,pitch);
        g.fall=fall;g.delay=delay;g.boost=boost;
        return g;
    }
    void turn(float yawRate,float pitchRate){
        yaw+=yawRate;
        pitch=Math.max(-89.5f,Math.min(89.5f,pitch+pitchRate));
    }
    double speed(){return Math.sqrt(vx*vx+vz*vz);}
    /** Velocity heading in the game's yaw convention. */
    float course(){return speed()<1e-4?yaw:Rules.heading(vx,vz);}

    /** The game drops tiny speeds before each tick: axis by axis in 1.21.4, sideways ones together in 26.x. */
    static boolean together;
    void settle(){
        if(together){if(vx*vx+vz*vz<9e-6)vx=vz=0;}
        else{if(Math.abs(vx)<0.003)vx=0;if(Math.abs(vz)<0.003)vz=0;}
        if(Math.abs(vy)<0.003)vy=0;
    }
    /** One tick of gliding acceleration and drag, before the move. */
    void accelerate(){
        if(vy>-0.5)fall=1;
        float f=pitch*0.017453292F,g=-yaw*0.017453292F;
        float cy=cos(g),sy=sin(g),cp=cos(f),sp=sin(f);
        double lx=sy*cp,lz=cy*cp;
        double d=Math.sqrt(lx*lx+lz*lz),e=Math.sqrt(vx*vx+vz*vz);
        double h=Math.cos((double)f);h*=h;
        vy+=0.08*(-1.0+h*0.75);
        if(vy<0 && d>0){double i=vy*-0.1*h;vx+=lx*i/d;vy+=i;vz+=lz*i/d;}
        if(f<0 && d>0){double i=e*(double)(-sin(f))*0.04;vx+=-lx*i/d;vy+=i*3.2;vz+=-lz*i/d;}
        if(d>0){vx+=(lx/d*e-vx)*0.1;vz+=(lz/d*e-vz)*0.1;}
        vx*=0.99F;vy*=0.98F;vz*=0.99F;
    }
    /** Move freely by the current velocity, tracking fall distance. */
    void drift(){
        if(vy<0)fall-=vy;
        x+=vx;y+=vy;z+=vz;
    }
    /** The rocket entity ticks after the player and pulls toward 1.5 blocks per tick along the view. */
    void rocket(){
        if(delay>0){delay--;return;}
        if(boost<=0)return;
        boost--;
        float f=pitch*0.017453292F,g=-yaw*0.017453292F;
        float cy=cos(g),sy=sin(g),cp=cos(f),sp=sin(f);
        double lx=sy*cp,ly=-sp,lz=cy*cp;
        vx+=lx*0.1+(lx*1.5-vx)*0.5;
        vy+=ly*0.1+(ly*1.5-vy)*0.5;
        vz+=lz*0.1+(lz*1.5-vz)*0.5;
    }
    /** Shortest rocket life for a flight duration: 10 × (duration + 1). */
    static int rocketTicks(int duration){return 10*(Math.max(0,duration)+1);}
}
