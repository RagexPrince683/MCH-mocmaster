package mcheli.aircraft;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import mcheli.MCH_Config;
import mcheli.weapon.MCH_PacketProjectileTrace;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.entity.Entity;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import org.lwjgl.opengl.GL11;
import org.lwjgl.input.Keyboard;

/** TestMode view of the component metadata and the last server projectile contact. */
@SideOnly(Side.CLIENT)
public final class MCH_ComponentDebugHud {
   private static int page;
   private static boolean pageUp, pageDown;
   private static int lastVehicleId = -1;
   private static final Deque<MCH_PacketProjectileTrace> INCOMING = new ArrayDeque<>();
   private static final Map<Integer, RecentTrace> TRAJECTORIES = new LinkedHashMap<>();
   private static World world;
   private static MCH_PacketProjectileTrace latest;

   private static final class RecentTrace {
      final MCH_PacketProjectileTrace trace;
      final long expires;

      RecentTrace(MCH_PacketProjectileTrace trace, long expires) {
         this.trace = trace;
         this.expires = expires;
      }
   }

   private MCH_ComponentDebugHud() {}

   public static void receive(MCH_PacketProjectileTrace trace) {
      if(INCOMING.size() == 32) INCOMING.removeFirst();
      INCOMING.addLast(trace);
   }

