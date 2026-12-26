package mcheli;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.relauncher.Side;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import mcheli.aircraft.MCH_VehicleInfoReload;

import mcheli.aircraft.MCH_BaseVehicleInfo;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.aircraft.MCH_EntityHide;
import mcheli.aircraft.MCH_EntitySeat;
import mcheli.aircraft.MCH_RenderBaseVehicle;
import mcheli.aircraft.MCH_EntityVehicleWreck;
import mcheli.aircraft.MCH_RenderVehicleWreck;
import mcheli.aircraft.MCH_SoundUpdater;
import mcheli.aircraft.MCH_VehicleItemModelRender;
import mcheli.block.MCH_DraftingTableItemRender;
import mcheli.block.MCH_DraftingTableRenderer;
import mcheli.block.MCH_DraftingTableTileEntity;
import mcheli.chain.MCH_EntityChain;
import mcheli.chain.MCH_RenderChain;
import mcheli.command.MCH_GuiTitle;
import mcheli.container.MCH_EntityContainer;
import mcheli.container.MCH_RenderContainer;
import mcheli.debug.MCH_RenderTest;
import mcheli.flare.MCH_EntityChaff;
import mcheli.flare.MCH_EntityFlare;
import mcheli.flare.MCH_RenderChaff;
import mcheli.flare.MCH_RenderFlare;
import mcheli.gltd.MCH_EntityGLTD;
import mcheli.gltd.MCH_ItemGLTDRender;
import mcheli.gltd.MCH_RenderGLTD;
import mcheli.helicopter.MCH_EntityHeli;
import mcheli.helicopter.MCH_HeliInfo;
import mcheli.helicopter.MCH_HeliInfoManager;
import mcheli.helicopter.MCH_RenderHeli;
import mcheli.hud.MCH_HudManager;
import mcheli.lweapon.MCH_ItemLightWeaponRender;
import mcheli.item.MCH_ItemInfoManager;
import mcheli.lod.MCH_VehicleLODManager;
import mcheli.network.packets.PacketVehicleLODSnapshot;
import mcheli.multiplay.MCH_MultiplayClient;
import mcheli.parachute.MCH_EntityParachute;
import mcheli.parachute.MCH_RenderParachute;
import mcheli.particles.MCH_ParticlesUtil;
import mcheli.particles.MCH_ParticleTexture;
import mcheli.plane.MCP_EntityPlane;
import mcheli.plane.MCP_PlaneInfo;
import mcheli.plane.MCP_PlaneInfoManager;
import mcheli.plane.MCP_RenderPlane;
import mcheli.ship.MCH_EntityShip;
import mcheli.ship.MCH_RenderShip;
import mcheli.ship.MCH_ShipInfo;
import mcheli.ship.MCH_ShipInfoManager;
import mcheli.tank.MCH_EntityTank;
import mcheli.tank.MCH_RenderTank;
import mcheli.tank.MCH_TankInfo;
import mcheli.tank.MCH_TankInfoManager;
import mcheli.throwable.MCH_EntityThrowable;
import mcheli.throwable.MCH_RenderThrowable;
import mcheli.throwable.MCH_ThrowableInfo;
import mcheli.throwable.MCH_ThrowableInfoManager;
import mcheli.tool.MCH_ItemRenderWrench;
import mcheli.tool.rangefinder.MCH_ItemRenderRangeFinder;
import mcheli.uav.MCH_EntityUavStation;
import mcheli.uav.MCH_RenderUavStation;
import mcheli.vehicle.MCH_EntityTurret;
import mcheli.vehicle.MCH_RenderTurret;
import mcheli.vehicle.MCH_TurretInfo;
import mcheli.vehicle.MCH_TurretInfoManager;
import mcheli.weapon.*;
import mcheli.wrapper.W_Item;
import mcheli.wrapper.W_McClient;
import mcheli.wrapper.W_MinecraftForgeClient;
import mcheli.wrapper.W_Reflection;
import mcheli.wrapper.W_TickRegistry;
import mcheli.wrapper.modelloader.W_MetasequoiaObject;
import mcheli.wrapper.modelloader.W_ModelCustom;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.network.Packet;
import net.minecraft.util.IChatComponent;
import net.minecraftforge.client.model.IModelCustom;
import net.minecraftforge.common.MinecraftForge;
import mcheli.multithread.MultiThreadModelManager;

import mcheli.mob.MCH_EntityGunner;
import mcheli.mob.MCH_RenderGunner;

public class MCH_ClientProxy extends MCH_CommonProxy {

   @Override
   public Object createVehicleWorkshopGui(MCH_EntityBaseVehicle vehicle) {
      return new mcheli.gui.MCH_GuiVehicleWorkshop(new mcheli.gui.MCH_ContainerVehicleWorkshop(vehicle));
   }

   @Override
   public Object createMetallurgyGui(int id, net.minecraft.entity.player.EntityPlayer player,
       net.minecraft.world.World world, int x, int y, int z) {
      net.minecraft.tileentity.TileEntity tile = world.getTileEntity(x, y, z);
      if ((id == mcheli.gui.MCH_GuiCommonHandler.GUIID_BLAST_FURNACE && tile instanceof mcheli.metallurgy.MCH_BlastFurnaceTile)
          || (id == mcheli.gui.MCH_GuiCommonHandler.GUIID_STEEL_FOUNDRY && tile instanceof mcheli.metallurgy.MCH_FoundryTile)) {
         return new mcheli.metallurgy.MCH_MetallurgyGui(player.inventory, (mcheli.metallurgy.MCH_MetallurgyTile) tile);
      }
      return null;
   }

   private static final java.util.Set LOADED_VEHICLE_MODELS = java.util.Collections.newSetFromMap(
         new java.util.WeakHashMap());
   private static final java.util.Set FAILED_VEHICLE_MODELS = java.util.Collections.newSetFromMap(
         new java.util.WeakHashMap());
   private static long vehicleModelResourceGeneration;

   private final MCH_RenderRWR rwrRenderer = new MCH_RenderRWR();
   public String lastLoadHUDPath = "";
   private long nextTargetedReloadId;
   private long pendingTargetedReloadId;
   private int pendingTargetedEntityId = -1;
   private String pendingTargetedDefinition;
   private Object pendingTargetedWorld;
   private long pendingTargetedDeadline;


   public String getDataDir() {
      return Minecraft.getMinecraft().mcDataDir.getPath();
   }

