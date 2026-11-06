package mcheli.compat;

import java.lang.reflect.Method;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import mcheli.MCH_MOD;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

/** Optional DH API 3+ read-only terrain query. No DH linkage on servers or without the mod. */
@SideOnly(Side.CLIENT)
public final class MCH_DistantTerrainRange {
    private static final AtomicBoolean BUSY = new AtomicBoolean();
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "MCHeli terrain ranging"); thread.setDaemon(true); return thread;
    });
    private static boolean absent;
    private static volatile boolean warned;
    private static Runnable pendingMark;
    private static void unavailable(Throwable exception) {
        if(!warned) { warned=true; mcheli.MCH_Lib.Log("DH terrain ranging unavailable: %s", exception.toString()); }
    }
    private MCH_DistantTerrainRange() {}

    public static void estimate(World world, Vec3 origin, Vec3 direction, int range, Consumer<Vec3> callback) {
        estimate(world,origin,direction,range,callback,false);
    }

    public static void estimate(World world, Vec3 origin, Vec3 direction, int range, Consumer<Vec3> callback, boolean marking) {
        Vec3 rendered=mcheli.lod.MCH_VehicleLODDhCompat.terrainPoint(world,origin,direction,range);
        if(rendered!=null) { callback.accept(rendered); return; }
        if(absent) { callback.accept(null); return; }
        if(!BUSY.compareAndSet(false,true)) {
            // At most one explicit mark waits behind periodic ranging. The caller
            // rechecks world, connection, pose and weapon before consuming it.
            if(marking) pendingMark=() -> estimate(world,origin,direction,range,callback,true);
            else callback.accept(null);
            return;
        }
        try {
            Class<?> delayed = Class.forName("com.seibel.distanthorizons.api.DhApi$Delayed");
            final Object repository = delayed.getField("terrainRepo").get(null);
            Object proxy = delayed.getField("worldProxy").get(null);
            Object selected = null;
            if(repository != null && proxy != null) {
                Iterable<?> levels = (Iterable<?>)proxy.getClass().getMethod("getAllLoadedLevelWrappers").invoke(proxy);
                for(Object level : levels) if(level.getClass().getMethod("getWrappedMcObject").invoke(level) == world) { selected = level; break; }
            }
            if(selected == null) { BUSY.set(false); callback.accept(null); return; }
            final Object level = selected;
            Method found = null;
            for(Method method : repository.getClass().getMethods())
                if(method.getName().equals("raycast") && method.getParameterTypes().length == 9) { found = method; break; }
            if(found == null) { BUSY.set(false); callback.accept(null); return; }
            final Method raycast = found;
            // The worker reads DH's terrain repository, never Minecraft blocks, entities or world state.
            WORKER.execute(() -> {
                Vec3 position = null;
                Object cache = null;
                try {
                    cache = repository.getClass().getMethod("createSoftCache").invoke(repository);
                    Object result = raycast.invoke(repository, level, origin.xCoord, origin.yCoord, origin.zCoord,
                            (float)direction.xCoord, (float)direction.yCoord, (float)direction.zCoord,
                            (int)Math.ceil(range * 1.733D), cache);
                    if(result.getClass().getField("success").getBoolean(result)) {
                        Object payload = result.getClass().getField("payload").get(result);
                        if(payload != null) {
                            Object pos = payload.getClass().getField("pos").get(payload);
                            Object data = payload.getClass().getField("dataPoint").get(payload);
                            int x = pos.getClass().getField("x").getInt(pos), z = pos.getClass().getField("z").getInt(pos);
                            int bottom = data.getClass().getField("bottomYBlockPos").getInt(data), top = data.getClass().getField("topYBlockPos").getInt(data);
                            Vec3 end = origin.addVector(direction.xCoord * range, direction.yCoord * range, direction.zCoord * range);
                            // DH reports the column's bottom, not the point where the beam intersects its surface.
                            MovingObjectPosition hit = AxisAlignedBB.getBoundingBox(x, bottom, z, x + 1, top, z + 1).calculateIntercept(origin, end);
                            if(hit != null) position = hit.hitVec;
                        }
                    }
                } catch(ReflectiveOperationException | RuntimeException | LinkageError exception) {
                    unavailable(exception);
                    // World unload or unsupported API versions produce an unavailable reading.
                } finally {
                    if(cache != null) {
                        try { cache.getClass().getMethod("close").invoke(cache); } catch(ReflectiveOperationException ignored) {}
                    }
                    final Vec3 answer = position;
                    MCH_MOD.proxy.scheduleClientTask(() -> {
                        BUSY.set(false);
                        callback.accept(answer);
                        Runnable pending=pendingMark; pendingMark=null;
                        if(pending!=null) pending.run();
                    });
                }
            });
        } catch(ClassNotFoundException exception) {
            absent = true; BUSY.set(false); callback.accept(null);
        } catch(ReflectiveOperationException | RuntimeException | LinkageError exception) {
            unavailable(exception);
            BUSY.set(false); callback.accept(null);
        }
    }
}
