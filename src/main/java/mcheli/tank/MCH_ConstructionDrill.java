package mcheli.tank;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

/** Per-head feed and contact state for a construction equipment drill. */
final class MCH_ConstructionDrill {
    // Drill and combine definitions are mutually exclusive and can share the HUD watcher.
    static final int STATUS_WATCHER_ID = MCH_CombineHarvest.STATUS_WATCHER_ID;
    static final int CARGO_SLOTS = 63, CARGO_FULL = 64, STABILIZED = 128;
    static final int IDLE = 0, SEEKING = 1, CUTTING = 2, BLOCKED = 103, NO_CAPACITY = 104, END_OF_FEED = 105;
    private static final float CONTACT_GAP = 0.004F;
    private static final float MAX_PENETRATION = 0.18F;
    private final Head[] heads;

    MCH_ConstructionDrill(MCH_ConstructionDefinition definition) {
        heads = new Head[definition.tools.size()];
        for (int i = 0; i < heads.length; ++i) heads[i] = new Head(definition, definition.tools.get(i));
    }

    boolean isSpindle(int joint) {
        for (Head head : heads) if (joint == head.tool.spindle) return true;
        return false;
    }

    void stop(MCH_ConstructionEquipment pose) {
        for (Head head : heads) head.stop(pose);
    }

    void tick(MCH_EntityTank tank, MCH_ConstructionEquipment pose, EntityPlayerMP operator,
              int movingJoints, int action) {
        int legs = pose.definition.stabilizer;
        int cargo = tank.getControlOperator() instanceof EntityPlayerMP ? cargo(tank) : 0;
        if (action == MCH_ConstructionEquipment.TRANSPORT) {
            stop(pose);
            boolean parked = true;
            for (int i = 0; i < pose.definition.joints.size(); ++i) {
                if (i != legs) parked &= parkJoint(pose, i);
            }
            if (parked) parkJoint(pose, legs);
        } else if (action >= MCH_ConstructionEquipment.DRILL_MODE) {
            int enabled = action - MCH_ConstructionEquipment.DRILL_MODE;
            float legInput = pose.jointInput(legs);
            if (legInput != 0) pose.moveJoint(legs, legInput);
            boolean canDrill = canDrill(tank, pose);
            for (int i = 0; i < heads.length; ++i) {
                Head head = heads[i];
                int manual = movingJoints & head.joints;
                if (manual != 0) {
                    head.stop(pose);
                    // Parents precede the feed, so its terrain probe uses this tick's new aim.
                    for (int joints = manual; joints != 0; joints &= joints - 1) {
                        int joint = Integer.numberOfTrailingZeros(joints);
                        float input = pose.jointInput(joint);
                        if (joint == head.tool.joint && input > 0) head.advanceManually(tank, pose, input);
                        else pose.moveJoint(joint, input);
                    }
                } else if ((enabled & (1 << i)) == 0 || !canDrill) {
                    head.stop(pose);
                } else if (head.status != NO_CAPACITY && head.status != BLOCKED && head.status != END_OF_FEED
                        && MCH_ConstructionWork.tryWork(tank.worldObj) && head.tick(tank, pose, operator)) {
                    cargo = cargo(tank);
                }
            }
        } else {
            stop(pose);
        }
        int status = cargo;
        if (deployed(pose)) status |= STABILIZED;
        for (int i = 0; i < heads.length; ++i) {
            if (heads[i].status == NO_CAPACITY) status |= CARGO_FULL;
            status |= heads[i].status << (8 + i * 7);
        }
        tank.getDataWatcher().updateObject(STATUS_WATCHER_ID, Integer.valueOf(status));
    }

    private static boolean parkJoint(MCH_ConstructionEquipment pose, int index) {
        float value = pose.angle(index);
        float rate = Math.abs(pose.definition.joints.get(index).rate);
        pose.setJoint(index, Math.copySign(Math.max(0, Math.abs(value) - rate), value));
        return Math.abs(value) <= rate;
    }

    private static boolean deployed(MCH_ConstructionEquipment pose) {
        int legs = pose.definition.stabilizer;
        return pose.angle(legs) <= pose.definition.joints.get(legs).min;
    }

