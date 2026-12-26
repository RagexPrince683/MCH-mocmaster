package mcheli.wrapper.modelloader;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import javax.imageio.ImageIO;
import mcheli.lod.MCH_VehicleLODRenderPass;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.ITextureObject;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.resources.IResourceManagerReloadListener;
import net.minecraft.client.resources.IReloadableResourceManager;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

/** Splits vehicle draws using the atlas actually used by the MQO or OBJ model. */
@SideOnly(Side.CLIENT)
public final class W_VehicleModelTransparency implements AutoCloseable {
   private static final int SOLID = 0;
   private static final int MIXED = 1;
   private static final int GLASS = 2;
   private static final int BACKED_GLASS = 3;
   private static final int DUPLICATE = 4;
   private static final int PASS_STATE = GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
         | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_POLYGON_BIT;
   private static final FloatBuffer MATRIX = BufferUtils.createFloatBuffer(16);
   private static final FloatBuffer COLOR = BufferUtils.createFloatBuffer(16);
   private static final Map<ResourceLocation, Atlas> ATLASES = new HashMap<>();
   private static final Atlas OPAQUE = new Atlas();
   private static W_VehicleModelTransparency active;

   private final W_VehicleModelTransparency previous = active;
   private final List<Pane> panes = new ArrayList<>();
   private Atlas atlas = OPAQUE;
   private int texture;
   private boolean overlay;

   public W_VehicleModelTransparency() {
      active = this;
   }

   public static void register() {
      IResourceManager resources = Minecraft.getMinecraft().getResourceManager();
      if (resources instanceof IReloadableResourceManager) {
         ((IReloadableResourceManager)resources).registerReloadListener(ignored -> ATLASES.clear());
      }
   }

   public static void bindAtlas(ResourceLocation source, ResourceLocation bound) {
      if (active == null) return;
      if (bound == null) {
         active.atlas = OPAQUE;
         active.texture = 0;
         return;
      }
      Minecraft mc = Minecraft.getMinecraft();
      ITextureObject texture = mc.getTextureManager().getTexture(bound);
      active.texture = texture == null ? 0 : texture.getGlTextureId();
      active.atlas = active.texture == 0 ? OPAQUE
            : ATLASES.computeIfAbsent(bound, key -> readAtlas(mc, source, texture));
   }

   public static boolean setOverlay(boolean overlay) {
      if (active == null) return false;
      boolean previous = active.overlay;
      active.overlay = overlay;
      return previous;
   }

   static boolean render(W_GroupObject group) {
      return active != null && active.atlas != OPAQUE && active.draw(group);
   }

   private boolean draw(W_GroupObject group) {
      Layout layout = atlas.layouts.get(group);
      if (layout == null || layout.revision != group.getTextureCoordinateRevision()) {
         layout = new Layout(atlas, group);
         atlas.layouts.put(group, layout);
      }
      if (!layout.hasTranslucent) return false;

      for (FaceRange range : layout.ranges) {
         if (range.kind == SOLID || (overlay && range.kind == MIXED)) {
            group.renderRange(range.first, range.end);
         }
      }
      if (overlay) return true;

      if (layout.hasMixed) {
         GL11.glPushAttrib(PASS_STATE);
         try {
            setAlphaPass(true);
            for (FaceRange range : layout.ranges) {
               if (range.kind == MIXED) group.renderRange(range.first, range.end);
            }
         } finally {
            resetAlphaPass();
            GL11.glPopAttrib();
         }
      }

      Pose pose = new Pose(group, texture);
      for (FaceRange range : layout.ranges) {
         if (range.kind == SOLID || range.kind == DUPLICATE) continue;
         for (int face = range.first; face < range.end; ++face) {
            panes.add(new Pane(pose, face, layout.centers, range.kind));
         }
      }
      return true;
   }

