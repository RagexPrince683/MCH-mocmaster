package mcheli.weapon;

import cpw.mods.fml.common.eventhandler.Event.Result;
import java.util.ArrayDeque;
import java.util.BitSet;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;
import mcheli.aircraft.MCH_PacketNotifyAmmoNum;
import mcheli.aircraft.MCH_VehicleBlockEdit;
import mcheli.aircraft.MCH_VehicleItemSupply;
import mcheli.tank.MCH_ConstructionEquipment;
import mcheli.tank.MCH_ConstructionWork.Edge;
import mcheli.tank.MCH_EntityTank;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemHoe;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.ChunkPosition;
import net.minecraft.world.World;
import net.minecraftforge.common.IPlantable;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.event.entity.player.UseHoeEvent;

public final class MCH_WeaponAgriculture extends MCH_WeaponBase {
   static final String PLANTER_TYPE = "agriculturalplanter";
   static final String PLOW_TYPE = "agriculturalplow";
   static final String COMBINED_TYPE = "agriculturalplowplanter";
   private static final int MAX_WIDTH = 16;
   private static final int SOIL_REACH = 4;
   private static final int MAX_PENDING_PLANTER_COLUMNS = 128;
   private static final int MAX_COLUMNS_PER_TICK = 64;
   private static final int MAX_WRITES_PER_TICK = 16;
   private static final int HYDRATED = 7;
   private static final Runnable NO_CARGO_CHANGE = () -> {};
   private static final Map<World, WorkBudget> WORLD_BUDGETS = new WeakHashMap<>();

   private final boolean planting;
   private final boolean combined, hydrate;
   private long nextAttemptTick = Long.MIN_VALUE;
   private EntityPlayer ammoRecipient;
   private boolean ammoSyncPending;
   private int seedHudTicks;
   private PlanterPass planterPass;

   MCH_WeaponAgriculture(World world, Vec3 position, float yaw, float pitch, String name, MCH_WeaponInfo info) {
      super(world, position, yaw, pitch, name, info);
      this.planting = PLANTER_TYPE.equals(info.type);
      this.combined = COMBINED_TYPE.equals(info.type);
      this.hydrate = this.combined || !this.planting && info.hydrateFarmland;
   }

   public static boolean usesCargoSeeds(MCH_WeaponBase weapon) {
      return weapon instanceof MCH_WeaponAgriculture && ((MCH_WeaponAgriculture)weapon).combined;
   }

   @Override
   public void modifyParameters() {
      // The server enforces Delay even for misses so it can reconcile rejected requests.
      this.interval = this.worldObj.isRemote ? Math.max(1, this.getInfo().delay) : 0;
   }

   @Override
   public boolean shot(MCH_WeaponParam prm) {
      if (!(prm.user instanceof EntityPlayer) || this.aircraft == null || prm.entity != this.aircraft) {
         return false;
      }
      EntityPlayer player = (EntityPlayer)prm.user;
      if (this.aircraft.isDead || this.aircraft.isDestroyed() || player.isDead
            || player.worldObj != this.worldObj || this.aircraft.getSeatIdByEntity(player) < 0
            || this.combined && player.openContainer != player.inventoryContainer) {
         return false;
      }

      Item payload = MCH_WeaponInfoManager.resolveDispenseItem(this.getInfo());
      MCH_WeaponSet tool = this.aircraft.getCurrentWeapon(player);
      boolean usesAmmo = this.getNumAmmoMax() > 0;
      boolean hasResource = this.planting ? payload == Items.wheat_seeds && usesAmmo : payload instanceof ItemHoe;
      if (this.combined && this.aircraft instanceof MCH_EntityTank) {
         MCH_EntityTank tank = (MCH_EntityTank)this.aircraft;
         MCH_ConstructionEquipment equipment = tank.getConstructionEquipment();
         if (equipment != null && equipment.hasPlanter()) {
            if (!hasResource || usesAmmo || !tank.isPilot(player) || !equipment.planterReady()) return false;
            return this.worldObj.isRemote || player instanceof EntityPlayerMP
                  && equipment.requestPlanting(tank, (EntityPlayerMP)player, this);
         }
      }
      if (this.worldObj.isRemote) {
         return hasResource;
      }

      if (usesAmmo) {
         this.ammoRecipient = player;
         this.ammoSyncPending = true;
      }
      long tick = this.worldObj.getTotalWorldTime();
      if (!hasResource || (usesAmmo && tool.getAmmoNum() <= 0) || tick < this.nextAttemptTick) {
         return false;
      }
      this.nextAttemptTick = tick + Math.max(1, this.getInfo().delay);
      if (this.worldObj.captureBlockSnapshots || this.worldObj.restoringBlockSnapshots) {
         return false;
      }

      if (this.workStrip(player, payload, workBudget(this.worldObj))) {
         this.playSound(this.aircraft);
         return true;
      }
      return false;
   }

