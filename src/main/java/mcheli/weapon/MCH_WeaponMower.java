package mcheli.weapon;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Set;
import mcheli.aircraft.MCH_VehicleBlockEdit;
import mcheli.tank.MCH_ConstructionWork;
import mcheli.tank.MCH_EntityTank;
import net.minecraft.block.Block;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.util.StatCollector;
import net.minecraft.util.Vec3;
import net.minecraft.world.ChunkPosition;
import net.minecraft.world.World;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.event.ForgeEventFactory;

/** A powered lawn attachment, driven by the pilot's held use-weapon input. */
public final class MCH_WeaponMower extends MCH_WeaponBase {
   static final String TYPE = "agriculturalmower";
   private static final int MAX_PENDING_CELLS = 128;
   private static final int INPUT_GRACE_TICKS = 2;

   private final Set<ChunkPosition> pending = new LinkedHashSet<>();
   private EntityPlayerMP operator;
   private long lastInputTick;
   private boolean windrow;
   private Vec3[] previousDeck;

   MCH_WeaponMower(World world, Vec3 position, float yaw, float pitch, String name, MCH_WeaponInfo info) {
      super(world, position, yaw, pitch, name, info);
   }

   @Override
   public void modifyParameters() {
      this.interval = 0;
   }

   @Override
   public String getName() {
      String key = "mcheli.weapon." + this.name;
      String translated = StatCollector.canTranslate(key) ? StatCollector.translateToLocal(key) : super.getName();
      if (!this.getInfo().mowerCollectForage) return translated;
      return translated + " [" + StatCollector.translateToLocal(this.getCurrentMode() == 1
            ? "mcheli.agriculture.windrow" : "mcheli.agriculture.collect_forage") + "]";
   }

   @Override
   public boolean shot(MCH_WeaponParam prm) {
      if (!(this.aircraft instanceof MCH_EntityTank) || prm.entity != this.aircraft
            || !(prm.user instanceof EntityPlayer)) return false;
      MCH_EntityTank tank = (MCH_EntityTank)this.aircraft;
      EntityPlayer player = (EntityPlayer)prm.user;
      if (!this.canRun(tank, player)) return false;
      if (this.worldObj.isRemote) {
         this.optionParameter1 = this.getInfo().mowerCollectForage ? this.getCurrentMode() : 0;
         return true;
      }
      if (!(player instanceof EntityPlayerMP) || ((EntityPlayerMP)player).playerNetServerHandler == null) return false;

      long now = this.worldObj.getTotalWorldTime();
      if (this.operator != player || now - this.lastInputTick > INPUT_GRACE_TICKS) {
         this.pending.clear();
         this.previousDeck = this.deckCorners(tank);
      }
      this.windrow = this.getInfo().mowerCollectForage && prm.option1 == 1;
      this.operator = (EntityPlayerMP)player;
      this.lastInputTick = now;
      this.playSound(tank);
      return true;
   }

   private boolean canRun(MCH_EntityTank tank, EntityPlayer player) {
      return player != null && !player.isDead && !player.isPlayerSleeping() && player.worldObj == this.worldObj
            && player.openContainer == player.inventoryContainer && tank.isPilot(player) && player.ridingEntity == tank
            && tank.getMower() == this && tank.getCurrentWeapon(player).getCurrentWeapon() == this
            && !tank.isDead && !tank.isDestroyed() && tank.ridingEntity == null && tank.canPowerMower()
            && !this.worldObj.captureBlockSnapshots && !this.worldObj.restoringBlockSnapshots;
   }

