package mcheli.gui;

import cpw.mods.fml.common.network.IGuiHandler;
import mcheli.MCH_Config;
import mcheli.MCH_Lib;
import mcheli.MCH_MOD;
import mcheli.aircraft.MCH_BaseVehicleGui;
import mcheli.aircraft.MCH_BaseVehicleGuiContainer;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.block.MCH_DraftingTableGui;
import mcheli.block.MCH_DraftingTableGuiContainer;
import mcheli.gui.MCH_ConfigGui;
import mcheli.gui.MCH_ConfigGuiContainer;
import mcheli.multiplay.MCH_ContainerScoreboard;
import mcheli.multiplay.MCH_GuiScoreboard;
import mcheli.uav.MCH_ContainerUavStation;
import mcheli.uav.MCH_EntityUavStation;
import mcheli.uav.MCH_GuiUavStation;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;

public class MCH_GuiCommonHandler implements IGuiHandler {

   public static final int GUIID_UAV_STATION = 0;
   public static final int GUIID_AIRCRAFT = 1;
   public static final int GUIID_CONFG = 2;
   public static final int GUIID_INVENTORY = 3;
   public static final int GUIID_DRAFTING = 4;
   public static final int GUIID_MULTI_MNG = 5;
   public static final int GUIID_BLAST_FURNACE = 6;
   public static final int GUIID_STEEL_FOUNDRY = 7;
   public static final int GUIID_VEHICLE_WORKSHOP = 8;


   public Object getServerGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
      if(id == GUIID_VEHICLE_WORKSHOP) {
         net.minecraft.entity.Entity entity = world.getEntityByID(x);
         if(entity instanceof MCH_EntityBaseVehicle && ((MCH_EntityBaseVehicle)entity).canUseWorkshop(player)) {
            return new MCH_ContainerVehicleWorkshop((MCH_EntityBaseVehicle)entity);
         }
         return null;
      }
      if (id == GUIID_BLAST_FURNACE || id == GUIID_STEEL_FOUNDRY) {
         net.minecraft.tileentity.TileEntity tile = world.getTileEntity(x, y, z);
         if ((id == GUIID_BLAST_FURNACE && tile instanceof mcheli.metallurgy.MCH_BlastFurnaceTile)
             || (id == GUIID_STEEL_FOUNDRY && tile instanceof mcheli.metallurgy.MCH_FoundryTile)) {
            return new mcheli.metallurgy.MCH_MetallurgyContainer(player.inventory, (mcheli.metallurgy.MCH_MetallurgyTile) tile);
         }
         return null;
      }
      MCH_Lib.DbgLog(world, "MCH_GuiCommonHandler.getServerGuiElement ID=%d (%d, %d, %d)", new Object[]{Integer.valueOf(id), Integer.valueOf(x), Integer.valueOf(y), Integer.valueOf(z)});
      switch(id) {
      case 0:
         if(player.ridingEntity instanceof MCH_EntityUavStation) {
            return new MCH_ContainerUavStation(player.inventory, (MCH_EntityUavStation)player.ridingEntity);
         }
         break;
      case GUIID_AIRCRAFT:
         MCH_EntityBaseVehicle ac = MCH_EntityBaseVehicle.getVehicleForGui(player);
         if(ac != null) {
            MCH_BaseVehicleGuiContainer container = new MCH_BaseVehicleGuiContainer(player, ac);
            if(container.canInteractWith(player)) {
               return container;
            }
         }
         break;
      case 2:
         return new MCH_ConfigGuiContainer(player);
      case 3:
      default:
         break;
      case 4:
         return new MCH_DraftingTableGuiContainer(player, x, y, z);
      case 5:
         if(MinecraftServer.getServer().isSinglePlayer()) {
            MCH_Config configuration = MCH_MOD.config;
            if(!MCH_Config.EnableMCHLibDebugLog.prmBool) {
               return null;
            }
         }

         return new MCH_ContainerScoreboard(player);
      }

      return null;
   }

   public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
      if(id == GUIID_VEHICLE_WORKSHOP) {
         net.minecraft.entity.Entity entity = world.getEntityByID(x);
         return entity instanceof MCH_EntityBaseVehicle
               ? MCH_MOD.proxy.createVehicleWorkshopGui((MCH_EntityBaseVehicle)entity) : null;
      }
      if (id == GUIID_BLAST_FURNACE || id == GUIID_STEEL_FOUNDRY) {
         return MCH_MOD.proxy.createMetallurgyGui(id, player, world, x, y, z);
      }
      MCH_Lib.DbgLog(world, "MCH_GuiCommonHandler.getClientGuiElement ID=%d (%d, %d, %d)", new Object[]{Integer.valueOf(id), Integer.valueOf(x), Integer.valueOf(y), Integer.valueOf(z)});
      switch(id) {
      case 0:
         if(player.ridingEntity instanceof MCH_EntityUavStation) {
            return new MCH_GuiUavStation(player.inventory, (MCH_EntityUavStation)player.ridingEntity);
         }
         break;
      case GUIID_AIRCRAFT:
         MCH_EntityBaseVehicle ac = MCH_EntityBaseVehicle.getVehicleForGui(player);
         if(ac != null) {
            return new MCH_BaseVehicleGui(player, ac);
         }
         break;
      case 2:
         return new MCH_ConfigGui(player);
      case 3:
      default:
         break;
      case 4:
         return new MCH_DraftingTableGui(player, x, y, z);
      case 5:
         return new MCH_GuiScoreboard(player);
      }

      return null;
   }
}
