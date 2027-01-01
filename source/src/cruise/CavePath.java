package cruise;

import java.util.*;

/**
 * Finds a way through the caves: a search (A*) over points 4 blocks apart that have open space around them,
 * dearer near walls, on climbs and close above the lava sea. The unexplored edge of the map counts as a way on, so a
 * flight can set out for a place it can't see yet; every new plan knows more. Free of game types.
 */
final class CavePath {
    /** Blocks between points, and points in the searched box: 512 x 128 x 512 blocks around the start. */
    static final int STEP=4,NX=128,NY=32,NZ=128;
    /** What the way ends at. */
    enum End {TARGET,LANDING,EDGE,NOWHERE}
    /** Points along the way about two blocks apart, what is at its end, and its cost with the rest still to go. */
    record Way(double[] x,double[] y,double[] z,End end,double cost){
        int size(){return x.length;}
        double length(){double l=0;for(int i=1;i<x.length;i++)l+=Math.sqrt(sq(x[i]-x[i-1])+sq(y[i]-y[i-1])+sq(z[i]-z[i-1]));return l;}
        /** Index of the point nearest to a place, looking from index from on, up to window points. */
        int near(double a,double b,double c,int from,int window){
            int best=from;double d=Double.MAX_VALUE;
            for(int i=Math.max(0,from);i<Math.min(size(),from+window);i++){
                double e=sq(x[i]-a)+sq(y[i]-b)+sq(z[i]-c);
                if(e<d){d=e;best=i;}
            }
            return best;
        }
    }
    /**
     * What to look for. land: end above good ground, else pass the target; seen: only through places
     * seen already; never: chunks (CaveMap.key) that don't load, which count as walls; hard: places the flight could
     * not get through, dearer each time they are listed.
     */
    record Task(double x,double y,double z,double toX,double toZ,boolean land,Way old,List<int[]> refused,boolean seen,Set<Long> never,List<double[]> hard){}

    private static double sq(double v){return v*v;}
    private final float[] cost=new float[NX*NY*NZ];
    private final int[] from=new int[NX*NY*NZ];
    /** 0 not looked at, 1 blocked, 2 tight, 3 open, 4 roomy, 5 unexplored; and 8 when done. */
    private final byte[] kind=new byte[NX*NY*NZ];
    private final byte[] hard=new byte[NX*NY*NZ];
    private final BitSet known=new BitSet();
    private int[] heap=new int[1<<16];private float[] rank=new float[1<<16];private int count;
    private int ox,oz;
    /** Points settled by the last search, and the most it may take. */
    int settled;
    static final int MOST=100_000;
    /** Ends further than this from the target don't count. */
    static final double FAR=400;
    /** Marks a heap entry that ends the way at its point. */
    private static final int ENDS=1<<30;
    /** What stopping short of the target costs: four blocks of flight for each block of it. */
    private static double shortBy(double left,boolean land){return 4*Math.max(0,left-(land?0:16));}

    private static int index(int i,int j,int k){return (i*NZ+k)*NY+j;}
    private int bx(int i){return ox+i*STEP+2;}
    private static int by(int j){return j*STEP+2;}
    private int bz(int k){return oz+k*STEP+2;}

