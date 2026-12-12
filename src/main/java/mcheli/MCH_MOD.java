package mcheli;


import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.Mod.EventHandler;
import cpw.mods.fml.common.Mod.Instance;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.relauncher.FMLLaunchHandler;
import mcheli.core.MCH_CorePlugin;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStartedEvent;
import cpw.mods.fml.common.event.FMLServerStartingEvent;
import cpw.mods.fml.common.registry.EntityRegistry;
import cpw.mods.fml.common.registry.GameRegistry;
import java.io.File;
import java.util.Iterator;


import cpw.mods.fml.relauncher.FMLLaunchHandler;

import mcheli.aircraft.MCH_EntityHide;
import mcheli.aircraft.MCH_EntityHitBox;
import mcheli.aircraft.MCH_EntityPSeat;
import mcheli.aircraft.MCH_EntitySeat;
import mcheli.aircraft.MCH_ItemBaseVehicle;
import mcheli.aircraft.MCH_ItemFuel;
import mcheli.block.MCH_DraftingTableBlock;
import mcheli.block.MCH_DraftingTableTileEntity;
import mcheli.chain.MCH_EntityChain;
import mcheli.chain.MCH_ItemChain;
import mcheli.command.MCH_Command;
import mcheli.container.MCH_EntityContainer;
import mcheli.container.MCH_ItemContainer;
import mcheli.flare.MCH_EntityChaff;
import mcheli.flare.MCH_EntityFlare;
import mcheli.gltd.MCH_EntityGLTD;
import mcheli.gltd.MCH_ItemGLTD;
import mcheli.gui.MCH_GuiCommonHandler;
import mcheli.helicopter.MCH_EntityHeli;
import mcheli.helicopter.MCH_HeliInfo;
import mcheli.helicopter.MCH_HeliInfoManager;
import mcheli.helicopter.MCH_ItemHeli;
import mcheli.item.MCH_Item;
import mcheli.item.MCH_ItemInfo;
import mcheli.item.MCH_ItemInfoManager;
import mcheli.light.BlockLight;
import mcheli.lweapon.MCH_ItemLightWeaponBase;
import mcheli.lweapon.MCH_ItemLightWeaponBullet;
import mcheli.network.PacketHandler;
import mcheli.parachute.MCH_EntityParachute;
import mcheli.parachute.MCH_ItemParachute;
import mcheli.plane.MCP_EntityPlane;
import mcheli.plane.MCP_ItemPlane;
import mcheli.plane.MCP_PlaneInfo;
import mcheli.plane.MCP_PlaneInfoManager;
import mcheli.tank.MCH_EntityTank;
import mcheli.tank.MCH_ItemTank;
import mcheli.tank.MCH_TankInfo;
import mcheli.tank.MCH_TankInfoManager;
import mcheli.throwable.MCH_EntityThrowable;
import mcheli.throwable.MCH_ItemThrowable;
import mcheli.throwable.MCH_ThrowableInfo;
import mcheli.throwable.MCH_ThrowableInfoManager;
import mcheli.tool.MCH_ItemWrench;
import mcheli.tool.rangefinder.MCH_ItemRangeFinder;
import mcheli.uav.MCH_EntityUavStation;
import mcheli.uav.MCH_ItemUavStation;
import mcheli.vehicle.MCH_EntityTurret;
import mcheli.vehicle.MCH_ItemTurret;
import mcheli.vehicle.MCH_TurretInfo;
import mcheli.vehicle.MCH_TurretInfoManager;
import mcheli.weapon.*;
import mcheli.wrapper.NetworkMod;
import mcheli.wrapper.W_Item;
import mcheli.wrapper.W_ItemList;
import mcheli.wrapper.W_LanguageRegistry;
import mcheli.wrapper.W_NetworkRegistry;
import net.minecraft.command.CommandHandler;
import net.minecraft.item.Item;
import net.minecraft.item.Item.ToolMaterial;
import net.minecraft.item.ItemStack;
import net.minecraft.launchwrapper.Launch;
import net.minecraft.world.World;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.common.MinecraftForge;

import mcheli.ship.MCH_EntityShip;
import mcheli.ship.MCH_ItemShip;
import mcheli.ship.MCH_ShipInfo;
import mcheli.ship.MCH_ShipInfoManager;
import mcheli.mob.MCH_EntityGunner;
import mcheli.mob.MCH_ItemSpawnGunner;
import net.minecraftforge.oredict.OreDictionary;

import java.util.List;

@Mod(
   modid = "mcheli",
   name = "Mcheli Overdrive Reforged Plus",
   dependencies = "required-after:Forge@[10.13.2.1230,);after:hbm",
   guiFactory = "mcheli.gui.MCH_SettingsGuiFactory"
)
@NetworkMod(
   clientSideRequired = true,
   serverSideRequired = false
)
public class MCH_MOD {

