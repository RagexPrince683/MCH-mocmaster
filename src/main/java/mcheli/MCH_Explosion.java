package mcheli;


import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

import mcheli.aircraft.MCH_BoundingBox;
import mcheli.flare.MCH_EntityFlare;
import mcheli.particles.MCH_ParticleParam;
import mcheli.particles.MCH_ParticlesUtil;
import mcheli.tank.MCH_EntityTank;
import mcheli.weapon.MCH_EntityBaseBullet;
import mcheli.wrapper.W_AxisAlignedBB;
import mcheli.wrapper.W_Block;
import mcheli.wrapper.W_Entity;
import mcheli.wrapper.W_WorldFunc;

import net.minecraft.block.Block;
import net.minecraft.enchantment.EnchantmentProtection;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityExpBottle;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.ChunkPosition;
import net.minecraft.world.Explosion;
import net.minecraft.world.World;

import cpw.mods.fml.common.Loader;

public class MCH_Explosion extends Explosion {

   private static final float MIN_KNOCKBACK_EXPLOSION_SIZE = 3.0F;

   //todo make it so that explosions don't just ignore safezones or claims
   //todo make it so explosions aren't as powerful and do not ignore blocks; specifically proximityfusedist/proximity weaponry
   //todo also make it so that explosions are not as powerful and correspond to the actual damagefactor they were assigned
   //todo make it so explosions are recognized by xenofactions

   public final int field_77289_h = 16;
   public World world;
   private static Random explosionRNG = new Random();
   public Map field_77288_k = new HashMap();
   public boolean isDestroyBlock;
   public int countSetFireEntity;
   public boolean isPlaySound;
   public boolean isInWater;
   MCH_Explosion.ExplosionResult result;
   public EntityPlayer explodedPlayer;
   private final Entity explosiveOperator;
   private final Entity explosiveEntity;
   public float explosionSizeBlock;
   public MCH_DamageFactor damageFactor = null;
   //public MCH_PowerFactor powerFactor = null;

   //private static int getFPS() {
   //   try {
   //      System.out.println("Got Fps");
   //      Field fpsField = Minecraft.class.getDeclaredField("debugFPS");
   //      fpsField.setAccessible(true);
   //      return fpsField.getInt(Minecraft.getMinecraft());
   //   } catch (Exception e) {
   //      System.out.println("Error getting FPS: " + e.getMessage());
   //      e.printStackTrace();
   //      return -1; // Return -1 if failed
   //   }
   //}

   //doesnt work


   public MCH_Explosion(World par1World, Entity exploder, Entity player, double x, double y, double z, float size) {
      super(par1World, exploder, x, y, z, size);
      this.world = par1World;
      this.isDestroyBlock = false;
      this.explosionSizeBlock = size;
      this.countSetFireEntity = 0;
      this.isPlaySound = true;
      this.isInWater = false;
      this.result = null;
      this.explodedPlayer = player instanceof EntityPlayer?(EntityPlayer)player:null;
      this.explosiveOperator = player;
      this.explosiveEntity = exploder;
   }

   public boolean isRemote() {
      return this.world.isRemote;
   }

   protected boolean shouldTraceBlocks() {
      return true;
   }

   protected boolean canTraceBlock(int x, int y, int z) {
      return true;
   }

   protected boolean canAffectBlock(int x, int y, int z) {
      return true;
   }

   @SuppressWarnings("unchecked")
   protected List<Entity> getExplosionEntities(AxisAlignedBB bounds) {
      return this.world.getEntitiesWithinAABBExcludingEntity(super.exploder, bounds);
   }

