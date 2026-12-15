package cruise;
import java.util.*;
import xaero.common.XaeroMinimapSession;
class Points {
    static List<Cruise.Point> load(){
        var world=XaeroMinimapSession.getCurrentSession().getWaypointsManager().getCurrentWorld();
        List<Cruise.Point> list=new ArrayList<>();
        world.getSets().forEach((name,set)->{
            for(var w:set.getWaypoints()) list.add(new Cruise.Point(name+" / "+w.getName(),w.getX(),w.getZ()));
        });
        list.sort(Comparator.comparing(Cruise.Point::name,String.CASE_INSENSITIVE_ORDER));
        return list;
    }
}