   public static final String MOD_ID = "mcheli";
   public static final String DOMAIN = "mcheli";
   public static final String MCVER = "1.7.10";
   public static String VER = "1.8";
   public static final String MOD_CH = "MCHeli_CH";
   @Instance("mcheli")
   public static MCH_MOD instance;
   @SidedProxy(
      clientSide = "mcheli.MCH_ClientProxy",
      serverSide = "mcheli.MCH_CommonProxy"
   )
   public static MCH_CommonProxy proxy;
   public static MCH_PacketHandler packetHandler = new MCH_PacketHandler();
   public static MCH_Config config;
   public static String sourcePath;
   public static MCH_InvisibleItem invisibleItem;
   public static MCH_ItemGLTD itemGLTD;
   public static MCH_ItemLightWeaponBullet itemStingerBullet;
   public static MCH_ItemLightWeaponBase itemStinger;
   public static MCH_ItemLightWeaponBullet itemJavelinBullet;
   public static MCH_ItemLightWeaponBase itemJavelin;
   public static MCH_ItemLightWeaponBase itemRpg;
   public static MCH_ItemLightWeaponBullet itemRpgBullet;
   public static MCH_ItemUavStation[] itemUavStation;
   public static MCH_ItemParachute itemParachute;
   public static MCH_ItemContainer itemContainer;
   public static MCH_ItemChain itemChain;
   public static MCH_ItemFuel itemFuel;
   public static MCH_ItemWrench itemWrench;
   public static MCH_ItemRangeFinder itemRangeFinder;
   public static MCH_ItemSpawnGunner itemSpawnGunnerVsPlayer;
   public static MCH_ItemSpawnGunner itemSpawnGunnerVsMonster;
   public static MCH_ItemSpawnGunner itemSpawnGunnerEvil;
   public static MCH_CreativeTabs creativeTabs;
   public static MCH_CreativeTabs creativeTabsItem;
   public static MCH_CreativeTabs creativeTabsHeli;
   public static MCH_CreativeTabs creativeTabsPlane;
   public static MCH_CreativeTabs creativeTabsShip;
   public static MCH_CreativeTabs creativeTabsTank;
   public static MCH_CreativeTabs creativeTabsVehicle;
   public static MCH_DraftingTableBlock blockDraftingTable;
   public static BlockLight lightBlock;
   public static MCH_DraftingTableBlock blockDraftingTableLit;
   public static Item sampleHelmet;
   public static final PacketHandler newPacketHandler = new PacketHandler();
   public static final MCH_EntityInfoManager entityInfoManager = new MCH_EntityInfoManager();

   public static PacketHandler getPacketHandler() {
      return newPacketHandler;
   }

   boolean isDev = Boolean.TRUE.equals(
           Launch.blackboard.get("fml.deobfuscatedEnvironment")
   );


