package mcheli.chain;

import java.util.List;
import mcheli.aircraft.MCH_BaseVehicleInfo;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.aircraft.MCH_EntityHitBox;
import mcheli.aircraft.MCH_EntitySeat;
import mcheli.chain.MCH_EntityChain;
import mcheli.parachute.MCH_EntityParachute;
import mcheli.plane.MCP_EntityPlane;
import mcheli.tank.MCH_SemiTrailer;
import mcheli.uav.MCH_EntityUavStation;
import mcheli.wrapper.W_Entity;
import mcheli.wrapper.W_Item;
import mcheli.wrapper.W_Lib;
import mcheli.wrapper.W_WorldFunc;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;

public class MCH_ItemChain extends W_Item {

   public MCH_ItemChain(int par1) {
      super(par1);
      this.setMaxStackSize(1);
   }

   public static void interactEntity(ItemStack item, Entity entity, EntityPlayer player, World world) {
      if(!world.isRemote && entity != null && !entity.isDead) {
         entity = resolveTrailerTarget(entity);
         if(entity instanceof EntityItem) {
            return;
         }

         if(entity instanceof MCH_EntityChain) {
            return;
         }

         if(entity instanceof MCH_EntityHitBox) {
            return;
         }

         if(entity instanceof MCH_EntitySeat) {
            return;
         }

         if(entity instanceof MCH_EntityUavStation) {
            return;
         }

         if(entity instanceof MCH_EntityParachute) {
            return;
         }

         if(W_Lib.isEntityLivingBase(entity)) {
            return;
         }

         if(entity instanceof MCP_EntityPlane) {
            player.addChatMessage(new ChatComponentText(EnumChatFormatting.RED + "Cannot attach chain: planes cannot use cargo hooks to transport cargo."));
            return;
         }

         Entity entityTowed = getTowedEntity(item, world);
         if(MCH_SemiTrailer.handleChain(player, entity, entityTowed)) {
            setTowedEntity(item, null);
            return;
         }

         MCH_EntityChain towingChain = getTowedEntityChain(entity);
         if(towingChain != null) {
            towingChain.setDead();
            return;
         }

         if(entityTowed == null) {
            if(!MCH_SemiTrailer.selectWithChain(player, entity)) return;
            playConnectTowedEntity(entity);
            setTowedEntity(item, entity);
         } else {
            if(W_Entity.isEqual(entityTowed, entity)) {
               return;
            }

            double diff = (double)entity.getDistanceToEntity(entityTowed);
            if(diff < 2.0D || diff > 16.0D) {
               return;
            }

            if(!canTowEntity(entityTowed, entity, player)) {
               return;
            }

            MCH_EntityChain chain = new MCH_EntityChain(world, (entityTowed.posX + entity.posX) / 2.0D, (entityTowed.posY + entity.posY) / 2.0D, (entityTowed.posZ + entity.posZ) / 2.0D);
            chain.setChainLength((int)diff);
            chain.setTowEntity(entityTowed, entity);
            chain.prevPosX = chain.posX;
            chain.prevPosY = chain.posY;
            chain.prevPosZ = chain.posZ;
            world.spawnEntityInWorld(chain);
            playConnectTowingEntity(entity);
            setTowedEntity(item, (Entity)null);
         }
      }

   }

   public static Entity resolveTrailerTarget(Entity entity) {
      Entity parent = entity instanceof MCH_EntityHitBox ? ((MCH_EntityHitBox)entity).parent
            : entity instanceof MCH_EntitySeat ? ((MCH_EntitySeat)entity).getParent() : null;
      return parent != null && !parent.isDead && MCH_SemiTrailer.of(parent) != null ? parent : entity;
   }

   private static boolean canTowEntity(Entity towedEntity, Entity towEntity, EntityPlayer player) {
      if(towedEntity instanceof MCP_EntityPlane || towEntity instanceof MCP_EntityPlane) {
         if(player != null) {
            player.addChatMessage(new ChatComponentText(EnumChatFormatting.RED + "Cannot attach chain: planes cannot use cargo hooks to transport cargo."));
         }

         return false;
      }

      MCH_BaseVehicleInfo towedInfo = getVehicleInfo(towedEntity);
      MCH_BaseVehicleInfo towInfo = getVehicleInfo(towEntity);
      if(towedInfo == null) {
         return true;
      }

      double towedWeight = Math.max(0.0D, towedInfo.weight);
      double payloadCapacity = towInfo != null?Math.max(0.0D, towInfo.maximumExternalPayloadCapacity):0.0D;
      if(towedWeight <= payloadCapacity) {
         return true;
      }

      if(player != null) {
         player.addChatMessage(new ChatComponentText(EnumChatFormatting.RED + "Cannot attach chain: " + getEntityDisplayName(towedEntity) + " weighs " + formatPounds(towedWeight) + " lb, exceeding " + getEntityDisplayName(towEntity) + "'s external payload capacity of " + formatPounds(payloadCapacity) + " lb."));
      }

      return false;
   }

