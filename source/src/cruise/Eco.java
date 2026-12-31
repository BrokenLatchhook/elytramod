package cruise;

/**
 * Eco mode: how much the game draws. The flight itself runs on game ticks, 20 a second, so drawing less
 * doesn't change it. View distance stays as it is, because the flight reads the terrain from loaded chunks.
 * Free of game types.
 */
final class Eco {
    private Eco(){}
    /** Loops a second while tabbed out: one for each game tick, so none come late or in bursts. */
    static final int AWAY=20;
    /** Frames a second while flying with the game in front. */
    static final int FLYING=30;
    /** While tabbed out the world is drawn this often, in nanoseconds, so a second screen still shows progress. */
    static final long REDRAW=1_000_000_000L;

    /** The frame limit to use instead of the player's own limit. */
    static int cap(boolean eco,boolean away,boolean flying,int usual){
        if(!eco)return usual;
        return away?Math.min(usual,AWAY):flying?Math.min(usual,FLYING):usual;
    }
    /** Whether a frame while tabbed out is due to be drawn. */
    static boolean due(long now,long drawn){return now-drawn>=REDRAW || now<drawn;}
}
