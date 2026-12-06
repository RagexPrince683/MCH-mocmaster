package mcheli.tank;

import java.util.List;
import mcheli.MCH_Lib;
import mcheli.aircraft.MCH_BaseVehicleInfo;
import mcheli.aircraft.MCH_ItemBaseVehicle;
import mcheli.tank.MCH_EntityTank;
import mcheli.tank.MCH_TankInfo;
import mcheli.tank.MCH_TankInfoManager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

public class MCH_ItemTank extends MCH_ItemBaseVehicle {

   public MCH_ItemTank(int par1) {
      super(par1);
      super.maxStackSize = 1;
   }

   public MCH_BaseVehicleInfo getAircraftInfo() {
      return MCH_TankInfoManager.getFromItem(this);
   }

   @Override
   public void addInformation(ItemStack stack, EntityPlayer player, List lines, boolean advanced) {
      super.addInformation(stack, player, lines, advanced);
      MCH_TankInfo info = MCH_TankInfoManager.getFromItem(this);
      if(!MCH_TrailerCompatibility.supportsCoupling(info)) return;
      List<String> names = MCH_TrailerCompatibility.partnerNames(info);
      lines.add(EnumChatFormatting.AQUA + MCH_TrailerCompatibility.heading(info));
      if(names.isEmpty()) {
         lines.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal("mcheli.trailer.no_partners"));
         return;
      }
      int visible = advanced ? names.size() : Math.min(5, names.size());
      for(int i = 0; i < visible; ++i) lines.add(EnumChatFormatting.GRAY + " \u2022 " + names.get(i));
      if(visible < names.size()) {
         lines.add(EnumChatFormatting.GRAY
               + StatCollector.translateToLocalFormatted("mcheli.trailer.more_tooltip", names.size() - visible));
      }
   }

   public MCH_EntityTank createAircraft(World world, double x, double y, double z, ItemStack itemStack) {
      MCH_TankInfo info = MCH_TankInfoManager.getFromItem(this);
      if(info == null) {
         MCH_Lib.Log(world, "##### MCH_EntityTank Tank info null %s", new Object[]{this.getUnlocalizedName()});
         return null;
      } else {
         MCH_EntityTank tank = new MCH_EntityTank(world);
         tank.setPosition(x, y + (double)tank.yOffset, z);
         tank.prevPosX = x;
         tank.prevPosY = y;
         tank.prevPosZ = z;
         tank.camera.setPosition(x, y, z);
         tank.setTypeName(info.name);
         if(!world.isRemote) {
            tank.setTextureName(info.getTextureName());
         }

         return tank;
      }
   }
}