   @Override
   public void update(int countWait) {
      super.update(countWait);
      if (this.aircraft == null || this.getNumAmmoMax() <= 0) {
         return;
      }
      if (this.worldObj.isRemote) {
         MCH_WeaponSet tool = this.aircraft.getWeaponByName(this.name);
         // A restored round also cancels a reload predicted for a rejected last round.
         if (tool != null && tool.getAmmoNum() > 0) {
            tool.countReloadWait = 0;
         }
      } else if (this.ammoRecipient != null) {
         EntityPlayer recipient = this.ammoRecipient;
         if (recipient.isDead || recipient.worldObj != this.worldObj || this.aircraft.getSeatIdByEntity(recipient) < 0) {
            this.ammoRecipient = null;
            this.ammoSyncPending = false;
            return;
         }
         MCH_WeaponSet tool = this.aircraft.getWeaponByName(this.name);
         if (tool != null && (this.ammoSyncPending || tool.countReloadWait == 0)) {
            int weaponId = this.aircraft.getWeaponIdByName(this.name);
            MCH_PacketNotifyAmmoNum.sendAmmoNum(this.aircraft, recipient, weaponId);
            this.ammoSyncPending = false;
            if (tool.countReloadWait == 0) {
               this.ammoRecipient = null;
            }
         }
      }
   }

   public void clearPlanterPass() {
      this.planterPass = null;
   }

   public void tickPlanter(MCH_EntityTank tank, EntityPlayerMP player, Edge edge) {
      double yaw = Math.toRadians(tank.getRotYaw());
      double forwardTravel = (tank.posZ - tank.prevPosZ) * Math.cos(yaw)
            - (tank.posX - tank.prevPosX) * Math.sin(yaw);
      if (forwardTravel < -0.001) {
         this.clearPlanterPass();
         return;
      }
      if (this.planterPass == null || this.planterPass.previousEdge.movementSquared(edge) > 16.0) {
         this.planterPass = new PlanterPass();
      }
      PlanterPass pass = this.planterPass;
      if (pass.previousEdge == null || pass.previousEdge.movementSquared(edge) > 1.0E-8 || pass.queueWasFull) {
         pass.queueWasFull = false;
         for (ChunkPosition column : edge.sweptColumns(this.worldObj, pass.previousEdge)) {
            if (pass.pending.size() >= MAX_PENDING_PLANTER_COLUMNS) {
               pass.queueWasFull = true;
               break;
            }
            pass.add(column);
         }
         pass.previousEdge = edge;
      }

      WorkBudget budget = workBudget(this.worldObj);
      Item payload = MCH_WeaponInfoManager.resolveDispenseItem(this.getInfo());
      if (!(payload instanceof ItemHoe)) return;
      ItemStack tool = new ItemStack(payload, 1, this.getInfo().dispenseDamege);
      boolean changed = false;
      while (!pass.pending.isEmpty() && budget.checkColumn(2)) {
         ChunkPosition column = pass.pending.removeFirst();
         changed |= this.workColumn(player, tool, column.chunkPosX, column.chunkPosY, column.chunkPosZ, 1, budget);
      }
      long tick = this.worldObj.getTotalWorldTime();
      if (changed && tick >= this.nextAttemptTick) {
         this.nextAttemptTick = tick + Math.max(1, this.getInfo().delay);
         this.playSound(tank);
      }
   }