   @EventHandler
   public void PreInit(FMLPreInitializationEvent evt) {

      VER = Loader.instance().activeModContainer().getVersion();
      config = proxy.loadConfig("config/mcheli.cfg");
      mcheli.tech.MCH_TechTierManager.configure(new File(evt.getModConfigurationDirectory(), "mcheli_tech.cfg"));
      MCH_Lib.init();
      MCH_Lib.Log("MC Ver:1.7.10 MOD Ver:" + VER + "", new Object[0]);
      MCH_Lib.Log("Start load...", new Object[0]);







      MCH_Lib.DbgLog(false, "[MCH] fml.deobf = %s", Launch.blackboard.get("fml.deobfuscatedEnvironment"));




       if (isDev) {


          //works in the IDE (codebase)
          // The config directory is usually ".minecraft/config"
          File configDir = evt.getModConfigurationDirectory();
          // The mod directory is usually one level up + /mods
          File modsDir = new File(configDir.getParentFile(), "mods");
          // Use this for scanning assets
          sourcePath = modsDir.getAbsolutePath() + "/mcheli" + "/";

           // In dev, discover classpath directories containing assets
           MCH_ResourceHelper.setSourceJar(null);
           MCH_ResourceHelper.discoverDevClasspath();

          MCH_Lib.DbgLog(false, "Mods Directory: %s", sourcePath);
       } else {
          //works in a live minecraft instance
          sourcePath = Loader.instance().activeModContainer().getSource().getPath();
          // Set the JAR file for classpath resource enumeration
          File sourceFile = Loader.instance().activeModContainer().getSource();
          MCH_ResourceHelper.setSourceJar(sourceFile);
          MCH_ResourceHelper.discoverDevClasspath();
          MCH_Lib.DbgLog(false, "Mods Directory: %s", sourcePath);
       }

       ///sourcePath = "D:\\Software\\GitHub\\MCHeli-Reforged\\src\\main\\resources";
               //new File(evt.getModConfigurationDirectory().getParentFile(), "/mods").getPath();
       MCH_Lib.DbgLog(false, "SourcePath: %s", sourcePath);
       //MCH_Lib I have NO FUCKING CLUE HOW TO USE. I LITERALLY DO NOT THINK IT WORKS ANYMORE.
       MCH_Lib.DbgLog(false, "CurrentDirectory: %s", (new File(".")).getAbsolutePath());
       MCH_DismountDiagnostics.startup(VER, sourcePath, FMLLaunchHandler.side().name(),
             MCH_CorePlugin.enabledDismountMixins());

       // Set up addon directory for user-created content
       // Addons live in <minecraft>/mcheli_addons/ and mirror the assets/mcheli/ structure
       File addonsDir = new File(evt.getModConfigurationDirectory().getParentFile(), "mcheli_addons");
       MCH_ResourceHelper.setAddonDir(addonsDir);

       // Resource packs are a client-only Minecraft API. Keep their classes out of this
       // common entry point so Forge can load PreInit on a dedicated server.
       proxy.registerAddonResourcePack();





      //its getting shit from the jar file because why not because it just fucking hates everything

      //sourcePath = evt.getSourceFile().getPath();
      //        sourceFile = evt.getSourceFile();

      proxy.init();
      creativeTabs = new MCH_CreativeTabs("MCHeliO Item");
      creativeTabsItem = new MCH_CreativeTabs("MCHeliO Recipe Items");
      creativeTabsHeli = new MCH_CreativeTabs("MCHeliO Helicopters");
      creativeTabsPlane = new MCH_CreativeTabs("MCHeliO Planes");
      creativeTabsShip = new MCH_CreativeTabs("MCHeliO Ships");
      creativeTabsTank = new MCH_CreativeTabs("MCHeliO Tanks");
      creativeTabsVehicle = new MCH_CreativeTabs("MCHeliO Vehicles");
      W_ItemList.init();
      mcheli.landmine.MCH_Landmines.register(new File(evt.getModConfigurationDirectory(), "mcheli_landmines.cfg"), creativeTabs);
       proxy.loadHUD("assets/" + "mcheli" + "/");
      MCH_WeaponInfoManager.load("assets/" + "mcheli" + "/");
      MCH_HeliInfoManager.getInstance().load("assets/" + "mcheli" + "/", "helicopters");
      MCP_PlaneInfoManager.getInstance().load("assets/" + "mcheli" + "/", "planes");
      MCH_ShipInfoManager.getInstance().load("assets/" + "mcheli" + "/", "ships");
      MCH_TankInfoManager.getInstance().load("assets/" + "mcheli" + "/", "tanks");
      MCH_TurretInfoManager.getInstance().load("assets/" + "mcheli" + "/", "vehicles");
      MCH_TurretInfoManager.getInstance().load("assets/" + "mcheli" + "/", "turrets");
      MCH_ItemInfoManager.load("assets/" + "mcheli" + "/");
      MCH_ThrowableInfoManager.load("assets/" + "mcheli" + "/");
      MCH_SoundsJson.update("assets/" + "mcheli" + "/");
      MCH_Lib.Log("Register item", new Object[0]);
      //do this first so our oredict shit can work properly
      registerItemCustom();
      this.registerItemRangeFinder();
      this.registerItemSpawnGunner();
      this.registerItemWrench();
      this.registerItemFuel();
      this.registerItemGLTD();
      this.registerItemChain();
      this.registerItemParachute();
      this.registerItemContainer();
      this.registerItemUavStation();
      mcheli.uav.MCH_ItemRemoteControl.registerItems();
      this.registerItemInvisible();
      registerItemThrowable();
      this.registerItemLightWeaponBullet();
      this.registerItemLightWeapon();
      registerItemAircraft();
      MCH_DraftingTableBlock draftingTableBlock = new MCH_DraftingTableBlock(MCH_Config.BlockID_DraftingTableOFF.prmInt, false);
      MCH_Config configuration = config;
      blockDraftingTable = draftingTableBlock;
      blockDraftingTable.setBlockName("drafting_table");
      lightBlock = (BlockLight) new BlockLight()
              .setBlockName("mcheli_lightblock")       // must be called BEFORE register
              .setBlockTextureName("mcheli:lightblock"); // same path as your PNG

      // Register it under the same name
      GameRegistry.registerBlock(lightBlock, "mcheli_lightblock");

      blockDraftingTable.setCreativeTab(creativeTabs);
      draftingTableBlock = new MCH_DraftingTableBlock(MCH_Config.BlockID_DraftingTableON.prmInt, true);
      configuration = config;
      blockDraftingTableLit = draftingTableBlock;
      blockDraftingTableLit.setBlockName("lit_drafting_table");
      GameRegistry.registerBlock(blockDraftingTable, "drafting_table");
      //GameRegistry.registerBlock(lightBlock, "mcheli_lightblock");
      GameRegistry.registerBlock(blockDraftingTableLit, "lit_drafting_table");
      mcheli.metallurgy.MCH_Metallurgy.register();
      W_LanguageRegistry.addName(blockDraftingTable, "Drafting Table");
      W_LanguageRegistry.addNameForObject(blockDraftingTable, "ja_JP", "製図台");
      MCH_Achievement.PreInit();
      MCH_Lib.Log("Register system", new Object[0]);
      W_NetworkRegistry.registerChannel(packetHandler, "MCHeli_CH");
      MinecraftForge.EVENT_BUS.register(new MCH_EventHook());
      FMLCommonHandler.instance().bus().register(new mcheli.tech.MCH_TechTierEvents());

      proxy.registerClientTick();

      W_NetworkRegistry.registerGuiHandler(this, new MCH_GuiCommonHandler());
      MCH_Lib.Log("Register entity", new Object[0]);
      this.registerEntity();
      MCH_Lib.Log("Register renderer", new Object[0]);
      proxy.registerRenderer();
      MCH_Lib.Log("Register models", new Object[0]);
      proxy.registerModels();
      MCH_Lib.Log("Register Sounds", new Object[0]);
      proxy.registerSounds();
      //W_LanguageRegistry.updateLang(sourcePath + "/assets/" + "mcheli" + "/lang/");
      W_LanguageRegistry.applyNames();
      MCH_Lib.Log("End load", new Object[0]);




      try {
         ForgeChunkManager.setForcedChunkLoadingCallback(this, (tickets, world) -> {
            for (ForgeChunkManager.Ticket ticket : tickets) {
               if(ticket.getModData().getBoolean("VehicleLODObservation")) {
                  // Observer leases are session-scoped and rediscovered after login.
                  ForgeChunkManager.releaseTicket(ticket);
                  continue;
               }
               if (ticket.getEntity() instanceof MCH_EntityBaseBullet) {
                  MCH_EntityBaseBullet bullet = (MCH_EntityBaseBullet) ticket.getEntity();
                  if (bullet.shouldLoadChunks()) {
                     ((MCH_IChunkLoader) bullet).init(ticket);
                  } else {
                     ForgeChunkManager.releaseTicket(ticket);
                  }
               }
            }
         });
      } catch (Exception e) {
         System.out.println("error loading chunk");
      }

   }