   @Override
   public void registerAddonResourcePack() {
      try {
         MCH_AddonResourcePack addonPack = new MCH_AddonResourcePack();
         // Register as a default pack so refreshResources() retains the live addon source.
         java.lang.reflect.Field field = Minecraft.class.getDeclaredField("defaultResourcePacks");
         field.setAccessible(true);
         @SuppressWarnings("unchecked")
         java.util.List<net.minecraft.client.resources.IResourcePack> defaultPacks =
             (java.util.List<net.minecraft.client.resources.IResourcePack>) field.get(Minecraft.getMinecraft());
         defaultPacks.add(addonPack);
         MCH_Lib.Log("Registered live MCHeli resource pack");
      } catch (Exception e) {
         MCH_Lib.Log("Failed to register addon resource pack: %s", e.getMessage());
      }
   }

   public void registerRenderer() {
      MinecraftForge.EVENT_BUS.register(MCH_VehicleLODManager.INSTANCE);
      RenderingRegistry.registerEntityRenderingHandler(MCH_EntitySeat.class, new MCH_RenderTest(0.0F, 0.0F, 0.0F, "seat"));
      RenderingRegistry.registerEntityRenderingHandler(MCH_EntityHeli.class, new MCH_RenderHeli());
      RenderingRegistry.registerEntityRenderingHandler(MCP_EntityPlane.class, new MCP_RenderPlane());
      RenderingRegistry.registerEntityRenderingHandler(MCH_EntityShip.class, new MCH_RenderShip());
      RenderingRegistry.registerEntityRenderingHandler(MCH_EntityTank.class, new MCH_RenderTank());
      RenderingRegistry.registerEntityRenderingHandler(MCH_EntityVehicleWreck.class, new MCH_RenderVehicleWreck());
      RenderingRegistry.registerEntityRenderingHandler(MCH_EntityGLTD.class, new MCH_RenderGLTD());
      RenderingRegistry.registerEntityRenderingHandler(MCH_EntityChain.class, new MCH_RenderChain());
      RenderingRegistry.registerEntityRenderingHandler(MCH_EntityParachute.class, new MCH_RenderParachute());
      RenderingRegistry.registerEntityRenderingHandler(MCH_EntityContainer.class, new MCH_RenderContainer());
      RenderingRegistry.registerEntityRenderingHandler(MCH_EntityTurret.class, new MCH_RenderTurret());
      RenderingRegistry.registerEntityRenderingHandler(MCH_EntityUavStation.class, new MCH_RenderUavStation());
      RenderingRegistry.registerEntityRenderingHandler(MCH_EntityCartridge.class, new MCH_RenderCartridge());
      RenderingRegistry.registerEntityRenderingHandler(MCH_EntityHide.class, new MCH_RenderNull());
      RenderingRegistry.registerEntityRenderingHandler(MCH_ViewEntityDummy.class, new MCH_RenderNull());
      RenderingRegistry.registerEntityRenderingHandler(MCH_EntityRocket.class, new MCH_RenderBullet());
      RenderingRegistry.registerEntityRenderingHandler(MCH_EntityLineCharge.class, new MCH_RenderLineCharge());
      RenderingRegistry.registerEntityRenderingHandler(MCH_EntityTvMissile.class, new MCH_RenderTvMissile());
      RenderingRegistry.registerEntityRenderingHandler(MCH_EntityBullet.class, new MCH_RenderBullet());
      RenderingRegistry.registerEntityRenderingHandler(MCH_EntityA10.class, new MCH_RenderA10());
      RenderingRegistry.registerEntityRenderingHandler(MCH_EntityAAMissile.class, new MCH_RenderAAMissile());
      RenderingRegistry.registerEntityRenderingHandler(MCH_EntityASMissile.class, new MCH_RenderASMissile());
      RenderingRegistry.registerEntityRenderingHandler(MCH_EntityATMissile.class, new MCH_RenderATMissile());
      RenderingRegistry.registerEntityRenderingHandler(MCH_EntityTorpedo.class, new MCH_RenderBullet());
      RenderingRegistry.registerEntityRenderingHandler(MCH_EntityBomb.class, new MCH_RenderBomb());
      RenderingRegistry.registerEntityRenderingHandler(MCH_EntityMarkerRocket.class, new MCH_RenderBullet());
      RenderingRegistry.registerEntityRenderingHandler(MCH_EntityDispensedItem.class, new MCH_RenderNone());
      RenderingRegistry.registerEntityRenderingHandler(MCH_EntityFlare.class, new MCH_RenderFlare());
      RenderingRegistry.registerEntityRenderingHandler(MCH_EntityThrowable.class, new MCH_RenderThrowable());
      RenderingRegistry.registerEntityRenderingHandler(MCH_EntityGunner.class, new MCH_RenderGunner());
      RenderingRegistry.registerEntityRenderingHandler(MCH_EntityLockBox.class, new MCH_RenderLockBox());
      RenderingRegistry.registerEntityRenderingHandler(MCH_EntityChaff.class, new MCH_RenderChaff());
      W_MinecraftForgeClient.registerItemRenderer(MCH_MOD.itemJavelin, new MCH_ItemLightWeaponRender());
      W_MinecraftForgeClient.registerItemRenderer(MCH_MOD.itemStinger, new MCH_ItemLightWeaponRender());
      W_MinecraftForgeClient.registerItemRenderer(MCH_MOD.itemRpg, new MCH_ItemLightWeaponRender());
      W_MinecraftForgeClient.registerItemRenderer(MCH_MOD.invisibleItem, new MCH_InvisibleItemRender());
      W_MinecraftForgeClient.registerItemRenderer(MCH_MOD.itemGLTD, new MCH_ItemGLTDRender());
      W_MinecraftForgeClient.registerItemRenderer(MCH_MOD.itemWrench, new MCH_ItemRenderWrench());
      W_MinecraftForgeClient.registerItemRenderer(MCH_MOD.itemRangeFinder, new MCH_ItemRenderRangeFinder());
      this.registerVehicleItemRenderers();
   }

   private void registerVehicleItemRenderers() {
      MCH_VehicleItemModelRender renderer = new MCH_VehicleItemModelRender();
      if(Minecraft.getMinecraft().getResourceManager() instanceof net.minecraft.client.resources.IReloadableResourceManager) {
         ((net.minecraft.client.resources.IReloadableResourceManager)Minecraft.getMinecraft().getResourceManager())
                 .registerReloadListener(renderer);
      }
      registerVehicleItemRenderers(MCH_HeliInfoManager.map.values().iterator(), renderer);
      registerVehicleItemRenderers(MCP_PlaneInfoManager.map.values().iterator(), renderer);
      registerVehicleItemRenderers(MCH_ShipInfoManager.map.values().iterator(), renderer);
      registerVehicleItemRenderers(MCH_TankInfoManager.map.values().iterator(), renderer);
      registerVehicleItemRenderers(MCH_TurretInfoManager.map.values().iterator(), renderer);
   }

