package mcheli.mixin;

import mcheli.aircraft.MCH_BoundingBox;
import mcheli.tank.MCH_EntityTank;
import net.minecraft.entity.Entity;
import net.minecraft.util.DamageSource;
import net.minecraft.util.Vec3;
import net.minecraft.world.Explosion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Explosion.class)
public abstract class ExplosionMixin {
   @Shadow public double explosionX;
   @Shadow public double explosionY;
   @Shadow public double explosionZ;

   @Redirect(method = "doExplosionA()V", at = @At(value = "INVOKE",
         target = "Lnet/minecraft/entity/Entity;getDistance(DDD)D"), require = 1)
   private double mcheli$measureTrackDistance(Entity target, double x, double y, double z) {
      if(target instanceof MCH_EntityTank) {
         Vec3 origin = Vec3.createVectorHelper(x, y, z);
         MCH_BoundingBox track = ((MCH_EntityTank)target).getExplosionTrack(origin);
         if(track != null) return track.distanceTo(origin);
      }
      return target.getDistance(x, y, z);
   }

   @Redirect(method = "doExplosionA()V", at = @At(value = "INVOKE",
         target = "Lnet/minecraft/entity/Entity;attackEntityFrom(Lnet/minecraft/util/DamageSource;F)Z"), require = 1)
   private boolean mcheli$damageTrackAtBlastOrigin(Entity target, DamageSource source, float damage) {
      if(target instanceof MCH_EntityTank) {
         MCH_EntityTank tank = (MCH_EntityTank)target;
         MCH_BoundingBox track = tank.getExplosionTrack(Vec3.createVectorHelper(explosionX, explosionY, explosionZ));
         if(track != null) return tank.attackEntityFromRegion(source, damage, track);
      }
      return target.attackEntityFrom(source, damage);
   }
}
