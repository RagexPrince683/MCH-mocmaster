package mcheli.gui;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import java.util.Collections;
import java.util.List;
import mcheli.MCH_ClientProxy;
import mcheli.aircraft.MCH_BaseVehicleInfo;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.aircraft.MCH_RenderBaseVehicle;
import mcheli.aircraft.MCH_MilitaryAttachment;
import mcheli.aircraft.MCH_VehicleWorkshop;
import mcheli.aircraft.MCH_VehicleWorkshop.ThrottleResponse;
import mcheli.tank.MCH_TankInfo;
import mcheli.tank.MCH_CivilianWorkshop;
import mcheli.tank.MCH_CivilianWorkshop.Slot;
import mcheli.wrapper.modelloader.W_ModelCustom;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

@SideOnly(Side.CLIENT)
public final class MCH_GuiVehicleWorkshop extends GuiContainer {
   private static final String LANG = "mcheli.workshop.";
   private static final int TEXT = 0xECF1F2;
   private static final int MUTED = 0xA9BEC6;
   private static final int ACCENT = 0x80D5BC;
   private static final int PANEL = 0xFF17232B;
   private static final int PREVIEW_X = 10;
   private static final int PREVIEW_Y = 39;
   private static final int PREVIEW_WIDTH = 156;
   private static final int PREVIEW_HEIGHT = 118;
   private static final int LIVERY_PREVIOUS = 0;
   private static final int LIVERY_NEXT = 1;
   private static final int THROTTLE_PREVIOUS = 2;
   private static final int THROTTLE_NEXT = 3;
   private static final int APPLY = 4;
   private static final int PAGE = 5;
   private static final int FIRST_PART = 6;
   private static final int MILITARY_PART = 11;

   private final MCH_ContainerVehicleWorkshop workshop;
   private final MCH_EntityBaseVehicle vehicle;
   private MCH_BaseVehicleInfo info;
   private List<String> liveries = Collections.emptyList();
   private GuiButton apply;
   private GuiButton page;
   private boolean partsPage;
   private int partEdits = MCH_CivilianWorkshop.MASK;
   private int selectedAttachment = -1;
   private String selectedLivery;
   private ThrottleResponse selectedThrottle;
   private int waitingTicks;
   private String status = "";
   private boolean accepted;
   private boolean dragging;
   private int lastMouseX;
   private float yaw = 32.0F;

   public MCH_GuiVehicleWorkshop(MCH_ContainerVehicleWorkshop workshop) {
      super(workshop);
      this.workshop = workshop;
      this.vehicle = workshop.vehicle;
      this.xSize = 310;
      this.ySize = 190;
   }

   @Override
   public void initGui() {
      super.initGui();
      this.buttonList.clear();
      this.buttonList.add(new GuiButton(LIVERY_PREVIOUS, this.guiLeft + 180, this.guiTop + 58, 18, 20, "<"));
      this.buttonList.add(new GuiButton(LIVERY_NEXT, this.guiLeft + 277, this.guiTop + 58, 18, 20, ">"));
      this.buttonList.add(new GuiButton(THROTTLE_PREVIOUS, this.guiLeft + 180, this.guiTop + 116, 18, 20, "<"));
      this.buttonList.add(new GuiButton(THROTTLE_NEXT, this.guiLeft + 277, this.guiTop + 116, 18, 20, ">"));
      this.apply = new GuiButton(APPLY, this.guiLeft + 230, this.guiTop + 164, 70, 20, I18n.format(LANG + "apply"));
      this.buttonList.add(this.apply);
      this.page = new GuiButton(PAGE, this.guiLeft + 185, this.guiTop + 15, 115, 20, "");
      this.buttonList.add(this.page);
      for(Slot slot : MCH_CivilianWorkshop.SLOTS) {
         this.buttonList.add(new GuiButton(FIRST_PART + slot.ordinal(), this.guiLeft + 179,
               this.guiTop + 43 + slot.ordinal() * 22, 116, 20, ""));
      }
      this.buttonList.add(new GuiButton(MILITARY_PART, this.guiLeft + 179, this.guiTop + 64, 116, 20, ""));
      this.refreshCatalog();
      this.updateButtons();
   }

   private void refreshCatalog() {
      if(this.info == this.vehicle.getAcInfo()) return;
      this.info = this.vehicle.getAcInfo();
      this.liveries = this.info == null ? Collections.<String>emptyList() : MCH_VehicleWorkshop.availableLiveries(this.info);
      this.selectedLivery = null;
      this.selectedThrottle = null;
      this.partEdits = MCH_CivilianWorkshop.MASK;
      this.selectedAttachment = -1;
      this.partsPage &= Slot.RIMS.limit(this.info) > 0 || this.hasMilitaryParts();
      MCH_ClientProxy.ensureVehicleModel(this.info);
   }

