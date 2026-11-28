package mcheli.tank;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.util.Vec3;

/** Validated, content-defined joint hierarchy and tool settings. */
public final class MCH_ConstructionDefinition {
    static final int MAX_JOINTS = 4;
    enum Operation { COLLECT, CLEAR, DUMP, PAVE, HARVEST }
    enum Axis { X, Y, Z }

    static final class Joint {
        final String name;
        final int parent;
        final Axis axis;
        final Vec3 pivot;
        final float min, max, rate;
        final List<String> groups;

        Joint(String name, int parent, Axis axis, Vec3 pivot, float min, float max, float rate, List<String> groups) {
            this.name = name;
            this.parent = parent;
            this.axis = axis;
            this.pivot = pivot;
            this.min = min;
            this.max = max;
            this.rate = rate;
            this.groups = Collections.unmodifiableList(groups);
        }

        boolean wraps() {
            return max - min == 360.0F;
        }

        float limit(float angle) {
            if (!Float.isFinite(angle)) return 0;
            if (wraps()) {
                float offset = (angle - min) % 360;
                return min + (offset < 0 ? offset + 360 : offset);
            }
            return Math.max(min, Math.min(max, angle));
        }
    }

    static final class Tool {
        final Operation operation;
        final int joint;
        final Vec3 point;
        final float minAngle, maxAngle, hardness;
        final float width;

        Tool(Operation operation, int joint, Vec3 point, float minAngle, float maxAngle,
             float width, float hardness) {
            this.operation = operation;
            this.joint = joint;
            this.point = point;
            this.minAngle = minAngle;
            this.maxAngle = maxAngle;
            this.width = width;
            this.hardness = hardness;
        }

        boolean isWorkingAngle(float angle) {
            return angle >= minAngle && angle <= maxAngle;
        }
    }

    static final class Harvester {
        final int reel, auger;
        final Vec3 outlet;
        final float minAngle, maxAngle;

        Harvester(int reel, int auger, Vec3 outlet, float minAngle, float maxAngle) {
            this.reel = reel;
            this.auger = auger;
            this.outlet = outlet;
            this.minAngle = minAngle;
            this.maxAngle = maxAngle;
        }
    }

    final List<Joint> joints;
    final Tool tool;
    final List<Block> materials;
    final int cab;
    final Vec3 receiver;
    final float dischargeMin, dischargeMax;
    final Harvester harvester;

    private MCH_ConstructionDefinition(List<Joint> joints, Tool tool, List<Block> materials, int cab,
                                       Vec3 receiver, float dischargeMin, float dischargeMax, Harvester harvester) {
        this.joints = Collections.unmodifiableList(joints);
        this.tool = tool;
        this.materials = Collections.unmodifiableList(materials);
        this.cab = cab;
        this.receiver = receiver;
        this.dischargeMin = dischargeMin;
        this.dischargeMax = dischargeMax;
        this.harvester = harvester;
    }

    static boolean isKey(String key) {
        switch (key.toLowerCase(Locale.ROOT)) {
            case "constructionequipment":
            case "constructionjoint":
            case "constructiontool":
            case "constructionmaterials":
            case "constructioncab":
            case "constructionreceiver":
            case "constructiondischarge":
            case "constructionharvester":
                return true;
            default:
                return false;
        }
    }

    static final class Builder {
        private boolean enabled;
        private final List<String> jointLines = new ArrayList<String>();
        private String toolLine, materialLine, cabName, receiverLine, dischargeLine, harvesterLine;

        void read(String key, String value) {
            switch (key.toLowerCase(Locale.ROOT)) {
                case "constructionequipment": enabled = Boolean.parseBoolean(value); break;
                case "constructionjoint": jointLines.add(value); break;
                case "constructiontool": toolLine = value; break;
                case "constructionmaterials": materialLine = value; break;
                case "constructioncab": cabName = value; break;
                case "constructionreceiver": receiverLine = value; break;
                case "constructiondischarge": dischargeLine = value; break;
                case "constructionharvester": harvesterLine = value; break;
                default: throw new IllegalArgumentException(key);
            }
        }

