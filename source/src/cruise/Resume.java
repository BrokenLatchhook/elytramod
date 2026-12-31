package cruise;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/**
 * The last route that was started and how far it got, so it can be flown on after a stop, a relog or a
 * restart. Free of game types.
 *
 * @param place   the server or world and the dimension the route belongs to
 * @param leg     index of the point the flight was heading for
 * @param points  every point of the route as {x, z}
 */
record Resume(String place,int leg,List<int[]> points){
    /** A later part of the route replaces the one the flight was on only if it is this much closer. */
    static final double CLOSER=64;

    Resume{
        place=clean(place);
        points=List.copyOf(points);
        if(points.isEmpty() || points.size()>512)throw new IllegalArgumentException("Invalid route length");
        leg=Math.max(0,Math.min(points.size()-1,leg));
    }
    /** A place as it is kept in the file: on one line. */
    static String clean(String place){return place.replaceAll("\\s+"," ").strip();}
    Resume at(int next){return new Resume(place,next,points);}

    /**
     * The point to fly to first from x, z: the end of the nearest part of the route not flown yet. Points
     * already passed never come back, and where the route runs close to itself the earlier part wins, so
     * resuming doesn't skip a stretch of an out-and-back route.
     */
    int next(double x,double z){
        int best=leg;
        double nearest=away(leg,x,z);
        for(int i=leg+1;i<points.size();i++){
            double d=away(i,x,z);
            if(d<nearest-CLOSER){nearest=d;best=i;}
        }
        return best;
    }
    /** Distance from x, z to the part of the route that ends at point i. */
    private double away(int i,double x,double z){
        double bx=points.get(i)[0],bz=points.get(i)[1];
        if(i==0)return Math.hypot(bx-x,bz-z);
        double ax=points.get(i-1)[0],az=points.get(i-1)[1],dx=bx-ax,dz=bz-az,l=dx*dx+dz*dz;
        double t=l==0?0:Math.max(0,Math.min(1,((x-ax)*dx+(z-az)*dz)/l));
        return Math.hypot(ax+t*dx-x,az+t*dz-z);
    }

    void save(Path file)throws IOException{
        var rows=new ArrayList<String>();
        rows.add(place);rows.add(""+leg);
        for(int[] p:points)rows.add(p[0]+","+p[1]);
        Files.createDirectories(file.toAbsolutePath().getParent());
        Files.write(file,rows);
    }
    /** The saved route, or null when there is none. */
    static Resume load(Path file)throws IOException{
        if(!Files.exists(file))return null;
        if(Files.size(file)>32768)throw new IOException("Saved route too large");
        var rows=Files.readAllLines(file);
        try{
            var points=new ArrayList<int[]>();
            for(String row:rows.subList(2,rows.size())){
                String[] pair=row.split(",");
                int x=Integer.parseInt(pair[0]),z=Integer.parseInt(pair[1]);
                if(Math.abs((long)x)>29999984 || Math.abs((long)z)>29999984)throw new IOException("Outside world");
                points.add(new int[]{x,z});
            }
            return new Resume(rows.get(0),Integer.parseInt(rows.get(1)),points);
        }catch(RuntimeException e){throw new IOException("Damaged saved route",e);}
    }
}
