package mcheli.particles;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import java.util.Random;
import mcheli.network.packets.PacketLineChargeEffect;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;

@SideOnly(Side.CLIENT)
public final class MCH_LineChargeEffects {
    private MCH_LineChargeEffects() {}

    public static void spawn(World world, int chargeId, double[] positions, float fireballSize, float smokeSize, int smokeDensity) {
        Minecraft client = Minecraft.getMinecraft();
        Entity viewer = client.renderViewEntity;
        if (client.theWorld != world || viewer == null) return;

        Random random = new Random();
        for (int i = 0; i < positions.length; i += 3) {
            double x = positions[i];
            double y = positions[i + 1];
            double z = positions[i + 2];
            double distanceSq = viewer.getDistanceSq(x, y, z);
            if (distanceSq > PacketLineChargeEffect.VIEW_DISTANCE * PacketLineChargeEffect.VIEW_DISTANCE) continue;
            random.setSeed(31L * chargeId + i);

            // Reuse the fullbright explosion flipbook with overlapping, warm-colored fireballs.
            float diameter = fireballSize * (0.95F + random.nextFloat() * 0.22F);
            MCH_ParticlesUtil.spawnParticleExplode(world, x, y + diameter * 0.29D, z, diameter / 4.0F,
                    1.0F, 0.50F + random.nextFloat() * 0.21F, 0.16F, 1.0F, 11 + random.nextInt(5));

            int puffs = Math.min(smokeDensity, distanceSq > 14400.0D ? 1 : distanceSq > 6400.0D ? 2 : 4);
            for (int puff = 0; puff < puffs; ++puff) {
                boolean groundCloud = puff == 0;
                double offsetX = random.nextDouble() - 0.5D;
                double offsetZ = random.nextDouble() - 0.5D;
                double height = smokeSize * (groundCloud ? 0.12D : 0.38D + random.nextDouble() * 0.26D);
                MCH_ParticleParam smoke = new MCH_ParticleParam(world, "Smoke", x + offsetX * 3.0D, y + height, z + offsetZ * 3.0D,
                        offsetX * 0.14D, groundCloud ? 0.08D : 0.11D + random.nextDouble() * 0.09D, offsetZ * 0.14D,
                        smokeSize * (groundCloud ? 4.5F : 3.0F + random.nextFloat()));
                float gray = groundCloud ? 0.32F : 0.57F + random.nextFloat() * 0.22F;
                smoke.setColor(groundCloud ? 0.80F : 0.96F, gray + 0.06F, gray + 0.025F, gray);
                smoke.age = 48 + random.nextInt(27);
                smoke.diffusible = !groundCloud;
                smoke.motionYUpAge = 0.28F;
                MCH_ParticlesUtil.spawnParticle(smoke);
            }
        }
    }
}