   @EventHandler
   public void init(FMLInitializationEvent evt) {

      //public void registerOreDict(Item item) {
      //   for (String oreName : this.oreDictNames) {
      //      OreDictionary.registerOre(oreName, item);
      //   }
      //}
      //item and oredictnames are not referencable here.

      getPacketHandler().initialise();
      GameRegistry.registerTileEntity(MCH_DraftingTableTileEntity.class, "drafting_table");
      proxy.registerBlockRenderer();
   }



   @EventHandler
   public void postInit(FMLPostInitializationEvent evt) {
      getPacketHandler().postInitialise();
      MCH_Config configuration2 = config;
      creativeTabs.setFixedIconItem(MCH_Config.CreativeTabIcon.prmString);
      configuration2 = config;
      creativeTabsHeli.setFixedIconItem(MCH_Config.CreativeTabIconHeli.prmString);
      configuration2 = config;
      creativeTabsPlane.setFixedIconItem(MCH_Config.CreativeTabIconPlane.prmString);
      configuration2 = config;
      creativeTabsShip.setFixedIconItem(MCH_Config.CreativeTabIconShip.prmString);
      configuration2 = config;
      creativeTabsTank.setFixedIconItem(MCH_Config.CreativeTabIconTank.prmString);
      configuration2 = config;
      creativeTabsVehicle.setFixedIconItem(MCH_Config.CreativeTabIconVehicle.prmString);



      mcheli.compat.MCH_MaterialCompat.initialize();
      mcheli.compat.MCH_FuelCompat.initialize();
      mcheli.metallurgy.MCH_Metallurgy.registerRecipes();
      mcheli.landmine.MCH_Landmines.registerRecipes();
      MCH_ItemRecipe.registerItemRecipe();
      mcheli.uav.MCH_ItemRemoteControl.registerRecipes();
      MCH_WeaponInfoManager.resolveAllExternalItems();
      proxy.readClientModList();
   }

   @Mod.EventHandler
   public void onStopVehicleLODServer(cpw.mods.fml.common.event.FMLServerStoppedEvent event) {
      mcheli.uav.MCH_RemoteControl.clear();
      MCH_ServerTickHandler.INSTANCE.clearLodTracking();
   }

   @EventHandler
   public void onStartServer(FMLServerStartingEvent event) {
      proxy.registerServerTick();

   }



      public void registerEntity() {
      // Parent aircraft and their child seats must cross the tracking boundary together.
      // A larger parent range leaves the server tracker holding a stale client entry after
      // the client unloads the chunk, so the parent is not spawned again when the seats are.
      int aircraftTrackingRange = 200;

      EntityRegistry.registerModEntity(MCH_EntitySeat.class, "MCH.E.Seat", 100, this, aircraftTrackingRange, 10, true);
      EntityRegistry.registerModEntity(MCH_EntityHeli.class, "MCH.E.Heli", 101, this, aircraftTrackingRange, 2, true);
      EntityRegistry.registerModEntity(MCH_EntityGLTD.class, "MCH.E.GLTD", 102, this, 600, 10, true);
      EntityRegistry.registerModEntity(MCP_EntityPlane.class, "MCH.E.Plane", 103, this, aircraftTrackingRange, 2, true);
      EntityRegistry.registerModEntity(MCH_EntityShip.class, "MCH.E.Ship", 403, this, aircraftTrackingRange, 2, true);
      EntityRegistry.registerModEntity(MCH_EntityChain.class, "MCH.E.Chain", 104, this, 200, 10, true);
      EntityRegistry.registerModEntity(MCH_EntityPSeat.class, "MCH.E.PSeat", 105, this, aircraftTrackingRange, 10, true);
      //was also 600, reduced to 200 to *hopefully prevent invalid entity error
      EntityRegistry.registerModEntity(MCH_EntityParachute.class, "MCH.E.Parachute", 106, this, 200, 10, true);
      EntityRegistry.registerModEntity(MCH_EntityContainer.class, "MCH.E.Container", 107, this, 200, 10, true);
      EntityRegistry.registerModEntity(MCH_EntityTurret.class, "MCH.E.Vehicle", 108, this, aircraftTrackingRange, 2, true);
      EntityRegistry.registerModEntity(MCH_EntityUavStation.class, "MCH.E.UavStation", 109, this, 200, 10, true);
      EntityRegistry.registerModEntity(MCH_EntityHitBox.class, "MCH.E.HitBox", 110, this, aircraftTrackingRange, 10, true);
      EntityRegistry.registerModEntity(MCH_EntityHide.class, "MCH.E.Hide", 111, this, 200, 10, true);
      EntityRegistry.registerModEntity(MCH_EntityTank.class, "MCH.E.Tank", 112, this, aircraftTrackingRange, 2, true);
      EntityRegistry.registerModEntity(MCH_EntityRocket.class, "MCH.E.Rocket", 200, this, 530, 3, true);
      EntityRegistry.registerModEntity(MCH_EntityTvMissile.class, "MCH.E.TvMissle", 201, this, 530, 2, true);
      EntityRegistry.registerModEntity(MCH_EntityBullet.class, "MCH.E.Bullet", 202, this, 530, 5, true);
      EntityRegistry.registerModEntity(MCH_EntityA10.class, "MCH.E.A10", 203, this, 530, 5, true);
      EntityRegistry.registerModEntity(MCH_EntityAAMissile.class, "MCH.E.AAM", 204, this, 530, 2, true);
      EntityRegistry.registerModEntity(MCH_EntityASMissile.class, "MCH.E.ASM", 205, this, 530, 5, true);
      EntityRegistry.registerModEntity(MCH_EntityTorpedo.class, "MCH.E.Torpedo", 206, this, 530, 5, true);
      EntityRegistry.registerModEntity(MCH_EntityATMissile.class, "MCH.E.ATMissle", 207, this, 530, 2, true);
      EntityRegistry.registerModEntity(MCH_EntityBomb.class, "MCH.E.Bomb", 208, this, 530, 5, true);
      EntityRegistry.registerModEntity(MCH_EntityMarkerRocket.class, "MCH.E.MkRocket", 209, this, 530, 5, true);
      EntityRegistry.registerModEntity(MCH_EntityDispensedItem.class, "MCH.E.DispItem", 210, this, 530, 5, true);
      EntityRegistry.registerModEntity(MCH_EntityLineCharge.class, "MCH.E.LineCharge", 211, this, 256, 2, false);
      EntityRegistry.registerModEntity(mcheli.landmine.MCH_EntityFallingLandmine.class, "MCH.E.FallingLandmine", 212, this, 96, 3, true);
      EntityRegistry.registerModEntity(MCH_EntityFlare.class, "MCH.E.Flare", 300, this, 330, 10, true);
      EntityRegistry.registerModEntity(MCH_EntityThrowable.class, "MCH.E.Throwable", 400, this, 330, 10, true);
      EntityRegistry.registerModEntity(MCH_EntityGunner.class, "MCH.E.Gunner", 500, this, 530, 5, true);
      EntityRegistry.registerModEntity(MCH_EntityLockBox.class, "MCH.E.LockBox", 401, this, 32, 20, false);
      EntityRegistry.registerModEntity(MCH_EntityChaff.class, "MCH.E.Chaff", 402, this, 330, 10, true);
   }

