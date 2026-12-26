package mcheli.lod;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import mcheli.MCH_Lib;
import net.minecraft.client.renderer.OpenGlHelper;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.*;

/** Late, isolated model pass with real depth against Minecraft and optional DH terrain. */
@SideOnly(Side.CLIENT)
public final class MCH_VehicleLODRenderPass implements AutoCloseable {
    private static int program, applyProgram, vertexArray, screenBuffer;
    private static int modelPosition, modelUv, applyPosition, applyUv;
    private static final java.util.Map<String, Integer> modelUniforms = new java.util.HashMap<String, Integer>();
    private static final java.util.Map<String, Integer> applyUniforms = new java.util.HashMap<String, Integer>();
    private static int framebuffer, colorTexture, depthTexture, mcDepthTexture, width, height;
    private static boolean failed, active, separateFramebuffers, vaoSupported;
    private static int trackClip;
    private static final FloatBuffer MATRIX = BufferUtils.createFloatBuffer(16);
    private static final FloatBuffer MODELVIEW = BufferUtils.createFloatBuffer(16);
    private static final FloatBuffer COLOR = BufferUtils.createFloatBuffer(16);
    private static final IntBuffer VIEWPORT = BufferUtils.createIntBuffer(16);
    private final int previousProgram, previousVertexArray, previousBuffer, matrixMode, activeTexture;
    private final int drawFramebuffer, readFramebuffer, drawBuffer;
    private final int x, y, w, h;
    private final int[] samplers;
    private final float mcA, mcB, lodA, lodB;

