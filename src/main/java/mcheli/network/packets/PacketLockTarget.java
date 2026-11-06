package mcheli.network.packets;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import mcheli.network.PacketBase;
import mcheli.weapon.MCH_EntityBaseBullet;
import mcheli.wrapper.W_Entity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;

public class PacketLockTarget extends PacketBase {
    public int targetID;
    public int entityID;

    public PacketLockTarget(int targetID, int entityID) {
        this.targetID = targetID;
        this.entityID = entityID;
    }

    public PacketLockTarget() {
    }

    @Override
    public void encodeInto(ChannelHandlerContext ctx, ByteBuf data) {
        data.writeInt(targetID);
        data.writeInt(entityID);
    }

    @Override
    public void decodeInto(ChannelHandlerContext ctx, ByteBuf data) {
        targetID = data.readInt();
        entityID = data.readInt();
    }

    @Override
    public void handleServerSide(final EntityPlayerMP playerEntity) {
        mcheli.MCH_ServerTickHandler.scheduleServerTask(new Runnable() {
            public void run() {
                Entity entity = playerEntity.worldObj.getEntityByID(entityID);
                if(!(entity instanceof MCH_EntityBaseBullet)) return;
                MCH_EntityBaseBullet bullet = (MCH_EntityBaseBullet)entity;
                if(bullet.isDead || bullet.shootingEntity != playerEntity || bullet.getInfo() == null
                        || !bullet.getInfo().passiveRadar
                        || mcheli.aircraft.MCH_EntityBaseVehicle.getAircraft_RiddenOrControl(playerEntity) != null) return;
                mcheli.weapon.MCH_WeaponBase weapon = mcheli.weapon.MCH_TargetingServer.weapon(playerEntity);
                if(!(weapon instanceof mcheli.weapon.MCH_WeaponEntitySeeker) || weapon.getInfo() != bullet.getInfo()) return;
                Entity target = playerEntity.worldObj.getEntityByID(targetID);
                mcheli.weapon.MCH_WeaponGuidanceSystem seeker = ((mcheli.weapon.MCH_WeaponEntitySeeker)weapon).guidanceSystem;
                if(seeker.usesServerLock(playerEntity)) return;
                if(target == null && targetID == 0) bullet.refreshIllumination(null);
                else if(seeker.canAcquire(playerEntity, target)) bullet.refreshIllumination(target);
            }
        });
    }

    @Override
    public void handleClientSide(EntityPlayer clientPlayer) {
    }
}