   private String installedLivery() {
      return MCH_VehicleWorkshop.baseLivery(this.vehicle.getTextureName());
   }

   private String previewLivery() {
      return this.selectedLivery == null ? this.installedLivery() : this.selectedLivery;
   }

   private ThrottleResponse previewThrottle() {
      return this.selectedThrottle == null ? this.vehicle.getWorkshopThrottle() : this.selectedThrottle;
   }

   private int previewParts() {
      int packed = this.vehicle.getCivilianWorkshop();
      for(Slot slot : MCH_CivilianWorkshop.SLOTS) {
         int value = slot.value(this.partEdits);
         if(value != 3) packed = slot.with(packed, value);
      }
      return packed;
   }

   private boolean hasMilitaryParts() {
      return this.info != null && !this.info.workshopAttachments.isEmpty();
   }

   private int previewMilitaryPart() {
      return this.selectedAttachment < 0 ? this.vehicle.getMilitaryAttachmentIndex() : this.selectedAttachment;
   }

   private void updateButtons() {
      for(Object value : this.buttonList) {
         GuiButton button = (GuiButton)value;
         if(button.id <= LIVERY_NEXT) button.visible = !this.partsPage && (this.liveries.size() > 1
               || this.liveries.size() == 1 && !this.liveries.contains(this.installedLivery()));
         else if(button.id <= THROTTLE_NEXT) button.visible = !this.partsPage && MCH_VehicleWorkshop.supportsThrottle(this.info);
         else if(button.id == PAGE) {
            button.visible = Slot.RIMS.limit(this.info) > 0 || this.hasMilitaryParts();
            button.displayString = I18n.format(LANG + (this.partsPage ? "finish" : this.hasMilitaryParts() ? "attachments" : "parts"));
         } else if(button.id == MILITARY_PART) {
            button.visible = this.partsPage && this.hasMilitaryParts();
            MCH_MilitaryAttachment attachment = MCH_MilitaryAttachment.at(this.info, this.previewMilitaryPart());
            button.displayString = this.fontRendererObj.trimStringToWidth(
                  I18n.format(LANG + "attachment." + (attachment == null ? MCH_MilitaryAttachment.BARE : attachment.id)), 108);
         } else if(button.id >= FIRST_PART) {
            Slot slot = MCH_CivilianWorkshop.SLOTS[button.id - FIRST_PART];
            button.visible = this.partsPage && slot.limit(this.info) > 0;
            String category = I18n.format(LANG + "part." + slot.name().toLowerCase(java.util.Locale.ROOT));
            String option = I18n.format(LANG + "mod." + slot.key(slot.value(this.previewParts())));
            button.displayString = this.fontRendererObj.trimStringToWidth(category + " / " + option, 108);
         }
         button.enabled = this.waitingTicks == 0;
      }
      this.apply.enabled &= !this.accepted && (!this.previewLivery().equals(this.installedLivery())
            || this.previewThrottle() != this.vehicle.getWorkshopThrottle()
            || this.previewParts() != this.vehicle.getCivilianWorkshop()
            || this.previewMilitaryPart() != this.vehicle.getMilitaryAttachmentIndex());
   }

   @Override
   public void updateScreen() {
      super.updateScreen();
      this.refreshCatalog();
      int result = this.workshop.takeResult();
      if(result != 0) {
         this.waitingTicks = 0;
         this.accepted = result == MCH_ContainerVehicleWorkshop.APPLIED;
         this.status = I18n.format(LANG + (this.accepted ? "applied" : "rejected"));
      } else if(this.waitingTicks > 0 && --this.waitingTicks == 0) {
         this.status = I18n.format(LANG + "timeout");
      }
      if(this.accepted) {
         if(this.previewLivery().equals(this.installedLivery())) this.selectedLivery = null;
         if(this.previewThrottle() == this.vehicle.getWorkshopThrottle()) this.selectedThrottle = null;
         if(this.previewParts() == this.vehicle.getCivilianWorkshop()) this.partEdits = MCH_CivilianWorkshop.MASK;
         if(this.previewMilitaryPart() == this.vehicle.getMilitaryAttachmentIndex()) this.selectedAttachment = -1;
      }
      this.updateButtons();
   }

