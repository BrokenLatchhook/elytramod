package cruise;
import java.util.*;
import xaero.common.XaeroMinimapSession;
class Points {
    static List<Cruise.Point> load(){
        List<Cruise.Point> points=new ArrayList<>();
        var hud=XaeroMinimapSession.getCurrentSession();
        if(hud==null || hud.getMinimapProcessor()==null)return points;
        var session=hud.getMinimapProcessor().getSession();
        if(session==null)return points;
        var world=session.getWorldManager().getCurrentWorld();
        if(world==null)return points;
        for(var set:world.getIterableWaypointSets()){
            for(var w:set.getWaypoints()){
                points.add(new Cruise.Point(set.getName()+" / "+w.getName(),w.getX(),w.getZ()));
            }
        }
        points.sort(Comparator.comparing(Cruise.Point::name,String.CASE_INSENSITIVE_ORDER));
        return points;
    }
}