   public void doExplosionA() {
      HashSet hashset = new HashSet();
      int i = this.shouldTraceBlocks() ? 0 : 16;

      while(true) {
         this.getClass();
         int j;
         int k;
         double d0;
         double d1;
         double d2;
         if(i >= 16) {
            // Use the configured entity explosion size before the temporary radius doubling below.
            float originalExplosionSize = super.explosionSize;
            boolean shouldApplyKnockback = originalExplosionSize >= MIN_KNOCKBACK_EXPLOSION_SIZE;
            super.affectedBlockPositions.addAll(hashset);
            super.explosionSize *= 2.0F;
            i = MathHelper.floor_double(super.explosionX - (double)super.explosionSize - 1.0D);
            j = MathHelper.floor_double(super.explosionX + (double)super.explosionSize + 1.0D);
            k = MathHelper.floor_double(super.explosionY - (double)super.explosionSize - 1.0D);
            int l1 = MathHelper.floor_double(super.explosionY + (double)super.explosionSize + 1.0D);
            int result2 = MathHelper.floor_double(super.explosionZ - (double)super.explosionSize - 1.0D);
            int j2 = MathHelper.floor_double(super.explosionZ + (double)super.explosionSize + 1.0D);
            List<Entity> entities = this.getExplosionEntities(W_AxisAlignedBB.getAABB((double)i, (double)k, (double)result2, (double)j, (double)l1, (double)j2));
            Vec3 vec3 = W_WorldFunc.getWorldVec3(this.world, super.explosionX, super.explosionY, super.explosionZ);
            super.exploder = this.explodedPlayer;
            DamageSource ds = explosiveOperator == null || explosiveEntity == null || explosiveOperator == explosiveEntity
                  ? DamageSource.setExplosionSource(this)
                  : new net.minecraft.util.EntityDamageSourceIndirect("explosion.player", explosiveEntity, explosiveOperator)
                        .setDifficultyScaled().setExplosion();

            for(int index = 0; index < entities.size(); ++index) {
               Entity entity = (Entity)entities.get(index);
               boolean damageExcluded = this.explosiveEntity instanceof MCH_EntityBaseBullet
                     && ((MCH_EntityBaseBullet)this.explosiveEntity).excludesImpactSplash(entity);
               if(!damageExcluded && entity instanceof mcheli.aircraft.MCH_EntityBaseVehicle) {
                  mcheli.aircraft.MCH_EntityBaseVehicle vehicle = (mcheli.aircraft.MCH_EntityBaseVehicle)entity;
                  if(vehicle.getAcInfo() != null && vehicle.getAcInfo().hasReactiveArmor()) {
                     vehicle.damageExposedReactiveArmor(ds, vec3, super.explosionSize, bankDistance -> {
                        double exposure = 1.0D - bankDistance / super.explosionSize;
                        float regionalDamage = (int)(((exposure * exposure + exposure) / 1.6D)
                              * 4.0D * super.explosionSize + 0.5D);
                        return MCH_Config.applyDamageVsEntity(entity, ds, regionalDamage)
                              * (this.damageFactor == null ? 1.0F : this.damageFactor.getDamageFactor(entity));
                     });
                  }
               }
               MCH_EntityTank tank = entity instanceof MCH_EntityTank ? (MCH_EntityTank)entity : null;
               MCH_BoundingBox track = tank == null ? null : tank.getExplosionTrack(vec3);
               double distance = track == null ? entity.getDistance(super.explosionX, super.explosionY, super.explosionZ)
                     : track.distanceTo(vec3);
               double positionX = distance / (double)super.explosionSize;
               if(positionX <= 1.0D) {
                  d0 = entity.posX - super.explosionX;
                  d1 = entity.posY + (double)entity.getEyeHeight() - super.explosionY;
                  d2 = entity.posZ - super.explosionZ;
                  double positionY = (double)MathHelper.sqrt_double(d0 * d0 + d1 * d1 + d2 * d2);
                  if(positionY != 0.0D) {
                     d0 /= positionY;
                     d1 /= positionY;
                     d2 /= positionY;
                     double result3 = this.getBlockDensity(vec3, track == null ? entity.boundingBox : track.boundingBox);
                     double result4 = (1.0D - positionX) * result3;
                     //WTF
                     //float damage = (float)((int)((calculatedValue * calculatedValue + calculatedValue) / 2.0D * 8.0D * (double)super.explosionSize + 1.0D));
                     //todo HERE
                     //todo get MCH_WeaponInfo.power for this
                     //whatever this looks like complete fucking cancer (double)this.getpower
                     //gonna just use damagefactor oh my FUCKING GOD
                     //float damage = (float)((int)((calculatedValue * calculatedValue + calculatedValue) / 2.0D * 2.0D * (double)this.damageFactor ));
                     //this shit pmo

                     //too weak:
                     //float damage = (float)((int)((calculatedValue * calculatedValue + calculatedValue) / 1.2D * (double)super.explosionSize));

                     //too powerful:
                     //float damage = (float)((int)((calculatedValue * calculatedValue + calculatedValue) / 2.0D * 8.0D * (double)super.explosionSize + 1.0D));

                     //median
                     float damage = (float)((int)(((result4 * result4 + result4) / 1.6D) * 4.0D * (double)super.explosionSize + 0.5D));


                     //this is the most fucking overly complex retarded shit I have ever seen and I'm definitely not helping
                     //whatever I'm just nerfing this retarded logic
                     //damagefactor.entity isn't a thing

                     //// Apply base entity damage factor from the explosion configuration
                     //if (this.damageFactor != null) {
                     //   damage *= this.damageFactor.entity;
                     //}
                     //SOMEONE FUCKING HELP ME

                     //of fucking course this caused a game crash
                     //float damage = (float)((int)((calculatedValue * calculatedValue + calculatedValue) / 2.0D * 2.0D * (double)(this.damageFactor != null ? this.damageFactor : 1.0F) + 1.0D));
                     if(damage > 0.0F && this.result != null && !(entity instanceof EntityItem) && !(entity instanceof EntityExpBottle) && !(entity instanceof EntityXPOrb) && !W_Entity.isEntityFallingBlock(entity)) {
                        if(entity instanceof MCH_EntityBaseBullet && super.exploder instanceof EntityPlayer) {
                           if(!W_Entity.isEqual(((MCH_EntityBaseBullet)entity).shootingEntity, super.exploder)) {
                              this.result.hitEntity = true;
                              MCH_Lib.DbgLog(this.world, "MCH_Explosion.doExplosionA:Damage=%.1f:HitEntityBullet=" + entity.getClass(), new Object[]{Float.valueOf(damage)});
                           }
                        } else {
                           MCH_Lib.DbgLog(this.world, "MCH_Explosion.doExplosionA:Damage=%.1f:HitEntity=" + entity.getClass(), new Object[]{Float.valueOf(damage)});
                           this.result.hitEntity = true;
                        }
                     }

                     MCH_Lib.applyEntityHurtResistantTimeConfig(entity);
                     MCH_Config configuration = MCH_MOD.config;
                     damage = MCH_Config.applyDamageVsEntity(entity, ds, damage);
                     damage *= this.damageFactor != null?this.damageFactor.getDamageFactor(entity):1.0F;
                     double originalMotionX = entity.motionX;
                     double originalMotionY = entity.motionY;
                     double originalMotionZ = entity.motionZ;
                     if (!damageExcluded) {
                        if(track != null) tank.attackEntityFromRegion(ds, damage, track);
                        else W_Entity.attackEntityFrom(entity, ds, damage);
                     }
                     if(shouldApplyKnockback) {
                        double d11 = EnchantmentProtection.func_92092_a(entity, result4);
                        if(!(entity instanceof MCH_EntityBaseBullet)) {
                           entity.motionX += d0 * d11 * 0.4D;
                           entity.motionY += d1 * d11 * 0.1D;
                           entity.motionZ += d2 * d11 * 0.4D;
                        }

                        if(entity instanceof EntityPlayer) {
                           this.field_77288_k.put((EntityPlayer)entity, W_WorldFunc.getWorldVec3(this.world, d0 * result4, d1 * result4, d2 * result4));
                        }
                     } else {
                        // Damage can apply vanilla knockback, so restore the entity's pre-explosion motion.
                        entity.motionX = originalMotionX;
                        entity.motionY = originalMotionY;
                        entity.motionZ = originalMotionZ;
                     }

                     if(damage > 0.0F && this.countSetFireEntity > 0) {
                        double fireFactor = 1.0D - positionY / (double)super.explosionSize;
                        if(fireFactor > 0.0D) {
                           entity.setFire((int)(fireFactor * (double)this.countSetFireEntity));
                        }
                     }
                  }
               }
            }

            super.explosionSize = originalExplosionSize;
            return;
         }

         j = 0;

         while(true) {
            this.getClass();
            if(j >= 16) {
               ++i;
               break;
            }

            k = 0;

            while(true) {
               this.getClass();
               if(k >= 16) {
                  ++j;
                  break;
               }

               label134: {
                  if(i != 0) {
                     this.getClass();
                     if(i != 16 - 1 && j != 0) {
                        this.getClass();
                        if(j != 16 - 1 && k != 0) {
                           this.getClass();
                           if(k != 16 - 1) {
                              break label134;
                           }
                        }
                     }
                  }

                  float result5 = (float)i;
                  this.getClass();
                  double f = (double)(result5 / (16.0F - 1.0F) * 2.0F - 1.0F);
                  result5 = (float)j;
                  this.getClass();
                  double i2 = (double)(result5 / (16.0F - 1.0F) * 2.0F - 1.0F);
                  result5 = (float)k;
                  this.getClass();
                  double list = (double)(result5 / (16.0F - 1.0F) * 2.0F - 1.0F);
                  double k2 = Math.sqrt(f * f + i2 * i2 + list * list);
                  f /= k2;
                  i2 /= k2;
                  list /= k2;
                  float d7 = this.explosionSizeBlock * (0.7F + this.world.rand.nextFloat() * 0.6F);
                  d0 = super.explosionX;
                  d1 = super.explosionY;
                  d2 = super.explosionZ;

                  for(float f2 = 0.3F; d7 > 0.0F; d7 -= 0.22500001F) {
                     int d8 = MathHelper.floor_double(d0);
                     int i1 = MathHelper.floor_double(d1);
                     int d9 = MathHelper.floor_double(d2);
                     if (!this.canTraceBlock(d8, i1, d9)) break;
                     int k1 = W_WorldFunc.getBlockId(this.world, d8, i1, d9);
                     if(k1 > 0) {
                        Block d10 = W_WorldFunc.getBlock(this.world, d8, i1, d9);
                        float f3;
                        if(super.exploder != null) {
                           f3 = W_Entity.getBlockExplosionResistance(super.exploder, this, this.world, d8, i1, d9, d10);
                        } else {
                           f3 = d10.getExplosionResistance(super.exploder, this.world, d8, i1, d9, super.explosionX, super.explosionY, super.explosionZ);
                        }

                        if(this.isInWater) {
                           f3 *= this.world.rand.nextFloat() * 0.2F + 0.2F;
                        }

                        d7 -= (f3 + 0.3F) * 0.3F;
                     }

                     if(d7 > 0.0F && this.canAffectBlock(d8, i1, d9)
                           && (super.exploder == null || W_Entity.shouldExplodeBlock(super.exploder, this, this.world, d8, i1, d9, k1, d7))) {
                        hashset.add(new ChunkPosition(d8, i1, d9));
                     }

                     d0 += f * 0.30000001192092896D;
                     d1 += i2 * 0.30000001192092896D;
                     d2 += list * 0.30000001192092896D;
                  }
               }

               ++k;
            }
         }
      }
   }

