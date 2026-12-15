package cruise;

import java.util.Set;

/**
 * Which mobs are a real danger to a landing or a pitstop, by entity type id. Free of game types so
 * tests can check it. Mobs that leave a player alone unless provoked (iron golems, endermen, wolves,
 * zombified piglins...) count only while the game shows them aggressive; passive mobs never count.
 */
final class Threat {
    /** Dangerous at any distance the landing checks, and they get a wide berth. */
    static final Set<String> BOSSES=Set.of("wither","ender_dragon");
    /** Attack a player on sight. */
    static final Set<String> HOSTILE=Set.of(
        "zombie","husk","drowned","zombie_villager","skeleton","stray","bogged","wither_skeleton","creeper","witch",
        "pillager","vindicator","evoker","illusioner","ravager","vex","blaze","ghast","magma_cube","slime","phantom",
        "guardian","elder_guardian","silverfish","endermite","hoglin","zoglin","piglin_brute","shulker","warden",
        "breeze","creaking","giant");
    /**
     * Leave a player alone unless provoked (spiders: in daylight; piglins: while gold is worn). A danger
     * only while aggressive, which the game shows once one has picked a target.
     */
    static final Set<String> NEUTRAL=Set.of("spider","cave_spider","enderman","zombified_piglin","piglin",
        "iron_golem","wolf","bee","polar_bear","panda");

    /**
     * @param id          entity type id without namespace
     * @param monster     the game files it as a hostile monster (decides for mobs from other mods)
     * @param aggressive  the game shows it aggressive
     * @param slimeSize   slime size, 0 for anything else
     */
    static boolean dangerous(String id,boolean monster,boolean aggressive,int slimeSize){
        if(BOSSES.contains(id))return true;
        // The smallest slimes do no damage.
        if(id.equals("slime"))return slimeSize>1;
        if(HOSTILE.contains(id))return true;
        if(NEUTRAL.contains(id))return aggressive;
        // Unknown (modded) mobs: only a hostile one that is coming for someone.
        return monster && aggressive;
    }
    static boolean boss(String id){return BOSSES.contains(id);}
}
