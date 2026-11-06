package mcheli.lod;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import mcheli.MCH_Lib;
import java.nio.FloatBuffer;
import mcheli.weapon.MCH_TargetGeometry;
import mcheli.weapon.MCH_TargetingServer;
import mcheli.weapon.MCH_WeaponBase;
import mcheli.weapon.MCH_WeaponTargetingPod;
import mcheli.tool.rangefinder.MCH_ItemRangeFinder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.entity.Entity;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.*;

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
    private static final float[] projectionMatrix=new float[16];
    private static final Field[] matrixFields=new Field[16];
    private static int queryFramebuffer;
    private static final FloatBuffer DEPTH=BufferUtils.createFloatBuffer(1);
    private static final FloatBuffer MODEL=BufferUtils.createFloatBuffer(16);
    private static World sampledWorld;
    private static Vec3 sampledPoint;
    private static long sampleTime,nextSample;
    private static boolean queryBroken;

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
                for(int col=0;col<4;++col)for(int row=0;row<4;++row) matrixFields[col*4+row]=matrix.getField("m"+row+col);
            }
            if (!present) { safe = true; return; }
            if (broken) return;
            if (!"DEFAULT".equals(String.valueOf(modeGet.invoke(modeField.get(null))))) { safe = true; return; }
            Object projection = projectionField.get(paramsField.get(null));
            int id = textureField.getInt(null);
            if (id <= 0) return;
            a = aField.getFloat(projection); b = bField.getFloat(projection);
            for(int i=0;i<16;++i)projectionMatrix[i]=matrixFields[i].getFloat(projection);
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

    /** One depth pixel, at most four times/second for active ranging/terrain pods. No DH writes. */
    public static void sampleTerrain(Minecraft mc,float partial) {
        long now=System.currentTimeMillis();
        if(now<nextSample)return;
        nextSample=now+250;
        sampledPoint=null;sampledWorld=null;
        if(queryBroken || mc.thePlayer==null || mc.renderViewEntity==null)return;
        MCH_WeaponBase weapon=MCH_TargetingServer.weapon(mc.thePlayer);
        boolean pod=weapon instanceof MCH_WeaponTargetingPod && (weapon.getInfo().target&64)!=0;
        if(!pod && (!MCH_ItemRangeFinder.canUse(mc.thePlayer)
            || !MCH_ItemRangeFinder.isUsingScope(mc.thePlayer)))return;
        capture();
        if(!safe || texture<=0)return;
        ContextCapabilities caps=GLContext.getCapabilities();
        boolean separate=caps.OpenGL30 || caps.GL_ARB_framebuffer_object;
        int draw=GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int read=separate?GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING):draw;
        int active=GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        int binding=GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D,texture);
            int width=GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D,0,GL11.GL_TEXTURE_WIDTH);
            int height=GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D,0,GL11.GL_TEXTURE_HEIGHT);
            if(width<=0 || height<=0)return;
            if(queryFramebuffer==0)queryFramebuffer=OpenGlHelper.func_153165_e();
            OpenGlHelper.func_153171_g(GL30.GL_FRAMEBUFFER,queryFramebuffer);
            OpenGlHelper.func_153188_a(GL30.GL_FRAMEBUFFER,GL30.GL_DEPTH_ATTACHMENT,
                GL11.GL_TEXTURE_2D,texture,0);
            GL11.glDrawBuffer(GL11.GL_NONE);
            GL11.glReadBuffer(GL11.GL_NONE);
            if(OpenGlHelper.func_153167_i(GL30.GL_FRAMEBUFFER)!=GL30.GL_FRAMEBUFFER_COMPLETE)
                throw new IllegalStateException("Incomplete DH depth query framebuffer");
            DEPTH.clear();GL11.glReadPixels(width/2,height/2,1,1,GL11.GL_DEPTH_COMPONENT,GL11.GL_FLOAT,DEPTH);
            float depth=DEPTH.get(0);
            if(!Float.isFinite(depth) || (reversed?depth<=0:depth>=1))return;
            MODEL.clear();GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX,MODEL);
            float[] model=new float[16];MODEL.get(model);
            double[] relative=MCH_TargetGeometry.unproject(depth,zero,
                2.0*(width/2+0.5)/width-1,2.0*(height/2+0.5)/height-1,model,projectionMatrix);
            if(relative==null)return;
            Entity camera=mc.renderViewEntity;
            sampledPoint=Vec3.createVectorHelper(
                camera.lastTickPosX+(camera.posX-camera.lastTickPosX)*partial+relative[0],
                camera.lastTickPosY+(camera.posY-camera.lastTickPosY)*partial+relative[1],
                camera.lastTickPosZ+(camera.posZ-camera.lastTickPosZ)*partial+relative[2]);
            sampledWorld=mc.theWorld;sampleTime=now;
        } catch(RuntimeException exception) {
            queryBroken=true;MCH_Lib.Log("DH depth ranging unavailable; using terrain repository: %s",exception.toString());
        } finally {
            OpenGlHelper.func_153171_g(separate?GL30.GL_DRAW_FRAMEBUFFER:GL30.GL_FRAMEBUFFER,draw);
            if(separate)OpenGlHelper.func_153171_g(GL30.GL_READ_FRAMEBUFFER,read);
            // Read/draw selectors belong to their framebuffer. Rebinding preserves
            // every shader MRT attachment; glDrawBuffer would collapse it to one.
            GL11.glBindTexture(GL11.GL_TEXTURE_2D,binding);
            GL13.glActiveTexture(active);
        }
    }

    public static Vec3 terrainPoint(World world,Vec3 origin,Vec3 direction,int range) {
        if(world!=sampledWorld || sampledPoint==null || System.currentTimeMillis()-sampleTime>300)return null;
        return MCH_TargetGeometry.acceptsEstimate(sampledPoint.xCoord-origin.xCoord,sampledPoint.yCoord-origin.yCoord,
            sampledPoint.zCoord-origin.zCoord,direction.xCoord,direction.yCoord,direction.zCoord,range)?sampledPoint:null;
    }

    public static void unload() {
        sampledWorld=null;sampledPoint=null;nextSample=0;
        if(queryFramebuffer!=0)OpenGlHelper.func_153174_h(queryFramebuffer);
        queryFramebuffer=0;
    }
}