        MCH_ConstructionDefinition build(int inventorySize) {
            if (!enabled) return null;
            require(!jointLines.isEmpty() && jointLines.size() <= MAX_JOINTS, "expected one to four joints");
            List<Joint> joints = new ArrayList<Joint>();
            Set<String> usedGroups = new HashSet<String>();
            for (String line : jointLines) {
                String[] s = fields(line, 10);
                require(s[0].matches("[a-z0-9_]+") && index(joints, s[0]) < 0, "invalid or duplicate joint " + s[0]);
                int parent = index(joints, s[1]);
                require(parent >= 0 || "-".equals(s[1]), "declare the parent before joint " + s[0]);
                List<String> groups = new ArrayList<String>();
                for (String group : s[9].split("/", -1)) {
                    String name = group.trim();
                    require(name.matches("[a-z0-9_]+") && usedGroups.add(name), "invalid or duplicate MQO group " + name);
                    groups.add(name);
                }
                float min = number(s[6], -180, 0);
                float max = number(s[7], 0, 180);
                require(min < max, "joint range must allow movement");
                float rate = number(s[8], -15, 15);
                require(Math.abs(rate) >= 0.1F, "joint movement rate is too small");
                joints.add(new Joint(s[0], parent, Axis.valueOf(s[2].toUpperCase(Locale.ROOT)), point(s, 3),
                        min, max, rate, groups));
            }

            require(toolLine != null, "missing construction tool");
            String[] s = toolLine.trim().split("\\s*,\\s*", -1);
            require(s.length == 9 || s.length == 10, "expected nine tool fields or the legacy depth field");
            Operation operation = Operation.valueOf(s[0].toUpperCase(Locale.ROOT));
            int jointIndex = index(joints, s[1]);
            require(jointIndex >= 0, "unknown tool joint " + s[1]);
            Joint joint = joints.get(jointIndex);
            float min = number(s[5], joint.min, joint.max);
            float max = number(s[6], min, joint.max);
            float width = number(s[7], 0.1F, 8);
            // Legacy definitions may still supply scan depth. Work now requires edge contact.
            if (s.length == 10) {
                int depth = Integer.parseInt(s[8]);
                require(depth >= 0 && depth <= 2, "legacy tool depth must be 0 to 2");
            }
            Tool tool = new Tool(operation, jointIndex, point(s, 2), min, max, width, number(s[s.length - 1], 0, 10));

            require(inventorySize > 0 && inventorySize % 9 == 0,
                    "material-handling equipment requires a chest-sized InventorySize");
            List<Block> materials = new ArrayList<Block>();
            if (operation != Operation.PAVE && operation != Operation.HARVEST) {
                require(materialLine != null, "missing ConstructionMaterials");
                for (String id : materialLine.split(",", -1)) {
                    Block block = Block.getBlockFromName(id.trim());
                    require(block != null && block != Blocks.air, "unknown material " + id);
                    if (!materials.contains(block)) materials.add(block);
                }
            }

            int cab = index(joints, cabName);
            require(cabName == null || cab >= 0 && joints.get(cab).parent < 0 && joints.get(cab).axis == Axis.Y,
                    "ConstructionCab must be a root yaw joint");
            Vec3 receiver = receiverLine == null ? null : point(fields(receiverLine, 3), 0);
            require(receiver == null || operation == Operation.DUMP, "only dump equipment can have a receiver");
            float dischargeMin = 1;
            float dischargeMax = 0;
            if (dischargeLine != null) {
                require(operation == Operation.COLLECT, "only a bucket can have a discharge range");
                String[] range = fields(dischargeLine, 2);
                dischargeMin = number(range[0], joint.min, joint.max);
                dischargeMax = number(range[1], dischargeMin, joint.max);
            }
            Harvester harvester = null;
            if (operation == Operation.HARVEST) {
                String[] h = fields(harvesterLine, 7);
                int reel = index(joints, h[0]);
                int auger = index(joints, h[1]);
                require(reel >= 0 && joints.get(reel).parent == jointIndex && joints.get(reel).wraps(),
                        "harvester reel must be a continuous child joint of the header");
                require(auger >= 0 && auger != jointIndex && joints.get(auger).parent < 0,
                        "harvester auger must be a separate root joint");
                Joint arm = joints.get(auger);
                float augerMin = number(h[5], arm.min, arm.max);
                harvester = new Harvester(reel, auger, point(h, 2), augerMin, number(h[6], augerMin, arm.max));
            } else {
                require(harvesterLine == null, "ConstructionHarvester requires a harvest tool");
            }
            return new MCH_ConstructionDefinition(joints, tool, materials, cab, receiver, dischargeMin, dischargeMax, harvester);
        }
    }

    int index(String name) {
        return index(joints, name);
    }

    private static int index(List<Joint> joints, String name) {
        for (int i = 0; i < joints.size(); ++i) {
            if (joints.get(i).name.equals(name)) return i;
        }
        return -1;
    }

    private static String[] fields(String line, int count) {
        require(line != null, "missing construction settings");
        String[] values = line.trim().split("\\s*,\\s*", -1);
        require(values.length == count, "expected " + count + " fields in " + line);
        return values;
    }

    private static Vec3 point(String[] values, int start) {
        return Vec3.createVectorHelper(number(values[start], -16, 16), number(values[start + 1], -16, 16),
                number(values[start + 2], -16, 16));
    }

    private static float number(String value, float min, float max) {
        float result = Float.parseFloat(value);
        require(Float.isFinite(result) && result >= min && result <= max, "out-of-range value " + value);
        return result;
    }

    private static void require(boolean condition, String reason) {
        if (!condition) throw new IllegalArgumentException("Construction equipment: " + reason);
    }
}