   /** Called on the server after tank movement and terrain pose have been applied. */
   public boolean tickMower(MCH_EntityTank tank) {
      if (this.worldObj.isRemote) return false;
      if (!this.isEngaged(tank)) {
         this.operator = null;
         this.previousDeck = null;
         this.pending.clear();
         return false;
      }

      Vec3[] currentDeck = this.deckCorners(tank);
      if (this.previousDeck != null) {
         for (int i = 0; i < currentDeck.length; ++i) {
            if (currentDeck[i].squareDistanceTo(this.previousDeck[i]) > 16.0D) {
               this.previousDeck = null;
               this.pending.clear();
               break;
            }
         }
      }
      MCH_ConstructionWork.queueMowerSweep(this.worldObj, this.previousDeck, currentDeck, this.pending, MAX_PENDING_CELLS);
      this.previousDeck = currentDeck;

      Vec3 chute = this.position.addVector(this.getInfo().mowerOutlet.xCoord, this.getInfo().mowerOutlet.yCoord,
            this.getInfo().mowerOutlet.zCoord);
      Vec3 outlet = tank.getTransformedPosition(chute);
      boolean outletLoaded = this.worldObj.blockExists(MathHelper.floor_double(outlet.xCoord),
            MathHelper.floor_double(outlet.yCoord), MathHelper.floor_double(outlet.zCoord));
      if (outletLoaded) {
         MCH_WeaponAgriculture.WorkBudget budget = MCH_WeaponAgriculture.workBudget(this.worldObj);
         Iterator<ChunkPosition> cells = this.pending.iterator();
         while (cells.hasNext() && this.isEngaged(tank) && budget.checkColumn(2)) {
            ChunkPosition cell = cells.next();
            cells.remove();
            this.cut(tank, budget, cell.chunkPosX, cell.chunkPosY, cell.chunkPosZ, outlet);
         }
      }
      return this.isEngaged(tank);
   }

   private boolean isEngaged(MCH_EntityTank tank) {
      return this.worldObj.getTotalWorldTime() - this.lastInputTick <= INPUT_GRACE_TICKS && this.canRun(tank, this.operator);
   }

   private Vec3[] deckCorners(MCH_EntityTank tank) {
      double x = this.getInfo().mowerWidth * 0.5D;
      double z = this.getInfo().mowerLength * 0.5D;
      return new Vec3[] {
            tank.getTransformedPosition(this.position.addVector(-x, 0, -z)),
            tank.getTransformedPosition(this.position.addVector(x, 0, -z)),
            tank.getTransformedPosition(this.position.addVector(x, 0, z)),
            tank.getTransformedPosition(this.position.addVector(-x, 0, z))
      };
   }

