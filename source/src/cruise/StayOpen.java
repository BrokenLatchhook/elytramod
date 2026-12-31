package cruise.hooks;
import cruise.Cruise;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** Keeps tabbing out from opening the pause menu, and so ending the flight. */
@Mixin(MinecraftClient.class)
abstract class StayOpen {
    @Inject(method="method_20539",at=@At("HEAD"),cancellable=true,remap=false)
    private void cruise$stay(boolean pauseOnly,CallbackInfo ci){ if(Cruise.keepFlying())ci.cancel(); }
}
