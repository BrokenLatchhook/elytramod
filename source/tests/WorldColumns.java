import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.zip.*;
import net.minecraft.Bootstrap;
import net.minecraft.SharedConstants;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.nbt.*;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.EmptyBlockView;
import net.minecraft.world.Heightmap;

/**
 * Reads a saved 1.21.4 world (read-only) into per-column data for the landing sweep.
 * Block shapes, heightmap rules and fluids come from Minecraft itself (run remapped to intermediary).
 *
 * Usage: WorldColumns <world dir> <out file> <centerX> <centerZ> <radius>
 *
 * Output, little-endian: int magic 'CRZ1', x0, z0, width, height; then width*height of
 *   short floor  (Heightmap MOTION_BLOCKING top, what Cruise.floorY returns)
 *   short surf   (Heightmap WORLD_SURFACE top)
 *   short coll   (top of the highest collision shape, in 1/16 blocks)
 *   byte  flags  (see the constants below)
 */
public class WorldColumns {
    static final int SAFE=1,WATER2=2,HARM2=4,HARMTOP=8,FLUID=16,LOADED=32,LAVA=64;
    // Per block state: bit 0 air, 1 motion blocking, 2 full top face, 3 harmless, 4 still water,
    // 5 fluid, 6 lava, bits 8-15 collision top in 1/16 (255 = no collision).
    static final ConcurrentHashMap<String,Integer> kinds=new ConcurrentHashMap<>();
    static Set<net.minecraft.block.Block> HARM;
    static void harmful(){HARM=Set.of(Blocks.MAGMA_BLOCK,Blocks.CACTUS,Blocks.FIRE,Blocks.SOUL_FIRE,
        Blocks.CAMPFIRE,Blocks.SOUL_CAMPFIRE,Blocks.SWEET_BERRY_BUSH,Blocks.WITHER_ROSE,Blocks.POWDER_SNOW,Blocks.COBWEB,
        Blocks.POINTED_DRIPSTONE,Blocks.NETHER_PORTAL,Blocks.END_PORTAL,Blocks.END_GATEWAY,Blocks.SLIME_BLOCK);}
    static int classify(NbtCompound tag){
        return kinds.computeIfAbsent(tag.toString(),k->{
            BlockState s=NbtHelper.toBlockState(Registries.BLOCK,tag);
            var shape=s.getCollisionShape(EmptyBlockView.INSTANCE,BlockPos.ORIGIN);
            int top=shape.isEmpty()?255:(int)Math.round(shape.getMax(Direction.Axis.Y)*16);
            boolean fluid=!s.getFluidState().isEmpty();
            int v=top<<8;
            if(s.isAir())v|=1;
            if(Heightmap.Type.MOTION_BLOCKING.getBlockPredicate().test(s))v|=2;
            if(s.isSideSolidFullSquare(EmptyBlockView.INSTANCE,BlockPos.ORIGIN,Direction.UP))v|=4;
            if(!fluid && !HARM.contains(s.getBlock()))v|=8;
            if(s.getBlock()==Blocks.WATER && s.getFluidState().isStill())v|=16;
            if(fluid)v|=32;
            if(s.getFluidState().isIn(net.minecraft.registry.tag.FluidTags.LAVA))v|=64;
            return v;
        });
    }
    static final int AIR=1|(255<<8)|8;

    static int x0,z0,W,H;
    static short[] floor,surf,coll;
    static byte[] flags;
    static final AtomicLong chunks=new AtomicLong(),skipped=new AtomicLong();