    private static boolean canDrill(MCH_EntityTank tank, MCH_ConstructionEquipment pose) {
        if (!deployed(pose) || tank.isDead || tank.isDestroyed() || Math.abs(tank.posX - tank.prevPosX) >= 0.001
                || Math.abs(tank.posY - tank.prevPosY) >= 0.001 || Math.abs(tank.posZ - tank.prevPosZ) >= 0.001
                || !tank.worldObj.getGameRules().getGameRuleBooleanValue("mobGriefing")) return false;
        return tank.onGround || (tank.getTankInfo().civilianCarGrip
                ? tank.WheelMng.hasSettledSuspensionSupport() : tank.WheelMng.hasWheelContact());
    }

    private static int cargo(MCH_EntityTank tank) {
        int occupied = 0;
        boolean full = true;
        for (int slot = 0; slot < tank.getSizeInventory(); ++slot) {
            ItemStack stack = tank.getStackInSlot(slot);
            if (stack != null) ++occupied;
            if (stack == null || stack.stackSize < Math.min(stack.getMaxStackSize(), tank.getInventoryStackLimit())) full = false;
        }
        return Math.min(CARGO_SLOTS, occupied) | (full ? CARGO_FULL : 0);
    }

    private static final class Head {
        final MCH_ConstructionDefinition.Tool tool;
        final MCH_ConstructionDefinition.Joint feed;
        final int joints;
        int status, cuttingTicks;
        Contact target;
        float contactFeed;

        Head(MCH_ConstructionDefinition definition, MCH_ConstructionDefinition.Tool tool) {
            this.tool = tool;
            this.feed = definition.joints.get(tool.joint);
            int chain = 0;
            for (int i = tool.joint; i >= 0; i = definition.joints.get(i).parent) chain |= 1 << i;
            joints = chain;
        }

        void stop(MCH_ConstructionEquipment pose) {
            if (target != null) pose.setJoint(tool.joint, contactFeed);
            target = null;
            cuttingTicks = 0;
            status = IDLE;
        }

        void advanceManually(MCH_EntityTank tank, MCH_ConstructionEquipment pose, float input) {
            if (!MCH_ConstructionWork.tryWork(tank.worldObj)) return;
            float current = pose.angle(tool.joint);
            float next = feed.limit(current + feed.rate * input);
            Probe probe = probe(tank, pose, current, -CONTACT_GAP, next - current + CONTACT_GAP);
            if (probe != null) {
                pose.setJoint(tool.joint, probe.contact == null ? next
                        : Math.max(current, Math.min(next, current + probe.distance - CONTACT_GAP)));
            }
        }

        boolean tick(MCH_EntityTank tank, MCH_ConstructionEquipment pose, EntityPlayerMP operator) {
            // Recheck the original entry plane as the spindle advances into the same block.
            float current = target == null ? pose.angle(tool.joint) : contactFeed;
            float next = feed.limit(current + feed.rate);
            Probe probe = probe(tank, pose, current, -CONTACT_GAP, next - current + CONTACT_GAP);
            if (probe == null) {
                stop(pose);
                return false;
            }
            if (probe.contact == null) {
                stop(pose);
                pose.setJoint(tool.joint, next);
                status = next > current ? SEEKING : END_OF_FEED;
                return false;
            }
            Contact contact = probe.contact;
            if (!contact.matches(target) || Math.abs(probe.distance) > 0.025F) {
                stop(pose);
                contactFeed = feed.limit(current + probe.distance - CONTACT_GAP);
                pose.setJoint(tool.joint, contactFeed);
                target = contact;
            }
            if (!contact.suitable(tank.worldObj, tool.hardness)
                    || MCH_ConstructionWork.intersectsHull(tank, contact.x, contact.y, contact.z)) {
                stop(pose);
                status = BLOCKED;
                return false;
            }
            float depth = Math.min(MAX_PENETRATION, feed.max - contactFeed);
            if (depth <= CONTACT_GAP) {
                stop(pose);
                status = END_OF_FEED;
                return false;
            }
            // The feed motor advances through the rock at a hardness-limited rate.
            int duration = 8 + MathHelper.ceiling_float_int(contact.hardness(tank.worldObj) * 18);
            float progress = Math.min(1, (float)++cuttingTicks / duration);
            pose.setJoint(tool.joint, contactFeed + depth * progress);
            pose.moveJoint(tool.spindle, 1);
            status = CUTTING + (int)(100 * progress);
            if (tank.worldObj.getTotalWorldTime() % 6 == 0) {
                tank.worldObj.playSoundEffect(probe.point.xCoord, probe.point.yCoord, probe.point.zCoord,
                        "mcheli:construction_drill", 0.65F, 1.0F);
            }
            if (progress < 1) return false;
            MCH_ConstructionWork.Excavation result = MCH_ConstructionWork.excavate(tank, operator,
                    contact.x, contact.y, contact.z, contact.block, contact.meta, operator.getHeldItem(), null, () -> {
                if (!canDrill(tank, pose) || !contact.suitable(tank.worldObj, tool.hardness)) return false;
                double reach = feed.limit(contactFeed + feed.rate) - contactFeed + CONTACT_GAP;
                Probe confirm = probe(tank, pose, contactFeed, -CONTACT_GAP, reach);
                return confirm != null && contact.matches(confirm.contact);
            });
            if (result == MCH_ConstructionWork.Excavation.REMOVED) {
                target = null;
                cuttingTicks = 0;
                status = SEEKING;
                return true;
            }
            stop(pose);
            status = result == MCH_ConstructionWork.Excavation.NO_CAPACITY ? NO_CAPACITY : BLOCKED;
            return false;
        }