   @EventHandler
   public void registerCommand(FMLServerStartedEvent e) {
      CommandHandler handler = (CommandHandler)FMLCommonHandler.instance().getSidedDelegate().getServer().getCommandManager();
      handler.registerCommand(new MCH_Command());
   }

   //do this first so oredict shit can work properly...?
   public static void registerItemCustom() {
      MCH_Lib.DbgLog(false, "[mcheli.MCH_MOD:registerItemCustom] Starting custom item registration...");

      Iterator<String> iteratedValueIndex = MCH_ItemInfoManager.getKeySet().iterator();

      while (iteratedValueIndex.hasNext()) {
         String name = iteratedValueIndex.next();
         MCH_Lib.DbgLog(false, "[mcheli.MCH_MOD:registerItemCustom] Processing item: %s", name);

         // Get the item info for the current item
         MCH_ItemInfo info = MCH_ItemInfoManager.get(name);

         // Check if item info is null
         if (info == null) {
            MCH_Lib.Log("[mcheli.MCH_MOD:registerItemCustom] Error: Item info for %s is null! Skipping...", name);
            continue;
         }

         // Separate logic for throwable items (grenades)
         if (isThrowableItem(name)) {
            // Skip registering the throwable item in the normal item registration logic
            MCH_Lib.DbgLog(false, "[mcheli.MCH_MOD:registerItemCustom] Skipping throwable item: %s", name);
            continue;
         }

         // Register as a normal item (non-throwable)
         info.item = new MCH_Item(info.itemID);
         info.item.setMaxStackSize(info.stackSize);

         // ===== Ore Dictionary registration =====
         // Register as a normal item (non-throwable)
         info.item = new MCH_Item(info.itemID);
         info.item.setMaxStackSize(info.stackSize);

         // ---- REGISTER THE ITEM FIRST ----
         registerItem(info.item, name, creativeTabsItem);
         info.itemID = W_Item.getIdFromItem(info.item) - 256;
         W_LanguageRegistry.addName(info.item, info.displayName);

         // ---- THEN REGISTER OREDICT ----
         if (!mcheli.compat.MCH_MaterialCompat.isPrivateMaterial(name)
                 && info.oreDictNames != null && !info.oreDictNames.isEmpty()) {
            for (String ore : info.oreDictNames) {
               if (ore == null || ore.isEmpty()) continue;

               OreDictionary.registerOre(
                       ore,
                       new ItemStack(info.item, 1, 0)
               );

               MCH_Lib.DbgLog(false, "[mcheli.MCH_MOD] Registered OreDict: %s -> %s", ore, name);
            }
         }


      }
   }

   private void registerItemRangeFinder() {
      String name = "rangefinder";
      MCH_ItemRangeFinder draftingTableBlock = new MCH_ItemRangeFinder(MCH_Config.ItemID_RangeFinder.prmInt);
      MCH_Config configuration = config;
      MCH_ItemRangeFinder item = draftingTableBlock;
      itemRangeFinder = item;
      registerItem(item, "rangefinder", creativeTabs);
      W_LanguageRegistry.addName(item, "Laser Rangefinder");
      W_LanguageRegistry.addNameForObject(item, "ja_JP", "レーザー レンジ ファインダー");
   }