   private double getBlockDensity(Vec3 vec3, AxisAlignedBB p_72842_2_) {
      double d0 = 1.0D / ((p_72842_2_.maxX - p_72842_2_.minX) * 2.0D + 1.0D);
      double d1 = 1.0D / ((p_72842_2_.maxY - p_72842_2_.minY) * 2.0D + 1.0D);
      double d2 = 1.0D / ((p_72842_2_.maxZ - p_72842_2_.minZ) * 2.0D + 1.0D);
      if(d0 >= 0.0D && d1 >= 0.0D && d2 >= 0.0D) {
         int i = 0;
         int j = 0;

         for(float f = 0.0F; f <= 1.0F; f = (float)((double)f + d0)) {
            for(float f1 = 0.0F; f1 <= 1.0F; f1 = (float)((double)f1 + d1)) {
               for(float f2 = 0.0F; f2 <= 1.0F; f2 = (float)((double)f2 + d2)) {
                  double d3 = p_72842_2_.minX + (p_72842_2_.maxX - p_72842_2_.minX) * (double)f;
                  double d4 = p_72842_2_.minY + (p_72842_2_.maxY - p_72842_2_.minY) * (double)f1;
                  double d5 = p_72842_2_.minZ + (p_72842_2_.maxZ - p_72842_2_.minZ) * (double)f2;
                  if(this.world.func_147447_a(Vec3.createVectorHelper(d3, d4, d5), vec3, false, true, false) == null) {
                     ++i;
                  }

                  ++j;
               }
            }
         }

         return (double)((float)i / (float)j);
      } else {
         return 0.0D;
      }
   }

