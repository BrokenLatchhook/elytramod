package cruise.hooks;

import cruise.Cruise;
import net.minecraft.client.render.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(Camera.class)
abstract class ViewMotion {
    @ModifyVariable(method="method_19325(FF)V",at=@At("HEAD"),argsOnly=true,ordinal=0,remap=false)
    private float cruise$yaw(float raw){
        Camera camera=(Camera)(Object)this;
        if(camera.isThirdPerson())return raw;
        return Cruise.view(camera.getFocusedEntity(),raw,camera.getLastTickDelta(),true);
    }

    @ModifyVariable(method="method_19325(FF)V",at=@At("HEAD"),argsOnly=true,ordinal=1,remap=false)
    private float cruise$pitch(float raw){
        Camera camera=(Camera)(Object)this;
        if(camera.isThirdPerson())return raw;
        return Cruise.view(camera.getFocusedEntity(),raw,camera.getLastTickDelta(),false);
    }
}