   @Override
   protected void actionPerformed(GuiButton button) {
      if(!button.enabled || !button.visible) return;
      if(button.id == APPLY) {
         String livery = this.previewLivery().equals(this.installedLivery()) ? "" : this.previewLivery();
         int throttle = this.previewThrottle() == this.vehicle.getWorkshopThrottle()
               ? MCH_VehicleWorkshop.KEEP_THROTTLE : this.previewThrottle().id;
         String military = MCH_MilitaryAttachment.KEEP;
         if(this.previewMilitaryPart() != this.vehicle.getMilitaryAttachmentIndex()) {
            MCH_MilitaryAttachment attachment = MCH_MilitaryAttachment.at(this.info, this.previewMilitaryPart());
            military = attachment == null ? MCH_MilitaryAttachment.BARE : attachment.id;
         }
         MCH_PacketWorkshopApply.send(this.workshop.windowId, this.vehicle.getEntityId(), livery, throttle, this.partEdits, military);
         this.waitingTicks = 100;
         this.status = I18n.format(LANG + "applying");
      } else if(button.id == PAGE) {
         this.partsPage = !this.partsPage;
      } else {
         this.accepted = false;
         this.status = "";
         if(button.id == MILITARY_PART) {
            this.selectedAttachment = (this.previewMilitaryPart() + 1) % (this.info.workshopAttachments.size() + 1);
         } else if(button.id >= FIRST_PART) {
            Slot slot = MCH_CivilianWorkshop.SLOTS[button.id - FIRST_PART];
            int next = (slot.value(this.previewParts()) + 1) % (slot.limit(this.info) + 1);
            this.partEdits = slot.with(this.partEdits, next == slot.value(this.vehicle.getCivilianWorkshop()) ? 3 : next);
         } else if(button.id <= LIVERY_NEXT && !this.liveries.isEmpty()) {
            int selected = this.liveries.indexOf(this.previewLivery());
            int next = selected < 0 ? (button.id == LIVERY_NEXT ? 0 : this.liveries.size() - 1)
                  : Math.floorMod(selected + (button.id == LIVERY_NEXT ? 1 : -1), this.liveries.size());
            this.selectedLivery = this.liveries.get(next);
         } else if(button.id == THROTTLE_PREVIOUS || button.id == THROTTLE_NEXT) {
            ThrottleResponse[] profiles = ThrottleResponse.values();
            int next = this.previewThrottle().ordinal() + (button.id == THROTTLE_NEXT ? 1 : -1);
            this.selectedThrottle = profiles[Math.floorMod(next, profiles.length)];
         }
      }
      this.updateButtons();
   }

   @Override
   protected void mouseClicked(int mouseX, int mouseY, int button) {
      super.mouseClicked(mouseX, mouseY, button);
      int x = mouseX - this.guiLeft - PREVIEW_X;
      int y = mouseY - this.guiTop - PREVIEW_Y;
      this.dragging = button == 0 && x >= 0 && x < PREVIEW_WIDTH && y >= 0 && y < PREVIEW_HEIGHT;
      this.lastMouseX = mouseX;
   }

   @Override
   protected void mouseClickMove(int mouseX, int mouseY, int button, long elapsed) {
      if(this.dragging && button == 0) {
         this.yaw = (this.yaw + (mouseX - this.lastMouseX) * 1.5F) % 360.0F;
         this.lastMouseX = mouseX;
      } else {
         super.mouseClickMove(mouseX, mouseY, button, elapsed);
      }
   }

   @Override
   protected void mouseMovedOrUp(int mouseX, int mouseY, int button) {
      if(button == 0) this.dragging = false;
      super.mouseMovedOrUp(mouseX, mouseY, button);
   }