   public void doExplosionB(boolean par1) {
      if(this.isPlaySound) {
         W_WorldFunc.DEF_playSoundEffect(this.world, super.explosionX, super.explosionY, super.explosionZ, "random.explode", 4.0F, (1.0F + (this.world.rand.nextFloat() - this.world.rand.nextFloat()) * 0.2F) * 0.7F);
      }

      MCH_Config result;
      Iterator iterator;
      ChunkPosition chunkposition;
      int i;
      int j;
      int k;
      int l;
      Block b;
      if(super.isSmoking) {
         iterator = super.affectedBlockPositions.iterator();

         while(iterator.hasNext()) {
            chunkposition = (ChunkPosition)iterator.next();
            i = chunkposition.chunkPosX;
            j = chunkposition.chunkPosY;
            k = chunkposition.chunkPosZ;
            l = W_WorldFunc.getBlockId(this.world, i, j, k);
            if(l > 0 && this.isDestroyBlock && this.explosionSizeBlock > 0.0F) {
               result = MCH_MOD.config;
               if(MCH_Config.Explosion_DestroyBlock.prmBool) {
                  b = W_Block.getBlockById(l);
                  this.destroyExplosionBlock(b, i, j, k);
               }
            }
         }
      }

      if(super.isFlaming) {
         result = MCH_MOD.config;
         if(MCH_Config.Explosion_FlamingBlock.prmBool) {
            iterator = super.affectedBlockPositions.iterator();

            while(iterator.hasNext()) {
               chunkposition = (ChunkPosition)iterator.next();
               i = chunkposition.chunkPosX;
               j = chunkposition.chunkPosY;
               k = chunkposition.chunkPosZ;
               l = W_WorldFunc.getBlockId(this.world, i, j, k);
               b = W_WorldFunc.getBlock(this.world, i, j - 1, k);
               if(l == 0 && b != null && b.isOpaqueCube() && explosionRNG.nextInt(3) == 0) {
                  W_WorldFunc.setBlock(this.world, i, j, k, Blocks.fire);
               }
            }
         }
      }

   }

