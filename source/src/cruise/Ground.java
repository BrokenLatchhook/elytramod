package cruise;

/** What the landing logic may ask about the world. The game and the offline tests both implement it. */
interface Ground extends Nav.Space, Corridor.Surface {
    /** One solid, harmless block to stand on at y-1 with two clear blocks above (Cruise.safeFloor). */
    boolean safe(int x,int z,int y);
    /** A 3 × 3 patch of still water at least two deep (Cruise.pool). */
    boolean pool(int x,int z,int y);
    /** Touching down on the block at y-1 does no harm. */
    boolean soft(int x,int z,int y);
    /** The player box with its feet at y touches water or lava. */
    boolean wet(double x,double y,double z);
}