   private void registerVehicleItemRenderers(Iterator iterator, MCH_VehicleItemModelRender renderer) {
      while(iterator.hasNext()) {
         MCH_BaseVehicleInfo info = (MCH_BaseVehicleInfo)iterator.next();
         if(info != null && info.getItem() != null) {
            W_MinecraftForgeClient.registerItemRenderer(info.getItem(), renderer);
         }
      }
   }

   public void registerBlockRenderer() {
      mcheli.landmine.MCH_LandmineRenderer.register();
      ClientRegistry.bindTileEntitySpecialRenderer(MCH_DraftingTableTileEntity.class, new MCH_DraftingTableRenderer());
      W_MinecraftForgeClient.registerItemRenderer(W_Item.getItemFromBlock(MCH_MOD.blockDraftingTable), new MCH_DraftingTableItemRender());
      mcheli.metallurgy.MCH_MetallurgyRenderer blast = new mcheli.metallurgy.MCH_MetallurgyRenderer(false);
      mcheli.metallurgy.MCH_MetallurgyRenderer foundry = new mcheli.metallurgy.MCH_MetallurgyRenderer(true);
      ClientRegistry.bindTileEntitySpecialRenderer(mcheli.metallurgy.MCH_BlastFurnaceTile.class, blast);
      ClientRegistry.bindTileEntitySpecialRenderer(mcheli.metallurgy.MCH_FoundryTile.class, foundry);
      W_MinecraftForgeClient.registerItemRenderer(W_Item.getItemFromBlock(mcheli.metallurgy.MCH_Metallurgy.blastFurnace), blast);
      W_MinecraftForgeClient.registerItemRenderer(W_Item.getItemFromBlock(mcheli.metallurgy.MCH_Metallurgy.foundry), foundry);
   }


   @Override
   public void scheduleClientInfoReload(MCH_VehicleInfoReload.Scope scope, int category, String name) {
      this.scheduleClientTask(() -> {
         Minecraft mc = Minecraft.getMinecraft();
         // The integrated client receives the prepared snapshot directly from its server.
         if(mc.theWorld == null || mc.getIntegratedServer() != null) return;
         MCH_VehicleInfoReload.Prepared reload;
         List<MCH_VehicleInfoReload.EntityUpdate> updates;
         try {
            reload = MCH_VehicleInfoReload.prepare(scope, category, name);
            if(scope == MCH_VehicleInfoReload.Scope.ALL) {
               MCH_ItemInfoManager.reload();
               MCH_ThrowableInfoManager.reload();
            }
            prepareReloadModels(reload, scope);
            updates = reload.prepareEntities(mc.theWorld);
         } catch(IllegalArgumentException | IllegalStateException e) {
            chatTargetedReload(false, MCH_VehicleInfoReload.reportFailure(e.toString()));
            return;
         }
         reload.publish();
         applyClientReload(reload, updates);
      });
   }

   @Override
   public void prepareIntegratedVehicleReload(MCH_VehicleInfoReload.Prepared reload,
         MCH_VehicleInfoReload.Scope scope, Consumer<String> completed) {
      this.scheduleClientTask(() -> {
         Minecraft mc = Minecraft.getMinecraft();
         if(mc.theWorld == null || mc.getIntegratedServer() == null) {
            completed.accept("Client world unloaded");
            return;
         }
         try {
            prepareReloadModels(reload, scope);
            reload.prepareEntities(mc.theWorld);
         } catch(IllegalArgumentException | IllegalStateException e) {
            completed.accept(e.toString());
            return;
         }
         completed.accept(null);
      });
   }

   @Override
   public void applyIntegratedVehicleReload(MCH_VehicleInfoReload.Prepared reload, net.minecraft.server.MinecraftServer server) {
      this.scheduleClientTask(() -> {
         Minecraft mc = Minecraft.getMinecraft();
         if(mc.theWorld == null || mc.getIntegratedServer() != server) return;
         applyClientReload(reload, reload.prepareEntities(mc.theWorld));
      });
   }

   private void refreshClientReloadResources() {
      Minecraft.getMinecraft().refreshResources();
      MCH_VehicleItemModelRender.resetForReload();
      MCH_ModelManager.clearForReload();
      this.registerModels();
      this.reloadHUD();
   }

   private void prepareReloadModels(MCH_VehicleInfoReload.Prepared reload, MCH_VehicleInfoReload.Scope scope) {
      java.util.Set<?> loaded = java.util.Collections.emptySet();
      if(scope == MCH_VehicleInfoReload.Scope.ALL) {
         loaded = new java.util.HashSet<Object>(LOADED_VEHICLE_MODELS);
         this.refreshClientReloadResources();
      }
      registerWeaponModels(reload.changedWeapons());
      if(scope == MCH_VehicleInfoReload.Scope.WEAPONS) return;
      for(Map.Entry<MCH_BaseVehicleInfo, MCH_BaseVehicleInfo> entry : reload.changedDefinitions().entrySet()) {
         MCH_BaseVehicleInfo info = entry.getKey();
         MCH_BaseVehicleInfo previous = entry.getValue();
         // Full reloads keep lazy registration for definitions the client has never rendered.
         if(scope != MCH_VehicleInfoReload.Scope.VEHICLE && !loaded.contains(previous)) continue;
         this.registerVehicleModel(info, true);
      }
   }

   private void applyClientReload(MCH_VehicleInfoReload.Prepared reload, List<MCH_VehicleInfoReload.EntityUpdate> updates) {
      reload.applyEntities(updates);
      for(MCH_BaseVehicleInfo previous : reload.changedDefinitions().values()) {
         if(previous == null) continue;
         MCH_VehicleItemModelRender.invalidate(previous);
         mcheli.tank.MCH_TurretPopModelCache.invalidate(previous);
         mcheli.aircraft.MCH_MilitaryAttachmentRender.invalidate(previous);
      }
      for(MCH_VehicleInfoReload.EntityUpdate update : updates)
         MCH_VehicleLODManager.INSTANCE.invalidate(update.vehicle.getUniqueID());
   }

   @Override
   public void openRemoteConsole(boolean onboard) {
      mcheli.uav.MCH_RemoteClient.open(onboard);
   }

   @Override
   public void receiveProjectileTrace(mcheli.weapon.MCH_PacketProjectileTrace trace) {
      mcheli.aircraft.MCH_ComponentDebugHud.receive(trace);
   }

   @Override
   public void receiveRemoteStatus(mcheli.uav.MCH_PacketRemoteStatus status) {
      mcheli.uav.MCH_RemoteClient.receive(status);
   }