    public static void main(String[] args)throws Exception{
        SharedConstants.createGameVersion();Bootstrap.initialize();harmful();
        Path world=Path.of(args[0]),out=Path.of(args[1]);
        int cx=Integer.parseInt(args[2]),cz=Integer.parseInt(args[3]),radius=Integer.parseInt(args[4]);
        int margin=256;
        x0=cx-radius-margin;z0=cz-radius-margin;W=H=2*(radius+margin);
        floor=new short[W*H];surf=new short[W*H];coll=new short[W*H];flags=new byte[W*H];
        Arrays.fill(floor,Short.MIN_VALUE);
        var files=new ArrayList<Path>();
        try(var list=Files.list(world.resolve("region"))){list.filter(p->p.toString().endsWith(".mca")).forEach(files::add);}
        var pool=Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors());
        var jobs=new ArrayList<Future<?>>();
        long start=System.nanoTime();
        for(Path f:files)jobs.add(pool.submit(()->{region(f);return null;}));
        int done=0;
        for(var j:jobs){try{j.get();}catch(ExecutionException e){pool.shutdownNow();throw e;}if(++done%20==0)System.err.printf("%d/%d regions, %d chunks, %.0fs%n",done,files.size(),chunks.get(),(System.nanoTime()-start)/1e9);}
        pool.shutdown();
        System.err.printf("Read %d full chunks, skipped %d not fully generated, %d block states, %.0fs%n",chunks.get(),skipped.get(),kinds.size(),(System.nanoTime()-start)/1e9);
        try(var ch=FileChannel.open(out,StandardOpenOption.CREATE,StandardOpenOption.TRUNCATE_EXISTING,StandardOpenOption.WRITE)){
            var head=ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN);
            head.putInt(0x315a5243).putInt(x0).putInt(z0).putInt(W).putInt(H).flip();
            ch.write(head);
            for(short[] a:new short[][]{floor,surf,coll}){
                var b=ByteBuffer.allocate(a.length*2).order(ByteOrder.LITTLE_ENDIAN);
                b.asShortBuffer().put(a);ch.write(b);
            }
            ch.write(ByteBuffer.wrap(flags));
        }
    }

    static void region(Path file)throws IOException{
        String[] part=file.getFileName().toString().split("\\.");
        int rx=Integer.parseInt(part[1]),rz=Integer.parseInt(part[2]);
        if((rx+1)*512<=x0 || rx*512>=x0+W || (rz+1)*512<=z0 || rz*512>=z0+H)return;
        byte[] data=Files.readAllBytes(file);
        if(data.length<8192)return;
        var buf=ByteBuffer.wrap(data);
        int[] kind=new int[24*4096];
        for(int i=0;i<1024;i++){
            int entry=buf.getInt(i*4),offset=(entry>>>8)*4096;
            if(offset==0 || offset+5>data.length)continue;
            int length=buf.getInt(offset),type=data[offset+4]&255;
            InputStream raw=new ByteArrayInputStream(data,offset+5,length-1);
            InputStream in=switch(type){
                case 1 -> new GZIPInputStream(raw);
                case 2 -> new InflaterInputStream(raw);
                case 3 -> raw;
                default -> null;
            };
            if(in==null){skipped.incrementAndGet();continue;}
            NbtCompound tag;
            try(var din=new DataInputStream(new BufferedInputStream(in))){tag=NbtIo.readCompound(din,NbtSizeTracker.ofUnlimitedBytes());}
            String status=tag.getString("Status");
            if(!status.equals("minecraft:full") && !status.equals("full")){skipped.incrementAndGet();continue;}
            int bx=(rx*32+i%32)*16,bz=(rz*32+i/32)*16;
            chunk(tag,bx,bz,kind);
            chunks.incrementAndGet();
        }
    }

    static void chunk(NbtCompound tag,int bx,int bz,int[] kind){
        Arrays.fill(kind,AIR);
        var sections=tag.getList("sections",NbtElement.COMPOUND_TYPE);
        int high=-1;
        for(int s=0;s<sections.size();s++){
            var sec=sections.getCompound(s);
            int sy=sec.getByte("Y")+4;
            if(sy<0 || sy>=24 || !sec.contains("block_states"))continue;
            var states=sec.getCompound("block_states");
            var palette=states.getList("palette",NbtElement.COMPOUND_TYPE);
            int[] pk=new int[palette.size()];
            boolean any=false;
            for(int p=0;p<pk.length;p++){pk[p]=classify(palette.getCompound(p));if((pk[p]&1)==0)any=true;}
            if(!any)continue;
            high=Math.max(high,sy);
            int base=sy*4096;
            if(pk.length==1){Arrays.fill(kind,base,base+4096,pk[0]);continue;}
            long[] d=states.getLongArray("data");
            int bits=Math.max(4,32-Integer.numberOfLeadingZeros(pk.length-1)),per=64/bits;
            long mask=(1L<<bits)-1;
            for(int k=0;k<4096;k++){
                int idx=(int)((d[k/per]>>>((k%per)*bits))&mask);
                kind[base+k]=pk[Math.min(idx,pk.length-1)];
            }
        }
        for(int lz=0;lz<16;lz++)for(int lx=0;lx<16;lx++){
            int x=bx+lx,z=bz+lz;
            if(x<x0 || x>=x0+W || z<z0 || z>=z0+H)continue;
            int c=(z-z0)*W+(x-x0),col=lz*16+lx;
            int top=(high+1)*16-1;
            int fy=-65,sy=-65,cy=Integer.MIN_VALUE,ctop=-64*16;
            for(int y=top;y>=0;y--){
                int k=kind[y*256+col];
                if(sy==-65 && (k&1)==0)sy=y;
                if(fy==-65 && (k&2)!=0)fy=y;
                int h=(k>>>8)&255;
                if(h!=255){
                    int t=(y-64)*16+h;
                    if(cy==Integer.MIN_VALUE){cy=y;ctop=t;}
                    else ctop=Math.max(ctop,t);
                    if(y<cy)break;
                }
                if(fy!=-65 && sy!=-65 && cy!=Integer.MIN_VALUE && y<Math.min(fy,cy)-2)break;
            }
            // Block indices fy and sy are the topmost matches; heightmaps hold the Y above them.
            int f=fy<0?-64:fy-63,s=sy<0?-64:sy-63;
            floor[c]=(short)f;surf[c]=(short)s;coll[c]=(short)ctop;
            int bits=LOADED;
            int below=fy>=0?kind[fy*256+col]:AIR;
            int at,over;
            if(fy<0){at=kind[col];over=kind[256+col];}
            else{at=fy+1<384?kind[(fy+1)*256+col]:AIR;over=fy+2<384?kind[(fy+2)*256+col]:AIR;}
            boolean harmless2=(at&8)!=0 && (over&8)!=0;
            if(fy>=0 && (below&8)!=0 && (below&4)!=0 && harmless2 && ((at>>>8)&255)==255 && ((over>>>8)&255)==255)bits|=SAFE;
            if(fy>=1 && (below&16)!=0 && (kind[(fy-1)*256+col]&16)!=0)bits|=WATER2;
            if(harmless2)bits|=HARM2;
            if(cy!=Integer.MIN_VALUE && (kind[cy*256+col]&8)!=0)bits|=HARMTOP;
            if(fy>=0 && (below&32)!=0)bits|=FLUID;
            if(fy>=0 && (below&64)!=0)bits|=LAVA;
            flags[c]=(byte)bits;
        }
    }
}