   @Override
   protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
      int x = this.guiLeft;
      int y = this.guiTop;
      drawRect(x, y, x + this.xSize, y + this.ySize, 0xFF102028);
      drawRect(x, y, x + this.xSize, y + 2, 0xFF80D5BC);
      drawRect(x + PREVIEW_X, y + PREVIEW_Y, x + PREVIEW_X + PREVIEW_WIDTH, y + PREVIEW_Y + PREVIEW_HEIGHT, 0xFF22343F);
      drawRect(x + 175, y + 39, x + 300, y + 157, PANEL);
      this.drawVehiclePreview();
   }

   @Override
   protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
      this.fontRendererObj.drawString(I18n.format(LANG + "title"), 10, 9, ACCENT);
      if(this.info != null) {
         String name = this.info.getItem() == null ? this.info.displayName : new ItemStack(this.info.getItem()).getDisplayName();
         this.fontRendererObj.drawString(this.fontRendererObj.trimStringToWidth(name, this.page.visible ? 170 : 286), 10, 22, TEXT);
      }
      if(!this.partsPage) this.drawFinishOptions();
      else if(this.hasMilitaryParts()) this.drawAttachmentOptions();
      this.fontRendererObj.drawString(this.fontRendererObj.trimStringToWidth(this.status, 214), 10, 170,
            this.accepted ? ACCENT : MUTED);
      if(this.info != null && this.info.model != null) this.centerLabel(I18n.format(LANG + "rotate"), 88, 144, 146, MUTED);
   }

   private void drawAttachmentOptions() {
      this.centerLabel(I18n.format(LANG + "attachments"), 237, 48, 115, MUTED);
      MCH_MilitaryAttachment attachment = MCH_MilitaryAttachment.at(this.info, this.previewMilitaryPart());
      if(attachment == null) return;
      this.centerLabel(I18n.format(LANG + "massAdded", Math.round(attachment.mass)), 237, 93, 115, TEXT);
      this.centerLabel(I18n.format(LANG + "mobilityLimit", Math.round(attachment.mobility * 100)), 237, 108, 115, TEXT);
   }

   private void drawFinishOptions() {
      this.fontRendererObj.drawString(I18n.format(LANG + "livery"), 180, 45, MUTED);
      String livery = this.previewLivery();
      int index = this.liveries.indexOf(livery);
      String liveryName = index < 0 ? I18n.format(LANG + "current")
            : livery.equals(this.info.name) ? I18n.format(LANG + "stock") : livery;
      this.centerLabel(liveryName, 237, 64, 76, TEXT);
      String count = index >= 0 && this.liveries.size() > 1
            ? I18n.format(LANG + "option", index + 1, this.liveries.size())
            : I18n.format(LANG + (this.liveries.isEmpty() ? "noLiveries" : "onlyLivery"));
      this.centerLabel(count, 237, 83, 112, MUTED);

      this.fontRendererObj.drawString(I18n.format(LANG + "throttle"), 180, 103, MUTED);
      if(MCH_VehicleWorkshop.supportsThrottle(this.info)) {
         ThrottleResponse profile = this.previewThrottle();
         this.centerLabel(I18n.format(LANG + "response." + profile.key), 237, 122, 76, TEXT);
         float rate = profile.rate(((MCH_TankInfo)this.info).carThrottleResponse);
         this.centerLabel(I18n.format(LANG + "rate", Math.round(rate * 100.0F)), 237, 140, 112, MUTED);
      } else {
         this.centerLabel(I18n.format(LANG + "unavailable"), 237, 122, 112, MUTED);
      }
   }

   private void centerLabel(String label, int x, int y, int width, int color) {
      String text = this.fontRendererObj.trimStringToWidth(label, width);
      this.fontRendererObj.drawString(text, x - this.fontRendererObj.getStringWidth(text) / 2, y, color);
   }

   private void drawVehiclePreview() {
      if(this.info == null || this.info.model == null) return;
      String texture = MCH_VehicleWorkshop.withLivery(this.vehicle.getTextureName(), this.previewLivery());
      if(MCH_VehicleWorkshop.baseLivery(texture).isEmpty()) texture = this.info.name;
      float size = Math.max(1.0F, Math.max(this.info.bodyWidth, this.info.bodyHeight));
      float centerX = 0.0F;
      float centerY = 0.0F;
      float centerZ = 0.0F;
      if(this.info.model instanceof W_ModelCustom) {
         W_ModelCustom model = (W_ModelCustom)this.info.model;
         if(model.size > 0.0F) {
            size = (float)Math.sqrt(model.sizeX * model.sizeX + model.sizeY * model.sizeY + model.sizeZ * model.sizeZ);
            centerX = (model.maxX + model.minX) * 0.5F;
            centerY = (model.maxY + model.minY) * 0.5F;
            centerZ = (model.maxZ + model.minZ) * 0.5F;
         }
      }
      float scale = 98.0F / Math.max(0.1F, size);
      GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_COLOR_BUFFER_BIT
            | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_TEXTURE_BIT);
      GL11.glPushMatrix();
      try {
         GL11.glTranslatef(this.guiLeft + PREVIEW_X + PREVIEW_WIDTH / 2.0F, this.guiTop + PREVIEW_Y + 52.0F, 100.0F);
         GL11.glScalef(scale, -scale, -scale);
         GL11.glRotatef(19.0F, 1.0F, 0.0F, 0.0F);
         GL11.glRotatef(this.yaw, 0.0F, 1.0F, 0.0F);
         GL11.glTranslatef(-centerX, -centerY, -centerZ);
         GL11.glEnable(GL11.GL_DEPTH_TEST);
         GL11.glDepthMask(true);
         GL11.glEnable(GL11.GL_ALPHA_TEST);
         GL11.glEnable(GL11.GL_TEXTURE_2D);
         GL11.glEnable(GL12.GL_RESCALE_NORMAL);
         GL11.glDisable(GL11.GL_LIGHTING);
         GL11.glColor4f(1, 1, 1, 1);
         MCH_RenderBaseVehicle.renderWorkshopPreview(this.info, texture, this.vehicle.getPaintDesign(), this.previewParts(),
               this.previewMilitaryPart(), this.vehicle.getSpentWorkshopEraMask());
      } finally {
         GL11.glPopMatrix();
         GL11.glPopAttrib();
      }
   }
}
