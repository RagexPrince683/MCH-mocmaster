package mcheli.aircraft;

import com.google.common.io.ByteArrayDataInput;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.Iterator;
import mcheli.MCH_Lib;
import mcheli.MCH_DismountDiagnostics;
import mcheli.MCH_MOD;
import mcheli.MCH_InfoManagerBase;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.aircraft.MCH_EntitySeat;
import mcheli.aircraft.MCH_PacketIndNotifyAmmoNum;
import mcheli.aircraft.MCH_PacketIndReload;
import mcheli.aircraft.MCH_PacketIndRotation;
import mcheli.aircraft.MCH_PacketNotifyAmmoNum;
import mcheli.aircraft.MCH_PacketNotifyClientSetting;
import mcheli.aircraft.MCH_PacketNotifyHitBullet;
import mcheli.aircraft.MCH_PacketNotifyInfoReloaded;
import mcheli.aircraft.MCH_PacketNotifyOnMountEntity;
import mcheli.aircraft.MCH_PacketNotifyTVMissileEntity;
import mcheli.aircraft.MCH_PacketNotifyWeaponID;
import mcheli.aircraft.MCH_PacketSeatListRequest;
import mcheli.aircraft.MCH_PacketSeatListResponse;
import mcheli.aircraft.MCH_PacketSeatPlayerControl;
import mcheli.aircraft.MCH_PacketStatusRequest;
import mcheli.aircraft.MCH_PacketStatusResponse;
//import mcheli.sensors.Mk1Eyeball;
import mcheli.weapon.MCH_EntityTvMissile;
import mcheli.weapon.MCH_WeaponInfoManager;
import mcheli.wrapper.W_Entity;
import mcheli.wrapper.W_Lib;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;

public class MCH_BaseVehiclePacketHandler {

   private static final long NORMAL_DISMOUNT_HOLD_NANOS = 3000000000L;
   private static final Map<EntityPlayer, ServerDismountHold> normalDismountHolds =
         new WeakHashMap<EntityPlayer, ServerDismountHold>();
   private static final Map<EntityPlayer, Boolean> loggedUnexpectedVanillaDismount =
         new WeakHashMap<EntityPlayer, Boolean>();

   private static final class ServerDismountHold {
      final int mountEntityId;
      final int parentEntityId;
      final int seatId;
      final UUID mountUuid;
      final UUID parentUuid;
      final net.minecraft.world.World world;
      final long startedNanos;
      boolean exitRequested;

      ServerDismountHold(EntityPlayer player, Entity mount, MCH_EntityBaseVehicle parent,
            int mountEntityId, int parentEntityId, int seatId) {
         this.mountEntityId = mountEntityId;
         this.parentEntityId = parentEntityId;
         this.seatId = seatId;
         this.mountUuid = mount.getUniqueID();
         this.parentUuid = parent.getUniqueID();
         this.world = player.worldObj;
         this.startedNanos = System.nanoTime();
      }

      boolean matches(int mountId, int parentId, int requestedSeatId) {
         return this.mountEntityId == mountId && this.parentEntityId == parentId && this.seatId == requestedSeatId;
      }

      boolean matchesCurrent(EntityPlayer player, Entity mount, MCH_EntityBaseVehicle parent, int seatId) {
         return player != null && player.worldObj == this.world && mount != null && parent != null
               && matches(mount.getEntityId(), parent.getEntityId(), seatId)
               && this.mountUuid.equals(mount.getUniqueID())
               && this.parentUuid.equals(parent.getUniqueID());
      }
   }

   public static void updateNormalDismountHold(EntityPlayer player, MCH_EntityBaseVehicle parent,
      int mountEntityId, int parentEntityId, int seatId, byte action) {
      MCH_DismountDiagnostics.log(player != null ? player.worldObj : null,
            "session=%s hold-packet stage=handled action=%d player=%s requestedMount=%d requestedParent=%d requestedSeat=%d",
            MCH_DismountDiagnostics.session(player), Byte.valueOf(action), MCH_DismountDiagnostics.identity(player),
            Integer.valueOf(mountEntityId), Integer.valueOf(parentEntityId), Integer.valueOf(seatId));
      if(action == 2) {
         ServerDismountHold removed = normalDismountHolds.get(player);
         boolean alreadyRequested = removed != null && removed.exitRequested;
         if(removed != null && removed.matches(mountEntityId, parentEntityId, seatId)
               && !removed.exitRequested) {
            normalDismountHolds.remove(player);
         } else {
            removed = null;
         }
         logServerDismount(player, removed,
               alreadyRequested ? "Completed request retained" : "Hold cancelled",
               "physical Sneak released");
         return;
      }
      if(action != 1 || !matchesCurrentMount(player, parent, mountEntityId, parentEntityId, seatId)) {
         normalDismountHolds.remove(player);
         logServerDismount(player, null, "Hold rejected", "invalid or wrong mount start");
         return;
      }
      ServerDismountHold current = normalDismountHolds.get(player);
      if(current == null || !current.matchesCurrent(player, player.ridingEntity, parent, seatId)) {
         current = new ServerDismountHold(player, player.ridingEntity, parent,
               mountEntityId, parentEntityId, seatId);
         normalDismountHolds.put(player, current);
         MCH_DismountDiagnostics.startSession(player, player.ridingEntity, current.startedNanos);
         logServerDismount(player, current, "Hold started", "none");
      }
   }

