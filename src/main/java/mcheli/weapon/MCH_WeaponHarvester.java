package mcheli.weapon;

import mcheli.tank.MCH_ConstructionEquipment;
import mcheli.tank.MCH_EntityTank;
import net.minecraft.block.Block;
import net.minecraft.block.BlockCrops;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.common.EnumPlantType;
import net.minecraftforge.common.IPlantable;

public final class MCH_WeaponHarvester extends MCH_WeaponBase {
   static final String TYPE = "agriculturalharvester";

   MCH_WeaponHarvester(World world, Vec3 position, float yaw, float pitch, String name, MCH_WeaponInfo info) {
      super(world, position, yaw, pitch, name, info);
   }

   @Override
   public void modifyParameters() {
      // Keep sampling the held control. Delay governs work batches on the server.
      this.interval = 0;
   }

   @Override
   public boolean shot(MCH_WeaponParam prm) {
      if (!(this.aircraft instanceof MCH_EntityTank) || prm.entity != this.aircraft || prm.user == null) return false;
      MCH_EntityTank tank = (MCH_EntityTank)this.aircraft;
      MCH_ConstructionEquipment equipment = tank.getConstructionEquipment();
      if (equipment == null || !equipment.hasHarvester() || !tank.isPilot(prm.user) || tank.isDestroyed()) return false;
      if (this.worldObj.isRemote) return true;
      return prm.user instanceof EntityPlayerMP && equipment.requestHarvest(tank, (EntityPlayerMP)prm.user, this);
   }

   public boolean isMatureCrop(World world, Block crop, int x, int y, int z, int metadata) {
      if (crop == Blocks.air || crop.hasTileEntity(metadata)) return false;
      if (crop == Blocks.wheat || crop == Blocks.carrots || crop == Blocks.potatoes) return metadata == 7;
      if (crop == Blocks.nether_wart) return metadata == 3;
      if (!(crop instanceof IPlantable) || ((IPlantable)crop).getPlantType(world, x, y, z) != EnumPlantType.Crop
            || world.getBlock(x, y - 1, z) == crop || world.getBlock(x, y + 1, z) == crop) return false;

      Integer configuredAge = this.getInfo().harvestCrops.isEmpty() ? null
            : this.getInfo().harvestCrops.get(Block.blockRegistry.getNameForObject(crop));
      if (configuredAge != null) return metadata == configuredAge;
      // BlockCrops supplies a maturity check. IPlantable by itself says nothing about readiness.
      return crop instanceof BlockCrops && !((BlockCrops)crop).func_149851_a(world, x, y, z, false);
   }
}
