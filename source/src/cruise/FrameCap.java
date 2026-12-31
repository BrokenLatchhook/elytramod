package cruise.hooks;
import cruise.Cruise;
import net.minecraft.client.option.InactivityFpsLimiter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
/** Eco mode: lowers the frame limit. */
@Mixin(InactivityFpsLimiter.class)
abstract class FrameCap {
    @Inject(method="method_61937",at=@At("RETURN"),cancellable=true,remap=false)
    private void cruise$cap(CallbackInfoReturnable<Integer> ci){ ci.setReturnValue(Cruise.frameCap(ci.getReturnValue())); }
}
