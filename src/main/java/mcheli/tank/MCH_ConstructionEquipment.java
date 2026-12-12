package mcheli.tank;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import mcheli.network.packets.PacketConstructionControl;
import mcheli.weapon.MCH_WeaponBase;
import mcheli.weapon.MCH_WeaponAgriculture;
import mcheli.weapon.MCH_WeaponHarvester;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.ChunkPosition;

/** Per-vehicle equipment pose. Only the server advances joints or applies tools. */
public final class MCH_ConstructionEquipment {
    static final int POSE_WATCHER_ID = 16;
    static final int EXTENDED_POSE_WATCHER_ID = 10;
    public static final int NO_ACTION = 0, WORK = 1, DISCHARGE = 2, ROTARY_WORK = 3, DRILL_MODE = 8, TRANSPORT = 16;
    private static final String NBT_KEY = "MCH_ConstructionPose";
    private static final int INPUT_TIMEOUT = 6;
    final MCH_ConstructionDefinition definition;
    private final float[] angles, previous;
    private long poseRevision;
    private EntityPlayerMP operator;
    private final byte[] motion;
    private int movingJoints, action;
    private long inputExpires;
    private long nextUnloadTick;
    private final MCH_ConstructionWork.Edge[] previousEdges;
    private final MCH_CombineHarvest harvest;
    private final MCH_ConstructionDrill drills;
    private final ByteBuffer poseData;
    private boolean posePublished;
    private MCH_WeaponAgriculture planter;
    private EntityPlayerMP planterOperator;
    private long lastPlantingInput;
    private MCH_WeaponAgriculture agriculturalTool;
    private EntityPlayerMP agriculturalOperator;
    private long lastAgricultureInput;
    private String clientPose = "";

    MCH_ConstructionEquipment(MCH_ConstructionDefinition definition, MCH_ConstructionEquipment old) {
        this.definition = definition;
        this.angles = new float[definition.joints.size()];
        this.previous = new float[angles.length];
        this.motion = new byte[angles.length];
        this.previousEdges = new MCH_ConstructionWork.Edge[definition.tools.size()];
        this.harvest = definition.harvester == null ? null : new MCH_CombineHarvest();
        this.drills = definition.hasDrills() ? new MCH_ConstructionDrill(definition) : null;
        this.poseData = definition.extendedPose ? ByteBuffer.allocate(angles.length * 2) : null;
        if (old != null) {
            NBTTagCompound saved = new NBTTagCompound();
            old.write(saved);
            read(saved);
        }
    }

    public void acceptInput(MCH_EntityTank tank, EntityPlayerMP player, int joint, int direction, int action) {
        if (!canControl(tank, player) || !definition.manualJoint(joint) || direction < -1 || direction > 1
                || !validAction(action)) return;
        beginInput(tank, player, action);
        motion[joint] = (byte)(direction * PacketConstructionControl.FULL_INPUT);
        movingJoints = action == NO_ACTION || direction == 0 ? 0 : 1 << joint;
    }

    public void acceptInput(MCH_EntityTank tank, EntityPlayerMP player, byte[] input, int action) {
        if (!canControl(tank, player) || input.length != MCH_ConstructionDefinition.MAX_JOINTS
                || !validAction(action)) return;
        int moving = 0;
        for (int i = 0; i < input.length; ++i) {
            if (input[i] == 0) continue;
            if (!definition.manualJoint(i) || input[i] < -PacketConstructionControl.FULL_INPUT) return;
            moving |= 1 << i;
        }
        beginInput(tank, player, action);
        System.arraycopy(input, 0, motion, 0, motion.length);
        movingJoints = action == NO_ACTION ? 0 : moving;
    }

    private void beginInput(MCH_EntityTank tank, EntityPlayerMP player, int action) {
        if (operator != player) {
            Arrays.fill(previousEdges, null);
            if (drills != null) drills.stop(this);
        }
        this.operator = player;
        this.action = action;
        this.inputExpires = tank.worldObj.getTotalWorldTime() + INPUT_TIMEOUT;
    }

    private boolean validAction(int action) {
        if (action == NO_ACTION) return true;
        if (drills != null) return action == TRANSPORT
                || action >= DRILL_MODE && action < DRILL_MODE + (1 << definition.tools.size());
        return action == WORK || action == DISCHARGE && supportsDischarge()
                || action == ROTARY_WORK && definition.rotaryDrive.length > 0;
    }

