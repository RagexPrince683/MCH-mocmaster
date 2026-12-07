package mcheli.weapon;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import java.util.ArrayList;
import java.util.List;
import mcheli.wrapper.W_Render;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;
import org.lwjgl.opengl.GL11;

@SideOnly(Side.CLIENT)
public final class MCH_RenderLineCharge extends W_Render {
    private static final double RADIUS = 0.16D;
    private static final double[] CIRCLE = {1.0D, 0.0D, -1.0D, 0.0D, 1.0D};

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTick) {
        MCH_EntityLineCharge charge = (MCH_EntityLineCharge) entity;
        MCH_WeaponInfo info = charge.getWeaponInfo();
        List<Vec3> ground = charge.getRenderPath();
        if (charge.isDead || info == null || ground.isEmpty()) return;

        double distance = charge.getRenderDistance(partialTick);
        float airborne = charge.getLiftFraction(partialTick);
        Vec3 first = ground.get(0);
        Vec3 muzzle = charge.getRenderMuzzle(partialTick);
        Vec3 tether = Vec3.createVectorHelper(muzzle.xCoord - first.xCoord, muzzle.yCoord - first.yCoord, muzzle.zCoord - first.zCoord);
        double tetherLength = Math.max(MCH_EntityLineCharge.SAMPLE_INTERVAL, Math.min(14.0D, info.lineChargeLeadIn));
        double progress = distance / charge.getMaxDistance();
        double rise = Math.min(12.0D, Math.max(0.0D, -charge.rotationPitch) * 0.26D);
        double tipLift = rise * 4.0D * progress * (1.0D - progress) * airborne;
        List<Vec3> rope = new ArrayList<>(ground.size());
        rope.add(muzzle);
        for (int i = 1; i < ground.size(); ++i) {
            double along = i * MCH_EntityLineCharge.SAMPLE_INTERVAL;
            double before = along - MCH_EntityLineCharge.SAMPLE_INTERVAL;
            if (before >= distance) break;
            double fraction = Math.min(1.0D, (distance - before) / MCH_EntityLineCharge.SAMPLE_INTERVAL);
            Vec3 a = ground.get(i - 1);
            Vec3 b = ground.get(i);
            addSegment(rope, a, b, before, fraction, distance, tether, tetherLength, tipLift);
        }

        GL11.glPushMatrix();
        try {
            GL11.glTranslated(x, y, z);
            if (rope.size() > 1) renderRope(rope, charge, info.lineChargeTexture);
            Vec3 tip = rope.get(rope.size() - 1);
            GL11.glTranslated(tip.xCoord - charge.posX, tip.yCoord - charge.posY, tip.zCoord - charge.posZ);
            renderProjectile(info, charge.rotationYaw, charge.rotationPitch * airborne);
        } finally {
            GL11.glPopMatrix();
        }
    }

    private static Vec3 lift(Vec3 point, double along, double distance, Vec3 tether, double tetherLength, double tipLift) {
        double attachment = Math.max(0.0D, 1.0D - along / tetherLength);
        double lift = tipLift * Math.min(1.0D, along / Math.max(tetherLength, distance - 16.0D));
        return point.addVector(tether.xCoord * attachment, tether.yCoord * attachment + lift, tether.zCoord * attachment);
    }

    private static void addSegment(List<Vec3> rope, Vec3 a, Vec3 b, double before, double fraction,
                                   double distance, Vec3 tether, double tetherLength, double tipLift) {
        double step = b.yCoord - a.yCoord;
        if (Math.abs(step) > 0.15D) {
            // Put the riser on the lower side of the block boundary so a diagonal span cannot cut the corner.
            boolean ascending = step > 0.0D;
            double xBoundary = boundaryFraction(a.xCoord, b.xCoord);
            double zBoundary = boundaryFraction(a.zCoord, b.zCoord);
            double boundary = Double.isNaN(xBoundary) ? zBoundary : Double.isNaN(zBoundary) ? xBoundary
                    : ascending ? Math.min(xBoundary, zBoundary) : Math.max(xBoundary, zBoundary);
            double riser = Double.isNaN(boundary) ? 0.5D : boundary;
            riser = Math.max(0.01D, Math.min(0.99D, riser + (ascending ? -0.35D : 0.35D)));
            if (fraction > riser) {
                double along = before + riser * MCH_EntityLineCharge.SAMPLE_INTERVAL;
                rope.add(lift(interpolate(a, b, riser, a.yCoord), along, distance, tether, tetherLength, tipLift));
                rope.add(lift(interpolate(a, b, riser, b.yCoord), along, distance, tether, tetherLength, tipLift));
            }
            double along = before + fraction * MCH_EntityLineCharge.SAMPLE_INTERVAL;
            rope.add(lift(interpolate(a, b, fraction, fraction > riser ? b.yCoord : a.yCoord),
                    along, distance, tether, tetherLength, tipLift));
        } else {
            double along = before + fraction * MCH_EntityLineCharge.SAMPLE_INTERVAL;
            rope.add(lift(interpolate(a, b, fraction, a.yCoord + fraction * step), along, distance, tether, tetherLength, tipLift));
        }
    }

    private static double boundaryFraction(double a, double b) {
        int from = MathHelper.floor_double(a);
        int to = MathHelper.floor_double(b);
        return from == to ? Double.NaN : (Math.max(from, to) - a) / (b - a);
    }

    private static Vec3 interpolate(Vec3 a, Vec3 b, double fraction, double y) {
        return Vec3.createVectorHelper(a.xCoord + (b.xCoord - a.xCoord) * fraction, y,
                a.zCoord + (b.zCoord - a.zCoord) * fraction);
    }

    private void renderRope(List<Vec3> rope, MCH_EntityLineCharge charge, String texture) {
        bindTexture(new ResourceLocation(texture));
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT);
        try {
            GL11.glEnable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            Tessellator tessellator = Tessellator.instance;
            tessellator.startDrawingQuads();
            double radians = Math.toRadians(charge.rotationYaw);
            double sideX = Math.cos(radians);
            double sideZ = Math.sin(radians);
            Vec3 a = rope.get(0);
            Vec3 upA = ringUp(rope, 0, sideX, sideZ);
            double uA = 0.0D;
            for (int i = 1; i < rope.size(); ++i) {
                Vec3 b = rope.get(i);
                Vec3 upB = ringUp(rope, i, sideX, sideZ);
                double uB = uA + a.distanceTo(b) * 2.0D;
                for (int side = 0; side < 4; ++side) {
                    vertex(tessellator, charge, a, upA, side, sideX, sideZ, uA);
                    vertex(tessellator, charge, a, upA, side + 1, sideX, sideZ, uA);
                    vertex(tessellator, charge, b, upB, side + 1, sideX, sideZ, uB);
                    vertex(tessellator, charge, b, upB, side, sideX, sideZ, uB);
                }
                a = b;
                upA = upB;
                uA = uB;
            }
            tessellator.draw();
        } finally {
            GL11.glPopAttrib();
        }
    }

    private static Vec3 ringUp(List<Vec3> rope, int index, double sideX, double sideZ) {
        Vec3 before = rope.get(Math.max(0, index - 1));
        Vec3 after = rope.get(Math.min(rope.size() - 1, index + 1));
        Vec3 tangent = Vec3.createVectorHelper(after.xCoord - before.xCoord, after.yCoord - before.yCoord,
                after.zCoord - before.zCoord);
        return tangent.crossProduct(Vec3.createVectorHelper(sideX, 0.0D, sideZ)).normalize();
    }

    private static void vertex(Tessellator tessellator, MCH_EntityLineCharge charge, Vec3 center, Vec3 up, int side,
                               double sideX, double sideZ, double u) {
        double lateral = RADIUS * CIRCLE[side];
        double vertical = RADIUS * CIRCLE[(side + 3) % 4];
        tessellator.addVertexWithUV(center.xCoord - charge.posX + sideX * lateral + up.xCoord * vertical,
                center.yCoord - charge.posY + up.yCoord * vertical,
                center.zCoord - charge.posZ + sideZ * lateral + up.zCoord * vertical,
                u, side / 4.0D);
    }

    private void renderProjectile(MCH_WeaponInfo info, float yaw, float pitch) {
        MCH_BulletModel model = info.bulletModel != null ? info.bulletModel : MCH_DefaultBulletModels.Rocket;
        if (model == null) return;
        GL11.glPushMatrix();
        try {
            GL11.glRotatef(-yaw, 0.0F, 1.0F, 0.0F);
            GL11.glRotatef(pitch, 1.0F, 0.0F, 0.0F);
            bindTexture("textures/bullets/" + model.name + ".png");
            model.model.renderAll();
        } finally {
            GL11.glPopMatrix();
        }
    }
}