   private static final class PlanterPass {
      final ArrayDeque<ChunkPosition> pending = new ArrayDeque<>();
      private final Map<Long, BitSet> visited = new HashMap<>();
      Edge previousEdge;
      boolean queueWasFull;

      void add(ChunkPosition column) {
         int x = column.chunkPosX, z = column.chunkPosZ;
         long chunk = ChunkCoordIntPair.chunkXZ2Int(x >> 4, z >> 4);
         BitSet cells = this.visited.computeIfAbsent(chunk, key -> new BitSet(256));
         int cell = ((z & 15) << 4) | (x & 15);
         if (!cells.get(cell)) {
            cells.set(cell);
            this.pending.addLast(column);
         }
      }
   }

   private boolean workStrip(EntityPlayer player, Item payload, WorkBudget budget) {
      // The packet's shot origin is client-supplied. Use the live mount transform.
      Vec3 mount = this.mountPosition();
      int centerX = MathHelper.floor_double(mount.xCoord);
      int startY = MathHelper.floor_double(mount.yCoord);
      int centerZ = MathHelper.floor_double(mount.zCoord);
      double yaw = Math.toRadians(this.aircraft.rotationYaw);
      double lateralX = Math.cos(yaw);
      double lateralZ = Math.sin(yaw);
      double scale = Math.max(Math.abs(lateralX), Math.abs(lateralZ));
      int width = Math.min(MAX_WIDTH, this.getInfo().dispenseRange);
      ItemStack tool = new ItemStack(payload, 1, this.getInfo().dispenseDamege);
      boolean changed = false;

      // Search across the direction of travel, starting at the attachment.
      for (int i = 0; i < width && budget.columns > 0 && budget.writes > 0; ++i) {
         int lane = (i + 1) / 2 * (i % 2 == 0 ? -1 : 1);
         int x = centerX + (int)Math.round(lane * lateralX / scale);
         int z = centerZ + (int)Math.round(lane * lateralZ / scale);
         --budget.columns;
         if (this.workColumn(player, tool, x, startY, z, SOIL_REACH, budget)) {
            changed = true;
            if (!this.combined) break;
         }
      }
      return changed;
   }

   private Vec3 mountPosition() {
      return this.getShotPos(this.aircraft).addVector(this.aircraft.posX, this.aircraft.posY, this.aircraft.posZ);
   }

   private boolean workColumn(EntityPlayer player, ItemStack tool, int x, int startY, int z, int reach, WorkBudget budget) {
      int top = Math.min(startY, this.worldObj.getHeight() - 2);
      int bottom = Math.max(0, startY - reach);
      if (top < bottom || !this.worldObj.checkChunksExist(x - 1, top, z - 1, x + 1, top, z + 1)) {
         return false;
      }
      for (int y = top; y >= bottom; --y) {
         Block soil = this.worldObj.getBlock(x, y, z);
         if (soil != Blocks.air) {
            if (this.hydrate && soil != Blocks.farmland && y > 0 && y - 1 >= bottom
                  && this.worldObj.getBlock(x, y - 1, z) == Blocks.farmland) {
               return this.workSoil(player, tool, Blocks.farmland, x, y - 1, z, budget);
            }
            return this.workSoil(player, tool, soil, x, y, z, budget);
         }
      }
      return false;
   }

