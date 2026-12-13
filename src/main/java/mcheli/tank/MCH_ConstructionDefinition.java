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
    public static final int MAX_JOINTS = 32;
    static final int CONTROL_AXES = 4;
    private static final int[][] NO_CONTROLS = new int[0][];
    static final int MAX_DRILLS = 3;
    enum Operation { COLLECT, CLEAR, DUMP, PAVE, HARVEST, DRILL, PLANT, AGRICULTURE, ARTICULATE }
    enum Layout { DIRECT, EXCAVATOR, LOADER, DOZER, BACKHOE, CRANE, DRILL, BUCKET_WHEEL, PAVER, AGRICULTURE }
    enum Axis {
        X, Y, Z, TX, TY, TZ;

        boolean linear() {
            return ordinal() >= TX.ordinal();
        }

        int coordinate() {
            return ordinal() % 3;
        }

        Vec3 translate(Vec3 point, double distance) {
            return point.addVector(this == TX ? distance : 0, this == TY ? distance : 0, this == TZ ? distance : 0);
        }
    }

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
            return !axis.linear() && max - min == 360.0F;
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
        final int spindle;
        final String label;

        Tool(Operation operation, int joint, Vec3 point, float minAngle, float maxAngle,
             float width, float hardness) {
            this(operation, joint, point, minAngle, maxAngle, width, hardness, -1, null);
        }

        Tool(Operation operation, int joint, Vec3 point, float minAngle, float maxAngle,
             float width, float hardness, int spindle, String label) {
            this.operation = operation;
            this.joint = joint;
            this.point = point;
            this.minAngle = minAngle;
            this.maxAngle = maxAngle;
            this.width = width;
            this.hardness = hardness;
            this.spindle = spindle;
            this.label = label;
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
    final List<Tool> tools;
    final List<Block> materials;
    final int cab;
    final Vec3 receiver;
    final float dischargeMin, dischargeMax;
    final Harvester harvester;
    final int stabilizer;
    final int steeringJoint;
    final int leftPlanterWing, rightPlanterWing;
    final boolean extendedPose;
    final Layout layout;
    final int[] rotaryDrive;
    private final String[][] directions;
    private final int[][][] controls;

    private MCH_ConstructionDefinition(List<Joint> joints, List<Tool> tools, List<Block> materials, int cab,
                                       Vec3 receiver, float dischargeMin, float dischargeMax, Harvester harvester,
                                       int stabilizer, int steeringJoint, int leftPlanterWing, int rightPlanterWing,
                                       Layout layout, int[][][] controls, int[] rotaryDrive, String[][] directions) {
        this.joints = Collections.unmodifiableList(joints);
        this.tools = Collections.unmodifiableList(tools);
        this.materials = Collections.unmodifiableList(materials);
        this.cab = cab;
        this.receiver = receiver;
        this.dischargeMin = dischargeMin;
        this.dischargeMax = dischargeMax;
        this.harvester = harvester;
        this.stabilizer = stabilizer;
        this.steeringJoint = steeringJoint;
        this.leftPlanterWing = leftPlanterWing;
        this.rightPlanterWing = rightPlanterWing;
        this.layout = layout;
        this.controls = controls;
        this.rotaryDrive = rotaryDrive;
        this.directions = directions;
        this.extendedPose = controls.length > 0 || joints.size() > 4 || joints.stream().anyMatch(joint -> joint.axis.linear());
    }

    Tool primaryTool() { return tools.get(0); }

    boolean hasDrills() { return primaryTool().operation == Operation.DRILL; }

    int[][] controlBanks(int boom) {
        return controls.length == 0 ? NO_CONTROLS : controls[boom];
    }

    boolean manualJoint(int index) {
        if (index < 0 || index >= joints.size() || index == steeringJoint || harvester != null && index == harvester.reel
                || primaryTool().operation == Operation.AGRICULTURE && joints.get(index).wraps()) return false;
        for (int joint : rotaryDrive) if (joint == index) return false;
        for (Tool tool : tools) if (tool.spindle == index) return false;
        return true;
    }

    String direction(int joint, boolean positive) {
        return directions[joint][positive ? 1 : 0];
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
            case "constructionstabilizer":
            case "constructionplanter":
            case "constructioncontrols":
            case "constructiondirections":
            case "constructionreach":
            case "constructionrotarydrive":
                return true;
            default:
                return false;
        }
    }

    static final class Builder {
        private boolean enabled;
        private final List<String> jointLines = new ArrayList<String>();
        private final List<String> toolLines = new ArrayList<String>();
        private final List<String> controlLines = new ArrayList<String>();
        private final List<String> directionLines = new ArrayList<>();
        private float reach = 16;
        private String rotaryDriveLine;
        private String materialLine, cabName, receiverLine, dischargeLine, harvesterLine, stabilizerName, planterLine;

        void read(String key, String value) {
            switch (key.toLowerCase(Locale.ROOT)) {
                case "constructionequipment": enabled = Boolean.parseBoolean(value); break;
                case "constructionjoint": jointLines.add(value); break;
                case "constructiontool": toolLines.add(value); break;
                case "constructionmaterials": materialLine = value; break;
                case "constructioncab": cabName = value; break;
                case "constructionreceiver": receiverLine = value; break;
                case "constructiondischarge": dischargeLine = value; break;
                case "constructionharvester": harvesterLine = value; break;
                case "constructionstabilizer": stabilizerName = value; break;
                case "constructionplanter": planterLine = value; break;
                case "constructioncontrols": controlLines.add(value); break;
                case "constructiondirections": directionLines.add(value); break;
                case "constructionreach": reach = number(value, 16, 128); break;
                case "constructionrotarydrive": rotaryDriveLine = value; break;
                default: throw new IllegalArgumentException(key);
            }
        }

        MCH_ConstructionDefinition build(int inventorySize, String steeringJointName) {
            if (!enabled) return null;
            require(!jointLines.isEmpty() && jointLines.size() <= MAX_JOINTS, "expected one to " + MAX_JOINTS + " joints");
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
                Axis axis = Axis.valueOf(s[2].toUpperCase(Locale.ROOT));
                float bound = axis.linear() ? 8 : 180;
                float min = number(s[6], -bound, 0);
                float max = number(s[7], 0, bound);
                require(min < max, "joint range must allow movement");
                float maxRate = axis.linear() ? 0.25F : 15;
                float rate = number(s[8], -maxRate, maxRate);
                require(Math.abs(rate) >= (axis.linear() ? 0.005F : 0.1F), "joint movement rate is too small");
                joints.add(new Joint(s[0], parent, axis, point(s, 3), min, max, rate, groups));
            }

            require(!toolLines.isEmpty() && toolLines.size() <= MAX_JOINTS, "expected one to " + MAX_JOINTS + " tools");
            List<Tool> tools = new ArrayList<Tool>();
            Operation[] attachments = new Operation[joints.size()];
            Set<String> labels = new HashSet<String>();
            for (String line : toolLines) {
                Tool tool = readTool(joints, line);
                Operation attached = attachments[tool.joint];
                require(attached == null || attached == Operation.COLLECT && tool.operation == Operation.COLLECT,
                        "only collecting edges can share a tool attachment");
                attachments[tool.joint] = tool.operation;
                require(tool.label == null || labels.add(tool.label), "duplicate drill label " + tool.label);
                tools.add(tool);
            }
            Tool primary = tools.get(0);
            Operation operation = primary.operation;
            int jointIndex = primary.joint;
            Joint joint = joints.get(jointIndex);
            boolean drilling = operation == Operation.DRILL;
            require(!drilling || tools.size() <= MAX_DRILLS, "too many drill heads");
            for (Tool tool : tools) {
                require((tool.operation == Operation.DRILL) == drilling, "drill controls require a drill-only vehicle");
                require(tools.size() == 1 || tool.operation != Operation.HARVEST && tool.operation != Operation.PLANT,
                        "harvester and planter settings require a single tool");
            }
            require(tools.size() == 1 || tools.stream().noneMatch(tool -> tool.operation == Operation.AGRICULTURE),
                    "agricultural attachments require a single tool");
            require(tools.size() == 1 || tools.stream().noneMatch(tool -> tool.operation == Operation.ARTICULATE),
                    "an articulation-only rig cannot declare other tools");
            int steeringJoint = index(joints, steeringJointName);
            if (steeringJointName != null) {
                require(steeringJoint >= 0 && joints.get(steeringJoint).axis == Axis.Y
                        && joints.get(steeringJoint).parent < 0 && attachments[steeringJoint] == null,
                        "SteeringHinge needs an independent root Y joint");
            }
            int stabilizer = index(joints, stabilizerName);
            require(!drilling && stabilizerName == null || drilling && stabilizer >= 0,
                    "drill tools require a ConstructionStabilizer joint");
            if (drilling) {
                Joint legs = joints.get(stabilizer);
                require(legs.axis == Axis.TY && legs.parent < 0 && legs.min < 0 && legs.max == 0,
                        "stabilizers must be a root TY joint with a negative deployed limit");
                Set<Integer> drillJoints = new HashSet<Integer>();
                drillJoints.add(stabilizer);
                for (Tool tool : tools) {
                    require(drillJoints.add(tool.spindle), "duplicate drill spindle");
                    for (int i = tool.joint; i >= 0; i = joints.get(i).parent) {
                        require(drillJoints.add(i), "drill booms must have independent joint chains");
                    }
                }
                if (steeringJoint >= 0) drillJoints.add(steeringJoint);
                require(drillJoints.size() == joints.size(), "every drill joint must belong to a boom, the stabilizers or steering");
            }

            require(operation == Operation.ARTICULATE || inventorySize > 0 && inventorySize % 9 == 0,
                    "material-handling equipment requires a chest-sized InventorySize");
            List<Block> materials = new ArrayList<Block>();
            if (tools.stream().anyMatch(tool -> tool.operation == Operation.COLLECT || tool.operation == Operation.CLEAR
                    || tool.operation == Operation.DUMP)) {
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
            require(receiver == null || tools.size() == 1 && operation == Operation.DUMP, "a receiver requires one dump tool");
            float dischargeMin = 1;
            float dischargeMax = 0;
            if (dischargeLine != null) {
                require(tools.size() == 1 && operation == Operation.COLLECT, "a discharge range requires one bucket tool");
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
            int leftWing = -1, rightWing = -1;
            if (operation == Operation.PLANT) {
                String[] wings = fields(planterLine, 2);
                leftWing = index(joints, wings[0]);
                rightWing = index(joints, wings[1]);
                require(leftWing >= 0 && rightWing >= 0 && leftWing != rightWing
                        && joints.get(leftWing).parent == jointIndex && joints.get(rightWing).parent == jointIndex
                        && joints.get(leftWing).axis == Axis.Z && joints.get(rightWing).axis == Axis.Z,
                        "planter wings must be distinct Z-axis children of the lift joint");
                require(primary.isWorkingAngle(0), "planter lift must work at its zero rest position");
            } else {
                require(planterLine == null, "ConstructionPlanter requires a plant tool");
            }
            Layout layout = drilling ? Layout.DRILL : controlLines.isEmpty() ? Layout.DIRECT
                    : Layout.valueOf(fields(controlLines.get(0), CONTROL_AXES + 1)[0].toUpperCase(Locale.ROOT));
            require(drilling || layout != Layout.DRILL, "drill layouts require drill tools");
            int[] rotaryDrive = readRotaryDrive(joints, tools, layout);
            int[][][] controls = readControls(joints, tools, stabilizer, layout);
            String[][] directions = new String[joints.size()][2];
            for (String line : directionLines) {
                String[] names = fields(line, 3);
                int index = index(joints, names[0]);
                require(index >= 0 && directions[index][0] == null && names[1].matches("[a-z0-9_]+")
                        && names[2].matches("[a-z0-9_]+"), "invalid or repeated directions for " + names[0]);
                directions[index][0] = names[1];
                directions[index][1] = names[2];
            }
            MCH_ConstructionDefinition definition = new MCH_ConstructionDefinition(joints, tools, materials, cab,
                    receiver, dischargeMin, dischargeMax, harvester, stabilizer, steeringJoint, leftWing, rightWing,
                    layout, controls, rotaryDrive, directions);
            for (int[][] group : controls) {
                for (int[] bank : group) {
                    for (int axis : bank) {
                        require(axis == 0 || definition.manualJoint(Math.abs(axis) - 1),
                                "control bank assigns an automatic joint");
                    }
                }
            }
            return definition;
        }

        private int[] readRotaryDrive(List<Joint> joints, List<Tool> tools, Layout layout) {
            if (rotaryDriveLine == null) return new int[0];
            require(layout == Layout.BUCKET_WHEEL, "rotary drive requires a bucket-wheel layout");
            String[] names = rotaryDriveLine.trim().split("\\s*,\\s*", -1);
            require(names.length <= joints.size(), "too many rotary drive joints");
            int[] drive = new int[names.length];
            Set<Integer> assigned = new HashSet<>();
            for (int i = 0; i < names.length; ++i) {
                int joint = index(joints, names[i]);
                require(joint >= 0 && joints.get(joint).wraps() && assigned.add(joint),
                        "rotary drive needs distinct continuous joints");
                drive[i] = joint;
            }
            for (Tool tool : tools) {
                require(tool.operation == Operation.COLLECT && tool.joint == drive[0],
                        "rotary drive tools must be collecting edges on its first joint");
            }
            return drive;
        }

        private int[][][] readControls(List<Joint> joints, List<Tool> tools, int stabilizer, Layout layout) {
            if (controlLines.isEmpty()) return new int[0][][];
            boolean drilling = stabilizer >= 0;
            boolean excavator = layout == Layout.EXCAVATOR;
            require(!excavator || controlLines.size() == 1, "expected a single excavator control bank");
            List<List<int[]>> banks = new ArrayList<>();
            for (int i = 0; i < (drilling ? tools.size() + 1 : 1); ++i) banks.add(new ArrayList<>());
            for (String line : controlLines) {
                String[] fields = fields(line, CONTROL_AXES + 1);
                int group = 0;
                if (drilling) {
                    while (group < tools.size() && !fields[0].equals("drill_" + tools.get(group).label)) ++group;
                    require(group < tools.size() || "stabilizers".equals(fields[0]), "unknown drill control group " + fields[0]);
                } else {
                    require(fields[0].equals(layout.name().toLowerCase(Locale.ROOT)), "invalid control pattern " + fields[0]);
                }
                int[] axes = new int[CONTROL_AXES];
                Set<Integer> assigned = new HashSet<>();
                for (int axis = 0; axis < axes.length; ++axis) {
                    String name = fields[axis + 1];
                    if ("-".equals(name) && !excavator) continue;
                    boolean inverted = name.startsWith("-");
                    int joint = index(joints, inverted ? name.substring(1) : name);
                    require(joint >= 0 && assigned.add(joint), "invalid or repeated control joint " + name);
                    if (drilling) {
                        int member = group < tools.size() ? tools.get(group).joint : stabilizer;
                        while (member >= 0 && member != joint) member = joints.get(member).parent;
                        require(member == joint, "control joint is outside its drill group " + name);
                    }
                    axes[axis] = (joint + 1) * (inverted ? -1 : 1);
                }
                require(!assigned.isEmpty(), "empty control bank");
                banks.get(group).add(axes);
            }
            int[][][] result = new int[banks.size()][][];
            for (int i = 0; i < banks.size(); ++i) result[i] = banks.get(i).toArray(new int[0][]);
            return result;
        }

        private Tool readTool(List<Joint> joints, String line) {
            String[] s = line.trim().split("\\s*,\\s*", -1);
            require(s.length >= 2, "missing tool attachment");
            Operation operation = Operation.valueOf(s[0].toUpperCase(Locale.ROOT));
            int jointIndex = index(joints, s[1]);
            require(jointIndex >= 0, "unknown tool joint " + s[1]);
            Joint joint = joints.get(jointIndex);
            if (operation == Operation.ARTICULATE) {
                require(s.length == 2, "articulation takes only a reference joint");
                return new Tool(operation, jointIndex, joint.pivot, 0, 0, 0, 0);
            }
            if (operation == Operation.DRILL) {
                require(s.length == 8, "expected eight drill fields");
                int spindle = index(joints, s[5]);
                require(joint.axis == Axis.TZ && joint.min == 0 && joint.max > 0 && joint.rate > 0 && spindle >= 0
                        && joints.get(spindle).parent == jointIndex && joints.get(spindle).axis == Axis.Z
                        && joints.get(spindle).wraps(), "drill needs a positive TZ feed with a continuous Z spindle child");
                require(s[7].matches("[a-z0-9_]+"), "invalid drill label " + s[7]);
                return new Tool(operation, jointIndex, point(s, 2), 0, joint.max, 0,
                        number(s[6], 0, 100), spindle, s[7]);
            }
            require(s.length == 9 || s.length == 10, "expected nine tool fields or the legacy depth field");
            float min = number(s[5], joint.min, joint.max);
            float max = number(s[6], min, joint.max);
            float maxWidth = operation == Operation.AGRICULTURE ? 40 : operation == Operation.PLANT ? 16 : 8;
            float width = number(s[7], 0.1F, maxWidth);
            // Legacy definitions may still supply scan depth. Work now requires edge contact.
            if (s.length == 10) {
                int depth = Integer.parseInt(s[8]);
                require(depth >= 0 && depth <= 2, "legacy tool depth must be 0 to 2");
            }
            return new Tool(operation, jointIndex, point(s, 2), min, max, width, number(s[s.length - 1], 0, 10));
        }

        private Vec3 point(String[] values, int start) {
            return Vec3.createVectorHelper(number(values[start], -reach, reach), number(values[start + 1], -reach, reach),
                    number(values[start + 2], -reach, reach));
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

    private static float number(String value, float min, float max) {
        float result = Float.parseFloat(value);
        require(Float.isFinite(result) && result >= min && result <= max, "out-of-range value " + value);
        return result;
    }

    private static void require(boolean condition, String reason) {
        if (!condition) throw new IllegalArgumentException("Construction equipment: " + reason);
    }
}
