package mcheli.aircraft;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.entity.Entity;
import org.lwjgl.input.Keyboard;

/** TestMode view of the component metadata and the last server projectile contact. */
@SideOnly(Side.CLIENT)
public final class MCH_ComponentDebugHud {
   private static int page;
   private static boolean pageUp, pageDown;
   private static int lastVehicleId = -1;

   private MCH_ComponentDebugHud() {}

   static int color(MCH_VehicleComponent component) {
      if(component == null) return 0xFFB440;
      switch(component.getType()) {
         case AMMO_RACK: return component.getHP() == 0 ? 0x916985 : 0xFF37C7;
         case TRACK: return 0x47D8FF;
         case OPTIC: return 0xFFE85A;
         case BREECH: return 0xFF524D;
         case ENGINE: return 0x72EC66;
         case RADIATOR: return 0x588CFF;
         case ERA: return 0xAC77FF;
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
      if(vehicle == null || vehicle.getAcInfo() == null) return;

      Map<String, String> ammo = new HashMap<>();
      for(String entry : vehicle.getDebugRackAmmo().split(",")) {
         int separator = entry.indexOf('=');
         if(separator > 0) ammo.put(entry.substring(0, separator), entry.substring(separator + 1));
      }
      Set<String> zones = new LinkedHashSet<>();
      List<String> lines = new ArrayList<>();
      List<Integer> colors = new ArrayList<>();
      int width = Math.max(80, Math.min(470, resolution.getScaledWidth() - 12));
      for(MCH_BoundingBox box : vehicle.getCalculatedDamageBoundingBoxes()) {
         if(box.componentId == null || !zones.add(box.componentId + "@" + box.assembly)) continue;
         MCH_VehicleComponent part = vehicle.getComponent(box.componentId);
         if(part == null) continue;
         String description = part.getId() + "  " + part.getType() + "  " + part.getHP() + "/" + part.getMaxHP()
               + " HP  " + part.getState() + "  " + box.assembly;
         if(part.getType() == MCH_VehicleComponent.Type.AMMO_RACK) {
            description += "  rounds " + ammo.getOrDefault(part.getId(), "pending")
                  + "  " + vehicle.getDebugRackCompartment(part.getId());
         }
         addLines(mc, lines, colors, description, color(part), width);
      }
      if(lines.isEmpty()) return;
      for(String impact : vehicle.getDebugProjectileImpact().split("\\n")) {
         if(!impact.isEmpty()) addLines(mc, lines, colors, impact, 0xFFFFFF, width);
      }

      int pageSize = Math.max(1, (resolution.getScaledHeight() - 40) / 10);
      int pages = (lines.size() + pageSize - 1) / pageSize;
      if(lastVehicleId != vehicle.getEntityId()) page = 0;
      lastVehicleId = vehicle.getEntityId();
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
      mc.fontRenderer.drawStringWithShadow("Server components  " + (pages > 1 ? (page + 1) + "/" + pages + " (PgUp/PgDn)" : ""),
            x, y, 0xFFFFFF);
      for(int i = first; i < end; ++i) {
         y += 10;
         mc.fontRenderer.drawStringWithShadow(lines.get(i), x, y, colors.get(i));
      }
   }

   private static void addLines(Minecraft mc, List<String> lines, List<Integer> colors, String text, int color, int width) {
      for(Object line : mc.fontRenderer.listFormattedStringToWidth(text, width)) {
         lines.add((String)line);
         colors.add(color);
      }
   }
}