   private void registerItemSpawnGunner() {
           String name = "spawn_gunner_vs_monster";
           MCH_ItemSpawnGunner item = new MCH_ItemSpawnGunner();
           item.targetType = 0;
           item.primaryColor = 12632224;
           item.secondaryColor = 12582912;
           itemSpawnGunnerVsMonster = item;
           registerItem((W_Item)item, name, creativeTabs);
           W_LanguageRegistry.addName(item, "Gunner (vs Monster)");
           W_LanguageRegistry.addNameForObject(item, "ja_JP", "対モンスター 射撃手");
           name = "spawn_gunner_vs_player";
           item = new MCH_ItemSpawnGunner();
           item.targetType = 1;
           item.primaryColor = 12632224;
           item.secondaryColor = 49152;
           itemSpawnGunnerVsPlayer = item;
           registerItem((W_Item)item, name, creativeTabs);
           W_LanguageRegistry.addName(item, "Gunner (vs Player of other team)");
           W_LanguageRegistry.addNameForObject(item, "ja_JP", "対他チームプレイヤー 射撃手");

           name = "spawn_gunner_evil";
           item = new MCH_ItemSpawnGunner();
           item.targetType = 2;
           item.primaryColor = 12582912;
           item.secondaryColor = 12582912;
           itemSpawnGunnerEvil = item;
           registerItem((W_Item)item, name, creativeTabs);
           W_LanguageRegistry.addName(item, "Gunner (EVIL)");
           W_LanguageRegistry.addNameForObject(item, "ja_JP", "対他チーム");
           //idk if it will work
         }

   private void registerItemWrench() {
      String name = "wrench";
      MCH_ItemWrench draftingTableBlock = new MCH_ItemWrench(MCH_Config.ItemID_Wrench.prmInt, ToolMaterial.IRON);
      MCH_Config configuration = config;
      MCH_ItemWrench item = draftingTableBlock;
      itemWrench = item;
      registerItem(item, "wrench", creativeTabs);
      W_LanguageRegistry.addName(item, "Wrench");
      W_LanguageRegistry.addNameForObject(item, "ja_JP", "レンチ");
   }

   public void registerItemInvisible() {
      String name = "internal";
      MCH_InvisibleItem draftingTableBlock = new MCH_InvisibleItem(MCH_Config.ItemID_InvisibleItem.prmInt);
      MCH_Config configuration = config;
      MCH_InvisibleItem item = draftingTableBlock;
      invisibleItem = item;
      registerItem(item, "internal", (MCH_CreativeTabs)null);
   }

   public void registerItemUavStation() {
      String[] dispName = new String[]{"UAV Station", "Portable UAV Controller"};
      String[] localName = new String[]{"UAVステーション", "携帯UAV制御端末"};
      itemUavStation = new MCH_ItemUavStation[MCH_ItemUavStation.UAV_STATION_KIND_NUM];
      String name = "uav_station";

      for(int i = 0; i < itemUavStation.length; ++i) {
         String nn = i > 0?"" + (i + 1):"";
         MCH_ItemUavStation draftingTableBlock = new MCH_ItemUavStation(MCH_Config.ItemID_UavStation[i].prmInt, 1 + i);
         MCH_Config configuration = config;
         MCH_ItemUavStation item = draftingTableBlock;
         itemUavStation[i] = item;
         registerItem(item, "uav_station" + nn, creativeTabs);
         W_LanguageRegistry.addName(item, dispName[i]);
         W_LanguageRegistry.addNameForObject(item, "ja_JP", localName[i]);
      }

   }

   public void registerItemParachute() {
      String name = "parachute";
      MCH_ItemParachute draftingTableBlock = new MCH_ItemParachute(MCH_Config.ItemID_Parachute.prmInt);
      MCH_Config configuration = config;
      MCH_ItemParachute item = draftingTableBlock;
      itemParachute = item;
      registerItem(item, "parachute", creativeTabs);
      W_LanguageRegistry.addName(item, "Parachute");
      W_LanguageRegistry.addNameForObject(item, "ja_JP", "パラシュート");
   }

   public void registerItemContainer() {
      String name = "container";
      MCH_ItemContainer draftingTableBlock = new MCH_ItemContainer(MCH_Config.ItemID_Container.prmInt);
      MCH_Config configuration = config;
      MCH_ItemContainer item = draftingTableBlock;
      itemContainer = item;
      registerItem(item, "container", creativeTabs);
      W_LanguageRegistry.addName(item, "Container");
      W_LanguageRegistry.addNameForObject(item, "ja_JP", "コンテナ");
   }

   public void registerItemLightWeapon() {
      String name = "fim92";
      MCH_ItemLightWeaponBase draftingTableBlock = new MCH_ItemLightWeaponBase(MCH_Config.ItemID_Stinger.prmInt, itemStingerBullet);
      MCH_Config configuration = config;
      MCH_ItemLightWeaponBase item = draftingTableBlock;
      itemStinger = item;
      registerItem(item, name, creativeTabs);
      W_LanguageRegistry.addName(item, "FIM-92 Stinger");
      name = "fgm148";
      draftingTableBlock = new MCH_ItemLightWeaponBase(MCH_Config.ItemID_Stinger.prmInt, itemJavelinBullet);
      configuration = config;
      item = draftingTableBlock;
      itemJavelin = item;
      registerItem(item, name, creativeTabs);
      W_LanguageRegistry.addName(item, "FGM-148 Javelin");
      name = "rpg7";
      draftingTableBlock = new MCH_ItemLightWeaponBase(MCH_Config.ItemID_Stinger.prmInt, itemRpgBullet);
      configuration = config;
      item = draftingTableBlock;
      itemRpg = item;
      registerItem(item, name, creativeTabs);
      W_LanguageRegistry.addName(item, "RPG-7");
   }

