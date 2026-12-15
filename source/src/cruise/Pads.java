package cruise;

import java.util.List;

/** Landing-site search, shared by the game and the offline sweep. */
final class Pads {
    /** A chosen site: block X, Z, the Y the feet rest at, and whether it is a water landing. */
    record Site(int x,int z,int y,boolean water){}

    /** Nearest safe site within 32 blocks of the destination, with room for the approach. */
    static Site find(Ground w,int destX,int destZ,double playerY,boolean emergency,List<Rules.Exclusion> rejected){
        Trace.begin(destX,destZ,54,true);
        int poolX=0,poolZ=0,poolY=0,padX=0,padZ=0,padY=0;
        boolean water=false;
        double bestScore=Double.POSITIVE_INFINITY;
        for(int r=0;r<=32 && r<=bestScore;r++)for(int i=-r;i<=r;i++)for(int j=-r;j<=r;j++){
            if(Math.max(Math.abs(i),Math.abs(j))!=r)continue;
            if(Trace.on)Trace.site(destX+i,destZ+j,w.top(destX+i,destZ+j),4);
            int a=destX+i,b=destZ+j;
            if(!Rules.candidate(i,j,a,b,rejected))continue;
            int y=w.top(a,b);
            if(y>playerY-(emergency?0:180))continue;
            if(!w.safe(a,b,y)){
                if(!water && w.pool(a,b,y) && Corridor.direction(w,a,b,y,320)>=0){
                    Trace.site(a,b,y,5);water=true;poolX=a;poolZ=b;poolY=y;
                }
                continue;
            }
            Trace.site(a,b,y,5);
            // Prefer room for drift but never require a flat neighborhood.
            double score=Math.hypot(i,j);
            for(int u=-1;u<=1;u++)for(int v=-1;v<=1;v++){
                if(u==0 && v==0)continue;
                int other=w.top(a+u,b+v);
                if(other>y)score+=1.5;
                else if(other<y-1 || !w.safe(a+u,b+v,other))score+=0.6;
                else if(other!=y)score+=0.2;
            }
            if(score<bestScore && Corridor.direction(w,a,b,y,320)>=0){bestScore=score;padX=a;padZ=b;padY=y;}
        }
        if(Double.isFinite(bestScore)){Trace.site(padX,padZ,padY,6);return new Site(padX,padZ,padY,false);}
        if(!water)return null;
        Trace.site(poolX,poolZ,poolY,6);
        return new Site(poolX,poolZ,poolY,true);
    }

    /** A new destination 33 to 159 blocks out when nothing within 32 blocks works. */
    static int[] redirect(Ground w,int destX,int destZ,List<Rules.Exclusion> rejected){
        Trace.begin(destX,destZ,162,true);
        for(int r=33;r<=159;r+=3)for(int i=-r;i<=r;i+=3)for(int j=-r;j<=r;j+=Math.abs(i)==r?3:2*r){
            if(Math.max(Math.abs(i),Math.abs(j))!=r)continue;
            if(Trace.on)Trace.site(destX+i,destZ+j,w.top(destX+i,destZ+j),4);
            int a=destX+i,b=destZ+j,y=w.top(a,b);
            if(!Rules.candidate(0,0,a,b,rejected) || !(w.safe(a,b,y) || w.pool(a,b,y)))continue;
            if(Corridor.direction(w,a,b,y,320)<0)continue;
            Trace.site(a,b,y,6);
            return new int[]{a,b};
        }
        return null;
    }
}
