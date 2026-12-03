package mcheli.aircraft;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import mcheli.MCH_InfoManagerBase;
import mcheli.MCH_Lib;
import mcheli.MCH_MOD;
import mcheli.MCH_ResourceHelper;
import mcheli.MCH_ServerTickHandler;
import mcheli.helicopter.MCH_EntityHeli;
import mcheli.helicopter.MCH_HeliInfoManager;
import mcheli.plane.MCP_EntityPlane;
import mcheli.plane.MCP_PlaneInfoManager;
import mcheli.ship.MCH_EntityShip;
import mcheli.ship.MCH_ShipInfoManager;
import mcheli.tank.MCH_EntityTank;
import mcheli.tank.MCH_TankInfoManager;
import mcheli.vehicle.MCH_EntityTurret;
import mcheli.vehicle.MCH_TurretInfoManager;
import mcheli.weapon.MCH_WeaponCreator;
import mcheli.weapon.MCH_WeaponInfo;
import mcheli.weapon.MCH_WeaponInfoManager;
import mcheli.weapon.MCH_WeaponSet;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;

/** Stages registry and entity changes before committing on the owning game thread. */
public final class MCH_VehicleInfoReload {
   public enum Scope { VEHICLE, WEAPONS, ALL }

   private static final MCH_InfoManagerBase[] MANAGERS = {MCH_HeliInfoManager.getInstance(),
         MCP_PlaneInfoManager.getInstance(), MCH_ShipInfoManager.getInstance(),
         MCH_TankInfoManager.getInstance(), MCH_TurretInfoManager.getInstance()};
   private static MinecraftServer reloadingServer;

   private MCH_VehicleInfoReload() {}

   public static MCH_InfoManagerBase managerFor(MCH_EntityBaseVehicle vehicle) {
      int category = categoryOf(vehicle);
      return category >= 0 ? MANAGERS[category] : null;
   }

   public static int categoryOf(MCH_EntityBaseVehicle vehicle) {
      if(vehicle instanceof MCH_EntityHeli) return 0;
      if(vehicle instanceof MCP_EntityPlane) return 1;
      if(vehicle instanceof MCH_EntityShip) return 2;
      if(vehicle instanceof MCH_EntityTank) return 3;
      if(vehicle instanceof MCH_EntityTurret) return 4;
      return -1;
   }

   public static Prepared prepare(Scope scope, int category, String name) {
      MCH_ResourceHelper.refreshResourceSources();
      boolean reloadWeapons = scope != Scope.VEHICLE;
      Map<String, MCH_WeaponInfo> weapons = reloadWeapons ? MCH_WeaponInfoManager.prepareReload()
            : MCH_WeaponInfoManager.getSnapshot();
      if(weapons == null) throw new IllegalArgumentException("Weapon definitions could not be loaded");
      if(scope == Scope.VEHICLE && (category < 0 || category >= MANAGERS.length)) {
         throw new IllegalArgumentException("Unsupported MCHeli vehicle type");
      }
      Prepared result = new Prepared(weapons, reloadWeapons);
      for(int i = 0; i < MANAGERS.length; ++i) {
         MCH_InfoManagerBase manager = MANAGERS[i];
         Map<String, MCH_BaseVehicleInfo> active = manager.getMap();
         Map<String, MCH_BaseVehicleInfo> next = active;
         if(scope == Scope.ALL || (scope == Scope.VEHICLE && i == category)) {
            next = manager.prepareReload(scope == Scope.VEHICLE ? name : null,
                  (info, previous, line) -> ((MCH_BaseVehicleInfo)info).loadReloadLine(line, (MCH_BaseVehicleInfo)previous, weapons));
            if(next == null) throw new IllegalArgumentException(manager.getLastReloadError());
            result.registries.put(manager, next);
         }
         for(MCH_BaseVehicleInfo info : next.values()) {
            MCH_BaseVehicleInfo previous = active.get(info.name);
            if(info != previous) {
               if(previous != null) validateLayout(previous, info);
               validateParts(info);
               result.definitions.put(info, previous);
            }
            if(reloadWeapons || info != previous) validateWeapons(info, weapons);
         }
      }
      return result;
   }