   public void drawTranslucent() {
      if (panes.isEmpty()) return;
      Collections.sort(panes, Comparator.comparingDouble(pane -> pane.depth));
      int oldTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
      int oldMatrixMode = GL11.glGetInteger(GL11.GL_MATRIX_MODE);
      boolean lod = MCH_VehicleLODRenderPass.isActive();
      int oldTrackClip = lod ? MCH_VehicleLODRenderPass.getTrackClip() : 0;
      float oldLightX = OpenGlHelper.lastBrightnessX, oldLightY = OpenGlHelper.lastBrightnessY;
      GL11.glPushAttrib(PASS_STATE | GL11.GL_CURRENT_BIT);
      GL11.glMatrixMode(GL11.GL_MODELVIEW);
      GL11.glPushMatrix();
      try {
         GL11.glEnable(GL11.GL_DEPTH_TEST);
         GL11.glDepthMask(false);
         GL11.glEnable(GL11.GL_BLEND);
         GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
         setAlphaPass(false);
         Pose pose = null;
         for (int i = 0; i < panes.size();) {
            Pane pane = panes.get(i++);
            if (pose != pane.pose) {
               pose = pane.pose;
               MATRIX.clear();
               MATRIX.put(pose.matrix).flip();
               GL11.glLoadMatrix(MATRIX);
               GL11.glBindTexture(GL11.GL_TEXTURE_2D, pose.texture);
               GL11.glColor4f(pose.red, pose.green, pose.blue, pose.alpha);
               OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, pose.lightX, pose.lightY);
               if(lod && MCH_VehicleLODRenderPass.getTrackClip() != pose.trackClip) {
                  MCH_VehicleLODRenderPass.setTrackClip(pose.trackClip);
               }
            }
            if (pane.twoSided) GL11.glDisable(GL11.GL_CULL_FACE);
            else if (pane.backed || pose.cull) GL11.glEnable(GL11.GL_CULL_FACE);
            else GL11.glDisable(GL11.GL_CULL_FACE);
            int end = pane.face + 1;
            while (i < panes.size()) {
               Pane next = panes.get(i);
               if (next.pose != pose || next.face != end || next.twoSided != pane.twoSided
                     || next.backed != pane.backed) break;
               ++end;
               ++i;
            }
            pose.group.renderRange(pane.face, end);
         }
      } finally {
         resetAlphaPass();
         if(lod && MCH_VehicleLODRenderPass.getTrackClip() != oldTrackClip) {
            MCH_VehicleLODRenderPass.setTrackClip(oldTrackClip);
         }
         GL11.glPopMatrix();
         GL11.glMatrixMode(oldMatrixMode);
         GL11.glPopAttrib();
         GL11.glBindTexture(GL11.GL_TEXTURE_2D, oldTexture);
         OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, oldLightX, oldLightY);
      }
   }

   private static void setAlphaPass(boolean solid) {
      if (MCH_VehicleLODRenderPass.isActive()) {
         MCH_VehicleLODRenderPass.setAlphaPass(solid ? 1 : 2);
      } else {
         GL11.glEnable(GL11.GL_ALPHA_TEST);
         GL11.glAlphaFunc(solid ? GL11.GL_GEQUAL : GL11.GL_LESS, 1.0F);
      }
   }

   private static void resetAlphaPass() {
      if (MCH_VehicleLODRenderPass.isActive()) MCH_VehicleLODRenderPass.setAlphaPass(0);
   }

   @Override
   public void close() {
      active = previous;
   }

   private static Atlas readAtlas(Minecraft mc, ResourceLocation source, ITextureObject texture) {
      try (InputStream stream = mc.getResourceManager().getResource(source).getInputStream()) {
         BufferedImage image = ImageIO.read(stream);
         if (image == null || !image.getColorModel().hasAlpha()) return OPAQUE;
         int width = image.getWidth();
         int height = image.getHeight();
         int[] pixels = texture instanceof DynamicTexture ? ((DynamicTexture)texture).getTextureData()
               : image.getRGB(0, 0, width, height, null, 0, width);
         return Atlas.read(width, height, pixels);
      } catch (IOException ignored) {
         return OPAQUE;
      }
   }

   private static final class Atlas {
      final int width, height;
      final BitSet[] fractional;
      final BitSet[] opaque;
      final Map<W_GroupObject, Layout> layouts = new WeakHashMap<>();

      Atlas() {
         this(0, 0, null, null);
      }

      Atlas(int width, int height, BitSet[] fractional, BitSet[] opaque) {
         this.width = width;
         this.height = height;
         this.fractional = fractional;
         this.opaque = opaque;
      }

      static Atlas read(int width, int height, int[] pixels) {
         if (pixels.length < width * height) return OPAQUE;
         BitSet[] fractional = new BitSet[height];
         BitSet[] opaque = new BitSet[height];
         boolean hasFractional = false;
         for (int y = 0; y < height; ++y) {
            fractional[y] = new BitSet(width);
            opaque[y] = new BitSet(width);
            for (int x = 0; x < width; ++x) {
               int alpha = pixels[y * width + x] >>> 24;
               if (alpha == 255) opaque[y].set(x);
               else if (alpha != 0) fractional[y].set(x);
            }
            hasFractional |= !fractional[y].isEmpty();
         }
         return hasFractional ? new Atlas(width, height, fractional, opaque) : OPAQUE;
      }

      int kind(float minU, float minV, float maxU, float maxV) {
         // Expand to the adjacent taps used by linear filtering. A bounding rectangle is
         // conservative for UV triangles, so mixed faces are also split by fragment alpha.
         int x = (int)Math.floor(minU * width - 0.5F);
         int y = (int)Math.floor(minV * height - 0.5F);
         int xEnd = (int)Math.floor(maxU * width + 0.5F);
         int yEnd = (int)Math.floor(maxV * height + 0.5F);
         int columns = (int)Math.min(width, (long)xEnd - x + 1);
         int rows = (int)Math.min(height, (long)yEnd - y + 1);
         x = Math.floorMod(x, width);
         y = Math.floorMod(y, height);
         if (!hasAlpha(fractional, x, y, columns, rows)) return SOLID;
         return hasAlpha(opaque, x, y, columns, rows) ? MIXED : GLASS;
      }

      private boolean hasAlpha(BitSet[] mask, int x, int y, int columns, int rows) {
         int firstWidth = Math.min(columns, width - x);
         for (int row = 0; row < rows; ++row) {
            BitSet line = mask[y];
            int first = line.nextSetBit(x);
            if (first >= 0 && first < x + firstWidth) return true;
            if (columns > firstWidth) {
               int wrapped = line.nextSetBit(0);
               if (wrapped >= 0 && wrapped < columns - firstWidth) return true;
            }
            if (++y == height) y = 0;
         }
         return false;
      }
   }

   private static final class Layout {
      final int revision;
      final byte[] kind;
      final float[] centers;
      final boolean hasTranslucent;
      final boolean hasMixed;
      final List<FaceRange> ranges;

      Layout(Atlas atlas, W_GroupObject group) {
         revision = group.getTextureCoordinateRevision();
         kind = new byte[group.getFaceCount()];
         boolean translucent = false;
         for (int face = 0; face < kind.length; ++face) {
            int start = group.getFaceFirstVertex(face);
            int end = start + group.getFaceVertexCount(face);
            float minU = group.getTextureU(start), maxU = minU;
            float minV = group.getTextureV(start), maxV = minV;
            for (int i = start + 1; i < end; ++i) {
               minU = Math.min(minU, group.getTextureU(i));
               maxU = Math.max(maxU, group.getTextureU(i));
               minV = Math.min(minV, group.getTextureV(i));
               maxV = Math.max(maxV, group.getTextureV(i));
            }
            kind[face] = (byte)atlas.kind(minU, minV, maxU, maxV);
            translucent |= kind[face] != SOLID;
         }
         hasTranslucent = translucent;
         if (hasTranslucent) resolveCoincidentFaces(group);
         ranges = hasTranslucent ? new ArrayList<>() : Collections.emptyList();
         boolean mixed = false;
         int first = 0;
         while (hasTranslucent && first < kind.length) {
            int end = first + 1;
            while (end < kind.length && kind[end] == kind[first]) ++end;
            ranges.add(new FaceRange(first, end, kind[first]));
            mixed |= kind[first] == MIXED;
            first = end;
         }
         hasMixed = mixed;
         centers = hasTranslucent ? new float[kind.length * 3] : null;
         for (int face = 0; hasTranslucent && face < kind.length; ++face) {
            if (kind[face] == SOLID || kind[face] == DUPLICATE) continue;
            int start = group.getFaceFirstVertex(face);
            int count = group.getFaceVertexCount(face);
            int offset = face * 3;
            for (int i = start; i < start + count; ++i) {
               centers[offset] += group.getVertexX(i) / count;
               centers[offset + 1] += group.getVertexY(i) / count;
               centers[offset + 2] += group.getVertexZ(i) / count;
            }
         }
      }

      private void resolveCoincidentFaces(W_GroupObject group) {
         // Old packs can provide an inside and an outside surface on the same plane,
         // with distinct UVs. Keep those sides culled so each sightline blends once.
         Map<Integer, List<Integer>> positions = new HashMap<>();
         for (int face = 0; face < kind.length; ++face) {
            if (kind[face] == SOLID) continue;
            int start = group.getFaceFirstVertex(face);
            int count = group.getFaceVertexCount(face);
            int key = count;
            for (int i = start; i < start + count; ++i) {
               key += 31 * (31 * Float.floatToIntBits(group.getVertexX(i)) + Float.floatToIntBits(group.getVertexY(i)))
                     + Float.floatToIntBits(group.getVertexZ(i));
            }
            List<Integer> coincident = positions.computeIfAbsent(key, ignored -> new ArrayList<>());
            for (int other : coincident) {
               if (matches(group, face, other, 1)) {
                  kind[face] = DUPLICATE;
                  break;
               }
               if (matches(group, face, other, -1)) {
                  if (kind[face] == GLASS) kind[face] = BACKED_GLASS;
                  if (kind[other] == GLASS) kind[other] = BACKED_GLASS;
               }
            }
            if (kind[face] != DUPLICATE) coincident.add(face);
         }
      }

      private static boolean matches(W_GroupObject group, int face, int other, int direction) {
         int start = group.getFaceFirstVertex(face);
         int otherStart = group.getFaceFirstVertex(other);
         int count = group.getFaceVertexCount(face);
         if (count != group.getFaceVertexCount(other)) return false;
         for (int shift = 0; shift < count; ++shift) {
            int i = 0;
            while (i < count) {
               int a = start + i;
               int b = otherStart + (shift + i * direction + count) % count;
               if (group.getVertexX(a) != group.getVertexX(b) || group.getVertexY(a) != group.getVertexY(b)
                     || group.getVertexZ(a) != group.getVertexZ(b)) break;
               if (direction == 1 && (group.getTextureU(a) != group.getTextureU(b)
                     || group.getTextureV(a) != group.getTextureV(b))) break;
               ++i;
            }
            if (i == count) return true;
         }
         return false;
      }
   }

   private static final class FaceRange {
      final int first, end, kind;

      FaceRange(int first, int end, int kind) {
         this.first = first;
         this.end = end;
         this.kind = kind;
      }
   }

   private static final class Pose {
      final W_GroupObject group;
      final int texture;
      final int trackClip = MCH_VehicleLODRenderPass.isActive() ? MCH_VehicleLODRenderPass.getTrackClip() : 0;
      final float[] matrix = new float[16];
      final float red, green, blue, alpha;
      final float lightX = OpenGlHelper.lastBrightnessX, lightY = OpenGlHelper.lastBrightnessY;
      final boolean cull;

      Pose(W_GroupObject group, int texture) {
         this.group = group;
         this.texture = texture;
         MATRIX.clear();
         GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, MATRIX);
         MATRIX.get(matrix);
         COLOR.clear();
         GL11.glGetFloat(GL11.GL_CURRENT_COLOR, COLOR);
         red = COLOR.get(0);
         green = COLOR.get(1);
         blue = COLOR.get(2);
         alpha = COLOR.get(3);
         cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
      }
   }

   private static final class Pane {
      final Pose pose;
      final int face;
      final float depth;
      final boolean twoSided;
      final boolean backed;

      Pane(Pose pose, int face, float[] centers, int kind) {
         this.pose = pose;
         this.face = face;
         this.twoSided = kind == GLASS;
         this.backed = kind == BACKED_GLASS;
         int offset = face * 3;
         float[] matrix = pose.matrix;
         depth = matrix[2] * centers[offset] + matrix[6] * centers[offset + 1]
               + matrix[10] * centers[offset + 2] + matrix[14];
      }
   }
}
