package mcheli.wrapper.modelloader;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.OpenGlHelper;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.ARBVertexArrayObject;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GLContext;
import org.lwjgl.opengl.GL30;

/** A named model section. Faces exist only while a parser is building the section. */
@SideOnly(Side.CLIENT)
public class W_GroupObject {

   private static final int FLOATS_PER_VERTEX = 8;
   private static final int U_OFFSET = 0;
   private static final int V_OFFSET = 1;
   private static final int NORMAL_OFFSET = 2;
   private static final int POSITION_OFFSET = 5;
   // One render-thread, context-owned VAO. Each draw supplies its own retained buffer.
   private static int modelVertexArray;

   public String name;
   public ArrayList faces;
   public int glDrawingMode;

   private float[] geometry;
   private int[] faceVertexOffsets;
   private int vertexBufferId;
   private int vboUploadFloats;
   private boolean vboUnavailable;
   private boolean vboDirty;
   private int textureCoordinateRevision;

   public W_GroupObject() {
      this("");
   }

   public W_GroupObject(String name) {
      this(name, -1);
   }

   public W_GroupObject(String name, int glDrawingMode) {
      this.faces = new ArrayList();
      this.name = name;
      this.glDrawingMode = glDrawingMode;
   }

   /** Finalizes all faces into two group-sized primitive arrays and releases every face object. */
   public void finalizeGeometry() {
      if(this.faces == null) {
         return;
      }

      int faceCount = this.faces.size();
      int vertexCount = 0;
      for(Object object : this.faces) {
         vertexCount += ((W_Face)object).getVertexCount();
      }

      this.geometry = new float[vertexCount * FLOATS_PER_VERTEX];
      this.faceVertexOffsets = new int[faceCount + 1];
      FloatBuffer output = FloatBuffer.wrap(this.geometry);
      int faceIndex = 0;
      int offset = 0;
      for(Object object : this.faces) {
         W_Face face = (W_Face)object;
         this.faceVertexOffsets[faceIndex++] = offset;
         face.appendInterleaved(output);
         offset += face.getVertexCount();
      }
      this.faceVertexOffsets[faceCount] = offset;
      this.faces.clear();
      this.faces = null;
   }

   public int getFaceCount() {
      return this.faceVertexOffsets != null ? this.faceVertexOffsets.length - 1
            : this.faces != null ? this.faces.size() : 0;
   }

   public int getVertexCount() {
      if(this.geometry != null) {
         return this.geometry.length / FLOATS_PER_VERTEX;
      }
      int vertexCount = 0;
      if(this.faces != null) {
         for(Object object : this.faces) {
            vertexCount += ((W_Face)object).getVertexCount();
         }
      }
      return vertexCount;
   }

   public long getRetainedGeometryBytes() {
      long geometryBytes = this.geometry != null ? (long)this.geometry.length * 4L : 0L;
      long offsetBytes = this.faceVertexOffsets != null ? (long)this.faceVertexOffsets.length * 4L : 0L;
      return geometryBytes + offsetBytes;
   }

   public int getFaceVertexCount(int face) {
      return this.faceVertexOffsets[face + 1] - this.faceVertexOffsets[face];
   }

   public int getFaceFirstVertex(int face) {
      return this.faceVertexOffsets[face];
   }

   public float getVertexX(int vertex) { return this.geometry[vertex * FLOATS_PER_VERTEX + POSITION_OFFSET]; }
   public float getVertexY(int vertex) { return this.geometry[vertex * FLOATS_PER_VERTEX + POSITION_OFFSET + 1]; }
   public float getVertexZ(int vertex) { return this.geometry[vertex * FLOATS_PER_VERTEX + POSITION_OFFSET + 2]; }
   public float getTextureU(int vertex) { return this.geometry[vertex * FLOATS_PER_VERTEX + U_OFFSET]; }
   public float getTextureV(int vertex) { return this.geometry[vertex * FLOATS_PER_VERTEX + V_OFFSET]; }

   public void setTextureCoordinates(int vertex, float u, float v) {
      int base = vertex * FLOATS_PER_VERTEX;
      this.geometry[base + U_OFFSET] = u;
      this.geometry[base + V_OFFSET] = v;
      this.vboDirty = true;
      ++this.textureCoordinateRevision;
   }

   int getTextureCoordinateRevision() {
      return this.textureCoordinateRevision;
   }

   public void render() {
      if(this.geometry == null) this.finalizeGeometry();
      if(this.getFaceCount() == 0 || W_VehicleModelTransparency.render(this)) return;
      this.renderRange(0, this.getFaceCount());
   }

   /** Draws a group whose caller already owns the atlas and alpha state. */
   public void renderOpaque() {
      if(this.geometry == null) this.finalizeGeometry();
      if(this.getFaceCount() != 0) this.renderRange(0, this.getFaceCount());
   }