    private MCH_VehicleLODRenderPass(float[] projection, double far) {
        previousProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        previousVertexArray = vaoSupported ? GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING) : -1;
        previousBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        matrixMode = GL11.glGetInteger(GL11.GL_MATRIX_MODE);
        activeTexture = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        ContextCapabilities caps = GLContext.getCapabilities();
        samplers = caps.OpenGL33 || caps.GL_ARB_sampler_objects ? new int[4] : null;
        if(samplers != null) for(int unit=0; unit<4; ++unit) {
            GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
            samplers[unit] = GL11.glGetInteger(GL33.GL_SAMPLER_BINDING);
            ARBSamplerObjects.glBindSampler(unit, 0);
        }
        GL13.glActiveTexture(activeTexture);
        drawFramebuffer = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        readFramebuffer = separateFramebuffers ? GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING) : drawFramebuffer;
        drawBuffer = GL11.glGetInteger(GL20.GL_DRAW_BUFFER0);
        VIEWPORT.clear(); GL11.glGetInteger(GL11.GL_VIEWPORT, VIEWPORT);
        x = VIEWPORT.get(0); y = VIEWPORT.get(1); w = VIEWPORT.get(2); h = VIEWPORT.get(3);
        mcA = projection[10]; mcB = projection[14];
        double near = 1.0D;
        far = Math.max(far + 256.0D, 512.0D);
        float[] extended = projection.clone();
        extended[10] = lodA = (float)(-(far + near) / (far - near));
        extended[14] = lodB = (float)(-2.0D * far * near / (far - near));
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        if (!vaoSupported) GL11.glPushClientAttrib(GL11.GL_CLIENT_VERTEX_ARRAY_BIT);
        GL11.glMatrixMode(GL11.GL_PROJECTION); GL11.glPushMatrix();
        try {
            allocate(w, h);
            // Copy only depth; never replace or clear Minecraft/Angelica's attachments.
            bindFramebuffer(GL30.GL_READ_FRAMEBUFFER, drawFramebuffer);
            bindTexture(3, mcDepthTexture);
            GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, x, y, w, h);
            bindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
            GL11.glDrawBuffer(GL30.GL_COLOR_ATTACHMENT0);
            GL11.glViewport(0, 0, w, h);
            GL11.glDisable(GL11.GL_SCISSOR_TEST); GL11.glDisable(GL11.GL_STENCIL_TEST);
            GL11.glColorMask(true, true, true, true); GL11.glDepthMask(true);
            GL11.glClearColor(0.0F, 0.0F, 0.0F, 0.0F); GL11.glClearDepth(1.0D);
            GL11.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
            MATRIX.clear(); MATRIX.put(extended).flip(); GL11.glLoadMatrix(MATRIX);
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            GL20.glUseProgram(program);
            bindVertexArray(vertexArray);
            MATRIX.rewind(); GL20.glUniformMatrix4(location(program, "projection"), false, MATRIX);
            sampler(program, "baseTexture", 0); sampler(program, "lightTexture", 1);
            sampler(program, "dhDepth", 2); sampler(program, "mcDepth", 3);
            setAlphaPass(0);
            setTrackClip(0);
            GL20.glUniform2f(location(program, "mcProjection"), mcA, mcB);
            GL20.glUniform2f(location(program, "viewportSize"), w, h);
            GL20.glUniform1i(location(program, "hasDh"), MCH_VehicleLODDhCompat.depthTexture() > 0 ? 1 : 0);
            GL20.glUniform2f(location(program, "dhProjection"), MCH_VehicleLODDhCompat.depthA(), MCH_VehicleLODDhCompat.depthB());
            GL20.glUniform1i(location(program, "dhZeroToOne"), MCH_VehicleLODDhCompat.zeroToOne() ? 1 : 0);
            GL20.glUniform1i(location(program, "dhReverse"), MCH_VehicleLODDhCompat.reverse() ? 1 : 0);
            bindTexture(2, MCH_VehicleLODDhCompat.depthTexture()); GL13.glActiveTexture(GL13.GL_TEXTURE0);
            GL11.glEnable(GL11.GL_DEPTH_TEST); GL11.glDepthFunc(GL11.GL_LEQUAL); GL11.glDisable(GL11.GL_FOG);
            active = true;
        } catch (RuntimeException exception) { restore(); throw exception; }
    }

    public static MCH_VehicleLODRenderPass begin(MCH_VehicleLODProjection.Context context, double far) {
        if (!context.validProjection || !prepare()) return null;
        try { return new MCH_VehicleLODRenderPass(context.projection, far); }
        catch (RuntimeException exception) {
            failed = true; MCH_Lib.Log("Vehicle LOD render target unavailable: %s", exception.toString()); return null;
        }
    }

    public static boolean prepare() {
        if (failed) return false;
        if (program != 0) return true;
        try {
            ContextCapabilities caps = GLContext.getCapabilities();
            if (!caps.OpenGL20 || !caps.OpenGL15 || !OpenGlHelper.framebufferSupported) return false;
            separateFramebuffers = caps.OpenGL30 || caps.GL_ARB_framebuffer_object;
            vaoSupported = caps.OpenGL30 || caps.GL_ARB_vertex_array_object;
            program = createProgram("vehicle_lod"); applyProgram = createProgram("vehicle_lod_apply");
            // Angelica may add explicit layout qualifiers while upgrading GLSL.
            // The linked program, rather than a requested pre-link index, owns the layout.
            modelPosition = GL20.glGetAttribLocation(program, "lodPosition");
            modelUv = GL20.glGetAttribLocation(program, "lodUv");
            applyPosition = GL20.glGetAttribLocation(applyProgram, "lodPosition");
            applyUv = GL20.glGetAttribLocation(applyProgram, "lodUv");
            if (modelPosition < 0 || modelUv < 0 || applyPosition < 0 || applyUv < 0)
                throw new IllegalStateException("Vehicle shader vertex layout is incomplete");
            if (vaoSupported) vertexArray = GLContext.getCapabilities().OpenGL30
                ? GL30.glGenVertexArrays() : ARBVertexArrayObject.glGenVertexArrays();
            int old = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
            try {
                screenBuffer = GL15.glGenBuffers(); GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, screenBuffer);
                FloatBuffer vertices = BufferUtils.createFloatBuffer(15);
                vertices.put(new float[]{-1,-1,0,0,0, 3,-1,0,2,0, -1,3,0,0,2}).flip();
                GL15.glBufferData(GL15.GL_ARRAY_BUFFER, vertices, GL15.GL_STATIC_DRAW);
            } finally { GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, old); }
            return true;
        } catch (RuntimeException exception) {
            if (program != 0) GL20.glDeleteProgram(program);
            if (applyProgram != 0) GL20.glDeleteProgram(applyProgram);
            program = applyProgram = 0; modelUniforms.clear(); applyUniforms.clear(); failed = true;
            MCH_Lib.Log("Vehicle LOD depth shader unavailable: %s", exception.toString()); return false;
        }
    }

    private static void allocate(int w, int h) {
        if (framebuffer != 0 && width == w && height == h) return;
        releaseTargets(); width = w; height = h;
        colorTexture = texture(GL11.GL_RGBA8, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE);
        depthTexture = texture(GL14.GL_DEPTH_COMPONENT24, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT);
        mcDepthTexture = texture(GL14.GL_DEPTH_COMPONENT24, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT);
        framebuffer = OpenGlHelper.func_153165_e(); bindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, framebuffer);
        OpenGlHelper.func_153188_a(framebufferTarget(GL30.GL_DRAW_FRAMEBUFFER), GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, colorTexture, 0);
        OpenGlHelper.func_153188_a(framebufferTarget(GL30.GL_DRAW_FRAMEBUFFER), GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, depthTexture, 0);
        GL11.glDrawBuffer(GL30.GL_COLOR_ATTACHMENT0);
        if (OpenGlHelper.func_153167_i(framebufferTarget(GL30.GL_DRAW_FRAMEBUFFER)) != GL30.GL_FRAMEBUFFER_COMPLETE)
            throw new IllegalStateException("Incomplete vehicle LOD framebuffer");
    }
    private static int texture(int internal, int format, int type) {
        int id = GL11.glGenTextures(); bindTexture(0, id);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, internal, width, height, 0, format, type, (ByteBuffer)null);
        return id;
    }
    private static void releaseTargets() {
        if (framebuffer != 0) OpenGlHelper.func_153174_h(framebuffer);
        if (colorTexture != 0) GL11.glDeleteTextures(colorTexture);
        if (depthTexture != 0) GL11.glDeleteTextures(depthTexture);
        if (mcDepthTexture != 0) GL11.glDeleteTextures(mcDepthTexture);
        framebuffer = colorTexture = depthTexture = mcDepthTexture = 0;
    }
    /** Render-thread lifecycle hook; programs and the small VAO/VBO remain context-owned. */
    public static void unloadWorld() { if (!active) { releaseTargets(); MCH_VehicleLODDhCompat.unload(); } }
    public static boolean isActive() { return active; }

    public static void setAlphaPass(int pass) {
        GL20.glUniform1i(location(program, "alphaPass"), pass);
    }

    public static int getTrackClip() { return trackClip; }

    public static void setTrackClip(int side) {
        trackClip = side;
        GL20.glUniform1f(location(program, "trackClip"), side);
    }

    public static void drawGroup(int buffer, int mode, int firstVertex, int vertices) {
        // glGetFloat is intercepted by Angelica when it owns the legacy state.
        MODELVIEW.clear(); GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, MODELVIEW);
        GL20.glUniformMatrix4(location(program, "modelView"), false, MODELVIEW);
        COLOR.clear(); GL11.glGetFloat(GL11.GL_CURRENT_COLOR, COLOR);
        GL20.glUniform4f(location(program, "tint"), COLOR.get(0), COLOR.get(1), COLOR.get(2), COLOR.get(3));
        GL20.glUniform2f(location(program, "lightCoord"), (OpenGlHelper.lastBrightnessX + 8.0F) / 256.0F,
            (OpenGlHelper.lastBrightnessY + 8.0F) / 256.0F);
        pointers(buffer, 32, 20L, 0L, modelPosition, modelUv);
        GL14.glBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glDrawArrays(mode, firstVertex, vertices);
    }
    private static void pointers(int buffer, int stride, long position, long uv, int positionIndex, int uvIndex) {
        bindVertexArray(vertexArray); GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, buffer);
        GL20.glEnableVertexAttribArray(positionIndex); GL20.glEnableVertexAttribArray(uvIndex);
        GL20.glVertexAttribPointer(positionIndex, 3, GL11.GL_FLOAT, false, stride, position);
        GL20.glVertexAttribPointer(uvIndex, 2, GL11.GL_FLOAT, false, stride, uv);
    }

    @Override public void close() {
        active = false;
        try {
            bindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawFramebuffer);
            GL11.glDrawBuffer(drawBuffer); GL11.glViewport(x, y, w, h);
            GL20.glUseProgram(applyProgram);
            sampler(applyProgram, "vehicleColor", 0); sampler(applyProgram, "vehicleDepth", 1);
            sampler(applyProgram, "mcDepth", 3);
            GL20.glUniform2f(location(applyProgram, "mcProjection"), mcA, mcB);
            GL20.glUniform2f(location(applyProgram, "lodProjection"), lodA, lodB);
            bindTexture(3, mcDepthTexture); bindTexture(1, depthTexture); bindTexture(0, colorTexture);
            GL11.glDisable(GL11.GL_CULL_FACE); GL11.glDisable(GL11.GL_ALPHA_TEST); GL11.glDisable(GL11.GL_FOG);
            GL11.glEnable(GL11.GL_DEPTH_TEST); GL11.glDepthFunc(GL11.GL_LEQUAL); GL11.glDepthMask(true);
            GL11.glEnable(GL11.GL_BLEND); GL11.glBlendFunc(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
            pointers(screenBuffer, 20, 0L, 12L, applyPosition, applyUv); GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
        } finally { restore(); }
    }
    private void restore() {
        active = false;
        bindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawFramebuffer);
        bindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFramebuffer);
        GL11.glMatrixMode(GL11.GL_PROJECTION); GL11.glPopMatrix(); GL11.glPopAttrib();
        if (vaoSupported) bindVertexArray(previousVertexArray);
        else GL11.glPopClientAttrib(); GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, previousBuffer);
        GL20.glUseProgram(previousProgram); GL13.glActiveTexture(activeTexture); GL11.glMatrixMode(matrixMode);
        if(samplers != null) for(int unit=0; unit<4; ++unit) ARBSamplerObjects.glBindSampler(unit, samplers[unit]);
    }
    private static int framebufferTarget(int target) { return separateFramebuffers ? target : GL30.GL_FRAMEBUFFER; }
    private static void bindFramebuffer(int target, int id) { OpenGlHelper.func_153171_g(framebufferTarget(target), id); }
    private static void bindVertexArray(int id) {
        if (!vaoSupported) return;
        if (GLContext.getCapabilities().OpenGL30) GL30.glBindVertexArray(id);
        else ARBVertexArrayObject.glBindVertexArray(id);
    }
    private static void bindTexture(int unit, int texture) { GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit); GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture); }
    private static int location(int shader, String name) {
        java.util.Map<String, Integer> locations = shader == program ? modelUniforms : applyUniforms;
        Integer location = locations.get(name);
        if (location == null) { location = GL20.glGetUniformLocation(shader, name); locations.put(name, location); }
        return location;
    }
    private static void sampler(int shader, String name, int unit) { GL20.glUniform1i(location(shader, name), unit); }
    private static int createProgram(String name) {
        int vertex = compile(GL20.GL_VERTEX_SHADER, resource(name + ".vert")), fragment = 0, shader = 0;
        try {
            fragment = compile(GL20.GL_FRAGMENT_SHADER, resource(name + ".frag")); shader = GL20.glCreateProgram();
            GL20.glAttachShader(shader, vertex); GL20.glAttachShader(shader, fragment);
            GL20.glBindAttribLocation(shader, 0, "lodPosition"); GL20.glBindAttribLocation(shader, 2, "lodUv"); GL20.glLinkProgram(shader);
            if (GL20.glGetProgrami(shader, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) throw new IllegalStateException(GL20.glGetProgramInfoLog(shader, 4096));
            return shader;
        } catch (RuntimeException exception) { if (shader != 0) GL20.glDeleteProgram(shader); throw exception; }
        finally { GL20.glDeleteShader(vertex); if (fragment != 0) GL20.glDeleteShader(fragment); }
    }
    private static String resource(String name) {
        try (InputStream input = MCH_VehicleLODRenderPass.class.getResourceAsStream("/assets/mcheli/shaders/" + name)) {
            if (input == null) throw new IllegalStateException("Missing vehicle shader " + name);
            ByteArrayOutputStream output = new ByteArrayOutputStream(); byte[] buffer = new byte[2048]; int count;
            while ((count = input.read(buffer)) >= 0) output.write(buffer, 0, count);
            return new String(output.toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (java.io.IOException exception) { throw new IllegalStateException(exception); }
    }
    private static int compile(int type, String source) {
        int shader = GL20.glCreateShader(type); GL20.glShaderSource(shader, source); GL20.glCompileShader(shader);
        if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            String log = GL20.glGetShaderInfoLog(shader, 4096); GL20.glDeleteShader(shader); throw new IllegalStateException(log);
        }
        return shader;
    }
}