   /** Runs at the head of EntityPlayer.updateRidden, immediately before vanilla's Sneak dismount. */
   public static void suppressEarlyVanillaDismount(EntityPlayer player) {
      if(player == null || player.worldObj.isRemote) {
         return;
      }
      Entity mount = player.ridingEntity;
      MCH_EntityBaseVehicle parent = getDismountParent(mount);
      ServerDismountHold hold = normalDismountHolds.get(player);
      int seatId = mount instanceof MCH_EntitySeat ? ((MCH_EntitySeat)mount).seatID : 0;
      if(hold != null && (!matchesCurrentMount(player, parent, hold.mountEntityId,
            hold.parentEntityId, hold.seatId)
            || !hold.matchesCurrent(player, mount, parent, seatId))) {
         normalDismountHolds.remove(player);
         logServerDismount(player, hold, "Hold cancelled", "server mount or player context changed");
         hold = null;
      }
      if(!player.isSneaking()) {
         loggedUnexpectedVanillaDismount.remove(player);
         return;
      }
      if(parent == null) {
         return;
      }
      updateNormalDismountHold(player, parent, mount.getEntityId(), parent.getEntityId(), seatId, (byte)1);
      logUnexpectedVanillaDismount(player, mount, parent, seatId, hold);
      player.setSneaking(false);
   }

   private static void logUnexpectedVanillaDismount(EntityPlayer player, Entity mount,
         MCH_EntityBaseVehicle parent, int seatId, ServerDismountHold previousHold) {
      if(!MCH_DismountDiagnostics.enabled()) {
         return;
      }
      if(loggedUnexpectedVanillaDismount.put(player, Boolean.TRUE) != null) {
         return;
      }
      ServerDismountHold hold = previousHold != null ? previousHold : normalDismountHolds.get(player);
      long elapsed = hold != null ? System.nanoTime() - hold.startedNanos : 0L;
      MCH_DismountDiagnostics.log(player.worldObj,
            "session=%s vanilla-sneak-action attempt=true actualDetach=false caller=EntityPlayer.updateRidden "
                  + "player=%s mount=%s#%d parent=%s#%d seatId=%d hold=%s elapsedMs=%d",
            MCH_DismountDiagnostics.session(player), player, mount.getClass().getName(), Integer.valueOf(mount.getEntityId()),
                  parent.getClass().getName(), Integer.valueOf(parent.getEntityId()), Integer.valueOf(seatId),
                  hold != null ? "active" : "missing", Long.valueOf(elapsed / 1000000L));
   }

   public static boolean validateNormalDismount(EntityPlayer player, MCH_EntityBaseVehicle parent,
         int mountEntityId, int parentEntityId, int seatId) {
      Entity mount = player != null ? player.ridingEntity : null;
      MCH_EntityBaseVehicle actualParent = null;
      int actualSeatId = -1;
      if(mount instanceof MCH_EntityBaseVehicle) {
         actualParent = (MCH_EntityBaseVehicle)mount;
         actualSeatId = 0;
      } else if(mount instanceof MCH_EntitySeat) {
         actualParent = ((MCH_EntitySeat)mount).getParent();
         actualSeatId = ((MCH_EntitySeat)mount).seatID;
      }

      String rejection = null;
      boolean destroyed = parent != null && parent.isDestroyed();
      if(player == null || player.isDead) {
         rejection = "player missing or dead";
      } else if(mount == null || mount.isDead) {
         rejection = "mount missing or dead";
      } else if(parent == null || parent.isDead) {
         rejection = "parent missing or invalid";
      } else if(mount.getEntityId() != mountEntityId) {
         rejection = "mount entity mismatch";
      } else if(actualParent != parent || parent.getEntityId() != parentEntityId) {
         rejection = "parent vehicle mismatch";
      } else if(actualSeatId != seatId) {
         rejection = "seat mismatch";
      }

      ServerDismountHold hold = normalDismountHolds.get(player);
      long elapsed = hold != null ? System.nanoTime() - hold.startedNanos : 0L;
      if(rejection == null && !destroyed
            && (hold == null || !hold.matchesCurrent(player, mount, parent, actualSeatId))) {
         rejection = "hold missing, stale, or wrong mount";
      } else if(rejection == null && !destroyed && elapsed < NORMAL_DISMOUNT_HOLD_NANOS) {
         // The client's three seconds begin before the start packet reaches the server.
         // Retain the completed request until the server's own clock catches up.
         hold.exitRequested = true;
         rejection = "waiting for three-second server hold";
      }

      if(rejection == null) {
         normalDismountHolds.remove(player);
      }

      String exitPath;
      if(destroyed) {
         exitPath = actualSeatId == 0 ? "destroyed-pilot-immediate" : "destroyed-passenger-immediate";
      } else {
         exitPath = actualSeatId == 0 ? "normal-pilot-control" : "normal-passenger-control";
      }
      MCH_DismountDiagnostics.log(player != null ? player.worldObj : null,
            "session=%s normal-exit-request action=%s path=%s player=%s mountId=%d parentId=%d seatId=%d serverElapsedMs=%d reason=%s",
            MCH_DismountDiagnostics.session(player), rejection == null ? "accepted" : "rejected",
                  exitPath, player,
                  Integer.valueOf(mount != null ? mount.getEntityId() : -1),
                  Integer.valueOf(actualParent != null ? actualParent.getEntityId() : -1),
                  Integer.valueOf(actualSeatId), Long.valueOf(elapsed / 1000000L), rejection != null ? rejection : "none");
      return rejection == null;
   }

   /** Completes a received exit request once the server hold has elapsed. Runs on the server tick thread. */
   public static void tickNormalDismountHolds() {
      Iterator<Map.Entry<EntityPlayer, ServerDismountHold>> iterator = normalDismountHolds.entrySet().iterator();
      while(iterator.hasNext()) {
         Map.Entry<EntityPlayer, ServerDismountHold> entry = iterator.next();
         EntityPlayer player = entry.getKey();
         ServerDismountHold hold = entry.getValue();
         Entity mount = player != null ? player.ridingEntity : null;
         MCH_EntityBaseVehicle parent = getDismountParent(mount);
         int seatId = mount instanceof MCH_EntitySeat ? ((MCH_EntitySeat)mount).seatID : 0;
         if(!matchesCurrentMount(player, parent, hold.mountEntityId, hold.parentEntityId, hold.seatId)
               || !hold.matchesCurrent(player, mount, parent, seatId)) {
            iterator.remove();
         } else if(hold.exitRequested && System.nanoTime() - hold.startedNanos >= NORMAL_DISMOUNT_HOLD_NANOS) {
            iterator.remove();
            logServerDismount(player, hold, "Deferred exit accepted", "server hold complete");
            if(mount instanceof MCH_EntitySeat) {
               parent.unmountEntityFromSeat(player);
            } else {
               parent.unmountEntity();
            }
         }
      }
   }

