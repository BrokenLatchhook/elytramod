package cruise.hooks;
import net.minecraft.client.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
@Mixin(Mouse.class)
public interface MouseClick {
    @Invoker(value="method_1601",remap=false)
    void cruise$button(long window,int button,int action,int mods);
}