    static boolean canOperate(MCH_EntityTank tank, EntityPlayerMP player) {
        return player != null && !player.isDead && !player.isPlayerSleeping()
                && tank.worldObj == player.worldObj && !tank.worldObj.isRemote && !tank.isDead && !tank.isDestroyed()
                && tank.isPilot(player) && (player.ridingEntity == tank || mcheli.uav.MCH_RemoteControl.target(player) == tank)
                && player.openContainer == player.inventoryContainer && tank.ridingEntity == null;
    }

    private boolean canControl(MCH_EntityTank machine, EntityPlayerMP player) {
        if (machine.getAgriculturalImplement() == null) return canOperate(machine, player);
        if (!hasAgriculture() || player == null || !(player.ridingEntity instanceof MCH_EntityTank)
                || machine.isDead || machine.isDestroyed() || machine.ridingEntity != null) return false;
        MCH_EntityTank tractor = (MCH_EntityTank)player.ridingEntity;
        return canOperate(tractor, player) && tractor.getTowedAgriculturalImplement() == machine
                && tractor.isUsingAgriculturalTowControl(player);
    }

    public boolean hasAgriculture() {
        return definition.primaryTool().operation == MCH_ConstructionDefinition.Operation.AGRICULTURE;
    }

    private boolean agricultureReady() {
        MCH_ConstructionDefinition.Tool tool = definition.primaryTool();
        if (!tool.isWorkingAngle(angle(tool.joint))) return false;
        for (int i = 0; i < angles.length; ++i) {
            if (i != tool.joint && !definition.joints.get(i).wraps() && angle(i) != 0) return false;
        }
        return true;
    }

    public boolean requestAgriculture(MCH_EntityTank tank, EntityPlayerMP player, MCH_WeaponAgriculture weapon) {
        if (!hasAgriculture() || !canControl(tank, player) || !agricultureReady()) return false;
        if (agriculturalTool != weapon || agriculturalOperator != player) stopAgriculture();
        agriculturalTool = weapon;
        agriculturalOperator = player;
        lastAgricultureInput = tank.worldObj.getTotalWorldTime();
        return true;
    }

    private void stopAgriculture() {
        if (agriculturalTool != null) agriculturalTool.clearCargoPass();
        agriculturalTool = null;
        agriculturalOperator = null;
    }

    private void tickAgriculture(MCH_EntityTank tank, long tick) {
        if (agriculturalTool == null) return;
        if (!canControl(tank, agriculturalOperator) || !agricultureReady() || tick - lastAgricultureInput > 2
                || tank.worldObj.captureBlockSnapshots || tank.worldObj.restoringBlockSnapshots) {
            stopAgriculture();
            return;
        }
        MCH_EntityTank tractor = (MCH_EntityTank)agriculturalOperator.ridingEntity;
        MCH_WeaponBase current = tractor.getCurrentWeapon(agriculturalOperator).getCurrentWeapon();
        if (!tractor.canPowerMower() || (tractor == tank ? current != agriculturalTool
                : !tractor.isUsingAgriculturalTowControl(agriculturalOperator))) {
            stopAgriculture();
            return;
        }
        MCH_ConstructionDefinition.Tool tool = definition.primaryTool();
        if (agriculturalTool.tickCargoTool(tank, agriculturalOperator, MCH_ConstructionWork.edge(tank, this, tool))) {
            for (int i = 0; i < angles.length; ++i) {
                if (definition.joints.get(i).wraps()) moveJoint(i, 1);
            }
        }
    }

    public boolean hasHarvester() {
        return harvest != null;
    }

    boolean supportsDischarge() {
        return hasHarvester() || definition.dischargeMin <= definition.dischargeMax;
    }

    public boolean requestHarvest(MCH_EntityTank tank, EntityPlayerMP player, MCH_WeaponHarvester weapon) {
        if (!hasHarvester() || !canOperate(tank, player)) return false;
        harvest.request(tank, player, weapon);
        return true;
    }

    public boolean hasPlanter() {
        return definition.leftPlanterWing >= 0;
    }

    public boolean planterReady() {
        if (!hasPlanter()) return false;
        MCH_ConstructionDefinition.Tool tool = definition.primaryTool();
        return tool.isWorkingAngle(angle(tool.joint))
                && angle(definition.leftPlanterWing) == 0 && angle(definition.rightPlanterWing) == 0;
    }