   public void registerItemLightWeaponBullet() {
      String name = "fim92_bullet";
      MCH_ItemLightWeaponBullet draftingTableBlock = new MCH_ItemLightWeaponBullet(MCH_Config.ItemID_StingerMissile.prmInt);
      MCH_Config configuration = config;
      MCH_ItemLightWeaponBullet item = draftingTableBlock;
      itemStingerBullet = item;
      registerItem(item, name, creativeTabs);
      W_LanguageRegistry.addName(item, "FIM-92 Stinger missile");
      name = "fgm148_bullet";
      draftingTableBlock = new MCH_ItemLightWeaponBullet(MCH_Config.ItemID_StingerMissile.prmInt);
      configuration = config;
      item = draftingTableBlock;
      itemJavelinBullet = item;
      registerItem(item, name, creativeTabs);
      W_LanguageRegistry.addName(item, "FGM-148 Javelin missile");
      name = "rpg7_bullet";
      draftingTableBlock = new MCH_ItemLightWeaponBullet(MCH_Config.ItemID_StingerMissile.prmInt);
      configuration = config;
      item = draftingTableBlock;
      itemRpgBullet = item;
      registerItem(item, name, creativeTabs);
      W_LanguageRegistry.addName(item, "RPG-7 Warhead");
   }

   public void registerItemChain() {
      String name = "chain";
      MCH_ItemChain draftingTableBlock = new MCH_ItemChain(MCH_Config.ItemID_Chain.prmInt);
      MCH_Config configuration = config;
      MCH_ItemChain item = draftingTableBlock;
      itemChain = item;
      registerItem(item, "chain", creativeTabs);
      W_LanguageRegistry.addName(item, "Chain");
      W_LanguageRegistry.addNameForObject(item, "ja_JP", "鎖");
   }

   public void registerItemFuel() {
      String name = "fuel";
      MCH_ItemFuel draftingTableBlock = new MCH_ItemFuel(MCH_Config.ItemID_Fuel.prmInt);
      MCH_Config configuration = config;
      MCH_ItemFuel item = draftingTableBlock;
      itemFuel = item;
      registerItem(item, "fuel", creativeTabs);
      W_LanguageRegistry.addName(item, "Fuel");
      W_LanguageRegistry.addNameForObject(item, "ja_JP", "燃料");
   }

   public void registerItemGLTD() {
      String name = "gltd";
      MCH_ItemGLTD draftingTableBlock = new MCH_ItemGLTD(MCH_Config.ItemID_GLTD.prmInt);
      MCH_Config configuration = config;
      MCH_ItemGLTD item = draftingTableBlock;
      itemGLTD = item;
      registerItem(item, "gltd", creativeTabs);
      W_LanguageRegistry.addName(item, "GLTD:Target Designator");
      W_LanguageRegistry.addNameForObject(item, "ja_JP", "GLTD:レーザー目標指示装置");
   }

   public static void registerItem(W_Item item, String name, MCH_CreativeTabs ct) {
      item.setUnlocalizedName("mcheli:" + name);
      item.setTexture(name);
      if(ct != null) {
         item.setCreativeTab(ct);
         ct.addIconItem(item);
      }

      GameRegistry.registerItem(item, name);
   }


   public static void registerItemThrowable() {
      Iterator iteratedValueIndex = MCH_ThrowableInfoManager.getKeySet().iterator();

      while(iteratedValueIndex.hasNext()) {
         String name = (String)iteratedValueIndex.next();
         MCH_ThrowableInfo info = MCH_ThrowableInfoManager.get(name);
         info.item = new MCH_ItemThrowable(info.itemID);
         info.item.setMaxStackSize(info.stackSize);
         registerItem(info.item, name, creativeTabs);
         MCH_ItemThrowable.registerDispenseBehavior(info.item);
         info.itemID = W_Item.getIdFromItem(info.item) - 256;
         W_LanguageRegistry.addName(info.item, info.displayName);
         Iterator iteratedValueIndex1 = info.displayNameLang.keySet().iterator();

         while(iteratedValueIndex1.hasNext()) {
            String lang = (String)iteratedValueIndex1.next();
            W_LanguageRegistry.addNameForObject(info.item, lang, (String)info.displayNameLang.get(lang));
         }
      }

   }

   /**
    * Helper function to check if an item is a throwable item (grenade)
    */
   private static boolean isThrowableItem(String name) {
      // This method can use specific checks based on the item names or types to differentiate throwable items
      // Example: Check if the item name contains "grenade" or another distinctive keyword
      return name.toLowerCase().contains("grenade");  // Modify as needed
      //useless fucking method
      //todo filepath...?
   }

