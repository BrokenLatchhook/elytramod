package cruise;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.Vec3;
final class WorldLines {
    static void install(){
        ClientTickEvents.END_CLIENT_TICK.register(client->{
            if(!Trace.on || !Cruise.active || client.level==null)return;
            try(var scope=client.collectPerTickGizmos()){
                Trace.draw((a,b,c,x,y,z,color)->Gizmos.line(new Vec3(a,b,c),new Vec3(x,y,z),color,1.8f));
            }
        });
    }
}