   private boolean workSoil(EntityPlayer player, ItemStack tool, Block soil, int x, int y, int z, WorkBudget budget) {
      if (this.planting) {
         return soil == Blocks.farmland && this.plant(player, tool, Blocks.wheat, 0, x, y, z, budget,
               () -> true, NO_CARGO_CHANGE);
      }
      boolean changed = false;
      if (soil == Blocks.dirt || soil == Blocks.grass) {
         changed = this.till(player, tool, soil, x, y, z, budget);
         if (!changed) return false;
      } else if (this.hydrate && soil == Blocks.farmland) {
         if (this.worldObj.getBlockMetadata(x, y, z) != HYDRATED) {
            changed = this.hydrate(player, tool, x, y, z, budget);
            if (!changed) return false;
         }
      } else {
         return false;
      }
      if (this.combined && budget.writes > 0 && this.worldObj.getBlock(x, y + 1, z) == Blocks.air) {
         Seed seed = this.findSeed(x, y, z, true);
         if (seed != null) {
            ItemStack expected = seed.stack.copy();
            changed |= this.plant(player, expected, seed.crop, seed.metadata, x, y, z, budget,
                  () -> MCH_VehicleItemSupply.stillAvailable(this.aircraft, seed.slot, seed.stack, expected),
                  () -> {
                     this.aircraft.decrStackSize(seed.slot, 1);
                     this.aircraft.markDirty();
                     this.publishSeedSupply(x, y, z);
                  });
         }
      }
      return changed;
   }

   private boolean till(EntityPlayer player, ItemStack tool, Block soil, int x, int y, int z, WorkBudget budget) {
      World world = this.worldObj;
      if (world.getBlock(x, y + 1, z) != Blocks.air || !MCH_VehicleBlockEdit.canEdit(world, player, x, y, z, tool)
            || !MCH_VehicleBlockEdit.allowUse(world, player, x, y, z)) return false;
      UseHoeEvent hoe = new UseHoeEvent(player, tool, world, x, y, z);
      if (MinecraftForge.EVENT_BUS.post(hoe) || hoe.getResult() != Result.DEFAULT
            || world.getBlock(x, y, z) != soil || world.getBlock(x, y + 1, z) != Blocks.air) return false;
      return this.write(player, x, y, z, Blocks.farmland, this.hydrate ? HYDRATED : 0, budget, () -> true, NO_CARGO_CHANGE);
   }

   private boolean hydrate(EntityPlayer player, ItemStack tool, int x, int y, int z, WorkBudget budget) {
      World world = this.worldObj;
      return MCH_VehicleBlockEdit.canEdit(world, player, x, y, z, tool)
            && MCH_VehicleBlockEdit.allowUse(world, player, x, y, z)
            && world.getBlock(x, y, z) == Blocks.farmland
            && this.write(player, x, y, z, Blocks.farmland, HYDRATED, budget, () -> true, NO_CARGO_CHANGE);
   }

   private boolean plant(EntityPlayer player, ItemStack tool, Block crop, int metadata, int x, int y, int z,
                         WorkBudget budget, BooleanSupplier available, Runnable consume) {
      World world = this.worldObj;
      return world.getBlock(x, y + 1, z) == Blocks.air
            && MCH_VehicleBlockEdit.canEdit(world, player, x, y, z, tool)
            && MCH_VehicleBlockEdit.canEdit(world, player, x, y + 1, z, tool)
            && MCH_VehicleBlockEdit.allowUse(world, player, x, y, z)
            && world.getBlock(x, y, z) == Blocks.farmland && world.getBlock(x, y + 1, z) == Blocks.air
            && (!this.combined || world.getBlockMetadata(x, y, z) == HYDRATED
                  && Blocks.farmland.canSustainPlant(world, x, y, z, ForgeDirection.UP, (IPlantable)tool.getItem()))
            && crop.canPlaceBlockAt(world, x, y + 1, z) && available.getAsBoolean()
            && this.write(player, x, y + 1, z, crop, metadata, budget,
                  () -> world.getBlock(x, y, z) == Blocks.farmland && available.getAsBoolean()
                        && (!this.combined || world.getBlockMetadata(x, y, z) == HYDRATED), consume);
   }