   private static MCH_BaseVehicleInfo getVehicleInfo(Entity entity) {
      if(entity instanceof MCH_EntityBaseVehicle) {
         return ((MCH_EntityBaseVehicle)entity).getAcInfo();
      }

      return null;
   }

   private static String getEntityDisplayName(Entity entity) {
      MCH_BaseVehicleInfo info = getVehicleInfo(entity);
      if(info != null && info.displayName != null && !info.displayName.isEmpty()) {
         return info.displayName;
      }

      return entity != null?entity.getCommandSenderName():"entity";
   }

   private static String formatPounds(double pounds) {
      if(Math.abs(pounds - (double)((long)pounds)) < 0.001D) {
         return String.valueOf((long)pounds);
      }

      return String.format(java.util.Locale.ROOT, "%.1f", pounds);
   }

   public static void playConnectTowingEntity(Entity e) {
      W_WorldFunc.MOD_playSoundEffect(e.worldObj, e.posX, e.posY, e.posZ, "chain_ct", 1.0F, 1.0F);
   }

   public static void playConnectTowedEntity(Entity e) {
      W_WorldFunc.MOD_playSoundEffect(e.worldObj, e.posX, e.posY, e.posZ, "chain", 1.0F, 1.0F);
   }

   public void onCreated(ItemStack par1ItemStack, World par2World, EntityPlayer par3EntityPlayer) {}

   public static MCH_EntityChain getTowedEntityChain(Entity entity) {
      List list = entity.worldObj.getEntitiesWithinAABB(MCH_EntityChain.class, entity.boundingBox.expand(25.0D, 25.0D, 25.0D));
      if(list == null) {
         return null;
      } else {
         for(int i = 0; i < list.size(); ++i) {
            MCH_EntityChain chain = (MCH_EntityChain)list.get(i);
            if(chain.isTowingEntity()) {
               if(W_Entity.isEqual(chain.towEntity, entity)) {
                  return chain;
               }

               if(W_Entity.isEqual(chain.towedEntity, entity)) {
                  return chain;
               }
            }
         }

         return null;
      }
   }

   public static void setTowedEntity(ItemStack item, Entity entity) {
      NBTTagCompound nbt = item.getTagCompound();
      if(nbt == null) {
         nbt = new NBTTagCompound();
         item.setTagCompound(nbt);
      }

      if(entity != null && !entity.isDead) {
         nbt.setInteger("TowedEntityId", W_Entity.getEntityId(entity));
         nbt.setString("TowedEntityUUID", entity.getPersistentID().toString());
         if(entity instanceof MCH_EntityBaseVehicle) {
            nbt.setString("TowedVehicleLinkId", ((MCH_EntityBaseVehicle)entity).getCommonUniqueId());
         } else {
            nbt.removeTag("TowedVehicleLinkId");
         }
      } else {
         nbt.setInteger("TowedEntityId", 0);
         nbt.setString("TowedEntityUUID", "");
         nbt.removeTag("TowedVehicleLinkId");
      }

   }

   public static Entity getTowedEntity(ItemStack item, World world) {
      NBTTagCompound nbt = item.getTagCompound();
      if(nbt != null && nbt.hasKey("TowedEntityId") && nbt.hasKey("TowedEntityUUID")) {
         int id = nbt.getInteger("TowedEntityId");
         String uuid = nbt.getString("TowedEntityUUID");
         Entity entity = world.getEntityByID(id);
         if(entity != null && !entity.isDead) {
            if(uuid.equals(entity.getPersistentID().toString())) return entity;
            // Forge spawn data carries the vehicle link ID. Non-player entity UUIDs are server-side.
            if(world.isRemote && entity instanceof MCH_EntityBaseVehicle) {
               String link = nbt.getString("TowedVehicleLinkId");
               if(!link.isEmpty() && link.equals(((MCH_EntityBaseVehicle)entity).getCommonUniqueId())) return entity;
            }
         }
      }

      return null;
   }
}
