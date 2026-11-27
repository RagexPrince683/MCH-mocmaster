package mcheli.weapon;

import cpw.mods.fml.common.eventhandler.Event.Result;
import java.util.Map;
import java.util.WeakHashMap;
import mcheli.aircraft.MCH_PacketNotifyAmmoNum;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemHoe;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.entity.player.UseHoeEvent;

public final class MCH_WeaponAgriculture extends MCH_WeaponBase {
   static final String PLANTER_TYPE = "agriculturalplanter";
   static final String PLOW_TYPE = "agriculturalplow";
   private static final int MAX_WIDTH = 16;
   private static final int SOIL_REACH = 4;
   private static final int MAX_COLUMNS_PER_TICK = 64;
   private static final int MAX_WRITES_PER_TICK = 16;
   private static final int TOP_FACE = ForgeDirection.UP.ordinal();
   private static final Map<World, WorkBudget> WORLD_BUDGETS = new WeakHashMap<>();

   private final boolean planting;
   private long nextAttemptTick = Long.MIN_VALUE;
   private EntityPlayer ammoRecipient;
   private boolean ammoSyncPending;

   MCH_WeaponAgriculture(World world, Vec3 position, float yaw, float pitch, String name, MCH_WeaponInfo info) {
      super(world, position, yaw, pitch, name, info);
      this.planting = PLANTER_TYPE.equals(info.type);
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
            || player.worldObj != this.worldObj || this.aircraft.getSeatIdByEntity(player) < 0) {
         return false;
      }

      Item payload = MCH_WeaponInfoManager.resolveDispenseItem(this.getInfo());
      MCH_WeaponSet tool = this.aircraft.getCurrentWeapon(player);
      boolean usesAmmo = this.getNumAmmoMax() > 0;
      boolean hasResource = this.planting ? payload == Items.wheat_seeds && usesAmmo : payload instanceof ItemHoe;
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

      WorkBudget budget = WORLD_BUDGETS.get(this.worldObj);
      if (budget == null || budget.tick != tick) {
         budget = new WorkBudget(tick);
         WORLD_BUDGETS.put(this.worldObj, budget);
      }
      if (this.workStrip(player, payload, budget)) {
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

   private boolean workStrip(EntityPlayer player, Item payload, WorkBudget budget) {
      // The packet's shot origin is client-supplied. Use the live mount transform.
      Vec3 mount = this.getShotPos(this.aircraft);
      int centerX = MathHelper.floor_double(this.aircraft.posX + mount.xCoord);
      int startY = MathHelper.floor_double(this.aircraft.posY + mount.yCoord);
      int centerZ = MathHelper.floor_double(this.aircraft.posZ + mount.zCoord);
      double yaw = Math.toRadians(this.aircraft.rotationYaw);
      double lateralX = Math.cos(yaw);
      double lateralZ = Math.sin(yaw);
      double scale = Math.max(Math.abs(lateralX), Math.abs(lateralZ));
      int width = Math.min(MAX_WIDTH, this.getInfo().dispenseRange);
      ItemStack tool = new ItemStack(payload, 1, this.getInfo().dispenseDamege);

      // Search across the direction of travel, starting at the attachment.
      for (int i = 0; i < width && budget.columns > 0 && budget.writes > 0; ++i) {
         int lane = (i + 1) / 2 * (i % 2 == 0 ? -1 : 1);
         int x = centerX + (int)Math.round(lane * lateralX / scale);
         int z = centerZ + (int)Math.round(lane * lateralZ / scale);
         --budget.columns;
         if (this.workColumn(player, tool, x, startY, z, budget)) {
            return true;
         }
      }
      return false;
   }

   private boolean workColumn(EntityPlayer player, ItemStack tool, int x, int startY, int z, WorkBudget budget) {
      int top = Math.min(startY, this.worldObj.getHeight() - 2);
      int bottom = Math.max(0, startY - SOIL_REACH);
      if (top < bottom || !this.worldObj.checkChunksExist(x - 1, top, z - 1, x + 1, top, z + 1)) {
         return false;
      }
      for (int y = top; y >= bottom; --y) {
         Block soil = this.worldObj.getBlock(x, y, z);
         if (soil != Blocks.air) {
            return this.workSoil(player, tool, soil, x, y, z, budget);
         }
      }
      return false;
   }

   private boolean workSoil(EntityPlayer player, ItemStack tool, Block soil, int x, int y, int z, WorkBudget budget) {
      if (this.planting ? soil != Blocks.farmland : soil != Blocks.dirt && soil != Blocks.grass) {
         return false;
      }
      int targetY = this.planting ? y + 1 : y;
      if (this.worldObj.getBlock(x, y + 1, z) != Blocks.air || !this.canEdit(player, tool, x, y, z)
            || (this.planting && !this.canEdit(player, tool, x, targetY, z))) {
         return false;
      }

      PlayerInteractEvent interaction = ForgeEventFactory.onPlayerInteract(player,
            PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK, x, y, z, TOP_FACE, this.worldObj);
      if (interaction.isCanceled() || interaction.useItem == Result.DENY || interaction.useBlock == Result.DENY) {
         return false;
      }
      if (!this.planting) {
         UseHoeEvent hoe = new UseHoeEvent(player, tool, this.worldObj, x, y, z);
         if (MinecraftForge.EVENT_BUS.post(hoe) || hoe.getResult() != Result.DEFAULT) {
            return false;
         }
      }
      if (this.worldObj.getBlock(x, y, z) != soil || this.worldObj.getBlock(x, y + 1, z) != Blocks.air
            || (this.planting && !Blocks.wheat.canPlaceBlockAt(this.worldObj, x, targetY, z))) {
         return false;
      }
      if (budget.writes <= 0) {
         return false;
      }
      --budget.writes;
      return this.placeBlock(player, x, targetY, z, this.planting ? Blocks.wheat : Blocks.farmland);
   }

   private boolean canEdit(EntityPlayer player, ItemStack tool, int x, int y, int z) {
      return this.worldObj.canMineBlock(player, x, y, z) && player.canPlayerEdit(x, y, z, TOP_FACE, tool);
   }

   private boolean placeBlock(EntityPlayer player, int x, int y, int z, Block replacement) {
      // Forge's place event reads the new block from the world. Delay notifications
      // until it accepts the change, and skip neighbor callbacks that can drop items.
      BlockSnapshot original = BlockSnapshot.getBlockSnapshot(this.worldObj, x, y, z);
      if (!this.worldObj.setBlock(x, y, z, replacement, 0, 0)) {
         return false;
      }
      boolean accepted = false;
      try {
         accepted = !ForgeEventFactory.onPlayerBlockPlace(player, original, ForgeDirection.UP).isCanceled()
               && this.worldObj.getBlock(x, y, z) == replacement;
      } finally {
         if (!accepted && this.worldObj.getBlock(x, y, z) == replacement) {
            this.worldObj.setBlock(x, y, z, original.getReplacedBlock(), original.meta, 0);
         }
      }
      if (accepted) {
         this.worldObj.markBlockForUpdate(x, y, z);
      }
      return accepted;
   }

   private static final class WorkBudget {
      final long tick;
      int columns = MAX_COLUMNS_PER_TICK;
      int writes = MAX_WRITES_PER_TICK;

      WorkBudget(long tick) {
         this.tick = tick;
      }
   }
}
