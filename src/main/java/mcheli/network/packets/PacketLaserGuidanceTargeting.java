package mcheli.network.packets;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.network.PacketBase;
import mcheli.weapon.MCH_WeaponTvMissile;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;

public class PacketLaserGuidanceTargeting extends PacketBase {

    boolean targeting;

    public PacketLaserGuidanceTargeting(boolean targeting) {
        this.targeting = targeting;
    }

    public PacketLaserGuidanceTargeting() {
    }

    @Override
    public void encodeInto(ChannelHandlerContext ctx, ByteBuf data) {
        data.writeBoolean(targeting);
    }

    @Override
    public void decodeInto(ChannelHandlerContext ctx, ByteBuf data) {
        targeting = data.readBoolean();
    }

    @Override
    public void handleServerSide(final EntityPlayerMP playerEntity) {
        mcheli.MCH_ServerTickHandler.scheduleServerTask(new Runnable() {
            public void run() {
                mcheli.weapon.MCH_WeaponBase weapon = mcheli.weapon.MCH_TargetingServer.weapon(playerEntity);
                if(!(weapon instanceof MCH_WeaponTvMissile)) return;
                MCH_WeaponTvMissile tv = (MCH_WeaponTvMissile)weapon;
                if(tv.guidanceSystem != null) {
                    tv.guidanceSystem.user = playerEntity;
                    tv.guidanceSystem.targeting = targeting;
                    tv.guidanceSystem.lastDesignationTick = playerEntity.worldObj.getTotalWorldTime();
                }
            }
        });
    }

    @Override
    public void handleClientSide(EntityPlayer clientPlayer) {

    }
}
