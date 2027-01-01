package cruise;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What is known of the caves under the Nether roof: for every chunk seen so far, which blocks from Y 0 to 127
 * a glide must not touch, which of them are harmless full blocks to land on, and which burn. Chunks never seen count as
 * blocked for flying and as unexplored for planning. A chunk's piece is never changed, only replaced, so the
 * planner can read the map from its own thread. Free of game types.
 */
final class CaveMap {
    static final int TOP=128;
    /** Blocks without collision that still hurt, hold or take the player away. */
    static final Set<String> TOUCHY=Set.of("fire","soul_fire","cobweb","nether_portal","end_portal","end_gateway","wither_rose","powder_snow",
        "sweet_berry_bush","weeping_vines","weeping_vines_plant","twisting_vines","twisting_vines_plant","ladder","vine","scaffolding","tripwire");
    /** Full blocks that hurt or bounce whoever lands on them. */
    static final Set<String> HARMFUL=Set.of("magma_block","cactus","campfire","soul_campfire","slime_block","honey_block","tnt","respawn_anchor");
    /** What a block means: 1 not to be touched, 2 good ground, 4 taller than its own space, 8 burns. */
    static int kind(String id,boolean full,boolean open,boolean fluid){
        int k=!open || fluid || TOUCHY.contains(id)?1:0;
        if(fluid && !id.equals("water") && !id.equals("bubble_column") || id.endsWith("fire") || id.equals("magma_block"))k|=8;
        if((full || id.equals("soul_sand")) && !fluid && !HARMFUL.contains(id))k|=2;
        if(id.endsWith("_fence") || id.endsWith("_wall") || id.endsWith("_fence_gate"))k|=4;
        return k;
    }
    /** One chunk: a bit for each block, 128 to a column, in two longs. */
    static final class Piece {
        final long[] shut=new long[512],floor=new long[512],burn=new long[512];
        void shut(int x,int y,int z){shut[at(x,z)+(y>>6)]|=1L<<(y&63);}
        void floor(int x,int y,int z){floor[at(x,z)+(y>>6)]|=1L<<(y&63);}
        /** Enters a block of the given kind. */
        void add(int x,int y,int z,int kind){
            if((kind&1)!=0)shut(x,y,z);
            if((kind&2)!=0)floor(x,y,z);
            if((kind&4)!=0 && y<TOP-1)shut(x,y+1,z);
            if((kind&8)!=0)burn[at(x,z)+(y>>6)]|=1L<<(y&63);
        }
        private static int at(int x,int z){return ((z&15)<<4|x&15)<<1;}
    }
    private final ConcurrentHashMap<Long,Piece> pieces=new ConcurrentHashMap<>();
    static long key(int cx,int cz){return (long)cx<<32|cz&0xffffffffL;}
    void put(int cx,int cz,Piece piece){pieces.put(key(cx,cz),piece);}
    boolean known(int cx,int cz){return pieces.containsKey(key(cx,cz));}
    int size(){return pieces.size();}
    void clear(){pieces.clear();}
    /** Drops chunks further than this many chunks away, so a long flight doesn't fill the memory. */
    void forget(int cx,int cz,int beyond){
        pieces.keySet().removeIf(k->Math.max(Math.abs((int)(k>>32)-cx),Math.abs((int)(long)k-cz))>beyond);
    }