   @Override
   public mcheli.wrapper.W_PacketBase wrapRemoteInput(mcheli.wrapper.W_PacketBase packet) {
      return mcheli.uav.MCH_RemoteClient.wrap(packet);
   }

   @Override
   public void scheduleClientTask(Runnable task) {
      Minecraft.getMinecraft().func_152344_a(task);
   }

   public boolean requestTargetedVehicleReload(MCH_EntityBaseVehicle vehicle) {
      Minecraft mc = Minecraft.getMinecraft();
      if(this.pendingTargetedReloadId != 0L) {
         chatTargetedReload(false, "A vehicle reload request is already pending");
         return false;
      }
      if(vehicle == null || vehicle.getAcInfo() == null) return false;
      long id = ++this.nextTargetedReloadId;
      if(id == 0L) id = ++this.nextTargetedReloadId;
      this.pendingTargetedReloadId = id;
      this.pendingTargetedEntityId = vehicle.getEntityId();
      this.pendingTargetedDefinition = vehicle.getAcInfo().name;
      this.pendingTargetedWorld = mc.theWorld;
      this.pendingTargetedDeadline = System.currentTimeMillis() + 10000L;
      mcheli.aircraft.MCH_PacketNotifyInfoReloaded.sendTargetedRequest(id, vehicle.getEntityId());
      return true;
   }

   public boolean isTargetedVehicleReloadPending() { return this.pendingTargetedReloadId != 0L; }

   public void tickTargetedVehicleReload() {
      if(this.pendingTargetedReloadId == 0L) return;
      Minecraft mc = Minecraft.getMinecraft();
      if(mc.theWorld == null || mc.theWorld != this.pendingTargetedWorld) {
         clearTargetedReload();
      } else if(System.currentTimeMillis() >= this.pendingTargetedDeadline) {
         clearTargetedReload();
         chatTargetedReload(false, "Request timed out");
      }
   }

   private void clearTargetedReload() {
      this.pendingTargetedReloadId = 0L;
      this.pendingTargetedEntityId = -1;
      this.pendingTargetedDefinition = null;
      this.pendingTargetedWorld = null;
      this.pendingTargetedDeadline = 0L;
   }

   private void chatTargetedReload(boolean success, String text) {
      if(Minecraft.getMinecraft().thePlayer != null)
         Minecraft.getMinecraft().thePlayer.addChatMessage(new net.minecraft.util.ChatComponentText(
               success ? "Vehicle configuration reloaded: " + text : "Vehicle reload failed: " + text));
   }

   @Override
   public void scheduleTargetedVehicleReload(long requestId, int entityId,
         String definition, boolean success, String reason) {
      this.scheduleClientTask(() -> {
         if(requestId == 0L || requestId != this.pendingTargetedReloadId) return;
         if(Minecraft.getMinecraft().theWorld == this.pendingTargetedWorld) {
            boolean matches = !success || (entityId == this.pendingTargetedEntityId
                  && definition.equals(this.pendingTargetedDefinition));
            this.chatTargetedReload(success && matches, matches ? (success ? definition : reason)
                  : "Reload response did not match the request");
         }
         this.clearTargetedReload();
      });
   }

   public void registerModels() {
      synchronized(MCH_ClientProxy.class) {
         LOADED_VEHICLE_MODELS.clear();
         FAILED_VEHICLE_MODELS.clear();
      }
      MCH_ModelManager.setForceReloadMode(true);
      MCH_RenderBaseVehicle.debugModel = MCH_ModelManager.load("box");
      MCH_ModelManager.load("a-10");
      MCH_RenderGLTD.model = MCH_ModelManager.load("gltd");
      MCH_ModelManager.load("chain");
      MCH_ModelManager.load("container");
      MCH_ModelManager.load("parachute1");
      MCH_ModelManager.load("parachute2");
      MCH_ModelManager.load("lweapons", "fim92");
      MCH_ModelManager.load("lweapons", "fgm148");
      MCH_ModelManager.load("lweapons", "rpg7");
      String[] iteratedValueIndex = MCH_RenderUavStation.MODEL_NAME;
      int wi = iteratedValueIndex.length;

      for(int iteratedValueIndex1 = 0; iteratedValueIndex1 < wi; ++iteratedValueIndex1) {
         String s = iteratedValueIndex[iteratedValueIndex1];
         MCH_ModelManager.load(s);
      }

      MCH_ModelManager.load("wrench");
      MCH_ModelManager.load("rangefinder");
      MCH_HeliInfoManager.getInstance();

      // Vehicle definitions stay lightweight. Body and part meshes are finalized on
      // the client render thread when an entity, item, or preview first consumes them.
      MultiThreadModelManager.start(this);

      registerModels_Bullet();
      MCH_DefaultBulletModels.Bullet = this.loadBulletModel("bullet");
      MCH_DefaultBulletModels.AAMissile = this.loadBulletModel("aamissile");
      MCH_DefaultBulletModels.ATMissile = this.loadBulletModel("asmissile");
      MCH_DefaultBulletModels.ASMissile = this.loadBulletModel("asmissile");
      MCH_DefaultBulletModels.Bomb = this.loadBulletModel("bomb");
      MCH_DefaultBulletModels.Rocket = this.loadBulletModel("rocket");
      MCH_DefaultBulletModels.Torpedo = this.loadBulletModel("torpedo");

      Iterator<?> throwableInfoIterator = MCH_ThrowableInfoManager.getValues().iterator();
      while(throwableInfoIterator.hasNext()) {
         MCH_ThrowableInfo throwableInfo = (MCH_ThrowableInfo)throwableInfoIterator.next();
         throwableInfo.model = MCH_ModelManager.load("throwable", throwableInfo.name);
      }

      MCH_ModelManager.load("blocks", "drafting_table");
   }

   public static void registerModels_Throwable(){
      System.out.println("Loading throwable");

      for (Object obj : MCH_ThrowableInfoManager.getValues()) {
         if (obj instanceof MCH_ThrowableInfo) { // Ensure the object is of type MCH_ThrowableInfo
            MCH_ThrowableInfo throwableInfo = (MCH_ThrowableInfo) obj;
            IModelCustom modelCustom = MCH_ModelManager.load("throwable", throwableInfo.name);
            if (modelCustom != null) {
               System.out.println("Adding model for " + throwableInfo.name);
               throwableInfo.model = modelCustom;
            } else {
               System.out.println("ERROR: No model found for throwable " + throwableInfo.name);
            }
         } else {
            System.out.println("ERROR: Invalid object type in throwable info manager");
         }
      }
   }

   public static void registerModels_Bullet() {
      registerWeaponModels(MCH_WeaponInfoManager.getValues());
   }

