package cruise;

import cruise.api.CruiseApi;
import cruise.api.CruiseApi.Mode;
import java.util.*;

/**
 * Internal: connects {@link CruiseApi} to the flight code. Not part of the API; other mods use CruiseApi.
 * Uses no Minecraft types, so port.py copies it unchanged; game calls go through small helpers in Cruise.
 */
public final class ApiBridge {
    private ApiBridge(){}
    private static volatile Thread client;

    /** Called once from Cruise.onInitializeClient, on the client thread. */
    static void init(){client=Thread.currentThread();}
    public static boolean ready(){return client!=null;}
    public static boolean onClientThread(){return Thread.currentThread()==client;}

    static void started(){if(Cruise.active)CruiseApi.fireStarted(mode());}
    static void stopped(String reason){CruiseApi.fireStopped(reason);}

    // ---- State ----
    public static boolean active(){return Cruise.active;}
    public static Mode mode(){
        if(!Cruise.active)return Mode.IDLE;
        if(Cruise.evac || Cruise.evacLanding)return Mode.EVACUATION;
        if(Cruise.airshow || Cruise.showLanding)return Mode.AIRSHOW;
        if(Cruise.stage==Cruise.Stage.PITSTOP || Cruise.pitLanding())return Mode.PITSTOP;
        if(Cruise.holding)return Mode.HOLD;
        return Cruise.route.isEmpty()?Mode.CRUISE:Mode.ROUTE;
    }
    public static String stage(){
        if(!Cruise.active)return "IDLE";
        if(Cruise.evac)return "EVACUATE";
        return Cruise.stage.name();
    }
    public static String status(){return Cruise.status;}
    public static int[] destination(){
        if(!Cruise.active || Cruise.evac || Cruise.airshow)return null;
        return new int[]{Cruise.destX,Cruise.destZ};
    }
    public static List<int[]> route(){
        var out=new ArrayList<int[]>();
        if(!Cruise.active)return out;
        // During a pitstop the route waits in pitRoute.
        var plan=Cruise.pitLanding() || Cruise.stage==Cruise.Stage.PITSTOP?Cruise.pitRoute:Cruise.route;
        for(var p:plan)out.add(new int[]{p.x(),p.z()});
        return out;
    }
    public static int routeLeg(){
        if(!Cruise.active)return -1;
        boolean pit=Cruise.pitLanding() || Cruise.stage==Cruise.Stage.PITSTOP;
        if(pit)return Cruise.pitRoute.isEmpty()?-1:Cruise.pitLeg;
        return Cruise.route.isEmpty()?-1:Cruise.leg;
    }

    // ---- Actions: each returns {error or null, message} ----
    private static String[] fail(String why){return new String[]{why,null};}
    private static String[] ok(String what){return new String[]{null,what};}
    private static String[] idle(){
        if(!Cruise.inGame())return fail("Not in a world");
        if(Cruise.active)return fail("Already flying • stop the current flight first");
        return null;
    }
    private static String[] begin(boolean airshow,List<Cruise.Point> plan,String what){
        var busy=idle();
        if(busy!=null)return busy;
        Cruise.testMode=false;
        Cruise.start(airshow,plan);
        Cruise.netherAsk=null;
        return Cruise.active?ok(what):fail(Cruise.status);
    }
    public static String[] cruise(int x,int z){
        Cruise.x=x;Cruise.z=z;
        return begin(false,List.of(),"Cruising to X "+x+" Z "+z);
    }
    public static String[] route(int[][] points){
        var plan=new ArrayList<Cruise.Point>();
        for(int[] p:points)plan.add(new Cruise.Point("",p[0],p[1]));
        return begin(false,plan,"Flying a route of "+points.length+" points");
    }
    public static String[] airshow(){return begin(true,List.of(),"Airshow started");}
    public static String[] endAirshow(){
        if(!Cruise.active || !Cruise.airshow)return fail("No airshow running");
        Cruise.finishShow();
        return Cruise.active?ok("Airshow finished • landing near start"):fail(Cruise.status);
    }
    public static String[] hold(int x,int z){
        var busy=idle();
        if(busy!=null)return busy;
        Cruise.testMode=false;
        Cruise.holdAt(x,z);
        return Cruise.active?ok("Holding at X "+x+" Z "+z):fail(Cruise.status);
    }
    public static String[] holdHere(){
        if(!Cruise.inGame())return fail("Not in a world");
        if(Cruise.circling())return fail("Already holding");
        if(!Cruise.active)Cruise.testMode=false;
        Cruise.holdHere();
        return Cruise.active && Cruise.holding?ok("Holding here"):fail(Cruise.active?"Can't hold right now":Cruise.status);
    }
    public static String[] endHold(){
        if(!Cruise.circling())return fail("Not holding");
        Cruise.endHold("");
        return ok("Hold ended • landing");
    }
    public static String[] flyOn(){
        if(!Cruise.circling())return fail("Not holding");
        if(!Cruise.heldFlight)return fail("No flight to continue");
        Cruise.flyOn();
        return ok("Flying on");
    }
    public static boolean canResume(){return Cruise.canResume();}
    public static String[] resume(){
        var busy=idle();
        if(busy!=null)return busy;
        Cruise.testMode=false;
        Cruise.resumeRoute();
        Cruise.netherAsk=null;
        return Cruise.active?ok("Resuming route"):fail(Cruise.status);
    }
    public static String[] evacuate(){
        if(!Cruise.inGame())return fail("Not in a world");
        if(Cruise.active && Cruise.evac)return fail("Already evacuating");
        Cruise.evacuate();
        return Cruise.active && Cruise.evac?ok("Evacuating"):fail(Cruise.status);
    }
    public static String[] stop(String note){
        if(!Cruise.active)return fail("Not flying");
        // "Manual" keeps a post-evacuation landing from turning the stop into another evacuation.
        String reason=note==null || note.isBlank()?"Manual stop":"Manual stop • "+note.strip();
        Cruise.stop(reason);
        return ok(reason);
    }

