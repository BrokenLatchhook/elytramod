package cruise.hooks;
import cruise.Cruise;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** Eco mode: leaves frames out while the player is in another window. */
@Mixin(GameRenderer.class)
abstract class Frames {
    @Inject(method="method_3192",at=@At("HEAD"),cancellable=true,remap=false)
    private void cruise$skip(CallbackInfo ci){ if(Cruise.skipFrame())ci.cancel(); }
}
