package mcheli.tank;

import mcheli.network.packets.PacketConstructionControl;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;

/** Per-vehicle equipment pose. Only the server advances joints or applies tools. */
public final class MCH_ConstructionEquipment {
    // The vanilla Entity reserves 0 and 1. The MCH base vehicle and tank use 17–31.
    static final int POSE_WATCHER_ID = 16;
    public static final int NO_ACTION = 0, WORK = 1, DISCHARGE = 2;
    private static final String NBT_KEY = "MCH_ConstructionPose";
    private static final int INPUT_TIMEOUT = 6;
    final MCH_ConstructionDefinition definition;
    private final float[] angles, previous;
    private EntityPlayerMP operator;
    private int selectedJoint, direction, action;
    private long inputExpires;
    private long nextUnloadTick;
    private MCH_ConstructionWork.Edge previousEdge;

    MCH_ConstructionEquipment(MCH_ConstructionDefinition definition, MCH_ConstructionEquipment old) {
        this.definition = definition;
        this.angles = new float[definition.joints.size()];
        this.previous = new float[angles.length];
        if (old != null) {
            NBTTagCompound saved = new NBTTagCompound();
            old.write(saved);
            read(saved);
        }
    }

    public void acceptInput(MCH_EntityTank tank, EntityPlayerMP player, int joint, int direction, int action) {
        if (!canOperate(tank, player) || joint < 0 || joint >= angles.length
                || direction < -1 || direction > 1 || action < NO_ACTION || action > DISCHARGE
                || action == DISCHARGE && definition.tool.operation != MCH_ConstructionDefinition.Operation.COLLECT) return;
        if (operator != player) previousEdge = null;
        this.operator = player;
        this.selectedJoint = joint;
        this.direction = direction;
        this.action = action;
        this.inputExpires = tank.worldObj.getTotalWorldTime() + INPUT_TIMEOUT;
    }

    private static boolean canOperate(MCH_EntityTank tank, EntityPlayerMP player) {
        return player != null && !player.isDead && !player.isPlayerSleeping()
                && tank.worldObj == player.worldObj && !tank.worldObj.isRemote && !tank.isDead && !tank.isDestroyed()
                && player.ridingEntity == tank && tank.getRiddenByEntity() == player && tank.isPilot(player)
                && player.openContainer == player.inventoryContainer && tank.ridingEntity == null;
    }

    void tickServer(MCH_EntityTank tank) {
        PacketConstructionControl.poll(tank, this);
        long tick = tank.worldObj.getTotalWorldTime();
        if (tick >= inputExpires || !canOperate(tank, operator)) {
            operator = null;
            direction = 0;
            action = NO_ACTION;
        }
        MCH_ConstructionDefinition.Tool tool = definition.tool;
        boolean sweep = action == WORK && tool.operation != MCH_ConstructionDefinition.Operation.DUMP;
        MCH_ConstructionWork.Edge before = sweep ? previousEdge : null;
        if (sweep && before == null && direction != 0 && tool.isWorkingAngle(angle(tool.joint))) {
            before = MCH_ConstructionWork.edge(tank, this);
        }
        if (direction != 0) {
            MCH_ConstructionDefinition.Joint joint = definition.joints.get(selectedJoint);
            angles[selectedJoint] = joint.limit(angles[selectedJoint] + joint.rate * direction);
        }
        publishPose(tank);
        previousEdge = sweep && tool.isWorkingAngle(angle(tool.joint)) ? MCH_ConstructionWork.edge(tank, this) : null;
        if (action != NO_ACTION) MCH_ConstructionWork.apply(tank, this, operator, action, before, previousEdge);
        if (tool.operation == MCH_ConstructionDefinition.Operation.PAVE && tank.getRiddenByEntity() instanceof EntityPlayerMP) {
            MCH_ConstructionWork.publishPavingSupply(tank);
        }
    }

    boolean canUnload(long tick) {
        return tick >= nextUnloadTick;
    }

    void delayUnload(long tick) {
        nextUnloadTick = tick + 10;
    }

    void publishPose(MCH_EntityTank tank) {
        int packed = 0;
        for (int i = 0; i < angles.length; ++i) {
            packed |= (Math.round(angles[i] * (127.0F / 180.0F)) & 255) << (i * 8);
        }
        if (tank.getDataWatcher().getWatchableObjectInt(POSE_WATCHER_ID) != packed) {
            tank.getDataWatcher().updateObject(POSE_WATCHER_ID, Integer.valueOf(packed));
        }
    }

    void tickClient(MCH_EntityTank tank) {
        int packed = tank.getDataWatcher().getWatchableObjectInt(POSE_WATCHER_ID);
        for (int i = 0; i < angles.length; ++i) {
            previous[i] = angles[i];
            angles[i] = definition.joints.get(i).limit((byte)(packed >>> (i * 8)) * (180.0F / 127.0F));
        }
    }

    void write(NBTTagCompound tag) {
        NBTTagCompound pose = new NBTTagCompound();
        for (int i = 0; i < angles.length; ++i) pose.setFloat(definition.joints.get(i).name, angles[i]);
        tag.setTag(NBT_KEY, pose);
    }

    void read(NBTTagCompound tag) {
        NBTTagCompound pose = tag.getCompoundTag(NBT_KEY);
        for (int i = 0; i < angles.length; ++i) {
            MCH_ConstructionDefinition.Joint joint = definition.joints.get(i);
            angles[i] = previous[i] = joint.limit(pose.getFloat(joint.name));
        }
    }

    float angle(int joint, float partial) {
        float delta = angles[joint] - previous[joint];
        if (definition.joints.get(joint).wraps()) delta = MathHelper.wrapAngleTo180_float(delta);
        return previous[joint] + delta * partial;
    }

    float angle(int joint) {
        return angles[joint];
    }

    boolean hasCab() {
        return definition.cab >= 0;
    }

    float cabYaw() {
        return -angles[definition.cab];
    }

    Vec3 cabinPoint(double x, double y, double z) {
        return transform(definition.cab, Vec3.createVectorHelper(x, y, z));
    }

    Vec3 transform(int joint, Vec3 point) {
        for (int i = joint; i >= 0; i = definition.joints.get(i).parent) {
            MCH_ConstructionDefinition.Joint part = definition.joints.get(i);
            double x = point.xCoord - part.pivot.xCoord;
            double y = point.yCoord - part.pivot.yCoord;
            double z = point.zCoord - part.pivot.zCoord;
            double radians = Math.toRadians(angles[i]);
            double c = Math.cos(radians), s = Math.sin(radians);
            switch (part.axis) {
                case X: point = part.pivot.addVector(x, y * c - z * s, y * s + z * c); break;
                case Y: point = part.pivot.addVector(x * c + z * s, y, z * c - x * s); break;
                case Z: point = part.pivot.addVector(x * c - y * s, x * s + y * c, z); break;
            }
        }
        return point;
    }

}