   public static void drawTrajectories(Minecraft mc, float partial) {
      if(world != mc.theWorld || !MCH_Config.TestMode.prmBool) {
         world = mc.theWorld;
         TRAJECTORIES.clear();
         INCOMING.clear();
         latest = null;
      }
      if(!MCH_Config.TestMode.prmBool || world == null || mc.renderViewEntity == null) return;
      long now = System.nanoTime();
      TRAJECTORIES.values().removeIf(trace -> trace.expires <= now);
      MCH_PacketProjectileTrace packet;
      while((packet = INCOMING.poll()) != null) {
         if(packet.dimension != world.provider.dimensionId) continue;
         TRAJECTORIES.remove(packet.projectileId);
         if(TRAJECTORIES.size() == 8) TRAJECTORIES.remove(TRAJECTORIES.keySet().iterator().next());
         TRAJECTORIES.put(packet.projectileId, new RecentTrace(packet, now + 5_000_000_000L));
      }
      latest = null;
      if(TRAJECTORIES.isEmpty()) return;
      Entity view = mc.renderViewEntity;
      double x = view.lastTickPosX + (view.posX - view.lastTickPosX) * partial;
      double y = view.lastTickPosY + (view.posY - view.lastTickPosY) * partial;
      double z = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * partial;
      GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_LINE_BIT | GL11.GL_POINT_BIT);
      GL11.glDisable(GL11.GL_TEXTURE_2D);
      GL11.glDisable(GL11.GL_LIGHTING);
      GL11.glDisable(GL11.GL_DEPTH_TEST);
      GL11.glLineWidth(2.0F);
      GL11.glPointSize(5.0F);
      for(RecentTrace recent : TRAJECTORIES.values()) {
         latest = recent.trace;
         GL11.glColor3f(0.2F, 1.0F, 0.65F);
         GL11.glBegin(GL11.GL_LINE_STRIP);
         for(Vec3 p : latest.points) GL11.glVertex3d(p.xCoord - x, p.yCoord - y, p.zCoord - z);
         GL11.glEnd();
         GL11.glColor3f(0.85F, 0.45F, 1.0F);
         GL11.glBegin(GL11.GL_LINES);
         for(Vec3[] box : latest.boxes) {
            for(int i = 0; i < box.length; ++i) {
               for(int axis = 1; axis <= 4; axis <<= 1) {
                  if((i & axis) != 0) continue;
                  Vec3 a = box[i], b = box[i | axis];
                  GL11.glVertex3d(a.xCoord - x, a.yCoord - y, a.zCoord - z);
                  GL11.glVertex3d(b.xCoord - x, b.yCoord - y, b.zCoord - z);
               }
            }
         }
         GL11.glEnd();
         if(latest.collision != null) {
            Vec3 p = latest.collision;
            GL11.glColor3f(1.0F, 0.55F, 0.15F);
            GL11.glBegin(GL11.GL_POINTS);
            GL11.glVertex3d(p.xCoord - x, p.yCoord - y, p.zCoord - z);
            GL11.glEnd();
         }
      }
      GL11.glPopAttrib();
   }

   static int color(MCH_VehicleComponent component) {
      if(component == null) return 0xFFB440;
      switch(component.getType()) {
         case AMMO_RACK: return component.getHP() == 0 ? 0x916985 : 0xFF37C7;
         case TRACK: return 0x47D8FF;
         case OPTIC: return 0xFFE85A;
         case BREECH: return 0xFF524D;
         case ENGINE: return 0x72EC66;
         case RADIATOR: return 0x588CFF;
         case ERA: return component.getHP() == 0 ? 0x877997 : 0xAC77FF;
         default: return 0xDDDDDD;
      }
   }

   public static void draw(Minecraft mc, ScaledResolution resolution) {
      if(mc.thePlayer == null || mc.gameSettings.hideGUI) return;
      Entity pointed = mc.objectMouseOver == null ? null : mc.objectMouseOver.entityHit;
      if(pointed instanceof MCH_EntitySeat) pointed = ((MCH_EntitySeat)pointed).getParent();
      if(pointed instanceof MCH_EntityHitBox) pointed = ((MCH_EntityHitBox)pointed).parent;
      MCH_EntityBaseVehicle vehicle = pointed instanceof MCH_EntityBaseVehicle
            ? (MCH_EntityBaseVehicle)pointed : MCH_EntityBaseVehicle.getAircraft_RiddenOrControl(mc.thePlayer);
      if(latest == null && (vehicle == null || vehicle.getAcInfo() == null)) return;

      Map<String, String> ammo = new HashMap<>();
      for(String entry : (vehicle == null ? "" : vehicle.getDebugRackAmmo()).split(",")) {
         int separator = entry.indexOf('=');
         if(separator > 0) ammo.put(entry.substring(0, separator), entry.substring(separator + 1));
      }
      Set<String> zones = new LinkedHashSet<>();
      List<String> lines = new ArrayList<>();
      List<Integer> colors = new ArrayList<>();
      int width = Math.max(80, Math.min(470, resolution.getScaledWidth() - 12));
      MCH_PacketProjectileTrace trace = latest;
      if(trace != null) {
         addLines(mc, lines, colors, "Recent projectile " + trace.weapon + " #" + trace.projectileId + " | " + trace.outcome, 0x50FFAC, width);
         addLines(mc, lines, colors, vector("Spawn", trace.spawn) + "  " + vector("Direction", trace.direction), 0x50FFAC, width);
         if(trace.collision != null) addLines(mc, lines, colors, vector("First collision", trace.collision), 0xFF9026, width);
         for(String report : trace.reports) addLines(mc, lines, colors, report, 0xFFFFFF, width);
      }
      if(vehicle != null && vehicle.getAcInfo() != null) {
         addLines(mc, lines, colors, "Selected components | " + vehicle.getDebugTargetName(), 0x50FFAC, width);
      }
      if(vehicle != null && vehicle.getAcInfo() != null) for(MCH_BoundingBox box : vehicle.getCalculatedDamageBoundingBoxes()) {
         if(box.componentId == null || !zones.add(box.componentId + "@" + box.assembly)) continue;
         MCH_VehicleComponent part = vehicle.getComponent(box.componentId);
         if(part == null) continue;
         String state = part.getType() == MCH_VehicleComponent.Type.ERA && part.getHP() == 0 ? "SPENT" : part.getState().name();
         String description = part.getId() + "  " + part.getType() + "  " + part.getHP() + "/" + part.getMaxHP()
               + " HP  " + state + "  " + box.assembly;
         if(part.getType() == MCH_VehicleComponent.Type.AMMO_RACK) {
            description += "  rounds " + ammo.getOrDefault(part.getId(), "pending")
                  + "  " + vehicle.getDebugRackCompartment(part.getId());
         }
         addLines(mc, lines, colors, description, color(part), width);
      }
      if(lines.isEmpty()) return;
      for(String impact : (vehicle == null ? "" : vehicle.getDebugProjectileImpact()).split("\\n")) {
         if(!impact.isEmpty()) addLines(mc, lines, colors, impact, 0xFFFFFF, width);
      }

      int pageSize = Math.max(1, (resolution.getScaledHeight() - 40) / 10);
      int pages = (lines.size() + pageSize - 1) / pageSize;
      int vehicleId = vehicle != null ? vehicle.getEntityId() : -1;
      if(lastVehicleId != vehicleId) page = 0;
      lastVehicleId = vehicleId;
      boolean up = Keyboard.isKeyDown(Keyboard.KEY_PRIOR), down = Keyboard.isKeyDown(Keyboard.KEY_NEXT);
      if(up && !pageUp) --page;
      if(down && !pageDown) ++page;
      pageUp = up;
      pageDown = down;
      page = Math.max(0, Math.min(page, pages - 1));

      int first = page * pageSize;
      int end = Math.min(first + pageSize, lines.size());
      int x = resolution.getScaledWidth() - width - 6;
      int y = 6;
      Gui.drawRect(x - 2, y - 2, x + width + 2, y + (end - first + 1) * 10 + 2, 0xC0101010);
      mc.fontRenderer.drawStringWithShadow("Server projectile and components  " + (pages > 1 ? (page + 1) + "/" + pages + " (PgUp/PgDn)" : ""),
            x, y, 0xFFFFFF);
      for(int i = first; i < end; ++i) {
         y += 10;
         mc.fontRenderer.drawStringWithShadow(lines.get(i), x, y, colors.get(i));
      }
   }

   private static String vector(String label, Vec3 point) {
      return String.format(Locale.ROOT, "%s %.2f, %.2f, %.2f", label, point.xCoord, point.yCoord, point.zCoord);
   }

   private static void addLines(Minecraft mc, List<String> lines, List<Integer> colors, String text, int color, int width) {
      for(Object line : mc.fontRenderer.listFormattedStringToWidth(text, width)) {
         lines.add((String)line);
         colors.add(color);
      }
   }
}