    private Task task;
    /** An unexplored chunk that may still show a way on. */
    private boolean hope(CaveMap.Eye eye,int x,int z){return eye.known(x,z) || !task.seen && !task.never.contains(CaveMap.key(x>>4,z>>4));}
    private int kind(CaveMap.Eye eye,int i,int j,int k){
        int at=index(i,j,k),v=kind[at]&7;
        if(v!=0)return v;
        int x=bx(i),y=by(j),z=bz(k);
        // Unexplored when any chunk its surroundings touch is.
        if(!eye.known(x-2,z-2) || !eye.known(x+2,z-2) || !eye.known(x-2,z+2) || !eye.known(x+2,z+2))v=y>=36 && y<=112 && hope(eye,x-2,z-2) && hope(eye,x+2,z-2) && hope(eye,x-2,z+2) && hope(eye,x+2,z+2)?5:1;
        else if(eye.open(x-2,y-2,z-2,x+2,y+2,z+2))v=!eye.open(x-4,y-3,z-4,x+4,y+4,z+4)?3:eye.open(x-7,y-5,z-7,x+7,y+6,z+7)?4:3;
        else v=eye.open(x-1,y-1,z-1,x+1,y+1,z+1)?2:1;
        kind[at]=(byte)(kind[at]&8|v);
        return v;
    }
    private void push(int node,float f){
        if(count==heap.length){heap=Arrays.copyOf(heap,count*2);rank=Arrays.copyOf(rank,count*2);}
        int i=count++;
        while(i>0){int p=(i-1)>>1;if(rank[p]<=f)break;heap[i]=heap[p];rank[i]=rank[p];i=p;}
        heap[i]=node;rank[i]=f;
    }
    private int pop(){
        int top=heap[0],last=heap[--count];float f=rank[count];
        int i=0;
        while(true){
            int c=2*i+1;
            if(c>=count)break;
            if(c+1<count && rank[c+1]<rank[c])c++;
            if(rank[c]>=f)break;
            heap[i]=heap[c];rank[i]=rank[c];i=c;
        }
        heap[i]=last;rank[i]=f;
        return top;
    }

