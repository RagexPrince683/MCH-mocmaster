package mcheli.tank;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import mcheli.MCH_Lib;
import mcheli.aircraft.MCH_RenderBaseVehicle;
import mcheli.wrapper.modelloader.W_MetasequoiaObject;
import net.minecraftforge.client.model.IModelCustom;
import org.lwjgl.opengl.GL11;

/** Draws the normal tank model with configurable equipment groups posed in place. */
@SideOnly(Side.CLIENT)
final class MCH_ConstructionRender {
    private static final WeakHashMap<MCH_ConstructionDefinition, ModelParts> MODELS = new WeakHashMap<>();

    static boolean render(IModelCustom model, MCH_ConstructionEquipment equipment, float partial) {
        if (!(model instanceof W_MetasequoiaObject)) return false;
        ModelParts parts = MODELS.get(equipment.definition);
        if (parts == null || parts.source != model) {
            parts = new ModelParts((W_MetasequoiaObject)model, equipment.definition);
            MODELS.put(equipment.definition, parts);
        }
        if (parts.hull == null) return false;
        MCH_RenderBaseVehicle.renderBody(parts.hull);
        for (int i = 0; i < parts.groups.size(); ++i) {
            GL11.glPushMatrix();
            try {
                apply(equipment, i, partial);
                List<String> names = equipment.definition.joints.get(i).groups;
                for (int j = 0; j < names.size(); ++j) {
                    MCH_RenderBaseVehicle.renderPart(parts.groups.get(i).get(j), model, names.get(j));
                }
            } finally {
                GL11.glPopMatrix();
            }
        }
        return true;
    }

    static void renderCabGlass(IModelCustom model) {
        if (model instanceof W_MetasequoiaObject && ((W_MetasequoiaObject)model).containsPart("$construction_glass")) {
            GL11.glPushAttrib(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
            try {
                GL11.glEnable(GL11.GL_BLEND);
                GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
                GL11.glDepthMask(false);
                MCH_RenderBaseVehicle.renderPart(null, model, "construction_glass");
            } finally {
                GL11.glPopAttrib();
            }
        }
    }

    private static void apply(MCH_ConstructionEquipment equipment, int index, float partial) {
        MCH_ConstructionDefinition.Joint joint = equipment.definition.joints.get(index);
        if (joint.parent >= 0) apply(equipment, joint.parent, partial);
        float position = equipment.angle(index, partial);
        int axis = joint.axis.coordinate();
        if (joint.axis.linear()) {
            GL11.glTranslatef(axis == 0 ? position : 0, axis == 1 ? position : 0, axis == 2 ? position : 0);
            return;
        }
        GL11.glTranslated(joint.pivot.xCoord, joint.pivot.yCoord, joint.pivot.zCoord);
        GL11.glRotatef(position, axis == 0 ? 1 : 0, axis == 1 ? 1 : 0, axis == 2 ? 1 : 0);
        GL11.glTranslated(-joint.pivot.xCoord, -joint.pivot.yCoord, -joint.pivot.zCoord);
    }

    private static final class ModelParts {
        final W_MetasequoiaObject source;
        final List<List<W_MetasequoiaObject>> groups = new ArrayList<>();
        final W_MetasequoiaObject hull;

        ModelParts(W_MetasequoiaObject source, MCH_ConstructionDefinition definition) {
            this.source = source;
            List<?> names = source.getPartNames();
            W_MetasequoiaObject.GroupRange body = source.resolveGroupRange("$body");
            Set<String> expected = new HashSet<>();
            for (MCH_ConstructionDefinition.Joint joint : definition.joints) expected.addAll(joint.groups);
            int first = body == null ? -1 : body.end - expected.size();
            // Leave the full $body section available to inventory and distant rendering.
            // Only the normal vehicle renderer substitutes the individual posed groups.
            if (body == null || first <= body.start || !expected.equals(new HashSet<>(names.subList(first, body.end)))) {
                MCH_Lib.Log("Construction model requires its moving groups at the end of $body.", new Object[0]);
                hull = null;
                return;
            }
            hull = source.createViewExcluding(Collections.singleton(source.resolveGroupRange((String)names.get(first))));
            for (MCH_ConstructionDefinition.Joint joint : definition.joints) {
                List<W_MetasequoiaObject> objects = new ArrayList<>();
                for (String group : joint.groups) {
                    W_MetasequoiaObject object = source.createView(Collections.singleton(source.resolveGroupRange(group)));
                    if (object.getGroupCount() > 1) {
                        String next = (String)object.getPartNames().get(1);
                        object = object.createViewExcluding(Collections.singleton(object.resolveGroupRange(next)));
                    }
                    objects.add(object);
                }
                groups.add(objects);
            }
        }
    }
}