   private static void registerWeaponModels(Iterable<MCH_WeaponInfo> definitions) {
      for(MCH_WeaponInfo wi : definitions) {
         IModelCustom m = null;
         if(!wi.bulletModelName.isEmpty()) {
            m = MCH_ModelManager.load("bullets", wi.bulletModelName);
            if(m != null) {
               wi.bulletModel = new MCH_BulletModel(wi.bulletModelName, m);
            }
         }

         if(!wi.bombletModelName.isEmpty()) {
            m = MCH_ModelManager.load("bullets", wi.bombletModelName);
            if(m != null) {
               wi.bombletModel = new MCH_BulletModel(wi.bombletModelName, m);
            }
         }

         if(wi.cartridge != null && !wi.cartridge.name.isEmpty()) {
            wi.cartridge.model = MCH_ModelManager.load("bullets", wi.cartridge.name);
            if(wi.cartridge.model == null) {
               wi.cartridge = null;
            }
         }
      }

   }

   public static synchronized boolean needsVehicleModelRegistration(MCH_BaseVehicleInfo info) {
      return info != null && !LOADED_VEHICLE_MODELS.contains(info) && !FAILED_VEHICLE_MODELS.contains(info);
   }

   public static synchronized void ensureVehicleModel(MCH_BaseVehicleInfo info) {
      if(info == null || LOADED_VEHICLE_MODELS.contains(info) || FAILED_VEHICLE_MODELS.contains(info)
            || !(MCH_MOD.proxy instanceof MCH_ClientProxy)) {
         return;
      }
      MCH_ClientProxy proxy = (MCH_ClientProxy)MCH_MOD.proxy;
      try {
         proxy.registerVehicleModel(info, false);
      } catch(RuntimeException failure) {
         if(markVehicleModelFailure(info)) {
            MCH_Lib.Log("Vehicle model registration failed: directory=%s name=%s generation=%d (%s). "
                        + "This definition will be retried after a resource or targeted vehicle reload.",
                  info.getDirectoryName(), info.name, Long.valueOf(vehicleModelResourceGeneration),
                  failure.getMessage());
         }
      }
      MCH_ModelManager.logDiagnostics();
   }

   private void registerVehicleModel(MCH_BaseVehicleInfo info, boolean reload) {
      if(info instanceof MCH_HeliInfo) this.registerModelsHeli((MCH_HeliInfo)info, reload);
      else if(info instanceof MCP_PlaneInfo) this.registerModelsPlane((MCP_PlaneInfo)info, reload);
      else if(info instanceof MCH_ShipInfo) this.registerModelsShip((MCH_ShipInfo)info, reload);
      else if(info instanceof MCH_TankInfo) this.registerModelsTank((MCH_TankInfo)info, reload);
      else if(info instanceof MCH_TurretInfo) this.registerModelsVehicle((MCH_TurretInfo)info, reload);
   }

   public void registerModelsHeli(String name, boolean reload) {
      registerModelsHeli(MCH_HeliInfoManager.get(name), reload);
   }

   private void registerModelsHeli(MCH_HeliInfo info, boolean reload) {
      beginVehicleModelRegistration(info, reload);
      info.model = MCH_ModelManager.loadWithoutFailureLog("helicopters", info.name, reload);
      requireBodyModel("helicopters", info);

      MCH_HeliInfo.Rotor rotor;
      for(Iterator iteratedValueIndex = info.rotorList.iterator(); iteratedValueIndex.hasNext(); rotor.model = this.loadPartModel("helicopters", info, rotor.modelName, reload)) {
         rotor = (MCH_HeliInfo.Rotor)iteratedValueIndex.next();
      }

      this.registerCommonPart("helicopters", info, reload);
      finishVehicleModelRegistration(info);
   }

   public void registerModelsPlane(String name, boolean reload) {
      registerModelsPlane(MCP_PlaneInfoManager.get(name), reload);
   }

   private void registerModelsPlane(MCP_PlaneInfo info, boolean reload) {
      beginVehicleModelRegistration(info, reload);
      info.model = MCH_ModelManager.loadWithoutFailureLog("planes", info.name, reload);
      requireBodyModel("planes", info);
      if (info.interiorModelName != null) {
         IModelCustom interior = MCH_ModelManager.loadWithoutFailureLog("planes", info.interiorModelName, reload);
         if (!(info.model instanceof W_MetasequoiaObject) || !(interior instanceof W_MetasequoiaObject)) {
            throw new IllegalStateException("Plane interior requires MQO assets for " + info.name + " and " + info.interiorModelName);
         }
         info.model = ((W_MetasequoiaObject) info.model).withVariant((W_MetasequoiaObject) interior);
      }

      Iterator iteratedValueIndex;
      MCH_BaseVehicleInfo.DrawnPart w;
      for(iteratedValueIndex = info.nozzles.iterator(); iteratedValueIndex.hasNext(); w.model = this.loadPartModel("planes", info, w.modelName, reload)) {
         w = (MCH_BaseVehicleInfo.DrawnPart)iteratedValueIndex.next();
      }

      iteratedValueIndex = info.rotorList.iterator();

      Iterator iteratedValueIndex1;
      while(iteratedValueIndex.hasNext()) {
         MCP_PlaneInfo.Rotor w1 = (MCP_PlaneInfo.Rotor)iteratedValueIndex.next();
         w1.model = this.loadPartModel("planes", info, w1.modelName, reload);

         MCP_PlaneInfo.Blade p;
         for(iteratedValueIndex1 = w1.blades.iterator(); iteratedValueIndex1.hasNext(); p.model = this.loadPartModel("planes", info, p.modelName, reload)) {
            p = (MCP_PlaneInfo.Blade)iteratedValueIndex1.next();
         }
      }

      iteratedValueIndex = info.wingList.iterator();

      while(iteratedValueIndex.hasNext()) {
         MCP_PlaneInfo.Wing w2 = (MCP_PlaneInfo.Wing)iteratedValueIndex.next();
         w2.model = this.loadPartModel("planes", info, w2.modelName, reload);
         MCP_PlaneInfo.Pylon p1;
         if(w2.pylonList != null) {
            for(iteratedValueIndex1 = w2.pylonList.iterator(); iteratedValueIndex1.hasNext(); p1.model = this.loadPartModel("planes", info, p1.modelName, reload)) {
               p1 = (MCP_PlaneInfo.Pylon)iteratedValueIndex1.next();
            }
         }
      }

      this.registerCommonPart("planes", info, reload);
      finishVehicleModelRegistration(info);
   }

   public void registerModelsShip(String name, boolean reload) {
      registerModelsShip(MCH_ShipInfoManager.get(name), reload);
   }

