package mcheli;

import mcheli.aircraft.MCH_BaseVehicleInfo;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.weapon.MCH_WeaponBase;
import mcheli.weapon.MCH_WeaponMachineGun1;
import mcheli.weapon.MCH_WeaponMachineGun2;
import mcheli.weapon.MCH_WeaponParam;
import mcheli.weapon.MCH_WeaponRocket;
import mcheli.weapon.MCH_WeaponSet;
import mcheli.wrapper.W_Reflection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;

/** Owns a local render camera while retaining the normal seat and aiming input. */
public final class MCH_GunnerSight {
   private static final MCH_Key TOGGLE = new MCH_Key(MCH_ClientKeyBindings.GUNNER_SIGHT.binding);
   private static MCH_EntityBaseVehicle vehicle;
   private static MCH_ViewEntityDummy camera;
   private static EntityLivingBase previousView;
   private static MCH_WeaponSet renderedWeapon;
   private static int previousPerspective;
   private static float previousZoom;

   private MCH_GunnerSight() {}

   static void tick(Minecraft mc) {
      TOGGLE.update();
      MCH_EntityBaseVehicle mounted = mc.thePlayer == null ? null
            : MCH_EntityBaseVehicle.getAircraft_RiddenOrControl(mc.thePlayer);
      MCH_WeaponSet set = eligibleWeapon(mounted, mc.thePlayer);
      if(vehicle != mounted || set == null) vehicle = null;
      if(mc.currentScreen == null && mc.inGameHasFocus && TOGGLE.isKeyDown() && set != null) {
         vehicle = vehicle == null ? mounted : null;
      }
      if(vehicle == null) camera = null;
   }

   private static MCH_WeaponSet eligibleWeapon(MCH_EntityBaseVehicle mounted, Entity player) {
      if(mounted == null || mounted.isDead || mounted.isDestroyed() || mounted.getAcInfo() == null
            || !mounted.isMountedEntity(player) || mounted.isMissileCameraMode(player)) return null;
      int seat = mounted.getSeatIdByEntity(player);
      int id = mounted.getCurrentWeaponID(player);
      if(seat < 0 || id < 0) return null;
      MCH_BaseVehicleInfo.Weapon mount = mounted.getAcInfo().getWeaponById(id);
      MCH_WeaponSet set = mounted.getWeapon(id);
      if(mount == null || set.getInfo() == null) return null;
      int assigned = mounted.getWeaponSeatID(set.getInfo(), mount);
      if(assigned != seat && !(seat == 0 && mount.canUsePilot
            && !MCH_EntityBaseVehicle.isWeaponOperator(mounted.getEntityBySeatId(assigned)))) return null;
      MCH_WeaponBase barrel = set.getSightBarrel(mounted.worldObj.getTotalWorldTime());
      if(!(barrel instanceof MCH_WeaponMachineGun1 || barrel instanceof MCH_WeaponMachineGun2
            || barrel instanceof MCH_WeaponRocket)) return null;
      if(mount.turret || mount.usesMountFrame()) return set;
      for(Object entry : mounted.getAcInfo().partWeapon) {
         MCH_BaseVehicleInfo.PartWeapon part = (MCH_BaseVehicleInfo.PartWeapon)entry;
         if((part.turret || part.yaw) && carries(mounted, part, set)) return set;
      }
      return null;
   }

   public static boolean isEnabledFor(MCH_EntityBaseVehicle mounted) {
      return vehicle != null && vehicle == mounted;
   }

   static boolean isEnabled() { return vehicle != null; }

