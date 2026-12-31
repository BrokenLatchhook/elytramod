package cruise;

import java.nio.file.*;
import java.util.*;

/** Where a stopped route is picked up again, and the files for unfinished routes and flight settings. */
class ResumeTest {
    static List<int[]> points(int... xz){
        var out=new ArrayList<int[]>();
        for(int i=0;i<xz.length;i+=2)out.add(new int[]{xz[i],xz[i+1]});
        return out;
    }
    static boolean refused(Path file,String text)throws Exception{
        Files.writeString(file,text);
        try{Resume.load(file);return false;}catch(java.io.IOException e){return true;}
    }
    public static void main(String[] args)throws Exception{
        var line=points(0,0,1000,0,2000,0,3000,0,4000,0);
        // Stopped on the way to a point: that point is still next, here or a little off the route.
        assert new Resume("a",2,line).next(1500,0)==2;
        assert new Resume("a",2,line).next(1500,300)==2;
        // Flown back past earlier points: they don't come back.
        assert new Resume("a",2,line).next(-500,0)==2;
        // Further along by hand: skip what was passed.
        assert new Resume("a",2,line).next(3400,20)==4;
        assert new Resume("a",0,line).next(-200,50)==0 && new Resume("a",0,line).next(1700,0)==2;
        assert new Resume("a",4,line).next(0,0)==4 && new Resume("a",0,points(5,5)).next(900,900)==0;
        // Out and back, and lanes side by side: never jumps to the return leg while beside the outbound one.
        var back=points(0,0,3000,0,3000,48,0,48);
        for(int x=0;x<=3000;x+=50)for(int z=-60;z<=60;z+=10)assert new Resume("a",1,back).next(x,z)==1:x+" "+z;
        // Repeated points don't divide by zero.
        assert new Resume("a",0,points(7,7,7,7,7,7)).next(1,1)==0;
        // Every answer is a point that is left, and never farther than the current leg.
        var rng=new Random(4);
        for(int k=0;k<20000;k++){
            int n=1+rng.nextInt(12);int[] xz=new int[2*n];
            for(int i=0;i<2*n;i++)xz[i]=rng.nextInt(4000)-2000;
            var r=new Resume("a",rng.nextInt(n),points(xz));
            int next=r.next(rng.nextInt(6000)-3000,rng.nextInt(6000)-3000);
            assert next>=r.leg() && next<n;
        }
        System.out.println("Resume point checks passed");

        var dir=Files.createTempDirectory("cruise");
        var file=dir.resolve("config").resolve("route.txt");
        assert Resume.load(file)==null;
        var saved=new Resume("play.example.net\n ResourceKey[a / b]",3,points(-29999984,29999984,5,-6,7,8,9,10));
        saved.save(file);
        var loaded=Resume.load(file);
        assert loaded.place().equals("play.example.net ResourceKey[a / b]") && loaded.place().equals(saved.place());
        assert loaded.leg()==3 && loaded.points().size()==4 && loaded.points().get(0)[0]==-29999984 && loaded.points().get(3)[1]==10;
        assert loaded.at(99).leg()==3 && loaded.at(1).leg()==1;
        assert refused(file,"") && refused(file,"a\n1") && refused(file,"a\nx\n1,2") && refused(file,"a\n0\n1") && refused(file,"a\n0\n30000000,0") && refused(file,"a\n0\n1,z");
        var many=new StringBuilder("a\n0\n");
        for(int i=0;i<513;i++)many.append("1,1\n");
        assert refused(file,many.toString());
        System.out.println("Unfinished route file checks passed");

        var prefs=dir.resolve("config").resolve("flight.properties");
        assert Prefs.load(prefs).equals(Prefs.USUAL) && Prefs.USUAL.altitude()==320 && Prefs.USUAL.restock()==20;
        var mine=new Prefs(455,true,true,true,64,120,true,true);
        mine.save(prefs);assert Prefs.load(prefs).equals(mine);
        // Values out of range are pulled in, unreadable ones fall back one by one.
        assert new Prefs(5,false,false,false,0,1,false,true).equals(new Prefs(100,false,false,false,1,Loiter.MIN,false,true));
        Files.writeString(prefs,"altitude=abc\nturbo=TRUE\nrestock=99999\nholdRadius= 60 \n");
        assert Prefs.load(prefs).equals(new Prefs(320,true,false,false,999,60,false,false));
        Files.writeString(prefs,"altitude=\\u00zz");
        boolean damaged=false;
        try{Prefs.load(prefs);}catch(java.io.IOException e){damaged=true;}
        assert damaged;
        System.out.println("Flight settings file checks passed");
    }
}
