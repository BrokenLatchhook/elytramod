package cruise.api;

import cruise.ApiBridge;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Public API for other client mods: start, stop and watch cruises, routes, holds, airshows and evacuations,
 * and read or change Elytra Cruise's settings.
 *
 * <p>Elytra Cruise is client-side only. Before touching this class, check that it is installed:
 * {@code FabricLoader.getInstance().isModLoaded("cruise")}, then {@link #isAvailable()}.
 *
 * <p>Threading: every method must be called on the Minecraft client thread (a tick event, a client
 * command, a screen callback, or a task given to {@code MinecraftClient.execute}). Calls from any other
 * thread throw {@link IllegalStateException}. Listeners are also called on the client thread.
 *
 * <p>Actions return a {@link Result} instead of throwing when the game refuses them (not in a world,
 * already flying, missing rockets, no clear launch and so on). The message is the same text the
 * cruise panel would show. Arguments out of range throw {@link IllegalArgumentException}.
 *
 * <p>This class uses no Minecraft types, so code written against it works on every Minecraft
 * version Elytra Cruise is built for.
 */
public final class CruiseApi {
    private CruiseApi(){}

    /** Bumped when this API changes in a way callers can detect. */
    public static final int API_VERSION=2;
    /** Minecraft's world border limit for X and Z. */
    public static final int MAX_COORDINATE=29999984;
    /** The most points a route may have, as in the map planner. */
    public static final int MAX_ROUTE_POINTS=512;

    /** What Elytra Cruise is doing. */
    public enum Mode {
        /** Not flying. */
        IDLE,
        /** Flying to a single X / Z target, then landing. */
        CRUISE,
        /** Flying a multi-point route, then landing at the last point. */
        ROUTE,
        /** Flying to a hold point or circling it, until told to land. Since API version 2. */
        HOLD,
        /** Aerobatics over the start point, or landing after them. */
        AIRSHOW,
        /** Escaping a fight, or landing after the escape. */
        EVACUATION,
        /** Landing for, doing, or taking off after a pitstop. */
        PITSTOP
    }

    /** The outcome of an action. {@code message} explains a refusal, or describes what started. */
    public record Result(boolean ok,String message){
        static Result ok(String message){return new Result(true,message);}
        static Result fail(String message){return new Result(false,message);}
    }

    /** A block X / Z position. */
    public record Waypoint(int x,int z){
        public Waypoint{
            if(Math.abs((long)x)>MAX_COORDINATE || Math.abs((long)z)>MAX_COORDINATE)
                throw new IllegalArgumentException("Coordinates must be within ±"+MAX_COORDINATE+": "+x+", "+z);
        }
    }

    /** Flight events. Every method has an empty default, so implement only what you need. */
    public interface Listener {
        /**
         * A flight started: a cruise, route, hold, airshow or evacuation. An evacuation can take over a flight that
         * is already running, so a second {@code started} may come without a {@code stopped} in between.
         * Holding in the middle of a cruise or route sends no event; {@link #mode()} changes to HOLD and back.
         */
        default void started(Mode mode){}
        /** The flight ended, with the reason shown to the player (for example "Landed" or "Manual stop"). */
        default void stopped(String reason){}
    }

    private static final CopyOnWriteArrayList<Listener> listeners=new CopyOnWriteArrayList<>();

    // ---- State ----

    /** Whether Elytra Cruise has finished loading and the API can be used. */
    public static boolean isAvailable(){return ApiBridge.ready();}
    /** Whether any flight is running (cruise, route, hold, airshow, evacuation or pitstop). */
    public static boolean isActive(){check();return ApiBridge.active();}
    /** What Elytra Cruise is doing now. */
    public static Mode mode(){check();return ApiBridge.mode();}
    /**
     * The internal flight stage, for display or logging: JUMP, CLIMB, ROUTE, DESCEND, ESCAPE, DEPART,
     * PITSTOP, NETHER (under the Nether roof), EVACUATE, or IDLE. Not a stable contract; use {@link #mode()} for logic.
     */
    public static String stage(){check();return ApiBridge.stage();}
    /** The latest status line, as shown at the bottom of the cruise panel. */
    public static String status(){check();return ApiBridge.status();}
    /** Where the current flight is heading: the next route point, or the landing spot. Empty while idle, in an airshow or an evacuation. */
    public static Optional<Waypoint> destination(){
        check();
        int[] d=ApiBridge.destination();
        return d==null?Optional.empty():Optional.of(new Waypoint(d[0],d[1]));
    }
    /** The route being flown, or an empty list for a single-target cruise or while idle. */
    public static List<Waypoint> route(){
        check();
        var out=new ArrayList<Waypoint>();
        for(int[] p:ApiBridge.route())out.add(new Waypoint(p[0],p[1]));
        return List.copyOf(out);
    }
    /** Index into {@link #route()} of the point being flown to, or -1 without a route. */
    public static int routeLeg(){check();return ApiBridge.routeLeg();}

    // ---- Actions ----

    /** Takes off (or continues a glide), flies to X / Z and lands there, with pitstops as needed. Same as the panel's Start cruise. */
    public static Result startCruise(int x,int z){
        check();
        var target=new Waypoint(x,z);
        return result(ApiBridge.cruise(target.x(),target.z()));
    }
    /** Flies a route point by point and lands at the last point. Same as flying a plan from the map planner. */
    public static Result flyRoute(List<Waypoint> points){
        check();
        Objects.requireNonNull(points,"points");
        if(points.isEmpty() || points.size()>MAX_ROUTE_POINTS)
            throw new IllegalArgumentException("A route needs 1 to "+MAX_ROUTE_POINTS+" points");
        int[][] plan=new int[points.size()][];
        for(int i=0;i<plan.length;i++){
            var p=Objects.requireNonNull(points.get(i),"route point");
            plan[i]=new int[]{p.x(),p.z()};
        }
        return result(ApiBridge.route(plan));
    }
    /**
     * Takes off (or continues a glide), flies to X / Z and circles there until {@link #endHold()}, a stop, or
     * rockets run low, which lands it. Same as the panel's Hold. Since API version 2.
     */
    public static Result startHold(int x,int z){
        check();
        var target=new Waypoint(x,z);
        return result(ApiBridge.hold(target.x(),target.z()));
    }
    /** Circles above the player's position, taking off if needed. In a cruise or route it interrupts it; see {@link #continueFlight()}. Since API version 2. */
    public static Result holdHere(){check();return result(ApiBridge.holdHere());}
    /** Stops circling and lands at the hold point, like pressing the cruise key while holding. Since API version 2. */
    public static Result endHold(){check();return result(ApiBridge.endHold());}
    /** Stops circling and flies on with the cruise or route {@link #holdHere()} interrupted. Since API version 2. */
    public static Result continueFlight(){check();return result(ApiBridge.flyOn());}
    /** Whether a route in this world and dimension was stopped before it landed at its end. Since API version 2. */
    public static boolean canResumeRoute(){check();return ApiBridge.canResume();}
    /** Flies the unfinished route on from the nearest part that is left. Same as the panel's Resume. Since API version 2. */
    public static Result resumeRoute(){check();return result(ApiBridge.resume());}
    /** Aerobatics over the player's position, then a landing near it. Same as the panel's Airshow. */
    public static Result startAirshow(){check();return result(ApiBridge.airshow());}
    /** Ends a running airshow and lands near its start, like pressing the cruise key during one. */
    public static Result endAirshow(){check();return result(ApiBridge.endAirshow());}
    /**
     * Evacuates now: takes off or boosts, dodges hazards, flies far from non-friends and lands.
     * Takes over any flight in progress. Same as /elyevac.
     */
    public static Result evacuate(){check();return result(ApiBridge.evacuate());}
    /**
     * Stops any flight and hands control back to the player, like pressing the cruise key.
     * @param note shown after "Manual stop •" in the stop message; may be null
     */
    public static Result stop(String note){check();return result(ApiBridge.stop(note));}

    // ---- Events ----

    /** Adds a listener for flight events. Adding the same listener twice has no effect. */
    public static void addListener(Listener listener){
        Objects.requireNonNull(listener,"listener");
        listeners.addIfAbsent(listener);
    }
    public static void removeListener(Listener listener){listeners.remove(listener);}

    // ---- Flight settings (saved to config/elytra-cruise-flight.properties, except rocketShop and debugOverlay) ----

    /** Cruise height, 100 to 700 (default 320). Below 320 the flight follows terrain. */
    public static int cruiseAltitude(){check();return ApiBridge.cruiseAltitude();}
    /** Sets the cruise height for the next flight. Returns false while flying. */
    public static boolean setCruiseAltitude(int y){
        check();
        range("Cruise altitude",y,100,700);
        return ApiBridge.setCruiseAltitude(y);
    }
    /** Whether flights use Riptide trident boosts in rain and water, with rockets as backup. */
    public static boolean riptide(){check();return ApiBridge.riptide();}
    /** Turns Riptide mode on or off for the next flight. Returns false while flying. */
    public static boolean setRiptide(boolean on){check();return ApiBridge.setRiptide(on);}
    /** Whether rockets are fired more often for more speed. Can change mid-flight. */
    public static boolean turbo(){check();return ApiBridge.turbo();}
    public static void setTurbo(boolean on){check();ApiBridge.setTurbo(on);}
    /** Whether cruising turns with mouse-like motion. Can change mid-flight. */
    public static boolean humanize(){check();return ApiBridge.humanize();}
    public static void setHumanize(boolean on){check();ApiBridge.setHumanize(on);}
    /**
     * Whether rockets are bought with /shop in flight when low (once per flight). The panel turns this off
     * when it closes while idle, as it does for its own toggle.
     */
    public static boolean rocketShop(){check();return ApiBridge.rocketShop();}
    public static void setRocketShop(boolean on){check();ApiBridge.setRocketShop(on);}
    /** The rocket count at or below which the rocket shop buys, 1 to 999. */
    public static int restockAt(){check();return ApiBridge.restockAt();}
    public static void setRestockAt(int rockets){check();range("Restock amount",rockets,1,999);ApiBridge.setRestockAt(rockets);}
    /** Blocks between a hold point and the circle around it, 48 to 200 (default 80). Since API version 2. */
    public static int holdRadius(){check();return ApiBridge.holdRadius();}
    /** Sets the circle radius for the next hold. Since API version 2. */
    public static void setHoldRadius(int blocks){check();range("Hold radius",blocks,48,200);ApiBridge.setHoldRadius(blocks);}
    /** Whether the planner's debug overlay is drawn while flying. */
    public static boolean debugOverlay(){check();return ApiBridge.debugOverlay();}
    public static void setDebugOverlay(boolean on){check();ApiBridge.setDebugOverlay(on);}

    // ---- Friends and player retreat (saved to config/elytra-cruise-friends.txt) ----

    /** Trusted players, lower case. Evacuation and player retreat ignore them. */
    public static Set<String> friends(){check();return Set.copyOf(ApiBridge.friends());}
    /**
     * Replaces the trusted players and saves them. Names are Minecraft usernames (letters, digits, _; up to 16)
     * and are stored in lower case. Returns false if the file could not be written.
     */
    public static boolean setFriends(Collection<String> names){
        check();
        Objects.requireNonNull(names,"names");
        var clean=new TreeSet<String>();
        for(String name:names)clean.add(username(name));
        return ApiBridge.saveFriends(ApiBridge.playerRetreat(),ApiBridge.disconnectAfter(),clean);
    }
    /** Adds one trusted player and saves. Returns false if the file could not be written. */
    public static boolean addFriend(String name){
        check();
        var next=new TreeSet<>(ApiBridge.friends());next.add(username(name));
        return ApiBridge.saveFriends(ApiBridge.playerRetreat(),ApiBridge.disconnectAfter(),next);
    }
    /** Removes one trusted player and saves. Returns false if the file could not be written. */
    public static boolean removeFriend(String name){
        check();
        var next=new TreeSet<>(ApiBridge.friends());next.remove(username(name));
        return ApiBridge.saveFriends(ApiBridge.playerRetreat(),ApiBridge.disconnectAfter(),next);
    }
    /** Whether a landing or pitstop retreats from any non-friend within 96 blocks. */
    public static boolean playerRetreat(){check();return ApiBridge.playerRetreat();}
    public static boolean setPlayerRetreat(boolean on){
        check();return ApiBridge.saveFriends(on,ApiBridge.disconnectAfter(),new TreeSet<>(ApiBridge.friends()));
    }
    /** Whether to leave the server after four landing attempts in a row are abandoned. */
    public static boolean disconnectAfterFailedLandings(){check();return ApiBridge.disconnectAfter();}
    public static boolean setDisconnectAfterFailedLandings(boolean on){
        check();return ApiBridge.saveFriends(ApiBridge.playerRetreat(),on,new TreeSet<>(ApiBridge.friends()));
    }

    // ---- Pitstops (saved to config/elytra-cruise-pitstop.properties) ----

    /** Elytra durability left that starts a pitstop, 60 to 300. */
    public static int pitstopDurability(){check();return ApiBridge.pitDurability();}
    public static void setPitstopDurability(int durability){
        check();range("Pitstop durability",durability,60,300);ApiBridge.setPitDurability(durability);
    }
    /** Hunger (out of 20) that starts a pitstop, 1 to 14, or 0 to ignore hunger. */
    public static int pitstopHunger(){check();return ApiBridge.pitHunger();}
    public static void setPitstopHunger(int hunger){check();range("Pitstop hunger",hunger,0,14);ApiBridge.setPitHunger(hunger);}
    /** Whether pitstops buy Bottles o' Enchanting with /shop when none are left. */
    public static boolean pitstopShop(){check();return ApiBridge.pitShop();}
    public static void setPitstopShop(boolean on){check();ApiBridge.setPitShop(on);}
    /** With the pitstop shop on: buy food when there is none safe to eat. */
    public static boolean pitstopBuyFood(){check();return ApiBridge.pitFood();}
    public static void setPitstopBuyFood(boolean on){check();ApiBridge.setPitFood(on);}
    /** With the pitstop shop on: buy a stack of rockets when under 128. */
    public static boolean pitstopBuyRockets(){check();return ApiBridge.pitRockets();}
    public static void setPitstopBuyRockets(boolean on){check();ApiBridge.setPitRockets(on);}
    /** After a pitstop, take off and continue the route (true) or stay landed (false). */
    public static boolean pitstopResume(){check();return ApiBridge.pitResume();}
    public static void setPitstopResume(boolean on){check();ApiBridge.setPitResume(on);}

    // ---- Called by Elytra Cruise ----

    /** Internal: tells listeners a flight started. */
    public static void fireStarted(Mode mode){
        for(var l:listeners){
            try{l.started(mode);}
            catch(RuntimeException e){System.err.println("[Cruise] API listener failed on start: "+e);}
        }
    }
    /** Internal: tells listeners a flight stopped. */
    public static void fireStopped(String reason){
        for(var l:listeners){
            try{l.stopped(reason);}
            catch(RuntimeException e){System.err.println("[Cruise] API listener failed on stop: "+e);}
        }
    }

    // ---- Helpers ----

    private static void check(){
        if(!ApiBridge.ready())throw new IllegalStateException("Elytra Cruise has not finished loading");
        if(!ApiBridge.onClientThread())throw new IllegalStateException("Call CruiseApi on the Minecraft client thread");
    }
    private static Result result(String[] r){return r[0]==null?Result.ok(r[1]):Result.fail(r[0]);}
    private static void range(String what,int value,int min,int max){
        if(value<min || value>max)throw new IllegalArgumentException(what+" must be "+min+" to "+max+": "+value);
    }
    private static String username(String name){
        Objects.requireNonNull(name,"name");
        String clean=name.trim().toLowerCase(Locale.ROOT);
        if(!clean.matches("[a-z0-9_]{1,16}"))throw new IllegalArgumentException("Not a Minecraft username: "+name);
        return clean;
    }
}
