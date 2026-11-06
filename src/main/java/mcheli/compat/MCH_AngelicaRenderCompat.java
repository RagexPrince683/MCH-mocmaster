package mcheli.compat;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import java.lang.reflect.Method;
import mcheli.MCH_Lib;

/** Optional render-pass query. Shadow geometry must never own a main-scene model. */
@SideOnly(Side.CLIENT)
public final class MCH_AngelicaRenderCompat {
    private static boolean initialized;
    private static Method shadowPass;

    private MCH_AngelicaRenderCompat() {}

    public static boolean isShadowPass() {
        if (!initialized) {
            initialized = true;
            if (Loader.isModLoaded("angelica")) {
                try {
                    shadowPass = Class.forName("net.coderbot.iris.shadows.ShadowRenderingState")
                        .getMethod("areShadowsCurrentlyBeingRendered");
                } catch (ReflectiveOperationException | LinkageError failure) {
                    unavailable(failure);
                }
            }
        }
        if (shadowPass == null) return false;
        try {
            return Boolean.TRUE.equals(shadowPass.invoke(null));
        } catch (ReflectiveOperationException | LinkageError failure) {
            unavailable(failure);
            return false;
        }
    }

    private static void unavailable(Throwable failure) {
        shadowPass = null;
        MCH_Lib.Log("Angelica shadow-pass query unavailable: %s", failure.toString());
    }
}
