package cruise;
import java.util.Random;
class Flight21 {
 public static void main(String[] args){
    for(int level:new int[]{100,150,200,240,280}){
        LowRoute route=new LowRoute(level);
        Corridor.Surface wall=(x,z)->z>=24 && z<=38?level+17:60;
        assert Float.isNaN(route.choose(wall,0,level,0,2,0,0));
        int roof=route.clearance(wall,0,0,0,0,2);
        assert roof==level+29;
        route.updateHeight(roof);
        assert Float.isFinite(route.choose(wall,0,roof,0,2,0,0));
        assert route.clearance(wall,0,40,0,0,2)==roof;
        for(int i=0;i<20;i++)route.updateHeight(route.clearance(wall,0,60,0,0,2));
        assert route.desiredY==level;
    }
    for(int seed=0;seed<100;seed++){
        var mouse=new MouseAim(new Random(seed));
        double yaw=137,pitch=-20,s=seed/99.0,unit=1.2*Math.pow(.2+.6*s,3);
        int pauses=0;
        for(int t=0;t<120;t++){
            mouse.step(yaw,pitch,s);
            assert Math.abs(mouse.x/unit-Math.rint(mouse.x/unit))<1e-6;
            if(mouse.x==0 && Math.abs(yaw)>8)pauses++;
            yaw-=mouse.x;pitch-=mouse.y;
        }
        assert Math.abs(yaw)<.7 && Math.abs(pitch)<.7 && pauses>0;
        mouse.reset();assert mouse.x==0 && mouse.y==0;
    }
    System.out.println("Clearance, descent, mouse strokes, pauses and sensitivity checks passed");
 }
}
