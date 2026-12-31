package cruise;

import java.nio.file.*;
import java.time.LocalDateTime;
import java.util.*;

/** The flight log, desktop notifications and Eco mode. Run with -ea; needs only the game-free classes. */
public class AwayTest {
    static final LocalDateTime AT=LocalDateTime.of(2026,12,31,13,5);
    public static void main(String[] args)throws Exception{
        var dir=Files.createTempDirectory("cruise-away");
        log(dir.resolve("config").resolve("log.csv"));flight();notify(args.length>0);eco();
    }
    static void flight(){
        var f=new FlightLog.Flight("play.example.net","Route",100.5,-200.5,64,AT);
        assert f.end("Takeoff needs clear, level ground")==null:"a failed takeoff isn't a flight";
        for(int i=1;i<=400;i++)f.tick(100.5+i*1.5,-200.5,true,64-i/100);
        var e=f.end("Landed");
        assert e.blocks()==600 && e.seconds()==20 && e.rockets()==4:e;
        assert e.started().equals("2026-12-31 13:05") && e.fromX()==100 && e.fromZ()==-201 && e.toX()==700:e;
        // A teleport adds no distance; buying, moving or dropping stacks isn't firing.
        f.tick(9000,9000,true,60);f.tick(9001,9000,true,124);f.tick(9002,9000,true,60);f.tick(9003,9000,true,58);
        e=f.end("Landed");
        assert e.blocks()==603 && e.rockets()==6:e;
        assert e.summary().equals("603 blocks in 0:20 • 6 rockets"):e.summary();
        assert FlightLog.time(3734).equals("1:02:14") && FlightLog.time(59).equals("0:59") && FlightLog.blocks(1).equals("1 block") && FlightLog.blocks(12345).equals("12,345 blocks");
        System.out.println("Flight measuring checks passed");
    }
    static void log(Path file)throws Exception{
        var log=new FlightLog(file);
        log.load();assert log.entries().isEmpty() && log.totals().rate()==0;
        var one=new FlightLog.Entry("2026-12-31 13:05","a \"quoted\", place\nwith lines","Route",1,-2,3,-4,3000,120,18,1,"Landed, \"safely\"");
        var two=new FlightLog.Entry("2026-12-31 14:00","world Test","Hold",0,0,9,9,1000,60,2,0,"");
        log.add(one);log.add(two);
        assert one.place().equals("a \"quoted\", place with lines");
        var again=new FlightLog(file);again.load();
        assert again.entries().equals(List.of(one,two)):again.entries();
        assert Files.readAllLines(file).size()==3 && Files.readAllLines(file).get(0).equals(FlightLog.HEADER);
        // Lines that aren't flights are skipped, and stay in the file.
        Files.write(file,new byte[]{'o','o','p','s',(byte)0xff,'\n','1',',','2','\r','\n','\n'},StandardOpenOption.APPEND);
        Files.writeString(file,"\"x\",\"y\",\"z\",1,2,3,4,-5,6,7,8,\"negative\"\n\"unclosed,1,2\n",StandardOpenOption.APPEND);
        again.load();assert again.entries().equals(List.of(one,two));
        again.add(two);
        var third=new FlightLog(file);third.load();
        var t=third.totals();
        assert t.flights()==3 && t.blocks()==5000 && t.seconds()==240 && t.rockets()==22 && t.longest()==3000 && Math.abs(t.rate()-4.4)<1e-9:t;
        System.out.println("Flight log file checks passed");
    }
    static void notify(boolean send){
        String evil="$(touch x)`id`\"; do shell script \"id\" -- '";
        for(String os:List.of("Mac OS X","Windows 11","Linux","FreeBSD")){
            var c=Notify.command(os,evil,evil);
            // The text appears only as whole arguments, or on Windows not at all.
            for(String part:c)assert part.equals(evil) || !part.contains("touch x"):os+" "+part;
            assert c.contains(evil)==!os.startsWith("Win"):os;
        }
        assert Notify.plain("§6Cruise\n\tstopped\u0007 now",80).equals("Cruise stopped now"):Notify.plain("§6Cruise\n\tstopped\u0007 now",80);
        assert Notify.plain("  ",80).equals(Notify.APP) && Notify.plain("x".repeat(500),80).length()==80;
        System.out.println("Notification checks passed");
        if(send){Notify.send("Elytra Cruise test","Sent by the test program.");try{Thread.sleep(3000);}catch(InterruptedException e){}}
    }
    static void eco(){
        for(int usual:new int[]{10,30,60,144,260}){
            for(boolean away:new boolean[]{false,true})for(boolean flying:new boolean[]{false,true})assert Eco.cap(false,away,flying,usual)==usual:"off changes nothing";
            assert Eco.cap(true,false,false,usual)==usual:"in front and not flying changes nothing";
            assert Eco.cap(true,true,false,usual)==Math.min(usual,20) && Eco.cap(true,true,true,usual)==Math.min(usual,20);
            assert Eco.cap(true,false,true,usual)==Math.min(usual,30);
        }
        long s=1_000_000_000L;
        assert !Eco.due(5*s,5*s-s/2) && Eco.due(5*s,4*s) && Eco.due(-3*s,5*s);
        // Twenty loops a second draw once.
        int drawn=0;long last=-10*s;
        for(int i=0;i<200;i++){long now=i*s/20;if(Eco.due(now,last)){last=now;drawn++;}}
        assert drawn==10:drawn;
        System.out.println("Eco mode checks passed");
    }
}