   static boolean beginFrame(Minecraft mc, float partial) {
      if(vehicle == null || mc.thePlayer == null || mc.theWorld != vehicle.worldObj) return false;
      MCH_WeaponSet set = eligibleWeapon(vehicle, mc.thePlayer);
      if(set == null) {
         vehicle = null;
         camera = null;
         return false;
      }
      MCH_WeaponBase barrel = set.getSightBarrel(vehicle.worldObj.getTotalWorldTime());
      MCH_WeaponParam shot = new MCH_WeaponParam();
      shot.entity = vehicle;
      shot.user = mc.thePlayer;
      set.prepareShotAngles(shot, barrel, partial);
      float turretYaw = vehicle.prevLastRiderYaw
            + MathHelper.wrapAngleTo180_float(vehicle.groundTurretYaw() - vehicle.prevLastRiderYaw) * partial;
      Vec3 offset = barrel.getShotPos(vehicle, vehicle.calcRotYaw(partial), vehicle.calcRotPitch(partial),
            vehicle.calcRotRoll(partial), turretYaw, partial);
      shot.setPosition(vehicle.lastTickPosX + (vehicle.posX - vehicle.lastTickPosX) * partial + offset.xCoord,
            vehicle.lastTickPosY + (vehicle.posY - vehicle.lastTickPosY) * partial + offset.yCoord,
            vehicle.lastTickPosZ + (vehicle.posZ - vehicle.lastTickPosZ) * partial + offset.zCoord);
      Vec3 direction = barrel.getLaunchDirection(shot).normalize();
      Vec3 spawn = barrel.getStraightProjectileSpawn(shot, direction);
      if(camera == null) camera = MCH_ViewEntityDummy.createSightCamera(mc.theWorld);
      camera.update(vehicle.camera);
      // Vanilla's first-person camera translates the eye back by 0.1 blocks.
      camera.setPosition(spawn.xCoord + direction.xCoord * 0.1D, spawn.yCoord + direction.yCoord * 0.1D,
            spawn.zCoord + direction.zCoord * 0.1D);
      camera.prevPosX = camera.lastTickPosX = camera.posX;
      camera.prevPosY = camera.lastTickPosY = camera.posY;
      camera.prevPosZ = camera.lastTickPosZ = camera.posZ;
      camera.prevRotationYaw = camera.rotationYaw = (float)Math.toDegrees(Math.atan2(-direction.xCoord, direction.zCoord));
      camera.prevRotationPitch = camera.rotationPitch = (float)Math.toDegrees(
            Math.atan2(-direction.yCoord, Math.hypot(direction.xCoord, direction.zCoord)));
      previousView = mc.renderViewEntity;
      previousPerspective = mc.gameSettings.thirdPersonView;
      previousZoom = W_Reflection.getCameraZoom();
      if(!(previousView instanceof MCH_ViewEntityDummy)) {
         W_Reflection.setCameraZoom(Math.max(1.0F, vehicle.camera.getCameraZoom()));
      }
      mc.gameSettings.thirdPersonView = 0;
      mc.renderViewEntity = camera;
      renderedWeapon = set;
      return true;
   }

   static void endFrame(Minecraft mc) {
      if(renderedWeapon == null) return;
      if(mc.renderViewEntity == camera) mc.renderViewEntity = previousView;
      if(!(previousView instanceof MCH_ViewEntityDummy)) W_Reflection.setCameraZoom(previousZoom);
      mc.gameSettings.thirdPersonView = previousPerspective;
      previousView = null;
      renderedWeapon = null;
   }

   static void reset(Minecraft mc) {
      endFrame(mc);
      vehicle = null;
      camera = null;
   }

   public static boolean drawsReticle() {
      return renderedWeapon != null;
   }

   public static boolean hidesPart(MCH_EntityBaseVehicle mounted, MCH_BaseVehicleInfo.PartWeapon part) {
      return mounted == vehicle && renderedWeapon != null && carries(mounted, part, renderedWeapon);
   }

   private static boolean carries(MCH_EntityBaseVehicle mounted, MCH_BaseVehicleInfo.PartWeapon part, MCH_WeaponSet set) {
      for(String name : part.name) {
         if(mounted.getWeaponByName(name) == set) return true;
      }
      return false;
   }

   static void drawReticle(ScaledResolution screen) {
      int x = screen.getScaledWidth() / 2;
      int y = screen.getScaledHeight() / 2;
      Gui.drawRect(x - 11, y - 1, x - 3, y + 2, 0xC0000000);
      Gui.drawRect(x + 4, y - 1, x + 12, y + 2, 0xC0000000);
      Gui.drawRect(x - 1, y - 11, x + 2, y - 3, 0xC0000000);
      Gui.drawRect(x - 1, y + 4, x + 2, y + 12, 0xC0000000);
      Gui.drawRect(x - 10, y, x - 4, y + 1, 0xFFFFFFFF);
      Gui.drawRect(x + 5, y, x + 11, y + 1, 0xFFFFFFFF);
      Gui.drawRect(x, y - 10, x + 1, y - 4, 0xFFFFFFFF);
      Gui.drawRect(x, y + 5, x + 1, y + 11, 0xFFFFFFFF);
      Gui.drawRect(x, y, x + 1, y + 1, 0xFFFFFFFF);
   }
}