   private static boolean matchesCurrentMount(EntityPlayer player, MCH_EntityBaseVehicle parent,
         int mountEntityId, int parentEntityId, int seatId) {
      Entity mount = player != null ? player.ridingEntity : null;
      MCH_EntityBaseVehicle actualParent = getDismountParent(mount);
      int actualSeatId = mount instanceof MCH_EntitySeat ? ((MCH_EntitySeat)mount).seatID : 0;
      return player != null && !player.isDead && mount != null && !mount.isDead
            && parent != null && !parent.isDead
            && mount.getEntityId() == mountEntityId && actualParent == parent
            && parent.getEntityId() == parentEntityId && actualSeatId == seatId;
   }

   private static MCH_EntityBaseVehicle getDismountParent(Entity mount) {
      if(mount instanceof MCH_EntityBaseVehicle) {
         return (MCH_EntityBaseVehicle)mount;
      }
      return mount instanceof MCH_EntitySeat ? ((MCH_EntitySeat)mount).getParent() : null;
   }

   private static void logServerDismount(EntityPlayer player, ServerDismountHold hold,
         String action, String reason) {
      long elapsed = hold != null ? System.nanoTime() - hold.startedNanos : 0L;
      MCH_DismountDiagnostics.log(player != null ? player.worldObj : null,
            "session=%s action=%s player=%s mountId=%d parentId=%d seatId=%d serverElapsedMs=%d reason=%s",
            MCH_DismountDiagnostics.session(player), action, player, Integer.valueOf(hold != null ? hold.mountEntityId : -1),
                  Integer.valueOf(hold != null ? hold.parentEntityId : -1),
                  Integer.valueOf(hold != null ? hold.seatId : -1), Long.valueOf(elapsed / 1000000L), reason);
   }
   private static final int MAX_PENDING_MOUNTS = 64;
   private static final int PENDING_MOUNT_TICKS = 100;
   private static final List<PendingMount> pendingMounts = new ArrayList<PendingMount>();
   private static int pendingWorldIdentity;
   private static int pendingPlayerIdentity;
   private static final Map<Integer, Integer> lastMountSequences = new HashMap<Integer, Integer>();
   private static MCH_PacketNotifyOnMountEntity pendingExit;
   private static int pendingExitTicks;

   private static final class PendingMount {
      final int aircraftId;
      final int riderId;
      final int seatId;
      final UUID aircraftUUID;
      final UUID riderUUID;
      int ticksLeft = PENDING_MOUNT_TICKS;

      PendingMount(MCH_PacketNotifyOnMountEntity packet) {
         this.aircraftId = packet.entityID_Ac;
         this.riderId = packet.entityID_rider;
         this.seatId = packet.seatID;
         this.aircraftUUID = packet.aircraftUUID;
         this.riderUUID = packet.riderUUID;
      }
   }

   public static void clearPendingMounts() {
      pendingMounts.clear();
      lastMountSequences.clear();
      pendingExit = null;
      pendingWorldIdentity = 0;
      pendingPlayerIdentity = 0;
   }