   protected void destroyExplosionBlock(Block block, int x, int y, int z) {
      if (block.canDropFromExplosion(this)) {
         block.dropBlockAsItemWithChance(this.world, x, y, z, this.world.getBlockMetadata(x, y, z), 1.0F / this.explosionSizeBlock, 0);
      }
      block.onBlockExploded(this.world, x, y, z, this);
   }

   public MCH_Explosion.ExplosionResult newExplosionResult() {
      return new MCH_Explosion.ExplosionResult();
   }

   public static MCH_Explosion.ExplosionResult newExplosion(World w, Entity entityExploded, Entity player, double x, double y, double z, float size, float sizeBlock, boolean playSound, boolean isSmoking, boolean isFlaming, boolean isDestroyBlock, int countSetFireEntity) {
      return newExplosion(w, entityExploded, player, x, y, z, size, sizeBlock, playSound, isSmoking, isFlaming, isDestroyBlock, countSetFireEntity, (MCH_DamageFactor)null);
   }

   private static Method hfrExplosionSoundMethod = null;
   private static boolean hfrExplosionSoundLookupFailed = false;

   private static void handleHFRExplosionSound(World world, double x, double y, double z, float size) {

      if(world == null || world.isRemote) {
         return;
      }

      if(!Loader.isModLoaded("hfr")) {
         return;
      }

      if(hfrExplosionSoundLookupFailed) {
         return;
      }

      try {
         if(hfrExplosionSoundMethod == null) {
            Class<?> clazz = Class.forName("com.hfr.handler.ExplosionSound");

            hfrExplosionSoundMethod = clazz.getMethod(
                    "handleMCHeliExplosion",
                    World.class,
                    double.class,
                    double.class,
                    double.class,
                    float.class
            );
         }

         hfrExplosionSoundMethod.invoke(null, world, x, y, z, size);

      } catch(Throwable t) {
         hfrExplosionSoundLookupFailed = true;

         // Optional log. Use whatever logger MCHeli already uses.
         MCH_Lib.Log("Failed to call HFR explosion sound hook: " + t);
      }
   }

   public static MCH_Explosion.ExplosionResult newExplosion(World w, Entity entityExploded, Entity player, double x, double y, double z, float size, float sizeBlock, boolean playSound, boolean isSmoking, boolean isFlaming, boolean isDestroyBlock, int countSetFireEntity, MCH_DamageFactor df) {
      if(w.isRemote) {
         return null;
      } else {
         MCH_Explosion exp = new MCH_Explosion(w, entityExploded, player, x, y, z, size);
         exp.isSmoking = isSmoking;
         exp.isFlaming = isFlaming;
         exp.isDestroyBlock = w.getGameRules().getGameRuleBooleanValue("mobGriefing") &&  isDestroyBlock;
         exp.explosionSizeBlock = sizeBlock;
         exp.countSetFireEntity = countSetFireEntity;
         exp.isPlaySound = playSound;
         exp.isInWater = false;
         exp.result = exp.newExplosionResult();
         exp.damageFactor = df;
         exp.doExplosionA();
         exp.doExplosionB(true);
         //TODO do ExplosionSound.handleMCHeliExplosion(w, exp); for xenofactions compat but only if modid hfr is loaded
         handleHFRExplosionSound(w, x, y, z, size);

         MCH_PacketEffectExplosion.ExplosionParam param = MCH_PacketEffectExplosion.create();
         param.exploderID = W_Entity.getEntityId(entityExploded);
         param.posX = x;
         param.posY = y;
         param.posZ = z;
         param.size = size;
         param.inWater = false;
         param.isSmoking = exp.isSmoking;
         MCH_PacketEffectExplosion.send(param);
         return exp.result;
      }
   }

