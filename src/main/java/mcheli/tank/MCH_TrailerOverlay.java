package mcheli.tank;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import mcheli.MCH_KeyName;
import mcheli.chain.MCH_ItemChain;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;

/** Client-only part of the vehicle interaction HUD. */
public final class MCH_TrailerOverlay {
   private MCH_SemiTrailer checkedTractor;
   private MCH_SemiTrailer checkedTrailer;
   private IChatComponent clearanceFailure;
   private int lastCheck;
   private MCH_TankInfo listedInfo;
   private Map<?, ?> listedRegistry;
   private List<String> listedNames;
   private int lastListCheck;

   public void render(RenderGameOverlayEvent.Post event) {
      if(event.type != RenderGameOverlayEvent.ElementType.ALL) return;
      Minecraft mc = Minecraft.getMinecraft();
      EntityPlayer player = mc.thePlayer;
      ItemStack held = player == null ? null : player.getHeldItem();
      if(mc.gameSettings.hideGUI || mc.gameSettings.showDebugInfo || mc.currentScreen != null
            || held == null || !(held.getItem() instanceof MCH_ItemChain) || mc.objectMouseOver == null) {
         checkedTractor = checkedTrailer = null;
         return;
      }
      MCH_SemiTrailer target = MCH_SemiTrailer.of(MCH_ItemChain.resolveTrailerTarget(mc.objectMouseOver.entityHit));
      if(target == null) {
         checkedTractor = checkedTrailer = null;
         return;
      }

      Entity selectedEntity = MCH_ItemChain.getTowedEntity(held, player.worldObj);
      MCH_SemiTrailer selected = MCH_SemiTrailer.of(selectedEntity);
      String use = key(mc.gameSettings.keyBindUseItem);
      List<String> status = new ArrayList<>();
      boolean hasSelectedTrailer = selected != null && selected.isTrailer();
      boolean compatible = hasSelectedTrailer && MCH_SemiTrailer.compatible(target, selected);
      IChatComponent failure;
      if(target.isCoupled()) {
         MCH_SemiTrailer partner = target.clientPartner();
         status.add(partner == null ? label("attached_unloaded")
               : label("attached_to", MCH_TrailerCompatibility.displayName(partner.info())));
         if(target.isTrailer()) status.add(label(selected == target ? "selection_yes" : "selection_no"));
         else if(hasSelectedTrailer) showSelection(status, selected, compatible);
         failure = target.detachFailure(player, partner);
         if(failure == null) {
            String detach = selectedEntity == null ? use : key(mc.gameSettings.keyBindSneak) + " + " + use;
            status.add(label("detach_action", detach));
         }
      } else if(target.isTrailer()) {
         status.add(label("uncoupled"));
         status.add(label(selected == target ? "selection_yes" : "selection_no"));
         failure = target.accessFailure(player);
         if(failure == null) status.add(label(selectedEntity != null ? "clear_action" : "select_action", use));
      } else {
         status.add(label("uncoupled"));
         if(hasSelectedTrailer) {
            showSelection(status, selected, compatible);
            failure = null;
            if(compatible) {
               failure = MCH_SemiTrailer.couplingFailure(player, target, selected);
               if(failure == null) failure = preview(target, selected, player.ticksExisted);
               if(failure == null) status.add(label("attach_action", use));
            }
         } else {
            failure = target.accessFailure(player);
            if(failure == null) status.add(label("select_first"));
         }
      }
      if(failure != null) status.add(EnumChatFormatting.RED + failure.getUnformattedText());

      MCH_TankInfo info = target.info();
      Map<?, ?> registry = MCH_TankInfoManager.map;
      int tick = player.ticksExisted;
      if(info != listedInfo || registry != listedRegistry || tick < lastListCheck || tick - lastListCheck >= 20) {
         listedInfo = info;
         listedRegistry = registry;
         listedNames = MCH_TrailerCompatibility.partnerNames(info);
         lastListCheck = tick;
      }
      draw(mc.fontRenderer, event.resolution.getScaledWidth(), event.resolution.getScaledHeight(), info, listedNames, status);
   }

   private static void showSelection(List<String> status, MCH_SemiTrailer selected, boolean compatible) {
      status.add(label("selected_trailer", MCH_TrailerCompatibility.displayName(selected.info())));
      status.add((compatible ? EnumChatFormatting.GREEN : EnumChatFormatting.RED) + label(compatible ? "match" : "incompatible"));
   }

   private IChatComponent preview(MCH_SemiTrailer tractor, MCH_SemiTrailer trailer, int tick) {
      if(tractor != checkedTractor || trailer != checkedTrailer || tick < lastCheck || tick - lastCheck >= 5) {
         checkedTractor = tractor;
         checkedTrailer = trailer;
         lastCheck = tick;
         clearanceFailure = trailer.previewCoupling(tractor);
      }
      return clearanceFailure;
   }

   private static void draw(FontRenderer font, int screenWidth, int screenHeight, MCH_TankInfo info,
         List<String> names, List<String> status) {
      int width = Math.min(230, screenWidth / 2 - 12);
      if(width < 60) return;
      int lineHeight = font.FONT_HEIGHT + 1;
      List<String> lines = new ArrayList<>();
      wrap(font, lines, MCH_TrailerCompatibility.displayName(info), width);
      wrap(font, lines, EnumChatFormatting.GRAY + MCH_TrailerCompatibility.heading(info), width);
      List<String> statusLines = new ArrayList<>();
      for(String line : status) wrap(font, statusLines, line, width);
      int available = Math.max(2, Math.min(7, (screenHeight - 45) / lineHeight - lines.size() - statusLines.size()));
      if(names.isEmpty()) {
         wrap(font, lines, EnumChatFormatting.GRAY + label("no_partners"), width);
      } else {
         int visible = 0;
         while(visible < names.size()) {
            List<String> entry = new ArrayList<>();
            wrap(font, entry, EnumChatFormatting.GRAY + " \u2022 " + names.get(visible), width);
            int required = entry.size() + (visible + 1 < names.size() ? 2 : 0);
            if(available < required) break;
            lines.addAll(entry);
            available -= entry.size();
            ++visible;
         }
         if(visible < names.size()) wrap(font, lines, EnumChatFormatting.GRAY + label("more_overlay", names.size() - visible), width);
      }
      lines.addAll(statusLines);
      int x = screenWidth - width - 10;
      int y = 10;
      Gui.drawRect(x - 4, y - 4, screenWidth - 6, y + lines.size() * lineHeight + 3, 0xA0101010);
      for(String line : lines) {
         font.drawStringWithShadow(line, x, y, 0xEEEEEE);
         y += lineHeight;
      }
   }

   private static void wrap(FontRenderer font, List<String> lines, String text, int width) {
      for(Object line : font.listFormattedStringToWidth(text, width)) lines.add((String)line);
   }

   private static String label(String key, Object... args) {
      return I18n.format("mcheli.trailer." + key, args);
   }

   private static String key(KeyBinding binding) {
      String name = MCH_KeyName.getDescOrName(binding);
      return name.isEmpty() ? I18n.format(binding.getKeyDescription()) : name;
   }
}
