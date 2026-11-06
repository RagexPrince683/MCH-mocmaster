package mcheli.mixin;

import mcheli.lod.MCH_VehicleLODDhCompat;
import net.minecraft.client.renderer.EntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
public abstract class VehicleLODRenderWorldMixin {
    @Inject(method = "renderWorld", at = @At("HEAD"))
    private void mcheli$beginVehicleFrame(float partialTicks, long finishTimeNano, CallbackInfo ci) {
        MCH_VehicleLODDhCompat.beginFrame();
        mcheli.lod.MCH_VehicleLODManager.INSTANCE.beginFrame();
    }
}
