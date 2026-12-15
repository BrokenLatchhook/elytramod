package cruise;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexRendering;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;

final class WorldLines {
    static void install(){
        WorldRenderEvents.AFTER_ENTITIES.register(ctx->{
            if(!Trace.on || !Cruise.active || ctx.consumers()==null || ctx.matrixStack()==null)return;
            var eye=ctx.camera().getPos();
            var buffer=ctx.consumers().getBuffer(RenderLayer.getLines());
            var start=new Vector3f();
            Trace.draw((a,b,c,x,y,z,color)->VertexRendering.drawVector(ctx.matrixStack(),buffer,
                start.set((float)(a-eye.x),(float)(b-eye.y),(float)(c-eye.z)),new Vec3d(x-a,y-b,z-c),color));
        });
    }
}