   private boolean write(EntityPlayer player, int x, int y, int z, Block block, int meta, WorkBudget budget,
                         BooleanSupplier valid, Runnable commit) {
      if (budget.writes <= 0) return false;
      --budget.writes;
      return MCH_VehicleBlockEdit.replace(this.worldObj, player, x, y, z, block, meta, false, valid, commit);
   }

   void updateSeedSupply() {
      if (!this.combined || this.worldObj.isRemote || this.aircraft == null || ++this.seedHudTicks % 5 != 1) return;
      Vec3 mount = this.mountPosition();
      int x = MathHelper.floor_double(mount.xCoord);
      int top = Math.min(MathHelper.floor_double(mount.yCoord), this.worldObj.getHeight() - 2);
      int z = MathHelper.floor_double(mount.zCoord);
      if (top < 0 || !this.worldObj.checkChunksExist(x - 1, top, z - 1, x + 1, top, z + 1)) return;
      int y = top;
      while (y > Math.max(0, top - SOIL_REACH) && this.worldObj.getBlock(x, y, z) == Blocks.air) --y;
      if (y > 0 && this.worldObj.getBlock(x, y - 1, z) == Blocks.farmland) --y;
      this.publishSeedSupply(x, y, z);
   }

   private void publishSeedSupply(int x, int y, int z) {
      Seed seed = this.findSeed(x, y, z, false);
      MCH_VehicleItemSupply.SEEDS.publish(this.aircraft, seed == null ? null : seed.stack);
   }

   private Seed findSeed(int x, int y, int z, boolean checkPlacement) {
      World world = this.worldObj;
      for (int slot = 0; slot < this.aircraft.getSizeInventory(); ++slot) {
         ItemStack stack = this.aircraft.getStackInSlot(slot);
         if (stack == null || stack.stackSize <= 0 || !(stack.getItem() instanceof IPlantable)) continue;
         IPlantable seed = (IPlantable)stack.getItem();
         Block crop = seed.getPlant(world, x, y + 1, z);
         int meta = seed.getPlantMetadata(world, x, y + 1, z);
         if (crop == null || crop == Blocks.air || crop.getMaterial().isLiquid() || meta < 0 || meta > 15
               || crop.hasTileEntity(meta) || !Blocks.farmland.canSustainPlant(world, x, y, z, ForgeDirection.UP, seed)
               || checkPlacement && !crop.canPlaceBlockAt(world, x, y + 1, z)) continue;
         return new Seed(slot, stack, crop, meta);
      }
      return null;
   }

   private static final class Seed {
      final int slot, metadata;
      final ItemStack stack;
      final Block crop;

      Seed(int slot, ItemStack stack, Block crop, int metadata) {
         this.slot = slot;
         this.stack = stack;
         this.crop = crop;
         this.metadata = metadata;
      }
   }

   public static synchronized WorkBudget workBudget(World world) {
      long tick = world.getTotalWorldTime();
      WorkBudget budget = WORLD_BUDGETS.get(world);
      if (budget == null || budget.tick != tick) {
         budget = new WorkBudget(tick);
         WORLD_BUDGETS.put(world, budget);
      }
      return budget;
   }

   public static final class WorkBudget {
      final long tick;
      int columns = MAX_COLUMNS_PER_TICK;
      int writes = MAX_WRITES_PER_TICK;

      WorkBudget(long tick) {
         this.tick = tick;
      }

      public boolean checkColumn(int requiredWrites) {
         if (columns <= 0 || writes < requiredWrites) return false;
         --columns;
         return true;
      }

      public void attemptWrites(int count) {
         writes -= count;
      }
   }
}