    public boolean requestPlanting(MCH_EntityTank tank, EntityPlayerMP player, MCH_WeaponAgriculture weapon) {
        if (!planterReady() || !canOperate(tank, player)) return false;
        if (planter != weapon || planterOperator != player) stopPlanting();
        planter = weapon;
        planterOperator = player;
        lastPlantingInput = tank.worldObj.getTotalWorldTime();
        return true;
    }

    private void stopPlanting() {
        if (planter != null) planter.clearPlanterPass();
        planter = null;
        planterOperator = null;
    }

    private void tickPlanter(MCH_EntityTank tank, long tick) {
        if (planter == null) return;
        if (!planterReady() || !canOperate(tank, planterOperator)
                || tick - lastPlantingInput > Math.max(1, planter.getInfo().delay) + 1L
                || tank.getCurrentWeapon(planterOperator).getCurrentWeapon() != planter
                || tank.worldObj.captureBlockSnapshots || tank.worldObj.restoringBlockSnapshots) {
            stopPlanting();
            return;
        }
        MCH_ConstructionDefinition.Tool tool = definition.primaryTool();
        float width = Math.min(tool.width, planter.getInfo().dispenseRange);
        planter.tickPlanter(tank, planterOperator, MCH_ConstructionWork.edge(tank, this, tool, width));
    }

    void beforeVehicleMove(MCH_EntityTank tank) {
        if (hasHarvester()) harvest.beforeMove(tank, this);
    }

    void tickServer(MCH_EntityTank tank) {
        long tick = tank.worldObj.getTotalWorldTime();
        if (tick >= inputExpires || !canControl(tank, operator)) {
            operator = null;
            movingJoints = 0;
            action = NO_ACTION;
        }
        if (drills != null) {
            drills.tick(tank, this, operator, movingJoints, action);
            publishPose(tank);
            return;
        }
        if (hasPlanter()) {
            moveManualJoints();
            tickPlanter(tank, tick);
            publishPose(tank);
            return;
        }
        if (hasAgriculture()) {
            moveManualJoints();
            tickAgriculture(tank, tick);
            publishPose(tank);
            return;
        }
        boolean rotaryWork = action == ROTARY_WORK;
        boolean working = rotaryWork || action == WORK && definition.rotaryDrive.length == 0;
        if (working && (rotaryWork || movingJoints != 0) && !hasHarvester()) {
            for (int i = 0; i < previousEdges.length; ++i) {
                MCH_ConstructionDefinition.Tool tool = definition.tools.get(i);
                if (previousEdges[i] == null && sweeps(tool) && tool.isWorkingAngle(angle(tool.joint))) {
                    previousEdges[i] = MCH_ConstructionWork.edge(tank, this, tool);
                }
            }
        }
        moveManualJoints();
        if (rotaryWork) {
            for (int joint : definition.rotaryDrive) moveJoint(joint, 1);
        }
        if (hasHarvester()) {
            if (harvest.tick(tank, this)) {
                int reel = definition.harvester.reel;
                moveJoint(reel, 1);
            }
            float auger = angle(definition.harvester.auger);
            if (action == DISCHARGE && auger >= definition.harvester.minAngle && auger <= definition.harvester.maxAngle
                    && canUnload(tick)) {
                MCH_ConstructionWork.unloadHarvest(tank, operator,
                        tank.getTransformedPosition(transform(definition.harvester.auger, definition.harvester.outlet)));
                delayUnload(tick);
            }
            harvest.publishCargo(tank);
            publishPose(tank);
            return;
        }
        publishPose(tank);
        boolean paving = false;
        Map<ChunkPosition, Float> checked = working && previousEdges.length > 1 ? new HashMap<>() : null;
        // Rotate the first cutting edge so early edges cannot monopolize the shared work budget.
        int firstEdge = rotaryWork ? (int)(tick % previousEdges.length) : 0;
        for (int offset = 0; offset < previousEdges.length; ++offset) {
            int i = (firstEdge + offset) % previousEdges.length;
            MCH_ConstructionDefinition.Tool tool = definition.tools.get(i);
            MCH_ConstructionWork.Edge before = previousEdges[i];
            previousEdges[i] = working && sweeps(tool) && tool.isWorkingAngle(angle(tool.joint))
                    ? MCH_ConstructionWork.edge(tank, this, tool) : null;
            if ((working || action == DISCHARGE) && tool.operation != MCH_ConstructionDefinition.Operation.ARTICULATE) {
                MCH_ConstructionWork.apply(tank, this, tool, operator, action, before, previousEdges[i], checked);
            }
            paving |= tool.operation == MCH_ConstructionDefinition.Operation.PAVE;
        }
        if (paving && tank.getControlOperator() instanceof EntityPlayerMP) {
            MCH_ConstructionWork.publishPavingSupply(tank);
        }
    }