   private void registerModelsShip(MCH_ShipInfo info, boolean reload) {
      beginVehicleModelRegistration(info, reload);
      info.model = MCH_ModelManager.loadWithoutFailureLog("ships", info.name, reload);
      requireBodyModel("ships", info);
      info.lodModel = info.useLodModel ? loadVehicleLodModel("ships", info.name, reload) : null;

      Iterator iteratedValueIndex;
      MCH_BaseVehicleInfo.DrawnPart w;
      for(iteratedValueIndex = info.nozzles.iterator(); iteratedValueIndex.hasNext(); w.model = this.loadPartModel("ships", info, w.modelName, reload)) {
         w = (MCH_BaseVehicleInfo.DrawnPart)iteratedValueIndex.next();
      }

      iteratedValueIndex = info.rotorList.iterator();

      Iterator iteratedValueIndex1;
      while(iteratedValueIndex.hasNext()) {
         MCH_ShipInfo.Rotor w1 = (MCH_ShipInfo.Rotor)iteratedValueIndex.next();
         w1.model = this.loadPartModel("ships", info, w1.modelName, reload);

         MCH_ShipInfo.Blade p;
         for(iteratedValueIndex1 = w1.blades.iterator(); iteratedValueIndex1.hasNext(); p.model = this.loadPartModel("ships", info, p.modelName, reload)) {
            p = (MCH_ShipInfo.Blade)iteratedValueIndex1.next();
         }
      }

      iteratedValueIndex = info.wingList.iterator();

      while(iteratedValueIndex.hasNext()) {
         MCH_ShipInfo.Wing w2 = (MCH_ShipInfo.Wing)iteratedValueIndex.next();
         w2.model = this.loadPartModel("ships", info, w2.modelName, reload);
         MCH_ShipInfo.Pylon p1;
         if(w2.pylonList != null) {
            for(iteratedValueIndex1 = w2.pylonList.iterator(); iteratedValueIndex1.hasNext(); p1.model = this.loadPartModel("ships", info, p1.modelName, reload)) {
               p1 = (MCH_ShipInfo.Pylon)iteratedValueIndex1.next();
            }
         }
      }

      this.registerCommonPart("ships", info, reload);
      finishVehicleModelRegistration(info);
   }

   public void registerModelsVehicle(String name, boolean reload) {
      registerModelsVehicle(MCH_TurretInfoManager.get(name), reload);
   }

   private void registerModelsVehicle(MCH_TurretInfo info, boolean reload) {
      beginVehicleModelRegistration(info, reload);
      String turretDirectory = info.getDirectoryName();
      info.model = MCH_ModelManager.loadWithoutFailureLog(turretDirectory, info.name, reload);
      requireBodyModel(turretDirectory, info);
      Iterator iteratedValueIndex = info.partList.iterator();

      while(iteratedValueIndex.hasNext()) {
         MCH_TurretInfo.VPart vp = (MCH_TurretInfo.VPart)iteratedValueIndex.next();
         vp.model = this.loadPartModel(turretDirectory, info, vp.modelName, reload);
         if(vp.child != null) {
            this.registerVCPModels(info, vp, reload);
         }
      }

      this.registerCommonPart(turretDirectory, info, reload);
      finishVehicleModelRegistration(info);
   }

   public void registerModelsTank(String name, boolean reload) {
      registerModelsTank(MCH_TankInfoManager.get(name), reload);
   }

   private void registerModelsTank(MCH_TankInfo info, boolean reload) {
      beginVehicleModelRegistration(info, reload);
      info.model = MCH_ModelManager.loadWithoutFailureLog("tanks", info.name, reload);
      requireBodyModel("tanks", info);
      if (info.sharedModelName != null) {
         IModelCustom shared = MCH_ModelManager.loadWithoutFailureLog("tanks", info.sharedModelName, reload);
         if (!(shared instanceof W_MetasequoiaObject) || !(info.model instanceof W_MetasequoiaObject)) {
            throw new IllegalStateException("Shared tank model requires MQO assets for " + info.sharedModelName + " and " + info.name);
         }
         info.model = ((W_MetasequoiaObject) shared).withVariant((W_MetasequoiaObject) info.model);
      }
      info.lodModel = info.useLodModel ? loadVehicleLodModel("tanks", info.name, reload) : null;
      this.registerCommonPart("tanks", info, reload);
      finishVehicleModelRegistration(info);
   }

   public MCH_BulletModel loadBulletModel(String name) {
      IModelCustom m = MCH_ModelManager.load("bullets", name);
      return m != null?new MCH_BulletModel(name, m):null;
   }

   private IModelCustom loadPartModel(String path, MCH_BaseVehicleInfo info, String part, boolean reload) {
      if(info.model instanceof W_ModelCustom && ((W_ModelCustom)info.model).containsPart("$" + part)) {
         return null;
      }
      IModelCustom model = MCH_ModelManager.loadWithoutFailureLog(path, info.name + "_" + part, reload);
      if(model == null) {
         MCH_Lib.Log("Vehicle model part unavailable: %s/%s (expected $%s or models/%s/%s_%s.[mqo|obj|tcn])",
               path, info.name, part, path, info.name, part);
      } else {
         info.hasExternalModelParts = true;
      }
      return model;
   }

   private static IModelCustom loadVehicleLodModel(String path, String name, boolean reload) {
      IModelCustom model = MCH_ModelManager.loadWithoutFailureLog(path, name + "_lod", reload);
      if(model == null) {
         MCH_Lib.Log("Vehicle LOD model unavailable: models/%s/%s_lod.[mqo|obj|tcn]. Using the regular model.",
               path, name);
      }
      return model;
   }

   private static synchronized void beginVehicleModelRegistration(MCH_BaseVehicleInfo info, boolean reload) {
      if(info == null) {
         throw new IllegalStateException("Vehicle definition is not registered");
      }
      info.hasExternalModelParts = false;
      if(reload) {
         LOADED_VEHICLE_MODELS.remove(info);
         FAILED_VEHICLE_MODELS.remove(info);
      }
   }

   private static void requireBodyModel(String path, MCH_BaseVehicleInfo info) {
      if(info.model == null) {
         throw new IllegalStateException("Missing model " + path + "/" + info.name);
      }
   }

   private static synchronized boolean markVehicleModelFailure(MCH_BaseVehicleInfo info) {
      return FAILED_VEHICLE_MODELS.add(info);
   }

   public static synchronized void onModelResourceReload() {
      ++vehicleModelResourceGeneration;
      LOADED_VEHICLE_MODELS.clear();
      FAILED_VEHICLE_MODELS.clear();
      MCH_ModelManager.clearForReload();
      mcheli.aircraft.MCH_MilitaryAttachmentRender.clear();
   }

