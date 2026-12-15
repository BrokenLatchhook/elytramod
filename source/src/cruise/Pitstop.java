package cruise;

import java.util.Set;

/** Pitstop decisions, free of game types so tests can check them. */
final class Pitstop {
    /**
     * Bottles o' Enchanting to throw for this much elytra damage. A bottle drops 3 to 11 XP, 7 on
     * average, and Mending repairs 2 durability per XP point.
     */
    static int bottles(int damage){return damage<=0?0:(damage+13)/14;}

    /**
     * Blocks the elytra can still fly with a margin for the landing: about 25 blocks per durability
     * point (gliding wears 1 point a second), less 60 points for the approach and one retreat.
     */
    static double reach(int left){return Math.max(0,left-60)*25.0;}

    /**
     * Why the flight should stop for a pitstop now, or null. Skipped when the rest of the route is
     * short enough to finish on what is left, so it never lands just short of the destination.
     *
     * @param left       elytra durability left
     * @param trigger    land at or below this durability
     * @param food       hunger bar, 0 to 20
     * @param hunger     land at or below this hunger; 0 never
     * @param remaining  blocks left on the route
     */
    static String due(int left,int trigger,int food,int hunger,double remaining){
        if(left<=trigger && remaining>reach(left))return "elytra at "+left;
        if(hunger>0 && food<=hunger && remaining>2000)return "hunger at "+food;
        return null;
    }

    /** Repaired enough to fly on without landing again right away. */
    static boolean airworthy(int left,int trigger,int max){return left>=Math.min(max-10,trigger+40);}

    /** Worth eating: hungry, or healing needs a fuller bar. */
    static boolean eat(int food,float health,float max){return food<=16 || food<20 && health<max;}

    /** Foods never eaten automatically: harmful, teleporting, or better kept for fights. */
    static final Set<String> AVOID=Set.of("rotten_flesh","spider_eye","poisonous_potato","pufferfish","chorus_fruit",
        "suspicious_stew","chicken","golden_apple","enchanted_golden_apple");
}
