package mcheli.lod;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import mcheli.MCH_Lib;

/** Optional, read-only adapter for DH Java 8 Edition's separate terrain depth. */
@SideOnly(Side.CLIENT)
public final class MCH_VehicleLODDhCompat {
    private static boolean initialized, present, broken, safe = true;
    private static Field paramsField, textureField, modeField, projectionField, aField, bField;
    private static Method modeGet, depthDirection, depthRange;
    private static Object proxy;
    private static int texture;
    private static float a, b;
    private static boolean reversed, zero;

    public static void beginFrame() { texture = 0; safe = !present; }

    /** Called after terrain passes, before RenderWorldLast. Never changes DH state. */
    public static void capture() {
        try {
            if (!initialized) {
                initialized = true;
                present = Loader.isModLoaded("distanthorizons");
                if (!present) { safe = true; return; }
                Class<?> api = Class.forName("com.seibel.distanthorizons.core.api.internal.ClientApi");
                paramsField = api.getDeclaredField("RENDER_PARAMS"); paramsField.setAccessible(true);
                Class<?> renderProxy = Class.forName("com.seibel.distanthorizons.core.render.DhApiRenderProxy");
                textureField = renderProxy.getField("activeOpenGlDhDepthTextureId");
                proxy = renderProxy.getField("INSTANCE").get(null);
                depthDirection = renderProxy.getMethod("getDepthDirection");
                depthRange = renderProxy.getMethod("getDepthRange");
                modeField = Class.forName("com.seibel.distanthorizons.core.config.Config$Client$Advanced$Debugging").getField("rendererMode");
                modeGet = modeField.get(null).getClass().getMethod("get");
                projectionField = paramsField.get(null).getClass().getField("dhProjectionMatrix");
                Class<?> matrix = projectionField.get(paramsField.get(null)).getClass();
                aField = matrix.getField("m22"); bField = matrix.getField("m23");
            }
            if (!present) { safe = true; return; }
            if (broken) return;
            if (!"DEFAULT".equals(String.valueOf(modeGet.invoke(modeField.get(null))))) { safe = true; return; }
            Object projection = projectionField.get(paramsField.get(null));
            int id = textureField.getInt(null);
            if (id <= 0) return;
            a = aField.getFloat(projection); b = bField.getFloat(projection);
            reversed = "REVERSE_Z".equals(String.valueOf(depthDirection.invoke(proxy)));
            zero = "ZERO_TO_POS_ONE".equals(String.valueOf(depthRange.invoke(proxy)));
            texture = id;
            safe = true;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
            broken = true;
            safe = false;
            MCH_Lib.Log("Vehicle LOD: unsupported DH depth interface; distant pass withheld to preserve terrain occlusion: %s", exception.toString());
        }
    }
    public static boolean isSafe() { return safe; }
    public static int depthTexture() { return texture; }
    public static float depthA() { return a; }
    public static float depthB() { return b; }
    public static boolean reverse() { return reversed; }
    public static boolean zeroToOne() { return zero; }
}