   private static void validateLayout(MCH_BaseVehicleInfo previous, MCH_BaseVehicleInfo info) {
      if(previous.getNumSeat() != info.getNumSeat() || previous.getNumRack() != info.getNumRack()) {
         throw new IllegalArgumentException(info.name + ": seat or rack count changed; restart is required");
      }
      if(previous.inventorySize != info.inventorySize) {
         throw new IllegalArgumentException(info.name + ": cargo slot count changed; restart is required");
      }
   }

   private static void validateWeapons(MCH_BaseVehicleInfo info, Map<String, MCH_WeaponInfo> definitions) {
      // Weapon count and IDs are encoded as signed bytes by the existing vehicle packets.
      if(info.getWeaponNum() > Byte.MAX_VALUE) throw new IllegalArgumentException(info.name + ": too many weapon stations");
      for(int id = 0; id < info.getWeaponNum(); ++id) {
         MCH_BaseVehicleInfo.WeaponSet station = info.getWeaponSetById(id);
         if(station.weapons.isEmpty() || !MCH_WeaponCreator.canCreate(definitions.get(station.type))) {
            throw new IllegalArgumentException(info.name + ": invalid weapon definition " + station.type);
         }
      }
   }

   private static void validateParts(MCH_BaseVehicleInfo info) {
      if(!Float.isFinite(info.bodyWidth) || !Float.isFinite(info.bodyHeight)) {
         throw new IllegalArgumentException(info.name + ": vehicle dimensions must be finite");
      }
      for(Object part : info.partWeapon) {
         MCH_BaseVehicleInfo.PartWeapon weapon = (MCH_BaseVehicleInfo.PartWeapon)part;
         if(weapon.name.length == 0) throw new IllegalArgumentException(info.name + ": empty weapon part name");
      }
   }

   /** A null completion message indicates that server publication and entity updates succeeded. */
   public static void reloadServer(Scope scope, int category, String name, Consumer<String> completed) {
      MinecraftServer server = MinecraftServer.getServer();
      if(server == null) {
         completed.accept("Server is unavailable");
         return;
      }
      if(reloadingServer == server) {
         completed.accept("Another reload is pending");
         return;
      }
      Prepared pending;
      try {
         pending = prepare(scope, category, name);
      } catch(IllegalArgumentException e) {
         completed.accept(reportFailure(e.toString()));
         return;
      }
      reloadingServer = server;
      if(server.isSinglePlayer()) {
         MCH_MOD.proxy.prepareIntegratedVehicleReload(pending, scope, failure ->
               MCH_ServerTickHandler.scheduleServerTask(() -> {
                  if(MinecraftServer.getServer() != server) return;
                  if(failure != null) {
                     reloadingServer = null;
                     completed.accept(reportFailure(failure));
                  } else {
                     finishServerReload(server, scope, category, name, pending, completed);
                  }
               }));
      } else {
         finishServerReload(server, scope, category, name, pending, completed);
      }
   }

   private static void finishServerReload(MinecraftServer server, Scope scope, int category, String name,
         Prepared pending, Consumer<String> completed) {
      List<EntityUpdate> updates;
      try {
         updates = pending.prepareEntities(server.worldServers);
      } catch(IllegalArgumentException e) {
         reloadingServer = null;
         completed.accept(reportFailure(e.toString()));
         return;
      }
      try {
         pending.publish();
         pending.applyEntities(updates);
         if(server.isSinglePlayer()) MCH_MOD.proxy.applyIntegratedVehicleReload(pending, server);
         if(scope == Scope.VEHICLE) MCH_PacketNotifyInfoReloaded.sendVehicleUpdate(category, name);
         else MCH_PacketNotifyInfoReloaded.sendToAllClients(scope == Scope.ALL
               ? MCH_PacketNotifyInfoReloaded.RELOAD_ALL : MCH_PacketNotifyInfoReloaded.WEAPONS_UPDATED);
         for(EntityUpdate update : updates) update.synchronizeRiders();
      } finally {
         reloadingServer = null;
      }
      completed.accept(null);
   }

