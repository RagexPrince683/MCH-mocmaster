package mcheli.mixin;

import mcheli.tank.MCH_EntityTank;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.entity.Entity;
import net.minecraft.network.play.server.S14PacketEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(NetHandlerPlayClient.class)
public abstract class NetHandlerPlayClientMixin {
   @Redirect(method = "handleEntityMovement", at = @At(value = "INVOKE",
         target = "Lnet/minecraft/entity/Entity;setPositionAndRotation2(DDDFFI)V"))
   private void mcheli$applyTrackedMovement(Entity entity, double x, double y, double z,
         float yaw, float pitch, int ticks, S14PacketEntity packet) {
      if(entity instanceof MCH_EntityTank) {
         ((MCH_EntityTank)entity).applyTrackedMovement(x, y, z, yaw, pitch, ticks, packet.func_149060_h());
      } else {
         entity.setPositionAndRotation2(x, y, z, yaw, pitch, ticks);
      }
   }
}