    /** The best way for a task on what the eye can see. Never null; NOWHERE when there is none. */
    Way find(CaveMap.Eye eye,Task t){
        eye.fresh();task=t;
        ox=(int)Math.floor(t.x/STEP)*STEP-NX/2*STEP;oz=(int)Math.floor(t.z/STEP)*STEP-NZ/2*STEP;
        Arrays.fill(kind,(byte)0);count=0;settled=0;
        // The way in use is a little cheaper, so two equally good ways don't take turns.
        known.clear();
        if(t.old!=null)for(int i=0;i<t.old.size();i++){
            int a=((int)Math.floor(t.old.x[i])-ox)/STEP,b=(int)Math.floor(t.old.y[i])/STEP,c=((int)Math.floor(t.old.z[i])-oz)/STEP;
            if(a>=0 && a<NX && b>=0 && b<NY && c>=0 && c<NZ)known.set(index(a,b,c));
        }
        Arrays.fill(hard,(byte)0);
        for(double[] p:t.hard){
            int a=(int)Math.floor(p[0]-ox)/STEP,b=(int)Math.floor(p[1])/STEP,c=(int)Math.floor(p[2]-oz)/STEP;
            for(int i=Math.max(0,a-2);i<=Math.min(NX-1,a+2);i++)for(int j=Math.max(0,b-2);j<=Math.min(NY-1,b+2);j++)for(int k=Math.max(0,c-2);k<=Math.min(NZ-1,c+2);k++)
                if(sq(bx(i)-p[0])+sq(by(j)-p[1])+sq(bz(k)-p[2])<=64 && hard[index(i,j,k)]<20)hard[index(i,j,k)]++;
        }
        int start=entry(eye,t.x,t.y,t.z);
        if(start<0)return new Way(new double[]{t.x},new double[]{t.y},new double[]{t.z},End.NOWHERE,Double.MAX_VALUE);
        cost[start]=0;from[start]=-1;kind[start]|=8;push(start,0);
        Arrays.fill(from,-2);from[start]=-1;
        int found=-1,best=start;double nearest=Double.MAX_VALUE;End end=End.NOWHERE;
        while(count>0){
            int n=pop();
            // The cheapest thing left is to end here: at the target, short of it on good ground, or by exploring on.
            if((n&ENDS)!=0){found=n&~ENDS;end=(kind[found]&7)==5 || edge(found)?End.EDGE:t.land?End.LANDING:End.TARGET;break;}
            int j=n%NY,k=n/NY%NZ,i=n/NY/NZ;
            if((kind[n]&8)!=0 && n!=start)continue;
            kind[n]|=8;
            if(++settled>MOST)break;
            int x=bx(i),y=by(j),z=bz(k),what=kind[n]&7;
            double left=Math.hypot(x+.5-t.toX,z+.5-t.toZ);
            if(what==5 || edge(n)){push(n|ENDS,(float)(cost[n]+1.15*left+60));continue;}
            if(left<=FAR && (!t.land || landing(eye,x,y,z,t.refused)!=null))push(n|ENDS,(float)(cost[n]+shortBy(left,t.land)));
            if(left<nearest){nearest=left;best=n;}
            for(int a=-1;a<=1;a++)for(int b=-1;b<=1;b++)for(int c=-1;c<=1;c++){
                if(a==0 && b==0 && c==0 || j+b<0 || j+b>=NY)continue;
                int m=index(i+a,j+b,k+c);
                if((kind[m]&8)!=0)continue;
                int v=kind(eye,i+a,j+b,k+c);
                if(v==1)continue;
                int turns=Math.abs(a)+Math.abs(b)+Math.abs(c);
                // Between diagonal points the open boxes don't overlap fully: look at the middle too.
                if(turns>1 && v!=5 && v!=4 && !eye.open(x+a*2-1,y+b*2-1,z+c*2-1,x+a*2+1,y+b*2+1,z+c*2+1))continue;
                double step=STEP*(turns==1?1:turns==2?1.4142:1.7321);
                double w=v==2?8:v==3?2:1;
                int ny=by(j+b);
                if(ny<42)w+=(42-ny)*0.08;
                if(ny>116)w+=0.5;
                if(b>0)w+=a==0 && c==0?1.2:0.35;else if(b<0 && a==0 && c==0)w+=0.8;
                if(known.get(m))w*=0.85;
                w+=4*hard[m];
                float g=(float)(cost[n]+step*w);
                if(from[m]!=-2 && g>=cost[m])continue;
                cost[m]=g;from[m]=n;
                push(m,(float)(g+1.15*Math.hypot(bx(i+a)+.5-t.toX,bz(k+c)+.5-t.toZ)));
            }
        }
        // Cut short, the way towards the nearest point is still worth flying.
        if(found<0){found=best;end=settled>MOST?End.EDGE:End.NOWHERE;}
        double total=cost[found]+1.15*Math.hypot(bx(found/NY/NZ)+.5-t.toX,bz(found/NY%NZ)+.5-t.toZ);
        return trace(eye,t,found,end,total);
    }
    /** At the rim of the searched box, beyond which the way goes on unseen. */
    private static boolean edge(int n){int k=n/NY%NZ,i=n/NY/NZ;return i==0 || k==0 || i==NX-1 || k==NZ-1;}
    /** The usable point nearest to a place inside the caves, or -1. */
    private int entry(CaveMap.Eye eye,double x,double y,double z){
        // Right beside a wall there is no room for the usual margin.
        int n=entry(eye,x,y,z,0.4);
        return n>=0?n:entry(eye,x,y,z,0.05);
    }
    private int entry(CaveMap.Eye eye,double x,double y,double z,double pad){
        int best=-1;double d=Double.MAX_VALUE;
        int i0=((int)Math.floor(x)-ox)/STEP,j0=(int)Math.floor(y)/STEP,k0=((int)Math.floor(z)-oz)/STEP;
        for(int r=1;r<=3 && best<0;r++)
            for(int i=i0-r;i<=i0+r;i++)for(int j=Math.max(0,j0-r);j<=Math.min(NY-1,j0+r);j++)for(int k=k0-r;k<=k0+r;k++){
                int v=kind(eye,i,j,k);
                if(v==1 || v==5)continue;
                double e=sq(bx(i)+.5-x)+sq(by(j)+.2-y)+sq(bz(k)+.5-z)+(v==2?30:0);
                if(e<d && clear(eye,x,y+0.3,z,bx(i)+.5,by(j)+.2,bz(k)+.5,pad)){d=e;best=index(i,j,k);}
            }
        return best;
    }
    /** Good ground at most 14 blocks under a point, that no landing was refused at: its {x, y, z}. */
    static int[] landing(CaveMap.Eye eye,int x,int y,int z,List<int[]> refused){
        int g=eye.ground(x,y,z,14);
        if(g<0 || !eye.calm(x,g,z))return null;
        for(int[] r:refused)if(Math.abs(r[0]-x)<=12 && Math.abs(r[2]-z)<=12 && Math.abs(r[1]-g)<=12)return null;
        return new int[]{x,g,z};
    }
    /** Can a box this much wider than the glider be moved in a straight line? */
    static boolean clear(CaveMap.Eye eye,double x,double y,double z,double a,double b,double c,double pad){
        double l=Math.sqrt(sq(a-x)+sq(b-y)+sq(c-z));int n=Math.max(1,(int)Math.ceil(l/0.5));
        for(int i=0;i<=n;i++){
            double s=(double)i/n;
            if(!eye.free(x+(a-x)*s,y+(b-y)*s-pad,z+(c-z)*s,Glide.HALF+pad,Glide.HEIGHT+2*pad))return false;
        }
        return true;
    }
    /** From the end back to the start, then straightened where there is room, with points two blocks apart. */
    private Way trace(CaveMap.Eye eye,Task t,int found,End end,double total){
        var list=new ArrayList<double[]>();
        for(int n=found;n>=0;n=from[n])list.add(new double[]{bx(n/NY/NZ)+.5,by(n%NY)+.2,bz(n/NY%NZ)+.5});
        Collections.reverse(list);
        list.add(0,new double[]{t.x,t.y,t.z});
        // The unexplored end can't be checked, so the way stops before it.
        if(end==End.EDGE && list.size()>2)list.remove(list.size()-1);
        var kept=new ArrayList<double[]>();kept.add(list.get(0));
        for(int i=0;i<list.size()-1;){
            int far=i+1;
            for(int j=Math.min(list.size()-1,i+14);j>i+1;j--){
                double[] a=list.get(i),b=list.get(j);
                if(clear(eye,a[0],a[1],a[2],b[0],b[1],b[2],2.2)){far=j;break;}
            }
            kept.add(list.get(far));i=far;
        }
        var fine=new ArrayList<double[]>();fine.add(kept.get(0));
        for(int i=1;i<kept.size();i++){
            double[] a=kept.get(i-1),b=kept.get(i);
            double l=Math.sqrt(sq(b[0]-a[0])+sq(b[1]-a[1])+sq(b[2]-a[2]));int n=Math.max(1,(int)Math.round(l/2));
            for(int s=1;s<=n;s++)fine.add(new double[]{a[0]+(b[0]-a[0])*s/n,a[1]+(b[1]-a[1])*s/n,a[2]+(b[2]-a[2])*s/n});
        }
        // Round the corners where the rounded line is still clear.
        for(int pass=0;pass<6;pass++)for(int i=1;i<fine.size()-1;i++){
            double[] a=fine.get(i-1),b=fine.get(i),c=fine.get(i+1);
            double x=(a[0]+2*b[0]+c[0])/4,y=(a[1]+2*b[1]+c[1])/4,z=(a[2]+2*b[2]+c[2])/4;
            if(eye.free(x,y-1.2,z,Glide.HALF+1.2,Glide.HEIGHT+2.4)){b[0]=x;b[1]=y;b[2]=z;}
        }
        int n=fine.size();double[] x=new double[n],y=new double[n],z=new double[n];
        for(int i=0;i<n;i++){x[i]=fine.get(i)[0];y[i]=fine.get(i)[1];z[i]=fine.get(i)[2];}
        return new Way(x,y,z,end,total);
    }
}
