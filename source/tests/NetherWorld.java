package cruise;

import java.io.*;import java.nio.file.*;import java.util.*;import java.util.zip.*;

/** A square of naturally generated Nether saved from the game (see NetherTest), as the cave map stores it. */
final class NetherWorld {
    final String name;final long seed;final int from,n;final CaveMap.Piece[] pieces;
    final CaveMap map=new CaveMap();
    /** Where touching hurts: lava, fire, magma. */
    final CaveMap pain=new CaveMap();
    /** Soul sand, which is lower than a full block. */
    final CaveMap soul=new CaveMap();
    NetherWorld(Path file)throws IOException{
        name=file.getFileName().toString().replace(".gz","");
        var rows=Files.readAllLines(Path.of(file.toString().replace(".gz",".txt")));
        int[] kind=new int[rows.size()];boolean[] hurts=new boolean[rows.size()],sand=new boolean[rows.size()];
        for(int i=0;i<kind.length;i++){
            String[] f=rows.get(i).split("\t");
            kind[i]=CaveMap.kind(f[0].replace("minecraft:",""),f[1].equals("1"),f[2].equals("1"),f[3].equals("1"));
            sand[i]=f[0].endsWith("soul_sand");
            hurts[i]=f[3].equals("1") || f[0].endsWith("fire") || f[0].endsWith("magma_block") || f[0].endsWith("wither_rose");
        }
        try(var in=new DataInputStream(new BufferedInputStream(new GZIPInputStream(Files.newInputStream(file),1<<16),1<<20))){
            seed=in.readLong();from=in.readInt();n=in.readInt();pieces=new CaveMap.Piece[n*n];
            byte[] row=new byte[65536];
            for(int cz=0;cz<n;cz++)for(int cx=0;cx<n;cx++){
                in.readFully(row);var p=new CaveMap.Piece();var q=new CaveMap.Piece();var u=new CaveMap.Piece();
                for(int i=0;i<32768;i++){
                    int id=(row[2*i]&255)<<8|row[2*i+1]&255,x=i&15,z=i>>4&15,y=i>>8;
                    if(kind[id]!=0)p.add(x,y,z,kind[id]);
                    if(hurts[id])q.shut(x,y,z);
                    if(sand[id])u.shut(x,y,z);
                }
                pieces[cz*n+cx]=p;
                // Repeated on all sides, so that no flight comes to the end of the world.
                for(int a=-1;a<=1;a++)for(int b=-1;b<=1;b++){map.put(from+cx+a*n,from+cz+b*n,p);pain.put(from+cx+a*n,from+cz+b*n,q);soul.put(from+cx+a*n,from+cz+b*n,u);}
            }
        }
    }
    CaveMap.Piece piece(int cx,int cz){
        return pieces[Math.floorMod(cz-from,n)*n+Math.floorMod(cx-from,n)];
    }
    int min(){return from*16;}
    int max(){return (from+n)*16;}
}
