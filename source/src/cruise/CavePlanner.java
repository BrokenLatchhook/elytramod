package cruise;

/** Looks for ways through the caves on a thread of its own, so that a long search never holds up the game. */
final class CavePlanner implements CaveFlight.Planner {
    private final CavePath path=new CavePath();
    private final CaveMap.Eye eye;
    private final Object lock=new Object();
    private CavePath.Task task;private CavePath.Way found;private boolean working,closed;
    /** When the next search may start: a long one is followed by a longer pause, to leave the processor to the game. */
    private long rested=System.nanoTime();
    CavePlanner(CaveMap map){
        eye=map.new Eye();
        var t=new Thread(this::work,"Elytra Cruise caves");
        t.setDaemon(true);t.start();
    }
    private void work(){
        while(true){
            CavePath.Task next;
            synchronized(lock){
                while(task==null && !closed)try{lock.wait();}catch(InterruptedException e){return;}
                if(closed)return;
                next=task;task=null;
            }
            CavePath.Way way=null;
            long began=System.nanoTime();
            // Whatever goes wrong, the thread must live on: without it the flight has no way.
            try{way=path.find(eye,next);}
            catch(Throwable e){System.err.println("[Cruise] Cave path: "+e);}
            finally{synchronized(lock){long now=System.nanoTime();found=way;working=false;rested=now+Math.min(1_500_000_000L,3*(now-began));}}
        }
    }
    public void ask(CavePath.Task next){synchronized(lock){task=next;found=null;working=true;lock.notify();}}
    public boolean busy(){synchronized(lock){return working || System.nanoTime()-rested<0;}}
    public CavePath.Way poll(){synchronized(lock){if(working)return null;var w=found;found=null;return w;}}
    /** Ends the thread; a search under way is thrown away. */
    void close(){synchronized(lock){closed=true;task=null;lock.notify();}}
}
