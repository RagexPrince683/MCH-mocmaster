package mcheli.aircraft;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.registry.IEntityAdditionalSpawnData;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import mcheli.MCH_ItemRecipe;
import mcheli.helicopter.MCH_HeliInfoManager;
import mcheli.plane.MCP_PlaneInfoManager;
import mcheli.ship.MCH_ShipInfo;
import mcheli.ship.MCH_ShipInfoManager;
import mcheli.tank.MCH_TankInfoManager;
import mcheli.vehicle.MCH_TurretInfoManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraftforge.oredict.OreDictionary;

public final class MCH_EntityVehicleWreck extends Entity implements IEntityAdditionalSpawnData {
   private String directory = "";
   private String type = "";
   private String texture = "";
   private float roll;
   private long hiddenDamageGroups;
   private boolean settling;
   private boolean recovering;
   private final List<ItemStack> salvage = new ArrayList<>();

   public MCH_EntityVehicleWreck(World world) {
      super(world);
      this.preventEntitySpawning = true;
      this.isImmuneToFire = true;
      this.ignoreFrustumCheck = true;
   }

   MCH_EntityVehicleWreck(MCH_EntityBaseVehicle vehicle) {
      this(vehicle.worldObj);
      MCH_BaseVehicleInfo info = vehicle.getAcInfo();
      this.directory = info.getDirectoryName();
      this.type = info.name;
      this.texture = vehicle.getTextureName();
      this.roll = vehicle.getRotRoll();
      this.hiddenDamageGroups = vehicle.getHiddenDamageModelMask();
      this.yOffset = (float)(vehicle.posY - vehicle.boundingBox.minY);
      this.setSize(vehicle.width, vehicle.height);
      this.setPositionAndRotation(vehicle.posX, vehicle.posY, vehicle.posZ, vehicle.getRotYaw(), vehicle.getRotPitch());
      this.settling = !(info instanceof MCH_ShipInfo) && !vehicle.onGround && !vehicle.isInWater()
            && vehicle.ridingEntity == null && vehicle.motionY < -0.05D;
      this.collectSalvage(info);
   }

   @Override
   protected void entityInit() {
   }

   public MCH_BaseVehicleInfo getVehicleInfo() {
      switch(this.directory) {
         case "helicopters": return MCH_HeliInfoManager.get(this.type);
         case "planes": return MCP_PlaneInfoManager.get(this.type);
         case "ships": return MCH_ShipInfoManager.get(this.type);
         case "tanks": return MCH_TankInfoManager.get(this.type);
         case "vehicles":
         case "turrets": return MCH_TurretInfoManager.get(this.type);
         default: return null;
      }
   }

   public String getTextureName() { return this.texture.isEmpty() ? this.type : this.texture; }

   public float getRoll() { return this.roll; }

   public long getHiddenDamageGroups() { return this.hiddenDamageGroups; }

   @Override
   public boolean canBeCollidedWith() { return !this.isDead; }

   @Override
   public AxisAlignedBB getBoundingBox() { return this.boundingBox; }

   @Override
   public void onUpdate() {
      super.onUpdate();
      if(!this.worldObj.isRemote && this.settling) {
         this.motionY = Math.max(-1.0D, this.motionY - 0.04D);
         this.moveEntity(0.0D, this.motionY, 0.0D);
         if(this.onGround) this.settling = false;
      }
   }

   private void collectSalvage(MCH_BaseVehicleInfo info) {
      for(Object entry : info.recipe) {
         if(!(entry instanceof IRecipe)) continue;
         List<ItemStack> ingredients = new ArrayList<>();
         for(Object input : MCH_ItemRecipe.getInputs((IRecipe)entry)) {
            List<ItemStack> choices = MCH_ItemRecipe.getIngredientChoices(input);
            if(choices.isEmpty()) continue;
            ItemStack stack = choices.get(this.rand.nextInt(choices.size())).copy();
            if(stack.getItem() instanceof MCH_ItemBaseVehicle) continue;
            if(stack.getItemDamage() == OreDictionary.WILDCARD_VALUE) stack.setItemDamage(0);
            stack.stackSize = 1;
            ingredients.add(stack);
         }
         if(!ingredients.isEmpty()) {
            Collections.shuffle(ingredients, this.rand);
            this.salvage.addAll(ingredients.subList(0, Math.min(3, ingredients.size())));
            return;
         }
      }
      this.salvage.add(new ItemStack(Items.iron_ingot));
   }

