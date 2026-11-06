package mcheli.lod;

import java.util.*;
import mcheli.MCH_Config;
import mcheli.MCH_MOD;
import mcheli.MCH_Lib;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.ForgeChunkManager;

/** Server-thread retention for discovered, observed vehicles. Never discovers or generates terrain. */
public final class MCH_VehicleLODChunks {
    private static final Map<WorldServer, Retention> WORLDS = new IdentityHashMap<WorldServer, Retention>();
    private static long nextWarning;
    private MCH_VehicleLODChunks() {}

    public static void clear() {
        for(Retention retention : WORLDS.values()) ForgeChunkManager.releaseTicket(retention.ticket);
        WORLDS.clear();
    }
    public static void unload(WorldServer world) {
        // Forge's HIGHEST-priority unload handler has already removed its world
        // registry. Only forget our references here; releaseTicket is no longer valid.
        WORLDS.remove(world);
    }

    public static void retainWorlds(Collection<WorldServer> worlds) {
        Iterator<Map.Entry<WorldServer, Retention>> iterator = WORLDS.entrySet().iterator();
        while(iterator.hasNext()) {
            Map.Entry<WorldServer, Retention> entry=iterator.next();
            if(!worlds.contains(entry.getKey())) { ForgeChunkManager.releaseTicket(entry.getValue().ticket); iterator.remove(); }
        }
    }

    public static void update(WorldServer world, Collection<MCH_EntityBaseVehicle> vehicles) {
        int budget=MCH_Config.VehicleLODChunkBudget == null ? 64 : Math.max(0,Math.min(128,MCH_Config.VehicleLODChunkBudget.prmInt));
        for(Map.Entry<WorldServer,Retention> entry : WORLDS.entrySet()) if(entry.getKey()!=world) budget-=entry.getValue().chunks.size();
        Retention retention=WORLDS.get(world);
        if(vehicles.isEmpty() || budget<=0) {
            if(retention!=null) { ForgeChunkManager.releaseTicket(retention.ticket); WORLDS.remove(world); }
            return;
        }
        if(retention==null) {
            ForgeChunkManager.Ticket ticket=ForgeChunkManager.requestTicket(MCH_MOD.instance,world,ForgeChunkManager.Type.NORMAL);
            if(ticket==null) { warn("ticket_unavailable"); return; }
            ticket.getModData().setBoolean("VehicleLODObservation",true);
            retention=new Retention(ticket); WORLDS.put(world,retention);
        }
        budget=Math.min(budget,retention.ticket.getChunkListDepth());
        Set<ChunkCoordIntPair> next=new LinkedHashSet<ChunkCoordIntPair>();
        for(MCH_EntityBaseVehicle vehicle : vehicles) {
            int x=(int)Math.floor(vehicle.posX/16), z=(int)Math.floor(vehicle.posZ/16);
            ChunkCoordIntPair chunk=new ChunkCoordIntPair(x,z);
            if(next.size()>=budget && !next.contains(chunk)) { warn("chunk_budget"); continue; }
            if(!vehicle.isDead && world.getChunkProvider().chunkExists(x,z)) next.add(chunk);
        }
        for(ChunkCoordIntPair chunk : retention.chunks) if(!next.contains(chunk)) ForgeChunkManager.unforceChunk(retention.ticket,chunk);
        for(ChunkCoordIntPair chunk : next) if(!retention.chunks.contains(chunk)) ForgeChunkManager.forceChunk(retention.ticket,chunk);
        retention.chunks=next;
        if(next.isEmpty()) { ForgeChunkManager.releaseTicket(retention.ticket); WORLDS.remove(world); }
    }

    private static void warn(String reason) {
        long now=System.currentTimeMillis();
        if(MCH_Config.DebugVehicleLODVisibility!=null && MCH_Config.DebugVehicleLODVisibility.prmBool && now>=nextWarning) {
            nextWarning=now+1000; MCH_Lib.Log("VehicleLODRetention result=%s",reason);
        }
    }
    private static final class Retention {
        final ForgeChunkManager.Ticket ticket;
        Set<ChunkCoordIntPair> chunks=new LinkedHashSet<ChunkCoordIntPair>();
        Retention(ForgeChunkManager.Ticket ticket) { this.ticket=ticket; }
    }
}