   private void cut(MCH_EntityTank tank, MCH_WeaponAgriculture.WorkBudget budget, int x, int y, int z, Vec3 outlet) {
      World world = this.worldObj;
      if (!MCH_ConstructionWork.loaded(world, x, y, z)) return;
      Block plant = world.getBlock(x, y, z);
      boolean doublePlant = plant == Blocks.double_plant;
      if (doublePlant && (world.getBlockMetadata(x, y, z) & 8) != 0) --y;
      if (!MCH_ConstructionWork.loaded(world, x, y, z) || world.getBlock(x, y, z) != plant) return;
      int meta = world.getBlockMetadata(x, y, z);
      if (doublePlant) {
         if ((meta != 2 && meta != 3) || world.getBlock(x, y + 1, z) != plant
               || (world.getBlockMetadata(x, y + 1, z) & 8) == 0
               || !MCH_VehicleBlockEdit.canEdit(world, this.operator, x, y + 1, z, this.operator.getHeldItem())) return;
      } else if (!(plant == Blocks.tallgrass && (meta == 1 || meta == 2)
            || plant == Blocks.yellow_flower || plant == Blocks.red_flower)) return;

      EntityPlayerMP player = this.operator;
      if (!MCH_VehicleBlockEdit.canEdit(world, player, x, y, z, player.getHeldItem())
            || !MCH_VehicleBlockEdit.allowUse(world, player, x, y, z)) return;
      budget.attemptWrites(doublePlant ? 2 : 1);
      try {
         if (ForgeHooks.onBlockBreakEvent(world, player.theItemInWorldManager.getGameType(), player, x, y, z).isCanceled()
               || doublePlant && ForgeHooks.onBlockBreakEvent(world, player.theItemInWorldManager.getGameType(),
                     player, x, y + 1, z).isCanceled()) return;
         if (!this.isEngaged(tank) || world.getBlock(x, y, z) != plant || world.getBlockMetadata(x, y, z) != meta
               || doublePlant && (world.getBlock(x, y + 1, z) != plant
                     || (world.getBlockMetadata(x, y + 1, z) & 8) == 0)) return;

         boolean forage = this.getInfo().mowerCollectForage && (doublePlant || plant == Blocks.tallgrass);
         ArrayList<ItemStack> drops = forage ? new ArrayList<>() : plant.getDrops(world, x, y, z, meta, 0);
         if (forage) drops.add(new ItemStack(Items.wheat));
         float chance = ForgeEventFactory.fireBlockHarvesting(drops, world, plant, x, y, z, meta, 0, 1.0F, false, player);
         if (!this.isEngaged(tank) || world.getBlock(x, y, z) != plant || world.getBlockMetadata(x, y, z) != meta
               || doublePlant && (world.getBlock(x, y + 1, z) != plant
                     || (world.getBlockMetadata(x, y + 1, z) & 8) == 0)) return;

         boolean tileDrops = world.getGameRules().getGameRuleBooleanValue("doTileDrops");
         MCH_ConstructionWork.CargoInsertion cargo = null;
         if (this.getInfo().mowerCollectForage && !this.windrow && tileDrops) {
            cargo = new MCH_ConstructionWork.CargoInsertion(tank);
            for (ItemStack drop : drops) {
               if (drop != null && drop.getItem() != null && drop.stackSize > 0 && chance > 0
                     && world.rand.nextFloat() <= chance && cargo.add(drop, drop.stackSize) != drop.stackSize) return;
            }
            if (!cargo.hasSpaceReserved()) return;
         }

         // Replace both halves before notifying neighbors so the upper half cannot drop separately.
         if (!world.setBlock(x, y, z, Blocks.air, 0, 2)) return;
         if (doublePlant) world.setBlock(x, y + 1, z, Blocks.air, 0, 2);
         if (cargo != null) cargo.commit();
         world.notifyBlocksOfNeighborChange(x, y, z, plant);
         if (doublePlant) world.notifyBlocksOfNeighborChange(x, y + 1, z, plant);
         if (tileDrops && (!this.getInfo().mowerCollectForage || this.windrow)) {
            this.discharge(tank, outlet, drops, chance, forage);
         }
      } finally {
         // Forge's break hook can optimistically clear the block on the pilot's client.
         world.markBlockForUpdate(x, y, z);
         if (doublePlant) world.markBlockForUpdate(x, y + 1, z);
      }
   }

   private void discharge(MCH_EntityTank tank, Vec3 outlet, ArrayList<ItemStack> drops, float chance, boolean forage) {
      Vec3 direction = tank.getTransformedPosition(this.position.addVector(Math.signum(this.getInfo().mowerOutlet.xCoord), 0, 0));
      Vec3 mount = tank.getTransformedPosition(this.position);
      for (ItemStack stack : drops) {
         if (stack == null || stack.getItem() == null || stack.stackSize <= 0 || this.worldObj.rand.nextFloat() > chance) continue;
         EntityItem item = new EntityItem(this.worldObj, outlet.xCoord, outlet.yCoord, outlet.zCoord, stack);
         item.motionX = (direction.xCoord - mount.xCoord) * 0.15D;
         item.motionY = 0.09D;
         item.motionZ = (direction.zCoord - mount.zCoord) * 0.15D;
         if (forage && stack.getItem() == Items.wheat) item.getEntityData().setBoolean(MCH_WeaponAgriculture.WINDROW_FORAGE, true);
         item.delayBeforeCanPickup = 10;
         this.worldObj.spawnEntityInWorld(item);
      }
   }
}