   public static MCH_Explosion.ExplosionResult newExplosionInWater(World w, Entity entityExploded, Entity player, double x, double y, double z, float size, float sizeBlock, boolean playSound, boolean isSmoking, boolean isFlaming, boolean isDestroyBlock, int countSetFireEntity, MCH_DamageFactor df) {
      if(w.isRemote) {
         return null;
      } else {
         MCH_Explosion exp = new MCH_Explosion(w, entityExploded, player, x, y, z, size);
         exp.isSmoking = isSmoking;
         exp.isFlaming = isFlaming;
         exp.isDestroyBlock = w.getGameRules().getGameRuleBooleanValue("mobGriefing") && isDestroyBlock;
         exp.explosionSizeBlock = sizeBlock;
         exp.countSetFireEntity = countSetFireEntity;
         exp.isPlaySound = playSound;
         exp.isInWater = true;
         exp.result = exp.newExplosionResult();
         exp.damageFactor = df;
         exp.doExplosionA();
         exp.doExplosionB(true);
         MCH_PacketEffectExplosion.ExplosionParam param = MCH_PacketEffectExplosion.create();
         param.exploderID = W_Entity.getEntityId(entityExploded);
         param.posX = x;
         param.posY = y;
         param.posZ = z;
         param.size = size;
         param.inWater = true;
         param.isSmoking = exp.isSmoking;
         MCH_PacketEffectExplosion.send(param);
         return exp.result;
      }
   }



   public static void playExplosionSound(World w, double x, double y, double z) {
      Random rand = new Random();
      W_WorldFunc.DEF_playSoundEffect(w, x, y, z, "random.explode", 4.0F, (1.0F + (rand.nextFloat() - rand.nextFloat()) * 0.2F) * 0.7F);
   }

   public static void effectExplosion(World world, Entity exploder, double explosionX, double explosionY, double explosionZ, float explosionSize, boolean isSmoking) {
      ArrayList affectedBlockPositions = new ArrayList();
      boolean field_77289_h = true;
      HashSet hashset = new HashSet();

      int i;
      int j;
      int k;
      double d0;
      double d1;
      double d2;
      for(i = 0; i < 16; ++i) {
         for(j = 0; j < 16; ++j) {
            for(k = 0; k < 16; ++k) {
               if(i == 0 || i == 15 || j == 0 || j == 15 || k == 0 || k == 15) {
                  double iterator = (double)((float)i / 15.0F * 2.0F - 1.0F);
                  double l = (double)((float)j / 15.0F * 2.0F - 1.0F);
                  double flareCnt = (double)((float)k / 15.0F * 2.0F - 1.0F);
                  double d6 = Math.sqrt(iterator * iterator + l * l + flareCnt * flareCnt);
                  iterator /= d6;
                  l /= d6;
                  flareCnt /= d6;
                  float f1 = explosionSize * (0.7F + world.rand.nextFloat() * 0.6F);
                  d0 = explosionX;
                  d1 = explosionY;
                  d2 = explosionZ;

                  for(float mz = 0.3F; f1 > 0.0F; f1 -= mz * 0.75F) {
                     int l1 = MathHelper.floor_double(d0);
                     int d61 = MathHelper.floor_double(d1);
                     int j1 = MathHelper.floor_double(d2);
                     int d7 = W_WorldFunc.getBlockId(world, l1, d61, j1);
                     if(d7 > 0) {
                        Block block = W_Block.getBlockById(d7);
                        float px = block.getExplosionResistance(exploder, world, l1, d61, j1, explosionX, explosionY, explosionZ);
                        f1 -= (px + 0.3F) * mz;
                     }

                     if(f1 > 0.0F) {
                        hashset.add(new ChunkPosition(l1, d61, j1));
                     }

                     d0 += iterator * (double)mz;
                     d1 += l * (double)mz;
                     d2 += flareCnt * (double)mz;
                  }
               }
            }
         }
      }

      affectedBlockPositions.addAll(hashset);

      //todo limit the amount of particles allowed to be made if under 60fps do not spawn anymore particles.
      //this did not work
      //if (getFPS() > 60) {
      //   System.out.println("FPS: " + getFPS() + " - Spawning particles");
      //   if (explosionSize >= 2.0F && isSmoking) {
      //      MCH_ParticlesUtil.DEF_spawnParticle("hugeexplosion", explosionX, explosionY, explosionZ, 1.0D, 0.0D, 0.0D, 10.0F);
      //   } else {
      //      MCH_ParticlesUtil.DEF_spawnParticle("largeexplode", explosionX, explosionY, explosionZ, 1.0D, 0.0D, 0.0D, 10.0F);
      //   }
      //}

      if(isSmoking) {
         Iterator iterator2 = affectedBlockPositions.iterator();
         int cnt = 0;
         int result = (int)explosionSize;

         while(iterator2.hasNext()) {
            ChunkPosition chunkposition = (ChunkPosition)iterator2.next();
            i = chunkposition.chunkPosX;
            j = chunkposition.chunkPosY;
            k = chunkposition.chunkPosZ;
            W_WorldFunc.getBlockId(world, i, j, k);
            ++cnt;
            d0 = (double)((float)i + world.rand.nextFloat());
            d1 = (double)((float)j + world.rand.nextFloat());
            d2 = (double)((float)k + world.rand.nextFloat());
            double mx = d0 - explosionX;
            double my = d1 - explosionY;
            double distance = d2 - explosionZ;
            double distance2 = (double)MathHelper.sqrt_double(mx * mx + my * my + distance * distance);
            mx /= distance2;
            my /= distance2;
            distance /= distance2;
            double distance3 = 0.5D / (distance2 / (double)explosionSize + 0.1D);
            distance3 *= (double)(world.rand.nextFloat() * world.rand.nextFloat() + 0.3F);
            mx *= distance3 * 0.5D;
            my *= distance3 * 0.5D;
            distance *= distance3 * 0.5D;
            double result2 = (d0 + explosionX * 1.0D) / 2.0D;
            double py = (d1 + explosionY * 1.0D) / 2.0D;
            double pz = (d2 + explosionZ * 1.0D) / 2.0D;
            double r = 3.141592653589793D * (double)world.rand.nextInt(360) / 180.0D;
            if(explosionSize >= 4.0F && result > 0) {
               double es = Math.min((double)(explosionSize / 12.0F), 0.6D) * (double)(0.5F + world.rand.nextFloat() * 0.5F);
               world.spawnEntityInWorld(new MCH_EntityFlare(world, result2, py + 2.0D, pz, Math.sin(r) * es, (1.0D + my / 5.0D) * es, Math.cos(r) * es, 2.0F, 0));
               --result;
            }

            if(cnt % 4 == 0) {
               float result3 = Math.min(explosionSize / 3.0F, 2.0F) * (0.5F + world.rand.nextFloat() * 0.5F);
               MCH_ParticlesUtil.spawnParticleTileDust(world, (int)(result2 + 0.5D), (int)(py - 0.5D), (int)(pz + 0.5D), result2, py + 1.0D, pz, Math.sin(r) * (double)result3, 0.5D + my / 5.0D * (double)result3, Math.cos(r) * (double)result3, Math.min(explosionSize / 2.0F, 3.0F) * (0.5F + world.rand.nextFloat() * 0.5F));
            }

            int result4 = (int)(explosionSize >= 4.0F?explosionSize:4.0F);
            if(explosionSize <= 1.0F || cnt % result4 == 0) {
               if(world.rand.nextBoolean()) {
                  my *= 3.0D;
                  mx *= 0.1D;
                  distance *= 0.1D;
               } else {
                  my *= 0.2D;
                  mx *= 3.0D;
                  distance *= 3.0D;
               }

               MCH_ParticleParam prm = new MCH_ParticleParam(world, "explode", result2, py, pz, mx, my, distance, explosionSize < 8.0F?(explosionSize < 2.0F?2.0F:explosionSize * 2.0F):16.0F);
               prm.r = prm.g = prm.b = 0.3F + world.rand.nextFloat() * 0.4F;
               prm.r += 0.1F;
               prm.g += 0.05F;
               prm.b += 0.0F;
               prm.age = 10 + world.rand.nextInt(30);
               prm.age = (int)((float)prm.age * (explosionSize < 6.0F?explosionSize:6.0F));
               prm.age = prm.age * 2 / 3;
               prm.diffusible = true;
               MCH_ParticlesUtil.spawnParticle(prm);
            }
         }
      }

   }

