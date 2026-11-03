package mcheli.mixin;

import mcheli.lod.MCH_VehicleLODDhCompat;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.entity.EntityLivingBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = RenderGlobal.class, priority = 900)
public abstract class VehicleLODTerrainMixin {
    @Inject(method = "sortAndRender", at = @At("RETURN"))
    private void mcheli$captureTerrainDepth(EntityLivingBase camera, int pass, double partialTicks, CallbackInfoReturnable<Integer> cir) {
        MCH_VehicleLODDhCompat.capture();
    }
}
