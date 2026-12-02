package mcheli.mixin;

import mcheli.MCH_ClientKeyBindings.PolledBinding;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.util.IntHashMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(KeyBinding.class)
public abstract class KeyBindingMixin {
    @Redirect(method = "resetKeyBindingArrayAndHash", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/IntHashMap;addKey(ILjava/lang/Object;)V"))
    private static void mcheli$preserveVanillaDispatch(IntHashMap bindings, int code, Object binding) {
        // 1.7.10 dispatches each key to a single binding. Contextual polling does not need that slot.
        if (!(binding instanceof PolledBinding)) bindings.addKey(code, binding);
    }
}
