package cruise.hooks;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(ClientPlayNetworkHandler.class)
abstract class Correction {
    @Inject(method="method_11157",at=@At("RETURN"),remap=false)
    private void cruise$corrected(CallbackInfo ci){ cruise.Cruise.corrected(); }
}
