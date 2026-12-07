package mcheli.tank;

import java.util.List;
import mcheli.MCH_Lib;
import mcheli.aircraft.MCH_BaseVehicleInfo;
import mcheli.aircraft.MCH_ItemBaseVehicle;
import mcheli.aircraft.MCH_SeatRackInfo;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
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
      if(info == null || !info.semiTrailer.trailer || info.seatList.size() < 2
            || !(info.seatList.get(1) instanceof MCH_SeatRackInfo)) return;
      boolean front = info.semiTrailer.loadsFromFront((MCH_SeatRackInfo)info.seatList.get(1));
      if(front) lines.add(EnumChatFormatting.GRAY + "Uncouple before loading or unloading.");
      lines.add(EnumChatFormatting.GRAY + "Park cargo near the " + (front ? "front" : "rear") + " ramp and dismount.");
      lines.add(EnumChatFormatting.GRAY + "Empty hand: right-click the parked trailer to load.");
      lines.add(EnumChatFormatting.GRAY + "Sneak-right-click with an empty hand to unload.");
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