   public static String reportFailure(String reason) {
      MCH_Lib.Log("Vehicle settings reload failed: %s", reason);
      return reason;
   }

   public static final class Prepared {
      private final Map<MCH_InfoManagerBase, Map<String, MCH_BaseVehicleInfo>> registries = new LinkedHashMap<>();
      private final Map<MCH_BaseVehicleInfo, MCH_BaseVehicleInfo> definitions = new LinkedHashMap<>();
      private final Map<String, MCH_WeaponInfo> weapons;
      private final boolean reloadWeapons;

      private Prepared(Map<String, MCH_WeaponInfo> weapons, boolean reloadWeapons) {
         this.weapons = weapons;
         this.reloadWeapons = reloadWeapons;
      }

      /** Entries map each proposed definition to its previous snapshot, if any. */
      public Map<MCH_BaseVehicleInfo, MCH_BaseVehicleInfo> changedDefinitions() {
         return java.util.Collections.unmodifiableMap(this.definitions);
      }

      public Iterable<MCH_WeaponInfo> changedWeapons() {
         return this.reloadWeapons ? java.util.Collections.unmodifiableCollection(this.weapons.values())
               : java.util.Collections.<MCH_WeaponInfo>emptyList();
      }

      public List<EntityUpdate> prepareEntities(World... worlds) {
         List<EntityUpdate> updates = new ArrayList<>();
         for(World world : worlds) {
            if(world == null) continue;
            for(Object entity : world.loadedEntityList) {
               if(!(entity instanceof MCH_EntityBaseVehicle)) continue;
               MCH_EntityBaseVehicle vehicle = (MCH_EntityBaseVehicle)entity;
               MCH_BaseVehicleInfo previous = vehicle.getAcInfo();
               if(vehicle.isDead || previous == null) continue;
               Map<String, MCH_BaseVehicleInfo> registry = this.registries.get(managerFor(vehicle));
               MCH_BaseVehicleInfo candidate = registry == null ? previous : registry.get(previous.name);
               if(candidate == null) candidate = previous;
               if(candidate != previous || this.reloadWeapons) {
                  validateLayout(previous, candidate);
                  updates.add(new EntityUpdate(vehicle, candidate, vehicle.buildWeapons(candidate, this.weapons, true)));
               }
            }
         }
         return updates;
      }

      public void publish() {
         if(this.reloadWeapons) MCH_WeaponInfoManager.publishReload(this.weapons);
         for(Map.Entry<MCH_InfoManagerBase, Map<String, MCH_BaseVehicleInfo>> entry : this.registries.entrySet()) {
            entry.getKey().publishReload(entry.getValue());
         }
      }

      public void applyEntities(List<EntityUpdate> updates) {
         for(EntityUpdate update : updates) update.vehicle.applyReloadedInfo(update.info, update.weapons);
      }
   }

   public static final class EntityUpdate {
      public final MCH_EntityBaseVehicle vehicle;
      private final MCH_BaseVehicleInfo info;
      private final MCH_WeaponSet[] weapons;

      private EntityUpdate(MCH_EntityBaseVehicle vehicle, MCH_BaseVehicleInfo info, MCH_WeaponSet[] weapons) {
         this.vehicle = vehicle;
         this.info = info;
         this.weapons = weapons;
      }

      private void synchronizeRiders() {
         for(int i = 0; i <= this.vehicle.getSeatNum(); ++i) {
            Entity rider = this.vehicle.getEntityBySeatId(i);
            if(rider instanceof EntityPlayer) {
               MCH_PacketStatusResponse.sendStatus(this.vehicle, (EntityPlayer)rider);
               MCH_PacketNotifyAmmoNum.sendAllAmmoNum(this.vehicle, (EntityPlayer)rider);
            }
         }
      }
   }
}