   public static void registerItemAircraft() {
      Iterator iteratedValueIndex = MCH_HeliInfoManager.map.keySet().iterator();

      String name;
      Iterator iteratedValueIndex1;
      String lang;
      while(iteratedValueIndex.hasNext()) {
         name = (String)iteratedValueIndex.next();
         MCH_HeliInfo info = (MCH_HeliInfo)MCH_HeliInfoManager.map.get(name);
         info.item = new MCH_ItemHeli(info.itemID);
         info.item.setMaxDamage(info.maxHp);
         if(!info.canRide && (info.ammoSupplyRange > 0.0F || info.fuelSupplyRange > 0.0F)) {
            registerItem(info.item, name, creativeTabs);
         } else {
            registerItem(info.item, name, creativeTabsHeli);
         }

         MCH_ItemBaseVehicle.registerDispenseBehavior(info.item);
         info.itemID = W_Item.getIdFromItem(info.item) - 256;
         W_LanguageRegistry.addName(info.item, info.displayName);
         iteratedValueIndex1 = info.displayNameLang.keySet().iterator();

         while(iteratedValueIndex1.hasNext()) {
            lang = (String)iteratedValueIndex1.next();
            W_LanguageRegistry.addNameForObject(info.item, lang, (String)info.displayNameLang.get(lang));
         }
      }

      iteratedValueIndex = MCP_PlaneInfoManager.map.keySet().iterator();

      while(iteratedValueIndex.hasNext()) {
         name = (String)iteratedValueIndex.next();
         MCP_PlaneInfo info1 = (MCP_PlaneInfo)MCP_PlaneInfoManager.map.get(name);
         info1.item = new MCP_ItemPlane(info1.itemID);
         info1.item.setMaxDamage(info1.maxHp);
         if(!info1.canRide && (info1.ammoSupplyRange > 0.0F || info1.fuelSupplyRange > 0.0F)) {
            registerItem(info1.item, name, creativeTabs);
         } else {
            registerItem(info1.item, name, creativeTabsPlane);
         }

         MCH_ItemBaseVehicle.registerDispenseBehavior(info1.item);
         info1.itemID = W_Item.getIdFromItem(info1.item) - 256;
         W_LanguageRegistry.addName(info1.item, info1.displayName);
         iteratedValueIndex1 = info1.displayNameLang.keySet().iterator();

         while(iteratedValueIndex1.hasNext()) {
            lang = (String)iteratedValueIndex1.next();
            W_LanguageRegistry.addNameForObject(info1.item, lang, (String)info1.displayNameLang.get(lang));
         }
      }

      iteratedValueIndex = MCH_ShipInfoManager.map.keySet().iterator();

      while(iteratedValueIndex.hasNext()) {
         name = (String)iteratedValueIndex.next();
         MCH_ShipInfo info4 = (MCH_ShipInfo) MCH_ShipInfoManager.map.get(name);
         info4.item = new MCH_ItemShip(info4.itemID);
         info4.item.setMaxDamage(info4.maxHp);
         if(!info4.canRide && (info4.ammoSupplyRange > 0.0F || info4.fuelSupplyRange > 0.0F)) {
            registerItem(info4.item, name, creativeTabs);
         } else {
            registerItem(info4.item, name, creativeTabsShip);
         }

         MCH_ItemBaseVehicle.registerDispenseBehavior(info4.item);
         info4.itemID = W_Item.getIdFromItem(info4.item) - 256;
         W_LanguageRegistry.addName(info4.item, info4.displayName);
         iteratedValueIndex1 = info4.displayNameLang.keySet().iterator();

         while(iteratedValueIndex1.hasNext()) {
            lang = (String)iteratedValueIndex1.next();
            W_LanguageRegistry.addNameForObject(info4.item, lang, (String)info4.displayNameLang.get(lang));
         }
      }

      iteratedValueIndex = MCH_TankInfoManager.map.keySet().iterator();

      while(iteratedValueIndex.hasNext()) {
         name = (String)iteratedValueIndex.next();
         MCH_TankInfo info2 = (MCH_TankInfo)MCH_TankInfoManager.map.get(name);
         info2.item = new MCH_ItemTank(info2.itemID);
         info2.item.setMaxDamage(info2.maxHp);
         if(!info2.canRide && (info2.ammoSupplyRange > 0.0F || info2.fuelSupplyRange > 0.0F)) {
            registerItem(info2.item, name, creativeTabs);
         } else {
            registerItem(info2.item, name, creativeTabsTank);
         }

         MCH_ItemBaseVehicle.registerDispenseBehavior(info2.item);
         info2.itemID = W_Item.getIdFromItem(info2.item) - 256;
         W_LanguageRegistry.addName(info2.item, info2.displayName);
         iteratedValueIndex1 = info2.displayNameLang.keySet().iterator();

         while(iteratedValueIndex1.hasNext()) {
            lang = (String)iteratedValueIndex1.next();
            W_LanguageRegistry.addNameForObject(info2.item, lang, (String)info2.displayNameLang.get(lang));
         }
      }

      iteratedValueIndex = MCH_TurretInfoManager.map.keySet().iterator();

      while(iteratedValueIndex.hasNext()) {
         name = (String)iteratedValueIndex.next();
         MCH_TurretInfo info3 = (MCH_TurretInfo)MCH_TurretInfoManager.map.get(name);
         info3.item = new MCH_ItemTurret(info3.itemID);
         info3.item.setMaxDamage(info3.maxHp);
         if(!info3.canRide && (info3.ammoSupplyRange > 0.0F || info3.fuelSupplyRange > 0.0F)) {
            registerItem(info3.item, name, creativeTabs);
         } else {
            registerItem(info3.item, name, creativeTabsVehicle);
         }

         MCH_ItemBaseVehicle.registerDispenseBehavior(info3.item);
         info3.itemID = W_Item.getIdFromItem(info3.item) - 256;
         W_LanguageRegistry.addName(info3.item, info3.displayName);
         iteratedValueIndex1 = info3.displayNameLang.keySet().iterator();

         while(iteratedValueIndex1.hasNext()) {
            lang = (String)iteratedValueIndex1.next();
            W_LanguageRegistry.addNameForObject(info3.item, lang, (String)info3.displayNameLang.get(lang));
         }
      }

   }

}