   public static void DEF_effectExplosion(World world, Entity exploder, double explosionX, double explosionY, double explosionZ, float explosionSize, boolean isSmoking) {
      ArrayList affectedBlockPositions = new ArrayList();
      boolean field_77289_h = true;
      HashSet hashset = new HashSet();

      int i;
      int j;
      int k;
      double d0;
      double d1;
      double d2;
      for(i = 0; i < 16; ++i) {
         for(j = 0; j < 16; ++j) {
            for(k = 0; k < 16; ++k) {
               if(i == 0 || i == 15 || j == 0 || j == 15 || k == 0 || k == 15) {
                  double iterator = (double)((float)i / 15.0F * 2.0F - 1.0F);
                  double l = (double)((float)j / 15.0F * 2.0F - 1.0F);
                  double d5 = (double)((float)k / 15.0F * 2.0F - 1.0F);
                  double d6 = Math.sqrt(iterator * iterator + l * l + d5 * d5);
                  iterator /= d6;
                  l /= d6;
                  d5 /= d6;
                  float f1 = explosionSize * (0.7F + world.rand.nextFloat() * 0.6F);
                  d0 = explosionX;
                  d1 = explosionY;
                  d2 = explosionZ;

                  for(float d61 = 0.3F; f1 > 0.0F; f1 -= d61 * 0.75F) {
                     int l1 = MathHelper.floor_double(d0);
                     int d7 = MathHelper.floor_double(d1);
                     int j1 = MathHelper.floor_double(d2);
                     int k1 = W_WorldFunc.getBlockId(world, l1, d7, j1);
                     if(k1 > 0) {
                        Block block = W_Block.getBlockById(k1);
                        float f3 = block.getExplosionResistance(exploder, world, l1, d7, j1, explosionX, explosionY, explosionZ);
                        f1 -= (f3 + 0.3F) * d61;
                     }

                     if(f1 > 0.0F) {
                        hashset.add(new ChunkPosition(l1, d7, j1));
                     }

                     d0 += iterator * (double)d61;
                     d1 += l * (double)d61;
                     d2 += d5 * (double)d61;
                  }
               }
            }
         }
      }

      affectedBlockPositions.addAll(hashset);
      if(explosionSize >= 2.0F && isSmoking) {
         MCH_ParticlesUtil.DEF_spawnParticle("hugeexplosion", explosionX, explosionY, explosionZ, 1.0D, 0.0D, 0.0D, 10.0F);
      } else {
         MCH_ParticlesUtil.DEF_spawnParticle("largeexplode", explosionX, explosionY, explosionZ, 1.0D, 0.0D, 0.0D, 10.0F);
      }

      if(isSmoking) {
         Iterator iterator2 = affectedBlockPositions.iterator();

         while(iterator2.hasNext()) {
            ChunkPosition chunkposition = (ChunkPosition)iterator2.next();
            i = chunkposition.chunkPosX;
            j = chunkposition.chunkPosY;
            k = chunkposition.chunkPosZ;
            W_WorldFunc.getBlockId(world, i, j, k);
            d0 = (double)((float)i + world.rand.nextFloat());
            d1 = (double)((float)j + world.rand.nextFloat());
            d2 = (double)((float)k + world.rand.nextFloat());
            double d3 = d0 - explosionX;
            double d4 = d1 - explosionY;
            double d51 = d2 - explosionZ;
            double distance = (double)MathHelper.sqrt_double(d3 * d3 + d4 * d4 + d51 * d51);
            d3 /= distance;
            d4 /= distance;
            d51 /= distance;
            double distance2 = 0.5D / (distance / (double)explosionSize + 0.1D);
            distance2 *= (double)(world.rand.nextFloat() * world.rand.nextFloat() + 0.3F);
            d3 *= distance2;
            d4 *= distance2;
            d51 *= distance2;
            MCH_ParticlesUtil.DEF_spawnParticle("explode", (d0 + explosionX * 1.0D) / 2.0D, (d1 + explosionY * 1.0D) / 2.0D, (d2 + explosionZ * 1.0D) / 2.0D, d3, d4, d51, 10.0F);
            MCH_ParticlesUtil.DEF_spawnParticle("smoke", d0, d1, d2, d3, d4, d51, 10.0F);
         }
      }

   }