   public void releaseVbo() {
      if(this.vertexBufferId != 0) GL15.glDeleteBuffers(this.vertexBufferId);
      this.vertexBufferId = 0;
      this.vboUploadFloats = 0;
   }

   void renderRange(int firstFace, int endFace) {
      int firstVertex = this.faceVertexOffsets[firstFace];
      int vertices = this.faceVertexOffsets[endFace] - firstVertex;
      if(this.renderVehicleLOD(firstVertex, vertices) || this.renderVbo(firstVertex, vertices)) return;
      Tessellator tessellator = Tessellator.instance;
      tessellator.startDrawing(this.glDrawingMode);
      this.renderFaces(tessellator, firstFace, endFace - 1);
      tessellator.draw();
   }

   public void renderTransformed() {
      // The explicit pointer path draws with the current model-view state. Keep
      // the public transformed entry point without streaming each animated mesh.
      this.render();
   }

   private boolean renderVehicleLOD(int firstVertex, int vertices) {
      if(!mcheli.lod.MCH_VehicleLODRenderPass.isActive()) return false;
      int previousBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
      try {
         if(this.vboDirty || this.vertexBufferId == 0 || this.vboUploadFloats < this.geometry.length) this.createVbo();
         if(this.vertexBufferId == 0) return true;
         mcheli.lod.MCH_VehicleLODRenderPass.drawGroup(this.vertexBufferId, this.glDrawingMode, firstVertex, vertices);
      } finally { GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, previousBuffer); }
      return true;
   }

   private boolean renderVbo(int firstVertex, int vertices) {
      if(this.vboUnavailable || !GLContext.getCapabilities().OpenGL15) {
         return false;
      }
      int previousArrayBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
      boolean vaoSupported = GLContext.getCapabilities().OpenGL30
            || GLContext.getCapabilities().GL_ARB_vertex_array_object;
      int previousVertexArray = vaoSupported ? GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING) : 0;
      // This also restores Angelica's emulated client texture unit/vertex flags.
      // Querying GL_CLIENT_ACTIVE_TEXTURE is invalid in its core-profile context.
      GL11.glPushClientAttrib(GL11.GL_CLIENT_VERTEX_ARRAY_BIT);
      if(vaoSupported) {
         if(modelVertexArray == 0) {
            modelVertexArray = GLContext.getCapabilities().OpenGL30
                  ? GL30.glGenVertexArrays() : ARBVertexArrayObject.glGenVertexArrays();
         }
         bindVertexArray(modelVertexArray);
      }
      boolean rendered = false;
      try {
         if(this.geometry == null) {
            this.finalizeGeometry();
         }
         if(this.vboDirty && this.vertexBufferId != 0) {
            GL15.glDeleteBuffers(this.vertexBufferId);
            this.vertexBufferId = 0;
            this.vboUploadFloats = 0;
            this.vboDirty = false;
         }
         if(this.vertexBufferId == 0 || this.vboUploadFloats < this.geometry.length) {
            this.createVbo();
         }
         GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.vertexBufferId);
         // Angelica's glInterleavedArrays is a no-op while an external shader is
         // active. Explicit conventional pointers also let it supply extended
         // shader attributes without rebuilding or streaming our static mesh.
         OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit);
         GL11.glTexCoordPointer(2, GL11.GL_FLOAT, FLOATS_PER_VERTEX * 4, (long)U_OFFSET * 4);
         GL11.glNormalPointer(GL11.GL_FLOAT, FLOATS_PER_VERTEX * 4, (long)NORMAL_OFFSET * 4);
         GL11.glVertexPointer(3, GL11.GL_FLOAT, FLOATS_PER_VERTEX * 4, (long)POSITION_OFFSET * 4);
         GL11.glEnableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
         GL11.glEnableClientState(GL11.GL_NORMAL_ARRAY);
         GL11.glEnableClientState(GL11.GL_VERTEX_ARRAY);
         GL11.glDisableClientState(GL11.GL_COLOR_ARRAY);
         OpenGlHelper.setClientActiveTexture(OpenGlHelper.lightmapTexUnit);
         GL11.glDisableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
         OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit);
         GL11.glDrawArrays(this.glDrawingMode, firstVertex, vertices);
         rendered = true;
      } catch(RuntimeException failure) {
         this.vboUnavailable = true;
      } finally {
         if(vaoSupported) bindVertexArray(previousVertexArray);
         GL11.glPopClientAttrib();
         GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, previousArrayBuffer);
      }
      return rendered;
   }

   private static void bindVertexArray(int array) {
      if(GLContext.getCapabilities().OpenGL30) GL30.glBindVertexArray(array);
      else ARBVertexArrayObject.glBindVertexArray(array);
   }

   private void createVbo() {
      this.prepareVboChunk(Integer.MAX_VALUE);
   }

   /** Number of vertices still requiring a render-thread VBO upload. */
   public int getPendingVboVertices() {
      if(this.vboUnavailable || !GLContext.getCapabilities().OpenGL15) {
         return 0;
      }
      if(this.geometry == null) {
         this.finalizeGeometry();
      }
      if(this.geometry == null || this.geometry.length == 0) {
         return 0;
      }
      return (this.geometry.length - (this.vboDirty ? 0 : this.vboUploadFloats) + FLOATS_PER_VERTEX - 1)
            / FLOATS_PER_VERTEX;
   }

   /** True when rendering this group cannot trigger an on-demand VBO allocation/upload. */
   public boolean isVboReady() {
      if(this.vboUnavailable || !GLContext.getCapabilities().OpenGL15) {
         return true;
      }
      if(this.geometry == null) {
         this.finalizeGeometry();
      }
      return this.geometry == null || this.geometry.length == 0
            || (!this.vboDirty && this.vertexBufferId != 0 && this.vboUploadFloats >= this.geometry.length);
   }

   public boolean canUseVbo() {
      return !this.vboUnavailable && GLContext.getCapabilities().OpenGL15;
   }

   /** Uploads at most maxVertices and returns true when normal rendering will not build more VBO data. */
   public boolean prepareVboChunk(int maxVertices) {
      if(this.vboUnavailable || !GLContext.getCapabilities().OpenGL15) {
         return true;
      }
      if(this.geometry == null) {
         this.finalizeGeometry();
      }
      if(this.geometry == null || this.geometry.length == 0) {
         return true;
      }
      int previousArrayBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
      try {
         if(this.vboDirty && this.vertexBufferId != 0) {
            GL15.glDeleteBuffers(this.vertexBufferId);
            this.vertexBufferId = 0;
            this.vboUploadFloats = 0;
            this.vboDirty = false;
         }
         if(this.vertexBufferId == 0) {
            this.vertexBufferId = GL15.glGenBuffers();
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.vertexBufferId);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, (long)this.geometry.length * 4L, GL15.GL_STATIC_DRAW);
            // The allocated buffer reflects the current corrected geometry. Future UV changes
            // will set this flag again and restart the bounded upload from zero.
            this.vboDirty = false;
         } else {
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.vertexBufferId);
         }
         int remaining = this.geometry.length - this.vboUploadFloats;
         long requested = (long)Math.max(1, maxVertices) * FLOATS_PER_VERTEX;
         int count = (int)Math.min((long)remaining, requested);
         if(count > 0) {
            FloatBuffer upload = BufferUtils.createFloatBuffer(count);
            upload.put(this.geometry, this.vboUploadFloats, count).flip();
            GL15.glBufferSubData(GL15.GL_ARRAY_BUFFER, (long)this.vboUploadFloats * 4L, upload);
            this.vboUploadFloats += count;
         }
         return this.vboUploadFloats >= this.geometry.length;
      } catch(RuntimeException failure) {
         this.vboUnavailable = true;
         if(this.vertexBufferId != 0) GL15.glDeleteBuffers(this.vertexBufferId);
         this.vertexBufferId = 0;
         this.vboUploadFloats = 0;
         return true;
      } finally {
         GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, previousArrayBuffer);
      }
   }

   public void render(Tessellator tessellator) {
      this.renderFaces(tessellator, 0, this.getFaceCount() - 1);
   }

   public void renderFaces(Tessellator tessellator, int firstFace, int lastFace) {
      int from = Math.max(0, firstFace);
      int to = Math.min(lastFace, this.getFaceCount() - 1);
      if(this.faceVertexOffsets == null || this.geometry == null) {
         for(int face = from; face <= to; ++face) {
            ((W_Face)this.faces.get(face)).addFaceForRender(tessellator);
         }
         return;
      }
      for(int face = from; face <= to; ++face) {
         int firstVertex = this.faceVertexOffsets[face];
         int endVertex = this.faceVertexOffsets[face + 1];
         for(int vertex = firstVertex; vertex < endVertex; ++vertex) {
            int base = vertex * FLOATS_PER_VERTEX;
            tessellator.setNormal(this.geometry[base + NORMAL_OFFSET], this.geometry[base + NORMAL_OFFSET + 1], this.geometry[base + NORMAL_OFFSET + 2]);
            tessellator.addVertexWithUV(this.geometry[base + POSITION_OFFSET], this.geometry[base + POSITION_OFFSET + 1], this.geometry[base + POSITION_OFFSET + 2], this.geometry[base + U_OFFSET], this.geometry[base + V_OFFSET]);
         }
      }
   }
}