   private static synchronized void finishVehicleModelRegistration(MCH_BaseVehicleInfo info) {
      FAILED_VEHICLE_MODELS.remove(info);
      LOADED_VEHICLE_MODELS.add(info);
      MCH_VehicleItemModelRender.onVehicleModelAvailable(info);
   }

   private void registerCommonPart(String path, MCH_BaseVehicleInfo info, boolean reload) {
      Iterator iteratedValueIndex;
      MCH_BaseVehicleInfo.Hatch c;
      for(iteratedValueIndex = info.hatchList.iterator(); iteratedValueIndex.hasNext(); c.model = this.loadPartModel(path, info, c.modelName, reload)) {
         c = (MCH_BaseVehicleInfo.Hatch)iteratedValueIndex.next();
      }

      MCH_BaseVehicleInfo.Camera c1;
      for(iteratedValueIndex = info.cameraList.iterator(); iteratedValueIndex.hasNext(); c1.model = this.loadPartModel(path, info, c1.modelName, reload)) {
         c1 = (MCH_BaseVehicleInfo.Camera)iteratedValueIndex.next();
      }

      MCH_BaseVehicleInfo.Throttle c2;
      for(iteratedValueIndex = info.partThrottle.iterator(); iteratedValueIndex.hasNext(); c2.model = this.loadPartModel(path, info, c2.modelName, reload)) {
         c2 = (MCH_BaseVehicleInfo.Throttle)iteratedValueIndex.next();
      }

      MCH_BaseVehicleInfo.RotPart c3;
      for(iteratedValueIndex = info.partRotPart.iterator(); iteratedValueIndex.hasNext(); c3.model = this.loadPartModel(path, info, c3.modelName, reload)) {
         c3 = (MCH_BaseVehicleInfo.RotPart)iteratedValueIndex.next();
      }

      iteratedValueIndex = info.partWeapon.iterator();

      while(iteratedValueIndex.hasNext()) {
         MCH_BaseVehicleInfo.PartWeapon c4 = (MCH_BaseVehicleInfo.PartWeapon)iteratedValueIndex.next();
         c4.model = this.loadPartModel(path, info, c4.modelName, reload);

         MCH_BaseVehicleInfo.PartWeaponChild wc;
         for(Iterator iteratedValueIndex1 = c4.child.iterator(); iteratedValueIndex1.hasNext(); wc.model = this.loadPartModel(path, info, wc.modelName, reload)) {
            wc = (MCH_BaseVehicleInfo.PartWeaponChild)iteratedValueIndex1.next();
         }
      }

      MCH_BaseVehicleInfo.Canopy c5;
      for(iteratedValueIndex = info.canopyList.iterator(); iteratedValueIndex.hasNext(); c5.model = this.loadPartModel(path, info, c5.modelName, reload)) {
         c5 = (MCH_BaseVehicleInfo.Canopy)iteratedValueIndex.next();
      }

      MCH_BaseVehicleInfo.LandingGear c6;
      for(iteratedValueIndex = info.landingGear.iterator(); iteratedValueIndex.hasNext(); c6.model = this.loadPartModel(path, info, c6.modelName, reload)) {
         c6 = (MCH_BaseVehicleInfo.LandingGear)iteratedValueIndex.next();
      }

      MCH_BaseVehicleInfo.WeaponBay c7;
      for(iteratedValueIndex = info.partWeaponBay.iterator(); iteratedValueIndex.hasNext(); c7.model = this.loadPartModel(path, info, c7.modelName, reload)) {
         c7 = (MCH_BaseVehicleInfo.WeaponBay)iteratedValueIndex.next();
      }

      MCH_BaseVehicleInfo.CrawlerTrack c8;
      for(iteratedValueIndex = info.partCrawlerTrack.iterator(); iteratedValueIndex.hasNext(); c8.model = this.loadPartModel(path, info, c8.modelName, reload)) {
         c8 = (MCH_BaseVehicleInfo.CrawlerTrack)iteratedValueIndex.next();
      }

      MCH_BaseVehicleInfo.TrackRoller c9;
      for(iteratedValueIndex = info.partTrackRoller.iterator(); iteratedValueIndex.hasNext(); c9.model = this.loadPartModel(path, info, c9.modelName, reload)) {
         c9 = (MCH_BaseVehicleInfo.TrackRoller)iteratedValueIndex.next();
      }

      MCH_BaseVehicleInfo.PartWheel c10;
      for(iteratedValueIndex = info.partWheel.iterator(); iteratedValueIndex.hasNext(); c10.model = this.loadPartModel(path, info, c10.modelName, reload)) {
         c10 = (MCH_BaseVehicleInfo.PartWheel)iteratedValueIndex.next();
      }

      for(iteratedValueIndex = info.partSteeringWheel.iterator(); iteratedValueIndex.hasNext(); c10.model = this.loadPartModel(path, info, c10.modelName, reload)) {
         c10 = (MCH_BaseVehicleInfo.PartWheel)iteratedValueIndex.next();
      }

   }

   private void registerVCPModels(MCH_TurretInfo info, MCH_TurretInfo.VPart vp, boolean reload) {
      Iterator iteratedValueIndex = vp.child.iterator();

      while(iteratedValueIndex.hasNext()) {
         MCH_TurretInfo.VPart vcp = (MCH_TurretInfo.VPart)iteratedValueIndex.next();
         vcp.model = this.loadPartModel(info.getDirectoryName(), info, vcp.modelName, reload);
         if(vcp.child != null) {
            this.registerVCPModels(info, vcp, reload);
         }
      }

   }

   public void registerClientTick() {
      Minecraft mc = Minecraft.getMinecraft();
      MCH_ClientKeyBindings.register();
      MCH_ClientCommonTickHandler.instance = new MCH_ClientCommonTickHandler(mc, MCH_MOD.config);
      W_TickRegistry.registerTickHandler(MCH_ClientCommonTickHandler.instance, Side.CLIENT);
   }

   public void updateVehicleLODSnapshots(int dimension, java.util.List<PacketVehicleLODSnapshot.Entry> entries) {
      MCH_VehicleLODManager.INSTANCE.update(dimension, entries);
   }

   public void updateVehicleLODDelta(mcheli.network.packets.PacketVehicleLODUpdate packet) {
      if(packet.connection != Minecraft.getMinecraft().getNetHandler()) return;
      MCH_VehicleLODManager.INSTANCE.updateDelta(packet);
   }

   public void clearVehicleLODSnapshots() {
      MCH_VehicleLODManager.INSTANCE.clear();
   }