    /** Reads the map; remembers the last chunks it looked at, so each thread needs its own. */
    final class Eye implements Ground {
        private final long[] keys=new long[64];
        private final Piece[] near=new Piece[64];
        private int age;
        /** Forget the remembered chunks: call before each use after the map may have changed. */
        Eye fresh(){Arrays.fill(near,null);return this;}
        Piece piece(int cx,int cz){
            int i=(cx&7)<<3|cz&7;long k=key(cx,cz);
            var p=near[i];
            if(p!=null && keys[i]==k)return p;
            p=pieces.get(k);
            if(p!=null){near[i]=p;keys[i]=k;}
            return p;
        }
        boolean known(int x,int z){return piece(x>>4,z>>4)!=null;}
        boolean shut(int x,int y,int z){
            if(y<0 || y>=TOP)return true;
            var p=piece(x>>4,z>>4);
            return p==null || (p.shut[Piece.at(x,z)+(y>>6)]>>>(y&63)&1)!=0;
        }
        boolean floor(int x,int y,int z){
            if(y<0 || y>=TOP)return false;
            var p=piece(x>>4,z>>4);
            return p!=null && (p.floor[Piece.at(x,z)+(y>>6)]>>>(y&63)&1)!=0;
        }
        /** Lava, fire or magma in or just below a box at a place. */
        boolean burns(double x,double y,double z,double r){
            int y0=Math.max(0,(int)Math.floor(y-0.3)),y1=Math.min(TOP-1,(int)Math.floor(y+Glide.HEIGHT));
            for(int a=(int)Math.floor(x-r);a<=(int)Math.floor(x+r);a++)for(int c=(int)Math.floor(z-r);c<=(int)Math.floor(z+r);c++){
                var p=piece(a>>4,c>>4);
                if(p!=null)for(int b=y0;b<=y1;b++)if((p.burn[Piece.at(a,c)+(b>>6)]>>>(b&63)&1)!=0)return true;
            }
            return false;
        }
        /** Nothing in the way of blocks x0..x1, y0..y1, z0..z1. */
        boolean open(int x0,int y0,int z0,int x1,int y1,int z1){
            if(y0<0 || y1>=TOP)return false;
            long lo=y0>63?0:(-1L<<y0)&(y1>=63?-1L:(1L<<y1+1)-1),hi=y1<64?0:(y0<=64?-1L:-1L<<y0-64)&(y1>=127?-1L:(1L<<y1-63)-1);
            for(int x=x0;x<=x1;x++)for(int z=z0;z<=z1;z++){
                var p=piece(x>>4,z>>4);
                if(p==null)return false;
                int i=Piece.at(x,z);
                if((p.shut[i]&lo)!=0 || (p.shut[i+1]&hi)!=0)return false;
            }
            return true;
        }
        boolean free(double x,double y,double z,double half,double h){
            return open((int)Math.floor(x-half),(int)Math.floor(y+1e-3),(int)Math.floor(z-half),(int)Math.floor(x+half-1e-9),(int)Math.floor(y+h-1e-9),(int)Math.floor(z+half-1e-9));
        }
        /**
         * Can the glider's box, this much wider, move from one place to another the way the game does it: up or down
         * first, then along the longer side, then the other? A fast diagonal touches corners a straight line clears.
         */
        boolean moves(double x,double y,double z,double a,double b,double c,double pad){
            double r=Glide.HALF+pad;
            boolean zFirst=Math.abs(a-x)<Math.abs(c-z);
            return box(x,Math.min(y,b),z,x,Math.max(y,b),z,r) &&
                (zFirst?box(x,b,Math.min(z,c),x,b,Math.max(z,c),r):box(Math.min(x,a),b,z,Math.max(x,a),b,z,r)) &&
                (zFirst?box(Math.min(x,a),b,c,Math.max(x,a),b,c,r):box(a,b,Math.min(z,c),a,b,Math.max(z,c),r));
        }
        private boolean box(double x0,double y0,double z0,double x1,double y1,double z1,double r){
            return open((int)Math.floor(x0-r),(int)Math.floor(y0+1e-3),(int)Math.floor(z0-r),(int)Math.floor(x1+r-1e-9),(int)Math.floor(y1+Glide.HEIGHT-1e-9),(int)Math.floor(z1+r-1e-9));
        }
        /** Height of the ground under a point (feet level), or -1 when there is none within depth blocks. */
        int ground(int x,int y,int z,int depth){
            for(int b=Math.min(y,TOP-1);b>=0 && y-b<=depth;b--)if(shut(x,b,z))return b+1;
            return -1;
        }
        /**
         * Good ground to come down on, feet at y: harmless blocks two around, nothing a step higher, no lava or drop
         * beside it, and room to stand.
         */
        boolean calm(int x,int y,int z){
            if(!floor(x,y-1,z) || !open(x,y,z,x,y+2,z))return false;
            for(int a=-2;a<=2;a++)for(int b=-2;b<=2;b++){
                int g=ground(x+a,y+1,z+b,4);
                if(g<0 || g<y-2 || g>y+1 || !floor(x+a,g-1,z+b))return false;
            }
            return true;
        }
        /** The same places for the exact hitbox. */
        final Ground exact=new Ground(){
            public boolean free(double x,double y,double z,double h){return Eye.this.free(x,y,z,Glide.HALF,h);}
            public int top(int x,int z){return Integer.MAX_VALUE;}
            public boolean safe(int x,int z,int y){return calm(x,y,z);}
            public boolean pool(int x,int z,int y){return false;}
            public boolean soft(int x,int z,int y){return floor(x,y-1,z);}
            public boolean wet(double x,double y,double z){return false;}
        };
        // Ground, for the shared flight forecast.
        public boolean free(double x,double y,double z,double h){return free(x,y,z,Glide.HALF+0.02,h);}
        public int top(int x,int z){return Integer.MAX_VALUE;}
        public boolean safe(int x,int z,int y){return calm(x,y,z);}
        public boolean pool(int x,int z,int y){return false;}
        public boolean soft(int x,int z,int y){return floor(x,y-1,z);}
        public boolean wet(double x,double y,double z){return false;}
    }
}