    // ---- Flight settings ----
    public static int cruiseAltitude(){return Cruise.cruiseY;}
    public static boolean setCruiseAltitude(int y){
        if(Cruise.active)return false;
        Cruise.cruiseY=y;Cruise.savePrefs();
        return true;
    }
    public static boolean riptide(){return Cruise.riptide;}
    public static boolean setRiptide(boolean on){
        if(Cruise.active)return false;
        Cruise.riptide=on;Cruise.savePrefs();
        return true;
    }
    public static boolean turbo(){return Cruise.turbo;}
    public static void setTurbo(boolean on){Cruise.turbo=on;Cruise.savePrefs();}
    public static boolean humanize(){return Cruise.humanizer;}
    public static void setHumanize(boolean on){
        if(Cruise.humanizer!=on)Cruise.aimMouse.reset();
        Cruise.humanizer=on;Cruise.savePrefs();
    }
    public static boolean rocketShop(){return Cruise.shop;}
    public static void setRocketShop(boolean on){Cruise.shop=on;}
    public static int restockAt(){return Cruise.limit;}
    public static void setRestockAt(int n){Cruise.limit=n;Cruise.savePrefs();}
    public static int holdRadius(){return Cruise.holdRadius;}
    public static void setHoldRadius(int r){Cruise.holdRadius=r;Cruise.savePrefs();}
    public static boolean debugOverlay(){return Trace.on;}
    public static void setDebugOverlay(boolean on){Trace.on=on;}

    // ---- Friends ----
    public static Set<String> friends(){return Cruise.friends;}
    public static boolean playerRetreat(){return Cruise.playerRetreat;}
    public static boolean disconnectAfter(){return Cruise.disconnectAfter;}
    public static boolean saveFriends(boolean retreat,boolean disconnect,Set<String> names){
        return Cruise.saveFriends(retreat,disconnect,new TreeSet<>(names));
    }

    // ---- Pitstops ----
    public static int pitDurability(){return Cruise.pitDurability;}
    public static void setPitDurability(int v){Cruise.pitDurability=v;Cruise.savePitstop();}
    public static int pitHunger(){return Cruise.pitHunger;}
    public static void setPitHunger(int v){Cruise.pitHunger=v;Cruise.savePitstop();}
    public static boolean pitShop(){return Cruise.pitShop;}
    public static void setPitShop(boolean on){Cruise.pitShop=on;Cruise.savePitstop();}
    public static boolean pitFood(){return Cruise.pitFood;}
    public static void setPitFood(boolean on){Cruise.pitFood=on;Cruise.savePitstop();}
    public static boolean pitRockets(){return Cruise.pitRockets;}
    public static void setPitRockets(boolean on){Cruise.pitRockets=on;Cruise.savePitstop();}
    public static boolean pitResume(){return Cruise.pitResume;}
    public static void setPitResume(boolean on){Cruise.pitResume=on;Cruise.savePitstop();}
}