   /** Called after the wrench validates its line of sight on the server. */
   public boolean recoverComponent() {
      if(this.worldObj.isRemote || this.isDead || this.recovering || this.salvage.isEmpty()) return false;
      ItemStack component = this.salvage.get(0);
      EntityItem drop = new EntityItem(this.worldObj, this.posX, this.boundingBox.maxY, this.posZ, component.copy());
      drop.delayBeforeCanPickup = 10;
      this.recovering = true;
      try {
         if(!this.worldObj.spawnEntityInWorld(drop)) return false;
         this.salvage.remove(0);
         if(this.salvage.isEmpty()) this.setDead();
         return true;
      } finally {
         this.recovering = false;
      }
   }

   @Override
   protected void writeEntityToNBT(NBTTagCompound tag) {
      tag.setString("Directory", this.directory);
      tag.setString("Type", this.type);
      tag.setString("Texture", this.texture);
      tag.setFloat("Roll", this.roll);
      tag.setLong("HiddenDamageGroups", this.hiddenDamageGroups);
      tag.setFloat("Width", this.width);
      tag.setFloat("Height", this.height);
      tag.setFloat("YOffset", this.yOffset);
      tag.setBoolean("Settling", this.settling);
      NBTTagList items = new NBTTagList();
      for(ItemStack stack : this.salvage) items.appendTag(stack.writeToNBT(new NBTTagCompound()));
      tag.setTag("Salvage", items);
   }

   @Override
   protected void readEntityFromNBT(NBTTagCompound tag) {
      this.directory = tag.getString("Directory");
      this.type = tag.getString("Type");
      this.texture = tag.getString("Texture");
      this.roll = tag.getFloat("Roll");
      this.hiddenDamageGroups = tag.getLong("HiddenDamageGroups");
      this.restoreBounds(tag.getFloat("Width"), tag.getFloat("Height"), tag.getFloat("YOffset"));
      this.settling = tag.getBoolean("Settling");
      this.salvage.clear();
      NBTTagList items = tag.getTagList("Salvage", 10);
      for(int i = 0; i < items.tagCount(); ++i) {
         ItemStack stack = ItemStack.loadItemStackFromNBT(items.getCompoundTagAt(i));
         if(stack != null && stack.stackSize > 0 && !(stack.getItem() instanceof MCH_ItemBaseVehicle)) {
            this.salvage.add(stack);
         }
      }
      if(this.salvage.isEmpty()) this.setDead();
   }

   @Override
   public void writeSpawnData(ByteBuf buffer) {
      ByteBufUtils.writeUTF8String(buffer, this.directory);
      ByteBufUtils.writeUTF8String(buffer, this.type);
      ByteBufUtils.writeUTF8String(buffer, this.texture);
      buffer.writeFloat(this.roll).writeLong(this.hiddenDamageGroups);
      buffer.writeFloat(this.width).writeFloat(this.height).writeFloat(this.yOffset);
   }

   @Override
   public void readSpawnData(ByteBuf buffer) {
      this.directory = ByteBufUtils.readUTF8String(buffer);
      this.type = ByteBufUtils.readUTF8String(buffer);
      this.texture = ByteBufUtils.readUTF8String(buffer);
      this.roll = buffer.readFloat();
      this.hiddenDamageGroups = buffer.readLong();
      this.restoreBounds(buffer.readFloat(), buffer.readFloat(), buffer.readFloat());
   }

   private void restoreBounds(float width, float height, float offset) {
      this.yOffset = offset;
      this.setSize(width, height);
      this.setPosition(this.posX, this.posY, this.posZ);
   }
}