   public static void effectExplosionInWater(World world, Entity exploder, double explosionX, double explosionY, double explosionZ, float explosionSize, boolean isSmoking) {
      if(explosionSize > 0.0F) {
         int range = (int)((double)explosionSize + 0.5D) / 1;
         int ex = (int)(explosionX + 0.5D);
         int ey = (int)(explosionY + 0.5D);
         int ez = (int)(explosionZ + 0.5D);

         for(int y = -range; y <= range; ++y) {
            if(ey + y >= 1) {
               for(int x = -range; x <= range; ++x) {
                  for(int z = -range; z <= range; ++z) {
                     int d = x * x + y * y + z * z;
                     if(d < range * range && W_Block.isEqualTo(W_WorldFunc.getBlock(world, ex + x, ey + y, ez + z), W_Block.getWater())) {
                        int n = explosionRNG.nextInt(2);

                        for(int i = 0; i < n; ++i) {
                           MCH_ParticleParam prm = new MCH_ParticleParam(world, "splash", (double)(ex + x), (double)(ey + y), (double)(ez + z), (double)x / (double)range * ((double)explosionRNG.nextFloat() - 0.2D), 1.0D - Math.sqrt((double)(x * x + z * z)) / (double)range + (double)explosionRNG.nextFloat() * 0.4D * (double)range * 0.4D, (double)z / (double)range * ((double)explosionRNG.nextFloat() - 0.2D), (float)(explosionRNG.nextInt(range) * 3 + range));
                           MCH_ParticlesUtil.spawnParticle(prm);
                        }
                     }
                  }
               }
            }
         }

      }
   }


   public class ExplosionResult {

      public boolean hitEntity = false;


   }
}
