package mcheli.particles;

import mcheli.MCH_Lib;
import mcheli.particles.MCH_EntityParticleBase;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.scoreboard.Team;
import net.minecraft.world.World;

public class MCH_EntityParticleMarkPoint extends MCH_EntityParticleBase {

   //TODO: rework, it's dog water, I actually hate this thing,
   // it has caused immense suffering given the client server skill gap it had,
   // still no idea why I couldn't cast the ASMissile to it's position.
   // Probably due to particle base.

   final Team taem;
   /** Visual designation from client DH data, not a server-verified block. */
   public boolean estimatedTerrain;


   public MCH_EntityParticleMarkPoint(World par1World, double x, double y, double z, Team team) {
      super(par1World, x, y, z, 0.0D, 0.0D, 0.0D);
      this.setParticleMaxAge(30);
      this.taem = team;
   }

   public void onUpdate() {
      super.prevPosX = super.posX;
      super.prevPosY = super.posY;
      super.prevPosZ = super.posZ;
      EntityClientPlayerMP player = Minecraft.getMinecraft().thePlayer;
      if(player == null) {
         this.setDead();
      } else if(player.getTeam() == null && this.taem != null) {
         this.setDead();
      } else if(player.getTeam() != null && !player.isOnTeam(this.taem)) {
         this.setDead();
      }

   }

   public void setDead() {
      super.setDead();
      MCH_Lib.DbgLog(true, "MCH_EntityParticleMarkPoint.setDead : " + this, new Object[0]);
   }

   public int getFXLayer() {
      return 3;
   }

   public void renderParticle(Tessellator tessellator, float partial, float x, float y, float z, float rx, float rz) {
      // The existing point HUD is submitted at RenderWorldLast, independently of
      // particle frustum culling. This particle retains its world/team lifecycle.
   }
}