    private static boolean sweeps(MCH_ConstructionDefinition.Tool tool) {
        return tool.operation == MCH_ConstructionDefinition.Operation.COLLECT
                || tool.operation == MCH_ConstructionDefinition.Operation.CLEAR
                || tool.operation == MCH_ConstructionDefinition.Operation.PAVE;
    }

    private void moveManualJoints() {
        for (int joints = movingJoints; joints != 0; joints &= joints - 1) {
            int joint = Integer.numberOfTrailingZeros(joints);
            moveJoint(joint, jointInput(joint));
        }
    }

    float jointInput(int joint) {
        return (movingJoints & (1 << joint)) == 0 ? 0 : motion[joint] / (float)PacketConstructionControl.FULL_INPUT;
    }

    void moveJoint(int index, float input) {
        setJoint(index, angles[index] + definition.joints.get(index).rate * input);
    }

    void setJoint(int index, float value) {
        float limited = definition.joints.get(index).limit(value);
        if(angles[index] != limited) {
            angles[index] = limited;
            ++poseRevision;
        }
    }

    long poseRevision() { return poseRevision; }

    boolean locksVehicle() {
        return drills != null && angle(definition.stabilizer) < 0;
    }

    boolean canUnload(long tick) {
        return tick >= nextUnloadTick;
    }

    void delayUnload(long tick) {
        nextUnloadTick = tick + 10;
    }

    void publishPose(MCH_EntityTank tank) {
        if (definition.extendedPose) {
            boolean changed = !posePublished;
            for (int i = 0; i < angles.length; ++i) {
                short value = (short)Math.round(angles[i] * 128.0F);
                if (poseData.getShort(i * 2) != value) {
                    poseData.putShort(i * 2, value);
                    changed = true;
                }
            }
            if (changed) {
                tank.getDataWatcher().updateObject(EXTENDED_POSE_WATCHER_ID, Base64.getEncoder().encodeToString(poseData.array()));
                posePublished = true;
            }
            return;
        }
        int packed = 0;
        for (int i = 0; i < angles.length; ++i) {
            packed |= (Math.round(angles[i] * (127.0F / 180.0F)) & 255) << (i * 8);
        }
        if (tank.getDataWatcher().getWatchableObjectInt(POSE_WATCHER_ID) != packed) {
            tank.getDataWatcher().updateObject(POSE_WATCHER_ID, Integer.valueOf(packed));
        }
    }

    void tickClient(MCH_EntityTank tank) {
        if (definition.extendedPose) {
            System.arraycopy(angles, 0, previous, 0, angles.length);
            String encoded = tank.getDataWatcher().getWatchableObjectString(EXTENDED_POSE_WATCHER_ID);
            if (encoded.isEmpty() || encoded.equals(clientPose)) return;
            clientPose = encoded;
            if (encoded.length() != ((angles.length * 2 + 2) / 3) * 4) return;
            byte[] decoded;
            try {
                decoded = Base64.getDecoder().decode(encoded);
            } catch (IllegalArgumentException malformed) {
                return;
            }
            if (decoded.length != angles.length * 2) return;
            ByteBuffer data = ByteBuffer.wrap(decoded);
            for (int i = 0; i < angles.length; ++i) setJoint(i, data.getShort() / 128.0F);
            return;
        }
        int packed = tank.getDataWatcher().getWatchableObjectInt(POSE_WATCHER_ID);
        for (int i = 0; i < angles.length; ++i) {
            previous[i] = angles[i];
            setJoint(i, (byte)(packed >>> (i * 8)) * (180.0F / 127.0F));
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
            setJoint(i, pose.getFloat(joint.name));
            previous[i] = angles[i];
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
        return transform(joint, point, joint < 0 ? 0 : angles[joint]);
    }

    Vec3 transform(int joint, Vec3 point, float position) {
        for (int i = joint; i >= 0; i = definition.joints.get(i).parent) {
            MCH_ConstructionDefinition.Joint part = definition.joints.get(i);
            float amount = i == joint ? position : angles[i];
            if (part.axis.linear()) {
                point = part.axis.translate(point, amount);
                continue;
            }
            double x = point.xCoord - part.pivot.xCoord;
            double y = point.yCoord - part.pivot.yCoord;
            double z = point.zCoord - part.pivot.zCoord;
            double radians = Math.toRadians(amount);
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