        private Probe probe(MCH_EntityTank tank, MCH_ConstructionEquipment pose, float feedPosition,
                            double from, double to) {
            Vec3 tip = tank.getTransformedPosition(pose.transform(tool.joint, tool.point, feedPosition));
            Vec3 ahead = tank.getTransformedPosition(pose.transform(tool.joint, tool.point.addVector(0, 0, 1), feedPosition));
            double x = ahead.xCoord - tip.xCoord, y = ahead.yCoord - tip.yCoord, z = ahead.zCoord - tip.zCoord;
            Vec3 start = tip.addVector(x * from, y * from, z * from);
            Vec3 end = tip.addVector(x * to, y * to, z * to);
            World world = tank.worldObj;
            int startX = MathHelper.floor_double(start.xCoord), startY = MathHelper.floor_double(start.yCoord);
            int startZ = MathHelper.floor_double(start.zCoord);
            if (!MCH_ConstructionWork.loaded(world, startX, startY, startZ)
                    || !MCH_ConstructionWork.loaded(world, MathHelper.floor_double(end.xCoord),
                    MathHelper.floor_double(end.yCoord), MathHelper.floor_double(end.zCoord))) return null;
            int tipX = MathHelper.floor_double(tip.xCoord), tipY = MathHelper.floor_double(tip.yCoord);
            int tipZ = MathHelper.floor_double(tip.zCoord);
            Block tipBlock = world.getBlock(tipX, tipY, tipZ);
            AxisAlignedBB bounds = tipBlock.getCollisionBoundingBoxFromPool(world, tipX, tipY, tipZ);
            // Swinging or lowering the boom can put the resting bit directly into a solid block.
            // A vanilla ray starting there finds the exit face, so check the occupied tip first.
            if (bounds != null && bounds.isVecInside(tip)) return new Probe(new Contact(world, tipX, tipY, tipZ), tip, 0);
            MovingObjectPosition hit = world.func_147447_a(start, end, false, true, false);
            if (hit == null) return new Probe(null, tip, 0);
            ForgeDirection face = ForgeDirection.getOrientation(hit.sideHit);
            if (face.offsetX * x + face.offsetY * y + face.offsetZ * z >= 0) return null;
            double distance = (hit.hitVec.xCoord - tip.xCoord) * x + (hit.hitVec.yCoord - tip.yCoord) * y
                    + (hit.hitVec.zCoord - tip.zCoord) * z;
            return new Probe(new Contact(world, hit.blockX, hit.blockY, hit.blockZ), hit.hitVec, (float)distance);
        }
    }

    private static final class Probe {
        final Contact contact;
        final Vec3 point;
        final float distance;

        Probe(Contact contact, Vec3 point, float distance) {
            this.contact = contact;
            this.point = point;
            this.distance = distance;
        }
    }

    private static final class Contact {
        final int x, y, z, meta;
        final Block block;

        Contact(World world, int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
            block = world.getBlock(x, y, z);
            meta = world.getBlockMetadata(x, y, z);
        }

        boolean matches(Contact other) {
            return other != null && x == other.x && y == other.y && z == other.z && block == other.block && meta == other.meta;
        }

        float hardness(World world) {
            return block.getBlockHardness(world, x, y, z);
        }

        boolean suitable(World world, float limit) {
            Material material = block.getMaterial();
            if ((material != Material.rock && material != Material.iron && material != Material.wood)
                    || !block.isOpaqueCube() || !block.renderAsNormalBlock()) return false;
            float hardness = hardness(world);
            return Float.isFinite(hardness) && hardness >= 0 && hardness <= limit && !block.hasTileEntity(meta)
                    && world.getTileEntity(x, y, z) == null;
        }
    }
}