   @Override public mcheli.weapon.MCH_WeaponBase handheldSensorWeapon() {
      return mcheli.lweapon.MCH_ClientLightWeaponTickHandler.sensorWeapon();
   }

   public boolean isRemote() {
      return true;
   }

   public String side() {
      return "Client";
   }

   public MCH_SoundUpdater CreateSoundUpdater(MCH_EntityBaseVehicle aircraft) {
      return aircraft != null && aircraft.worldObj.isRemote?new MCH_SoundUpdater(Minecraft.getMinecraft(), aircraft, Minecraft.getMinecraft().thePlayer):null;
   }

   public void registerSounds() {
      W_McClient.addSound("alert.ogg");
      W_McClient.addSound("locked.ogg");
      W_McClient.addSound("gltd.ogg");
      W_McClient.addSound("zoom.ogg");
      W_McClient.addSound("ng.ogg");
      W_McClient.addSound("a-10_snd.ogg");
      W_McClient.addSound("gau-8_snd.ogg");
      W_McClient.addSound("hit.ogg");
      W_McClient.addSound("helidmg.ogg");
      W_McClient.addSound("heli.ogg");
      W_McClient.addSound("plane.ogg");
      W_McClient.addSound("plane_cc.ogg");
      W_McClient.addSound("plane_cv.ogg");
      W_McClient.addSound("chain.ogg");
      W_McClient.addSound("chain_ct.ogg");
      W_McClient.addSound("eject_seat.ogg");
      W_McClient.addSound("fim92_snd.ogg");
      W_McClient.addSound("fim92_reload.ogg");
      W_McClient.addSound("lockon.ogg");
      Iterator iteratedValueIndex = MCH_WeaponInfoManager.getValues().iterator();

      while(iteratedValueIndex.hasNext()) {
         MCH_WeaponInfo info = (MCH_WeaponInfo)iteratedValueIndex.next();
         W_McClient.addSound(info.soundFileName + ".ogg");
      }

      while(iteratedValueIndex.hasNext()) {
         MCH_WeaponInfo info = (MCH_WeaponInfo)iteratedValueIndex.next();
         W_McClient.addSound(info.weaponSwitchSound + ".ogg");
      }

      iteratedValueIndex = MCP_PlaneInfoManager.map.values().iterator();

      while(iteratedValueIndex.hasNext()) {
         MCP_PlaneInfo info1 = (MCP_PlaneInfo)iteratedValueIndex.next();
         if(!info1.soundMove.isEmpty()) {
            W_McClient.addSound(info1.soundMove + ".ogg");
         }
      }

      iteratedValueIndex = MCH_HeliInfoManager.map.values().iterator();

      while(iteratedValueIndex.hasNext()) {
         MCH_HeliInfo info2 = (MCH_HeliInfo)iteratedValueIndex.next();
         if(!info2.soundMove.isEmpty()) {
            W_McClient.addSound(info2.soundMove + ".ogg");
         }
      }

      iteratedValueIndex = MCH_TankInfoManager.map.values().iterator();

      while(iteratedValueIndex.hasNext()) {
         MCH_TankInfo info3 = (MCH_TankInfo)iteratedValueIndex.next();
         if(!info3.soundMove.isEmpty()) {
            W_McClient.addSound(info3.soundMove + ".ogg");
         }
      }

      iteratedValueIndex = MCH_TurretInfoManager.map.values().iterator();

      while(iteratedValueIndex.hasNext()) {
         MCH_TurretInfo info4 = (MCH_TurretInfo)iteratedValueIndex.next();
         if(!info4.soundMove.isEmpty()) {
            W_McClient.addSound(info4.soundMove + ".ogg");
         }
      }

   }

   public MCH_Config loadConfig(String fileName) {
      super.lastConfigFileName = fileName;
      MCH_Config config = new MCH_Config(Minecraft.getMinecraft().mcDataDir.getPath(), "/" + fileName);
      boolean exists = new java.io.File(MCH_Config.configFilePath).isFile();
      config.load();
      if (!exists) config.write();
      return config;
   }

   public MCH_Config reconfig() {
      MCH_Lib.DbgLog(false, "MCH_ClientProxy.reconfig()", new Object[0]);
      MCH_Config config = this.loadConfig(super.lastConfigFileName);
      return config;
   }

   public void loadHUD(String path) {
      this.lastLoadHUDPath = path;
      MCH_HudManager.load(path);
   }

   public void reloadHUD() {
      this.loadHUD(this.lastLoadHUDPath);
   }

   public Entity getClientPlayer() {
      return Minecraft.getMinecraft().thePlayer;
   }

   @Override
   public void sendPacketToServer(Packet packet) {
      if (packet != null && Minecraft.getMinecraft().thePlayer != null) {
         Minecraft.getMinecraft().thePlayer.sendQueue.addToSendQueue(packet);
      }
   }

   public void init() {
      MCH_ParticleTexture.register();
      mcheli.texture.MCH_ModelTextureRepairManager.register();
      mcheli.wrapper.modelloader.W_VehicleModelTransparency.register();
      MinecraftForge.EVENT_BUS.register(new MCH_ParticlesUtil());
      MinecraftForge.EVENT_BUS.register(new MCH_ClientEventHook());
      MinecraftForge.EVENT_BUS.register(new MCH_RenderBVRLockBox());
      mcheli.weapon.MCH_TargetingClient.register();
      MinecraftForge.EVENT_BUS.register(this.rwrRenderer);
   }

   public MCH_RenderRWR getRwrRenderer() {
      return this.rwrRenderer;
   }

   public void setCreativeDigDelay(int n) {
      W_Reflection.setCreativeDigSpeed(n);
   }

   public boolean isFirstPerson() {
      return Minecraft.getMinecraft().gameSettings.thirdPersonView == 0;
   }

   public int getNewRenderType() {
      return RenderingRegistry.getNextAvailableRenderId();
   }

   public boolean isSinglePlayer() {
      return Minecraft.getMinecraft().isSingleplayer();
   }

   public void readClientModList() {
      try {
         Minecraft e = Minecraft.getMinecraft();
         MCH_MultiplayClient.readModList(e.getSession().getPlayerID());
      } catch (Exception exception) {
         exception.printStackTrace();
      }

   }

   public void printChatMessage(IChatComponent chat, int showTime, int pos) {
      ((MCH_GuiTitle)MCH_ClientCommonTickHandler.instance.gui_Title).setupTitle(chat, showTime, pos);
   }

   public void hitBullet() {
      MCH_ClientCommonTickHandler.instance.gui_Common.hitBullet();
   }

   public void clientLocked() {
      MCH_ClientCommonTickHandler.isLocked = true;
   }
}