   public static void tickPendingMounts(EntityPlayer player) {
      if(player == null || !player.worldObj.isRemote) return;
      int worldIdentity = System.identityHashCode(player.worldObj);
      int playerIdentity = System.identityHashCode(player);
      if(pendingWorldIdentity != worldIdentity || pendingPlayerIdentity != playerIdentity) {
         clearPendingMounts();
         pendingWorldIdentity = worldIdentity;
         pendingPlayerIdentity = playerIdentity;
      }
      for(int i = pendingMounts.size() - 1; i >= 0; --i) {
         PendingMount pending = pendingMounts.get(i);
         if(applyMount(player, pending.aircraftId, pending.riderId, pending.seatId,
               pending.aircraftUUID, pending.riderUUID) || --pending.ticksLeft <= 0) {
            pendingMounts.remove(i);
         }
      }
      if(pendingExit != null) {
         MCH_PacketNotifyOnMountEntity exit = pendingExit;
         Integer current = lastMountSequences.get(exit.entityID_rider);
         if(player.ridingEntity != null || current == null || current.intValue() != exit.sequence
               || !player.getUniqueID().equals(exit.riderUUID)) {
            MCH_Lib.DbgLog(player.worldObj, "[MCH-EXIT] side=CLIENT player=%s vehicle=%s seat=%d operation=%d stale-completion",
                  player.getUniqueID(), exit.aircraftUUID, exit.exitSeat, exit.sequence);
            pendingExit = null;
         } else if(Math.abs(player.posX - exit.feetX) < 0.01D && Math.abs(player.posZ - exit.feetZ) < 0.01D
               && Math.abs(player.boundingBox.minY - exit.feetY) < 0.01D) {
            pendingExit = null;
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new MCH_DismountEvent(player, exit.aircraftUUID,
                  exit.entityID_Ac, exit.exitSeat, exit.sequence,
                  net.minecraft.util.Vec3.createVectorHelper(exit.feetX, exit.feetY, exit.feetZ), true));
            MCH_Lib.DbgLog(player.worldObj,
                  "[MCH-EXIT] side=CLIENT player=%s vehicle=%s seat=%d operation=%d accepted posY=%.5f minY=%.5f yOffset=%.5f ySize=%.5f",
                  player.getUniqueID(), exit.aircraftUUID, exit.exitSeat, exit.sequence,
                  player.posY, player.boundingBox.minY, player.yOffset, player.ySize);
         } else if(--pendingExitTicks <= 0) {
            MCH_Lib.DbgLog(player.worldObj, "[MCH-EXIT] side=CLIENT player=%s vehicle=%s seat=%d operation=%d completion-unobserved; no teleport retry",
                  player.getUniqueID(), exit.aircraftUUID, exit.exitSeat, exit.sequence);
            pendingExit = null;
         }
      }
   }

   private static void queueMount(EntityPlayer player, MCH_PacketNotifyOnMountEntity packet) {
      int worldIdentity = System.identityHashCode(player.worldObj);
      int playerIdentity = System.identityHashCode(player);
      if(pendingWorldIdentity != worldIdentity || pendingPlayerIdentity != playerIdentity) {
         clearPendingMounts();
         pendingWorldIdentity = worldIdentity;
         pendingPlayerIdentity = playerIdentity;
      }
      for(int i = pendingMounts.size() - 1; i >= 0; --i) {
         if(pendingMounts.get(i).riderId == packet.entityID_rider) pendingMounts.remove(i);
      }
      if(pendingMounts.size() >= MAX_PENDING_MOUNTS) pendingMounts.remove(0);
      pendingMounts.add(new PendingMount(packet));
   }

   private static boolean applyMount(EntityPlayer player, int aircraftId, int riderId, int seatId,
                                     UUID aircraftUUID, UUID riderUUID) {
      Entity aircraftEntity = player.worldObj.getEntityByID(aircraftId);
      Entity rider = player.worldObj.getEntityByID(riderId);
      if(rider == null || rider.isDead || !rider.getUniqueID().equals(riderUUID)) return false;
      if(seatId < 0) {
         Entity currentMount = rider.ridingEntity;
         Entity parent = currentMount instanceof MCH_EntitySeat ? ((MCH_EntitySeat)currentMount).getParent() : currentMount;
         // A stale dismount must never detach an unrelated/newer mount.
         if(parent != null && parent.getEntityId() == aircraftId && parent.getUniqueID().equals(aircraftUUID)) {
            rider.mountEntity((Entity)null);
         }
         return rider.ridingEntity == null;
      }
      if(!(aircraftEntity instanceof MCH_EntityBaseVehicle)) return false;
      if(!aircraftEntity.getUniqueID().equals(aircraftUUID)) return false;
      MCH_EntityBaseVehicle aircraft = (MCH_EntityBaseVehicle)aircraftEntity;
      if(aircraft.isUAV() || aircraft.isNewUAV()) return true;
      Entity mount = seatId == 0 ? aircraft : aircraft.getSeat(seatId - 1);
      if(mount == null || mount.isDead) return false;
      if(mount instanceof MCH_EntitySeat && ((MCH_EntitySeat)mount).getParent() != aircraft) return false;
      if(rider.ridingEntity != mount) rider.mountEntity(mount);
      return rider.ridingEntity == mount && mount.riddenByEntity == rider;
   }

   private static void applyEntryDenied(EntityPlayer player, MCH_PacketNotifyOnMountEntity packet) {
      if(packet.entityID_rider != player.getEntityId() || !player.getUniqueID().equals(packet.riderUUID)) return;
      Entity mount = player.ridingEntity;
      Entity parent = mount instanceof MCH_EntitySeat ? ((MCH_EntitySeat)mount).getParent() : mount;
      if(!(parent instanceof MCH_EntityBaseVehicle) || parent.getEntityId() != packet.entityID_Ac
            || !parent.getUniqueID().equals(packet.aircraftUUID)) return;
      player.mountEntity((Entity)null);
      ((MCH_EntityBaseVehicle)parent).finishRejectedClientMount(player, mount);
      // Server feet and client posY differ by the local player's yOffset.
      player.setPosition(packet.deniedX, packet.deniedY + player.yOffset - player.ySize, packet.deniedZ);
      player.prevPosX = player.lastTickPosX = packet.deniedX;
      player.prevPosY = player.lastTickPosY = player.posY;
      player.prevPosZ = player.lastTickPosZ = packet.deniedZ;
   }

   public static void handleVehicleAccessLockToggle(EntityPlayer player, MCH_EntityBaseVehicle vehicle,
                                                     MCH_PacketPlayerControlBase control) {
      if(control.toggleVehicleAccessLock) {
         vehicle.requestVehicleAccessLockToggle(player);
      }
   }

   public static void handleRadarToggle(EntityPlayer player, MCH_EntityBaseVehicle vehicle,
                                        MCH_PacketPlayerControlBase control) {
      if(control.toggleRadar && vehicle != null && vehicle.hasRadar() && vehicle.isPilot(player)) {
         vehicle.toggleRadar(player);
      }
   }

   public static void onPacketIndRotation(EntityPlayer player, ByteArrayDataInput data) {
      if(player != null && !player.worldObj.isRemote) {
         MCH_PacketIndRotation req = new MCH_PacketIndRotation();
         req.readData(data);
         if(req.entityID_Ac > 0) {
            Entity e = player.worldObj.getEntityByID(req.entityID_Ac);
            if(e instanceof MCH_EntityBaseVehicle) {
               MCH_EntityBaseVehicle ac = (MCH_EntityBaseVehicle)e;
               if(!ac.usesServerTerrainPose()) ac.setRotRoll(req.roll);
               if(req.rollRev) {
                  //System.out.println("req.rollRev");
                  MCH_Lib.DbgLog(ac.worldObj, "onPacketIndRotation Error:req.rollRev y=%.2f, p=%.2f, r=%.2f", new Object[]{Float.valueOf(req.yaw), Float.valueOf(req.pitch), Float.valueOf(req.roll)});
                  if(ac.getRiddenByEntity() != null) {
                     ac.getRiddenByEntity().rotationYaw = req.yaw;
                     ac.getRiddenByEntity().prevRotationYaw = req.yaw;
                  }

                  for(int sid = 0; sid < ac.getSeatNum(); ++sid) {
                     Entity entity = ac.getEntityBySeatId(1 + sid);
                     if(entity != null) {
                        entity.rotationYaw += entity.rotationYaw <= 0.0F?180.0F:-180.0F;
                        //System.out.println("entity isn't null yaw applied");
                     }
                  }
               }

               ac.setRotYaw(req.yaw);
               //System.out.println("yaw changed");
               if(!ac.usesServerTerrainPose()) ac.setRotPitch(req.pitch);
               //System.out.println("pitch changed");
            }

         }
      }
   }

   public static void onPacketOnMountEntity(EntityPlayer player, ByteArrayDataInput data) {
      //System.out.println("player mount entity");
      if(player != null && player.worldObj.isRemote) {
         MCH_PacketNotifyOnMountEntity req = new MCH_PacketNotifyOnMountEntity();
         req.readData(data);
         int worldIdentity = System.identityHashCode(player.worldObj);
         int playerIdentity = System.identityHashCode(player);
         if(pendingWorldIdentity != worldIdentity || pendingPlayerIdentity != playerIdentity) {
            clearPendingMounts();
            pendingWorldIdentity = worldIdentity;
            pendingPlayerIdentity = playerIdentity;
         }
         MCH_Lib.DbgLog(player.worldObj, "onPacketOnMountEntity.rcv:%d, %d, %d, %d", new Object[]{Integer.valueOf(W_Entity.getEntityId(player)), Integer.valueOf(req.entityID_Ac), Integer.valueOf(req.entityID_rider), Integer.valueOf(req.seatID)});
         Integer riderKey = Integer.valueOf(req.entityID_rider);
         Integer lastSequence = lastMountSequences.get(riderKey);
         if(req.entityID_Ac > 0 && req.entityID_rider > 0
               && (lastSequence == null || req.sequence > lastSequence.intValue())) {
            if(lastMountSequences.size() >= MAX_PENDING_MOUNTS && !lastMountSequences.containsKey(riderKey)) {
               lastMountSequences.remove(lastMountSequences.keySet().iterator().next());
            }
            lastMountSequences.put(riderKey, Integer.valueOf(req.sequence));
            for(int i = pendingMounts.size() - 1; i >= 0; --i) {
               if(pendingMounts.get(i).riderId == req.entityID_rider) pendingMounts.remove(i);
            }
             if(req.seatID == -3) {
                applyEntryDenied(player, req);
                return;
             }
            if(req.seatID == -2) {
               if(req.entityID_rider == player.getEntityId() && player.getUniqueID().equals(req.riderUUID)) {
                  pendingExit = req;
                  pendingExitTicks = 40;
               }
               return;
            }
            if(!applyMount(player, req.entityID_Ac, req.entityID_rider, req.seatID,
                  req.aircraftUUID, req.riderUUID) && req.seatID >= 0) {
               queueMount(player, req);
            }
         }
      }
   }

   public static void onPacketNotifyAmmoNum(EntityPlayer player, ByteArrayDataInput data) {
      if(player != null && player.worldObj.isRemote) {
         MCH_PacketNotifyAmmoNum status = new MCH_PacketNotifyAmmoNum();
         status.readData(data);
         if(status.entityID_Ac > 0) {
            Entity e = player.worldObj.getEntityByID(status.entityID_Ac);
            if(e instanceof MCH_EntityBaseVehicle) {
               MCH_EntityBaseVehicle ac = (MCH_EntityBaseVehicle)e;
               String msg = "onPacketNotifyAmmoNum:";
               msg = msg + (ac.getAcInfo() != null?ac.getAcInfo().displayName:"null") + ":";
               if(status.all) {
                  msg = msg + "All=true, Num=" + status.num;

                  for(int i = 0; i < ac.getWeaponNum() && i < status.num; ++i) {
                     ac.getWeapon(i).setAmmoNum(status.ammo[i]);
                     ac.getWeapon(i).setRestAllAmmoNum(status.restAmmo[i]);
                     msg = msg + ", [" + status.ammo[i] + "/" + status.restAmmo[i] + "]";
                  }

                  MCH_Lib.DbgLog(e.worldObj, msg, new Object[0]);
               } else if(status.weaponID < ac.getWeaponNum()) {
                  msg = msg + "All=false, WeaponID=" + status.weaponID + ", " + status.ammo[0] + ", " + status.restAmmo[0];
                  ac.getWeapon(status.weaponID).setAmmoNum(status.ammo[0]);
                  ac.getWeapon(status.weaponID).setRestAllAmmoNum(status.restAmmo[0]);
                  MCH_Lib.DbgLog(e.worldObj, msg, new Object[0]);
               } else {
                  MCH_Lib.DbgLog(e.worldObj, "Error:" + status.weaponID, new Object[0]);
               }
            }

         }
      }
   }

   public static void onPacketStatusRequest(EntityPlayer player, ByteArrayDataInput data) {
      if(!player.worldObj.isRemote) {
         MCH_PacketStatusRequest req = new MCH_PacketStatusRequest();
         req.readData(data);
         if(req.entityID_AC > 0) {
            Entity e = player.worldObj.getEntityByID(req.entityID_AC);

            if(e instanceof MCH_EntityBaseVehicle) {
               MCH_PacketStatusResponse.sendStatus((MCH_EntityBaseVehicle)e, player);
            }

         }
      }
   }

   public static void onPacketIndNotifyAmmoNum(EntityPlayer player, ByteArrayDataInput data) {
      if(!player.worldObj.isRemote) {
         MCH_PacketIndNotifyAmmoNum req = new MCH_PacketIndNotifyAmmoNum();
         req.readData(data);
         if(req.entityID_Ac > 0) {
            Entity e = player.worldObj.getEntityByID(req.entityID_Ac);
            if(e instanceof MCH_EntityBaseVehicle) {
               if(req.weaponID >= 0) {
                  MCH_PacketNotifyAmmoNum.sendAmmoNum((MCH_EntityBaseVehicle)e, player, req.weaponID);
               } else {
                  MCH_PacketNotifyAmmoNum.sendAllAmmoNum((MCH_EntityBaseVehicle)e, player);
               }
            }

         }
      }
   }

   public static void onPacketIndReload(EntityPlayer player, ByteArrayDataInput data) {
      if(!player.worldObj.isRemote) {
         MCH_PacketIndReload ind = new MCH_PacketIndReload();
         ind.readData(data);
         if(ind.entityID_Ac > 0) {
            Entity e = player.worldObj.getEntityByID(ind.entityID_Ac);
            if(e instanceof MCH_EntityBaseVehicle) {
               MCH_EntityBaseVehicle ac = (MCH_EntityBaseVehicle)e;
               MCH_Lib.DbgLog(e.worldObj, "onPacketIndReload :%s", new Object[]{ac.getAcInfo().displayName});
               ac.supplyAmmo(ind.weaponID);
            }

         }
      }
   }

   public static void onPacketStatusResponse(EntityPlayer player, ByteArrayDataInput data) {
      if(player.worldObj.isRemote) {
         MCH_PacketStatusResponse status = new MCH_PacketStatusResponse();
         status.readData(data);
         //System.out.println("reading data");
         String msg = "onPacketStatusResponse:";
         if(status.entityID_AC > 0) {
            msg = msg + "EID=" + status.entityID_AC + ":";
            Entity e = player.worldObj.getEntityByID(status.entityID_AC);
            //System.out.println("player is an object");
            if(e instanceof MCH_EntityBaseVehicle) {
              // System.out.println("is player MCH_EntityBaseVehicle, MCH_BaseVehiclePacketHandler");
               MCH_EntityBaseVehicle ac = (MCH_EntityBaseVehicle)e;
               if(status.seatNum > 0 && status.weaponIDs != null && status.weaponIDs.length == status.seatNum) {
                  msg = msg + "seatNum=" + status.seatNum + ":";

                  for(int i = 0; i < status.seatNum; ++i) {
                     ac.updateWeaponID(i, status.weaponIDs[i]);
                     msg = msg + "[" + i + "," + status.weaponIDs[i] + "]";
                  }
               } else {
                  msg = msg + "Error seatNum=" + status.seatNum;
               }
            }

            MCH_Lib.DbgLog(true, msg, new Object[0]);
         }
      }
   }

   public static void onPacketNotifyWeaponID(EntityPlayer player, ByteArrayDataInput data) {
      if(player.worldObj.isRemote) {
         MCH_PacketNotifyWeaponID status = new MCH_PacketNotifyWeaponID();
         status.readData(data);
         if(status.entityID_Ac > 0) {
            Entity e = player.worldObj.getEntityByID(status.entityID_Ac);
            if(e instanceof MCH_EntityBaseVehicle) {
               MCH_EntityBaseVehicle ac = (MCH_EntityBaseVehicle)e;
               if(ac.isValidSeatID(status.seatID)) {
                  ac.getWeapon(status.weaponID).setAmmoNum(status.ammo);
                  ac.getWeapon(status.weaponID).setRestAllAmmoNum(status.restAmmo);
                  MCH_Lib.DbgLog(true, "onPacketNotifyWeaponID:WeaponID=%d (%d / %d)", new Object[]{Integer.valueOf(status.weaponID), Short.valueOf(status.ammo), Short.valueOf(status.restAmmo)});
                  if(W_Lib.isClientPlayer(ac.getEntityBySeatId(status.seatID))) {
                     MCH_Lib.DbgLog(true, "onPacketNotifyWeaponID:#discard:SeatID=%d, WeaponID=%d", new Object[]{Integer.valueOf(status.seatID), Integer.valueOf(status.weaponID)});
                  } else {
                     MCH_Lib.DbgLog(true, "onPacketNotifyWeaponID:SeatID=%d, WeaponID=%d", new Object[]{Integer.valueOf(status.seatID), Integer.valueOf(status.weaponID)});
                     ac.updateWeaponID(status.seatID, status.weaponID);
                  }
               }
            }

         }
      }
   }

   public static void onPacketNotifyHitBullet(EntityPlayer player, ByteArrayDataInput data) {
      if(player.worldObj.isRemote) {
         MCH_PacketNotifyHitBullet status = new MCH_PacketNotifyHitBullet();
         status.readData(data);
         if(status.entityID_Ac <= 0) {
            MCH_MOD.proxy.hitBullet();
         } else {
            Entity e = player.worldObj.getEntityByID(status.entityID_Ac);
            if(e instanceof MCH_EntityBaseVehicle) {
               ((MCH_EntityBaseVehicle)e).hitBullet();
            }
         }

      }
   }

   public static void onPacketSeatListRequest(EntityPlayer player, ByteArrayDataInput data) {
      if(!player.worldObj.isRemote) {
         MCH_PacketSeatListRequest req = new MCH_PacketSeatListRequest();
         req.readData(data);
         if(req.entityID_AC > 0) {
            Entity e = player.worldObj.getEntityByID(req.entityID_AC);
            if(e instanceof MCH_EntityBaseVehicle) {
               MCH_Lib.DbgLog(player.worldObj, "[MCH-SYNC][SEAT-REQUEST-RECEIVE] aircraftId=%d player=%s playerUuid=%s",
                       new Object[]{Integer.valueOf(req.entityID_AC), player.getCommandSenderName(), player.getUniqueID()});
               MCH_PacketSeatListResponse.sendSeatList((MCH_EntityBaseVehicle)e, player);
            }

         }
      }
   }

   public static void onPacketNotifyTVMissileEntity(EntityPlayer player, ByteArrayDataInput data) {
      if(player.worldObj.isRemote) {
         MCH_PacketNotifyTVMissileEntity packet = new MCH_PacketNotifyTVMissileEntity();
         packet.readData(data);
         if(packet.entityID_Ac <= 0) {
            return;
         }

         if(packet.entityID_TVMissile <= 0) {
            return;
         }

         Entity e = player.worldObj.getEntityByID(packet.entityID_Ac);
         if(e == null || !(e instanceof MCH_EntityBaseVehicle)) {
            return;
         }

         MCH_EntityBaseVehicle ac = (MCH_EntityBaseVehicle)e;
         e = player.worldObj.getEntityByID(packet.entityID_TVMissile);
         if(e == null || !(e instanceof MCH_EntityTvMissile)) {
            return;
         }

         ((MCH_EntityTvMissile)e).shootingEntity = player;
         ac.setTVMissile((MCH_EntityTvMissile)e);
      }

   }

   public static void onPacketSeatListResponse(EntityPlayer player, ByteArrayDataInput data) {
      if(player.worldObj.isRemote) {
         MCH_PacketSeatListResponse seatList = new MCH_PacketSeatListResponse();
         seatList.readData(data);
         if(seatList.entityID_AC > 0) {
            Entity e = player.worldObj.getEntityByID(seatList.entityID_AC);
            if(e instanceof MCH_EntityBaseVehicle) {
               MCH_EntityBaseVehicle ac = (MCH_EntityBaseVehicle)e;
               MCH_Lib.DbgLog(player.worldObj, "[MCH-SYNC][SEAT-RESPONSE-RECEIVE] aircraftId=%d aircraftUuid=%s packetSeats=%d localSeats=%d",
                       new Object[]{Integer.valueOf(seatList.entityID_AC), ac.getUniqueID(), Integer.valueOf(seatList.seatNum), Integer.valueOf(ac.getSeats().length)});
               if(seatList.seatNum > 0 && seatList.seatNum == ac.getSeats().length && seatList.seatEntityID != null && seatList.seatEntityID.length == seatList.seatNum) {
                  for(int i = 0; i < seatList.seatNum; ++i) {
                     Entity entity = player.worldObj.getEntityByID(seatList.seatEntityID[i]);
                     if(entity instanceof MCH_EntitySeat) {
                        MCH_EntitySeat seat = (MCH_EntitySeat)entity;
                        MCH_Lib.DbgLog(player.worldObj, "[MCH-SYNC][SEAT-APPLY] aircraftId=%d index=%d seatId=%d seatUuid=%s",
                                new Object[]{Integer.valueOf(seatList.entityID_AC), Integer.valueOf(i), Integer.valueOf(seat.getEntityId()), seat.getUniqueID()});
                        seat.seatID = i;
                        seat.setParent(ac);
                        seat.parentUniqueID = ac.getCommonUniqueId();
                        if(seatList.riderEntityID == null || seatList.riderEntityID.length <= i || seatList.riderEntityID[i] <= 0) {
                           seat.riddenByEntity = null;
                        } else {
                           Entity rider = player.worldObj.getEntityByID(seatList.riderEntityID[i]);
                           if(rider != null) {
                              Entity previousMount = rider.ridingEntity;
                              seat.riddenByEntity = rider;
                              rider.ridingEntity = seat;
                              if(rider instanceof EntityPlayer && previousMount != seat) {
                                 MCH_DismountDiagnostics.mountChange((EntityPlayer)rider,
                                       previousMount, seat, "seat-list-response-direct-attach", true);
                              }
                           }
                        }
                        ac.setSeat(i, seat);
                     } else {
                        ac.setSeat(i, null);
                        MCH_Lib.DbgLog(player.worldObj, "[MCH-SYNC][SEAT-APPLY-FAIL] reason=seat_entity_missing_or_wrong_type aircraftId=%d index=%d requestedSeatId=%d resolved=%s",
                                new Object[]{Integer.valueOf(seatList.entityID_AC), Integer.valueOf(i), Integer.valueOf(seatList.seatEntityID[i]), entity});
                     }
                  }
                  ac.debugVehicleState("SEAT-RESPONSE-APPLIED", player);
               } else {
                  MCH_Lib.DbgLog(player.worldObj, "[MCH-SYNC][SEAT-APPLY-FAIL] reason=count_mismatch aircraftId=%d packetSeats=%d localSeats=%d",
                          new Object[]{Integer.valueOf(seatList.entityID_AC), Integer.valueOf(seatList.seatNum), Integer.valueOf(ac.getSeats().length)});
               }
            }

         }
      }
   }

   public static void onPacket_PlayerControl(EntityPlayer player, ByteArrayDataInput data) {
      if(!player.worldObj.isRemote) {
         MCH_PacketSeatPlayerControl pc1 = new MCH_PacketSeatPlayerControl();
         pc1.readData(data);
         if(pc1.dismountHoldAction != 0) {
            MCH_DismountDiagnostics.log(player.worldObj,
                  "session=%s hold-packet stage=received action=%d player=%s",
                  MCH_DismountDiagnostics.session(player), Byte.valueOf(pc1.dismountHoldAction),
                  MCH_DismountDiagnostics.identity(player));
         } else if(pc1.isUnmount) {
            MCH_DismountDiagnostics.log(player.worldObj,
                  "session=%s dismount-packet stage=received type=seat normalExit=true player=%s",
                  MCH_DismountDiagnostics.session(player), MCH_DismountDiagnostics.identity(player));
         }
         // Hold packets have no exit or seat-control side effects, even if a
         // legacy client supplies other flags in the same packet.
         if(pc1.dismountHoldAction != 0) {
            updateNormalDismountHold(player, getDismountParent(player.ridingEntity),
                  pc1.dismountMountEntityId, pc1.dismountParentEntityId,
                  pc1.dismountSeatId, pc1.dismountHoldAction);
            return;
         }
         MCH_EntityBaseVehicle ac = null;
         if(player.ridingEntity instanceof MCH_EntitySeat) {
            MCH_EntitySeat pc = (MCH_EntitySeat)player.ridingEntity;
            ac = pc.getParent();
         } else {
            ac = MCH_EntityBaseVehicle.getAircraft_RiddenOrControl(player);
         }

         if(ac != null) {
            if(pc1.isUnmount) {
               if(validateNormalDismount(player, ac, pc1.dismountMountEntityId,
                     pc1.dismountParentEntityId, pc1.dismountSeatId)) {
                  if(player.ridingEntity instanceof MCH_EntitySeat) {
                     ac.unmountEntityFromSeat(player);
                  } else if(player.ridingEntity == ac) {
                     ac.unmountEntity();
                  }
               }
            } else if(pc1.switchSeat > 0) {
               if(!ac.canPlayerEnterVehicle(player)) return;
               if(pc1.switchSeat == 3) {
                  player.mountEntity((Entity)null);
                  ac.keepOnRideRotation = true;
                  ac.interactFirst(player, true);
               }

               if(pc1.switchSeat == 1) {
                  ac.switchNextSeat(player);
               }

               if(pc1.switchSeat == 2) {
                  ac.switchPrevSeat(player);
               }
            } else if(pc1.parachuting) {
               ac.unmount(player);
            }

         }
      }
   }

   public static void onPacket_ClientSetting(EntityPlayer player, ByteArrayDataInput data) {
      if(!player.worldObj.isRemote) {
         MCH_PacketNotifyClientSetting pc = new MCH_PacketNotifyClientSetting();
         pc.readData(data);
         MCH_EntityBaseVehicle ac = MCH_EntityBaseVehicle.getAircraft_RiddenOrControl(player);
         if(ac != null) {
            int sid = ac.getSeatIdByEntity(player);
            if(sid == 0) {
               ac.cs_dismountAll = pc.dismountAll;
               ac.cs_heliAutoThrottleDown = pc.heliAutoThrottleDown;
               ac.cs_planeAutoThrottleDown = pc.planeAutoThrottleDown;
               ac.cs_shipAutoThrottleDown = pc.shipAutoThrottleDown;
               ac.cs_tankAutoThrottleDown = pc.tankAutoThrottleDown;
            }

            ac.camera.setShaderSupport(sid, Boolean.valueOf(pc.shaderSupport));
         }

      }
   }

   public static void onPacketNotifyInfoReloaded(EntityPlayer player, ByteArrayDataInput data) {
      MCH_PacketNotifyInfoReloaded pc = new MCH_PacketNotifyInfoReloaded();
      pc.readData(data);

      // Client-side: full info reload (sent by server after /mcheli reload)
      if(player.worldObj.isRemote && pc.type == 2) {
         MCH_MOD.proxy.scheduleClientInfoReload();
         return;
      }

      if(player.worldObj.isRemote && pc.type == 4) {
         MCH_MOD.proxy.scheduleTargetedVehicleReload(pc.requestId, pc.entityId,
               pc.definition, pc.success, pc.reason);
         return;
      }

      if(!player.worldObj.isRemote) {
         MinecraftServer server = MinecraftServer.getServer();
         boolean owner = server != null && server.isSinglePlayer()
               && player.getCommandSenderName().equals(server.getServerOwner());
         if (!owner && !player.canCommandSenderUseCommand(2, "mcheli")) return;
         MCH_EntityBaseVehicle ac;
         int iteratedValueIndex;
         switch(pc.type) {
         case 0:
            // Legacy clients get the same authoritative, single-entity behavior.
            handleTargetedReload(player, pc, false);
            break;
         case 3:
            handleTargetedReload(player, pc, true);
            break;
         case 1:
            MCH_WeaponInfoManager.reload();
            WorldServer[] iteratedValues = MinecraftServer.getServer().worldServers;
            int iteratedValueCount = iteratedValues.length;

            for(iteratedValueIndex = 0; iteratedValueIndex < iteratedValueCount; ++iteratedValueIndex) {
               WorldServer world = iteratedValues[iteratedValueIndex];
               List list = world.loadedEntityList;

               for(int i = 0; i < list.size(); ++i) {
                  if(list.get(i) instanceof MCH_EntityBaseVehicle) {
                     ac = (MCH_EntityBaseVehicle)list.get(i);
                     if(ac.getAcInfo() != null) {
                        ac.changeType(ac.getAcInfo().name);
                        ac.createSeats(UUID.randomUUID().toString());
                     }
                  }
               }
            }
         }

      }
   }

   private static void handleTargetedReload(EntityPlayer player,
         MCH_PacketNotifyInfoReloaded request, boolean validateIdentity) {
      MCH_EntityBaseVehicle vehicle = MCH_EntityBaseVehicle.getAircraft_RiddenOrControl(player);
      if(vehicle == null || vehicle.getAcInfo() == null) {
         MCH_PacketNotifyInfoReloaded.sendTargetedResult(player, request.requestId,
               request.entityId, "", false, "No controlled vehicle");
         return;
      }
      if(validateIdentity && request.entityId != vehicle.getEntityId()) {
         MCH_PacketNotifyInfoReloaded.sendTargetedResult(player, request.requestId,
               request.entityId, vehicle.getAcInfo().name, false, "Entity ID changed");
         return;
      }
      String name = vehicle.getAcInfo().name;
      MCH_InfoManagerBase manager = MCH_VehicleInfoReload.managerFor(vehicle);
      if(manager == null) {
         MCH_PacketNotifyInfoReloaded.sendTargetedResult(player, request.requestId, request.entityId, name, false,
               "Unsupported MCHeli vehicle type");
         return;
      }
      boolean success = manager.reloadEntry(name);
      String reason = manager.getLastReloadError();
      if(success) {
         MCH_BaseVehicleInfo info = (MCH_BaseVehicleInfo)manager.getMap().get(name);
         success = vehicle.applyTargetedInfo(info);
         if(!success) reason = "Seat count changed; restart is required";
      }
      MCH_PacketNotifyInfoReloaded.sendTargetedResult(player, request.requestId, request.entityId, name, success,
            success ? "Reloaded vehicle definition and model" : reason);
   }

   public static void onPacketAircraftLocation(EntityPlayer entityPlayer, ByteArrayDataInput data) {
      if(entityPlayer.worldObj.isRemote) {
         MCH_PacketBaseVehicleLocation pc = new MCH_PacketBaseVehicleLocation();
         pc.readData(data);

         //Mk1Eyeball.getInstance().addContact(pc);
      }
   }
}
