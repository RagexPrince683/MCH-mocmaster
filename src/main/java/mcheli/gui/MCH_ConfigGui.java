package mcheli.gui;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import mcheli.MCH_Config;
import mcheli.MCH_MOD;
import mcheli.MCH_ServerSettings;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.aircraft.MCH_PacketNotifyInfoReloaded;
import mcheli.aircraft.MCH_VehicleInfoReload;
import mcheli.gui.MCH_SettingsSession.Category;
import mcheli.gui.MCH_SettingsSession.Entry;
import mcheli.gui.MCH_SettingsSession.Kind;
import mcheli.hud.layout.MCH_GuiHudLayoutEditor;
import mcheli.weapon.MCH_WeaponInfoManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiControls;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.entity.player.EntityPlayer;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

public class MCH_ConfigGui extends GuiScreen {
    private static final int CONTROLS = 10, RESET_CATEGORY = 11, RESET_ALL = 12;
    private static final int CANCEL = 13, APPLY = 14, DONE = 15;
    private static final int GAP = 4;

    private final GuiScreen parent;
    private final boolean legacyContainer;
    private final MCH_SettingsSession session = new MCH_SettingsSession();
    private final List<SettingRow> rows = new ArrayList<SettingRow>();
    private final int[] offsets = new int[Category.values().length];
    private NumberFormat numbers;
    private Category category = Category.GENERAL;
    private String feedback = "";
    private boolean feedbackError;
    private int left, right, top, contentLeft, viewportTop, viewportBottom, contentHeight;
    private int scroll;
    private boolean compactNavigation;
    private boolean draggingScroll;
    private SettingRow draggingSlider;
    private SettingRow focusedSlider;

    public MCH_ConfigGui(GuiScreen parent) {
        this.parent = parent;
        this.legacyContainer = false;
    }

    /** Compatibility with the old Forge container GUI ID. */
    public MCH_ConfigGui(EntityPlayer player) {
        this.parent = null;
        this.legacyContainer = true;
    }

    private static String text(String key, Object... args) {
        return I18n.format("mcheli.settings." + key, args);
    }

    @Override
    public void initGui() {
        buttonList.clear();
        draggingSlider = null;
        draggingScroll = false;
        numbers = NumberFormat.getNumberInstance(Locale.forLanguageTag(mc.gameSettings.language.replace('_', '-')));
        numbers.setMaximumFractionDigits(2);
        numbers.setGroupingUsed(false);
        int panelWidth = Math.min(548, width - 16);
        left = (width - panelWidth) / 2;
        right = left + panelWidth;
        top = Math.max(6, (height - 460) / 2);
        int bottom = height - top;
        int sidebar = Math.min(126, Math.max(80, panelWidth / 4));
        contentLeft = left + sidebar + 9;
        viewportTop = top + 36;

        int footerWidth = (panelWidth - 2 * GAP) / 3;
        String[] first = {text("controls"), text("reset_category"), text("reset_all")};
        String[] second = {I18n.format("gui.cancel"), text("apply"), I18n.format("gui.done")};
        int firstHeight = buttonHeight(footerWidth, first);
        int secondHeight = buttonHeight(footerWidth, second);
        int secondY = bottom - secondHeight;
        int firstY = secondY - GAP - firstHeight;
        int statusLines = 1;
        for (String key : new String[]{"pending", "reset_staged", "saved", "save_error",
                "hud_reloaded", "vehicle_reloading", "weapons_reloaded"}) {
            statusLines = Math.max(statusLines, fontRendererObj.listFormattedStringToWidth(text(key), panelWidth).size());
        }
        viewportBottom = firstY - statusLines * fontRendererObj.FONT_HEIGHT - 8;
        addFooter(first, CONTROLS, firstY, footerWidth, firstHeight);
        addFooter(second, CANCEL, secondY, footerWidth, secondHeight);

        int verticalSpace = 0;
        for (Category tab : Category.values()) {
            verticalSpace += MCH_WrappedButton.heightFor(fontRendererObj, text(categoryKey(tab)), sidebar) + GAP;
        }
        compactNavigation = verticalSpace > viewportBottom - viewportTop + GAP;
        int navY = viewportTop;
        if (compactNavigation) {
            contentLeft = left;
            String[] labels = new String[Category.values().length];
            for (Category tab : Category.values()) labels[tab.ordinal()] = text(categoryKey(tab));
            int navHeight = buttonHeight(footerWidth, labels);
            for (Category tab : Category.values()) {
                int column = tab.ordinal() % 3;
                int x = left + column * (footerWidth + GAP);
                int tabWidth = column == 2 ? right - x : footerWidth;
                addCategory(tab, x, navY + tab.ordinal() / 3 * (navHeight + GAP), tabWidth, navHeight);
            }
            viewportTop += 2 * (navHeight + GAP) + 2;
        } else {
            for (Category tab : Category.values()) {
                int tall = MCH_WrappedButton.heightFor(fontRendererObj, text(categoryKey(tab)), sidebar);
                addCategory(tab, left, navY, sidebar, tall);
                navY += tall + GAP;
            }
        }
        createRows();
    }

    private void addCategory(Category tab, int x, int y, int width, int height) {
        GuiButton navigation = new MCH_WrappedButton(tab.ordinal(), x, y, width, height, text(categoryKey(tab)));
        navigation.enabled = tab != category;
        buttonList.add(navigation);
    }

    private String categoryKey(Category tab) {
        return "category." + tab.name().toLowerCase(Locale.ROOT);
    }

    private int buttonHeight(int buttonWidth, String[] labels) {
        int height = 20;
        for (String label : labels) {
            height = Math.max(height, MCH_WrappedButton.heightFor(fontRendererObj, label, buttonWidth));
        }
        return height;
    }

    private void addFooter(String[] labels, int start, int y, int buttonWidth, int height) {
        for (int i = 0; i < labels.length; i++) {
            int x = left + i * (buttonWidth + GAP);
            int size = i == labels.length - 1 ? right - x : buttonWidth;
            buttonList.add(new MCH_WrappedButton(start + i, x, y, size, height, labels[i]));
        }
    }

    private void createRows() {
        rows.clear();
        draggingSlider = null;
        focusedSlider = null;
        int y = 0;
        for (Entry entry : session.entries) {
            if (entry.category == category) {
                SettingRow row = new SettingRow(entry, y);
                rows.add(row);
                y += row.rowHeight;
            }
        }
        contentHeight = y;
        scrollTo(offsets[category.ordinal()]);
    }

    private int maxScroll() {
        return Math.max(0, contentHeight - (viewportBottom - viewportTop));
    }

    private void scrollTo(int value) {
        scroll = Math.max(0, Math.min(value, maxScroll()));
        offsets[category.ordinal()] = scroll;
        for (SettingRow row : rows) row.position();
    }

    private boolean inViewport(int x, int y) {
        return x >= contentLeft && x < right && y >= viewportTop && y < viewportBottom;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        drawCenteredString(fontRendererObj, text("title"), width / 2, top + 1, 0xFFFFFF);
        if (!compactNavigation) drawString(fontRendererObj, text(categoryKey(category)), contentLeft, top + 21, 0xFFFFFF);
        drawRect(contentLeft - 1, viewportTop - 1, right, viewportBottom + 1, 0xA0101010);
        drawRows(mouseX, mouseY);
        drawScrollBar();

        String message = feedback.isEmpty() && session.isDirty() ? text("pending") : feedback;
        fontRendererObj.drawSplitString(message, left, viewportBottom + 4, right - left,
                feedbackError ? 0xFF7777 : 0xCCCCCC);
        super.drawScreen(mouseX, mouseY, partialTicks);

        if (inViewport(mouseX, mouseY) && draggingSlider == null) {
            for (SettingRow row : rows) {
                if (row.isHovered(mouseX, mouseY)) {
                    drawSettingTooltip(row, mouseX, mouseY);
                    break;
                }
            }
        }
    }

    private void drawRows(int mouseX, int mouseY) {
        double scaleX = (double) mc.displayWidth / width;
        double scaleY = (double) mc.displayHeight / height;
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor((int) Math.ceil(contentLeft * scaleX), mc.displayHeight - (int) Math.floor(viewportBottom * scaleY),
                (int) Math.floor((right - contentLeft) * scaleX), (int) Math.floor((viewportBottom - viewportTop) * scaleY));
        try {
            for (SettingRow row : rows) {
                if (row.fitsViewport()) row.draw(mouseX, mouseY);
            }
        } finally {
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
        }
    }

    private int thumbHeight() {
        int available = viewportBottom - viewportTop;
        return Math.max(12, available * available / contentHeight);
    }

    private void drawScrollBar() {
        if (maxScroll() == 0) return;
        int thumb = thumbHeight();
        int y = viewportTop + (viewportBottom - viewportTop - thumb) * scroll / maxScroll();
        drawRect(right - 6, viewportTop, right - 2, viewportBottom, 0xFF303030);
        drawRect(right - 6, y, right - 2, y + thumb, 0xFFAAAAAA);
    }

    @SuppressWarnings("unchecked")
    private void drawSettingTooltip(SettingRow row, int x, int y) {
        String key = row.entry.name + ".tip";
        String tip = text(key);
        if (tip.equals("mcheli.settings." + key)) return;
        List<String> lines = new ArrayList<String>(fontRendererObj.listFormattedStringToWidth(tip, 166));
        String scope = row.scope();
        lines.addAll(fontRendererObj.listFormattedStringToWidth(scope, 166));
        // Place tooltips beside the current row so they never cover the row's own value.
        int position = x;
        if (width - x < 185) position = Math.max(12, x - 184);
        drawHoveringText(lines, position, y, fontRendererObj);
        RenderHelper.disableStandardItemLighting();
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id < Category.values().length) {
            category = Category.values()[button.id];
            initGui();
            return;
        }
        switch (button.id) {
            case CONTROLS:
                mc.displayGuiScreen(new NativeControls(this, mc.gameSettings));
                break;
            case RESET_CATEGORY:
                session.reset(category, privateWorld());
                status("reset_staged", false);
                createRows();
                break;
            case RESET_ALL:
                mc.displayGuiScreen(new ResetDialog());
                break;
            case CANCEL:
                leaveSettings();
                break;
            case APPLY:
                apply();
                break;
            case DONE:
                if (apply()) leaveSettings();
                break;
            default:
                break;
        }
    }

    @Override
    public void confirmClicked(boolean accepted, int id) {
        if (accepted) {
            session.reset(null, privateWorld());
            status("reset_staged", false);
        }
        mc.displayGuiScreen(this);
    }

    private void status(String key, boolean error) {
        feedback = text(key);
        feedbackError = error;
    }

    private boolean apply() {
        boolean heliThrottle = MCH_Config.AutoThrottleDownHeli.prmBool;
        boolean planeThrottle = MCH_Config.AutoThrottleDownPlane.prmBool;
        boolean shipThrottle = MCH_Config.AutoThrottleDownShip.prmBool;
        boolean tankThrottle = MCH_Config.AutoThrottleDownTank.prmBool;
        if (!session.save(privateWorld())) {
            status("save_error", true);
            return false;
        }
        if (heliThrottle != MCH_Config.AutoThrottleDownHeli.prmBool
                || planeThrottle != MCH_Config.AutoThrottleDownPlane.prmBool
                || shipThrottle != MCH_Config.AutoThrottleDownShip.prmBool
                || tankThrottle != MCH_Config.AutoThrottleDownTank.prmBool) {
            MCH_EntityBaseVehicle vehicle = currentVehicle();
            if (vehicle != null && vehicle.getSeatIdByEntity(mc.thePlayer) == 0) {
                vehicle.updateClientSettings(0);
            }
        }
        status("saved", false);
        createRows();
        return true;
    }

    private void leaveSettings() {
        if (legacyContainer && mc.thePlayer != null) mc.thePlayer.closeScreen();
        else mc.displayGuiScreen(parent);
    }

    @Override
    protected void keyTyped(char character, int key) {
        switch (key) {
            case Keyboard.KEY_ESCAPE:
                leaveSettings();
                break;
            case Keyboard.KEY_PRIOR:
            case Keyboard.KEY_NEXT:
                scrollTo(scroll + (key == Keyboard.KEY_PRIOR ? -1 : 1) * (viewportBottom - viewportTop - 20));
                break;
            case Keyboard.KEY_HOME: scrollTo(0); break;
            case Keyboard.KEY_END: scrollTo(maxScroll()); break;
            case Keyboard.KEY_LEFT:
            case Keyboard.KEY_RIGHT:
                if (focusedSlider != null && focusedSlider.fitsViewport()) {
                    focusedSlider.adjust(key == Keyboard.KEY_LEFT ? -1 : 1);
                }
                break;
            default: break;
        }
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        int x = Mouse.getEventX() * width / mc.displayWidth;
        int y = height - Mouse.getEventY() * height / mc.displayHeight - 1;
        if (wheel != 0 && inViewport(x, y) && draggingSlider == null) {
            scrollTo(scroll - Integer.signum(wheel) * 26 * Math.max(1, Math.abs(wheel) / 120));
        }
    }

    @Override
    protected void mouseClicked(int x, int y, int mouseButton) {
        if (mouseButton == 0 && inViewport(x, y)) {
            if (x >= right - 7 && maxScroll() > 0) {
                draggingScroll = true;
                dragScroll(y);
            } else {
                for (SettingRow row : rows) if (row.click(x, y)) break;
            }
            return;
        }
        super.mouseClicked(x, y, mouseButton);
    }

    @Override
    protected void mouseClickMove(int x, int y, int button, long time) {
        if (button == 0 && draggingScroll) dragScroll(y);
        if (button == 0 && draggingSlider != null) draggingSlider.slide(x);
    }

    @Override
    protected void mouseMovedOrUp(int x, int y, int button) {
        if (button == 0) {
            draggingSlider = null;
            draggingScroll = false;
        }
        super.mouseMovedOrUp(x, y, button);
    }

    private void dragScroll(int y) {
        int thumb = thumbHeight();
        int track = viewportBottom - viewportTop - thumb;
        if (track > 0) scrollTo((y - viewportTop - thumb / 2) * maxScroll() / track);
    }

    private MCH_EntityBaseVehicle currentVehicle() {
        return mc.thePlayer == null ? null : MCH_EntityBaseVehicle.getAircraft_RiddenOrControl(mc.thePlayer);
    }

    private boolean privateWorld() {
        return mc.theWorld != null && mc.getIntegratedServer() != null && !mc.getIntegratedServer().getPublic();
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    private final class SettingRow {
        final Entry entry;
        final int offset;
        final int rowHeight;
        final String label;
        final List<String> lines;
        final MCH_WrappedButton button;
        final boolean readOnly;
        int screenY;

        @SuppressWarnings("unchecked")
        SettingRow(Entry entry, int offset) {
            this.entry = entry;
            this.offset = offset;
            int available = right - contentLeft - 17;
            int valueWidth = Math.min(105, Math.max(66, available / 3));
            readOnly = entry.name.startsWith("server_") || entry.name.equals("hit_preview");
            boolean action = entry.kind == Kind.ACTION && !readOnly;
            this.label = text(entry.kind == Kind.HEADING ? "group." + entry.name : entry.name);

            int labelWidth = entry.kind == Kind.HEADING ? available : available - valueWidth - 4;
            lines = fontRendererObj.listFormattedStringToWidth(label, labelWidth);
            int tall = Math.max(20, lines.size() * fontRendererObj.FONT_HEIGHT + 8);
            if (action) tall = MCH_WrappedButton.heightFor(fontRendererObj, label, available);
            if (entry.kind == Kind.TOGGLE || readOnly && !entry.name.equals("hit_preview")) {
                tall = Math.max(tall, buttonHeight(valueWidth, new String[]{text("on"), text("off"), text("unavailable")}));
            }
            rowHeight = tall + GAP;
            int x = action ? contentLeft + 5 : right - 12 - valueWidth;
            button = entry.kind == Kind.HEADING ? null
                    : new MCH_WrappedButton(1000 + offset, x, 0, action ? available : valueWidth, tall, label);
        }

        void position() {
            screenY = viewportTop + offset - scroll;
            if (button != null) button.yPosition = screenY + 1;
        }

        boolean isHovered(int x, int y) {
            return fitsViewport() && entry.kind != Kind.HEADING && x >= contentLeft && x < right - 8
                    && y >= screenY + 1 && y < screenY + rowHeight - GAP + 1;
        }

        boolean fitsViewport() {
            return screenY >= viewportTop && screenY + rowHeight - GAP + 1 <= viewportBottom;
        }

        private boolean enabled() {
            if (entry.local) return privateWorld();
            if (entry.name.equals("show_markers") && mc.theWorld != null) return MCH_ServerSettings.enableEntityMarker;
            if (entry.name.equals("reload_weapons")) return privateWorld();
            if (entry.name.equals("reload_vehicle")) {
                if (!privateWorld() || MCH_MOD.proxy.isTargetedVehicleReloadPending()) return false;
                MCH_EntityBaseVehicle vehicle = currentVehicle();
                return vehicle != null && vehicle.getAcInfo() != null && MCH_VehicleInfoReload.managerFor(vehicle) != null;
            }
            return !readOnly;
        }

        void draw(int x, int y) {
            if (entry.kind == Kind.HEADING) {
                int lineY = screenY + 7;
                for (String line : lines) {
                    drawString(fontRendererObj, line, contentLeft + 5, lineY, 0xFFF0AE);
                    lineY += fontRendererObj.FONT_HEIGHT;
                }
                drawRect(contentLeft + 5, screenY + rowHeight - GAP, right - 12, screenY + rowHeight - GAP + 1, 0xFF515151);
                return;
            }
            if (entry.kind != Kind.ACTION || readOnly) {
                int labelY = screenY + (rowHeight - GAP - lines.size() * fontRendererObj.FONT_HEIGHT) / 2 + 1;
                for (String line : lines) {
                    drawString(fontRendererObj, line, contentLeft + 5, labelY, 0xEEEEEE);
                    labelY += fontRendererObj.FONT_HEIGHT;
                }
            }
            if (entry.name.equals("hit_preview")) {
                drawHitMarker();
                return;
            }
            button.enabled = enabled();
            if (entry.kind == Kind.TOGGLE) {
                button.displayString = text(entry.value == 0 ? "off" : "on");
            } else if (entry.kind == Kind.SLIDER) {
                String value = numbers.format(entry.value);
                button.displayString = entry.unit.isEmpty() ? value : text("unit." + entry.unit, value);
            } else if (readOnly) {
                button.displayString = serverStatus();
            }
            boolean hover = inViewport(x, y);
            button.drawButton(mc, hover ? x : -1, hover ? y : -1);
            if (entry.kind == Kind.SLIDER) {
                int inner = button.getButtonWidth() - 12;
                double fraction = Math.max(0, Math.min(1, (entry.value - entry.min) / (entry.max - entry.min)));
                int barStart = button.xPosition + 5;
                int barY = screenY + rowHeight - GAP - 4;
                drawRect(barStart, barY, barStart + inner, barY + 2, 0xFF292929);
                int color = this == focusedSlider ? 0xFFFFFFAA : 0xFFCCBB80;
                drawRect(barStart, barY, barStart + (int)(fraction * inner), barY + 2, color);
            }
        }

        private void drawHitMarker() {
            int center = button.xPosition + button.getButtonWidth() / 2;
            int y = screenY + 10;
            int color = session.hitColor();
            for (int i = 2; i < 7; i++) {
                drawRect(center + i, y + i, center + i + 1, y + i + 1, color);
                drawRect(center - i, y + i, center - i + 1, y + i + 1, color);
                drawRect(center + i, y - i, center + i + 1, y - i + 1, color);
                drawRect(center - i, y - i, center - i + 1, y - i + 1, color);
            }
        }

        private String serverStatus() {
            if (mc.theWorld == null) return text("unavailable");
            boolean enabled;
            switch (entry.name) {
                case "server_camera": enabled = MCH_ServerSettings.enableCamDistChange; break;
                case "server_markers": enabled = MCH_ServerSettings.enableEntityMarker; break;
                case "server_pvp": enabled = MCH_ServerSettings.enablePVP; break;
                case "server_tiers": enabled = MCH_ServerSettings.enableTechTiers; break;
                default: return text("unavailable");
            }
            return text(enabled ? "on" : "off");
        }

        String scope() {
            if (entry.local || entry.name.equals("reload_vehicle") || entry.name.equals("reload_weapons")) {
                return text("scope.private");
            }
            if (entry.name.startsWith("server_")) return text("scope.server");
            if (entry.name.equals("show_markers") && !enabled()) return text("scope.markers_blocked");
            if (entry.kind == Kind.SLIDER) return text("scope.slider");
            return text("scope.client");
        }

        boolean click(int x, int y) {
            if (button == null || !isHovered(x, y)) return false;
            button.enabled = enabled();
            if (!button.mousePressed(mc, x, y)) return false;
            button.func_146113_a(mc.getSoundHandler());
            switch (entry.kind) {
                case SLIDER:
                    draggingSlider = this;
                    focusedSlider = this;
                    slide(x);
                    break;
                case TOGGLE:
                    focusedSlider = null;
                    entry.value = 1 - entry.value;
                    feedback = "";
                    break;
                case ACTION:
                    perform();
                    break;
                default:
                    break;
            }
            return true;
        }

        void slide(int x) {
            double fraction = (x - button.xPosition - 5.0) / (button.getButtonWidth() - 10);
            double selected = entry.min + Math.max(0, Math.min(1, fraction)) * (entry.max - entry.min);
            double snapped = entry.min + Math.round((selected - entry.min) / entry.step) * entry.step;
            setNumericValue(snapped);
        }

        void adjust(int direction) {
            setNumericValue(entry.value + direction * entry.step);
        }

        private void setNumericValue(double value) {
            entry.value = Math.round(Math.max(entry.min, Math.min(entry.max, value)) * 100D) / 100D;
            feedback = "";
        }

        private void perform() {
            switch (entry.name) {
                case "layout": mc.displayGuiScreen(new MCH_GuiHudLayoutEditor(MCH_ConfigGui.this)); break;
                case "reload_hud":
                    MCH_MOD.proxy.reloadHUD();
                    status("hud_reloaded", false);
                    break;
                case "reload_vehicle":
                    if (MCH_MOD.proxy.requestTargetedVehicleReload(currentVehicle())) status("vehicle_reloading", false);
                    break;
                case "reload_weapons":
                    MCH_PacketNotifyInfoReloaded.sendRealodAllWeapon();
                    MCH_WeaponInfoManager.reload();
                    status("weapons_reloaded", false);
                    break;
                default: break;
            }
        }
    }

    private final class ResetDialog extends GuiScreen {
        private int textWidth;
        private int titleY;
        private int detailY;

        @Override
        public void initGui() {
            buttonList.clear();
            textWidth = Math.min(320, width - 20);
            String title = text("reset_all_confirm");
            String detail = text("reset_all_detail");
            int fontHeight = fontRendererObj.FONT_HEIGHT;
            int titleHeight = fontRendererObj.listFormattedStringToWidth(title, textWidth).size() * fontHeight;
            int detailHeight = fontRendererObj.listFormattedStringToWidth(detail, textWidth).size() * fontHeight;
            int buttonWidth = (textWidth - GAP) / 2;
            String[] labels = {I18n.format("gui.cancel"), text("reset_all")};
            int buttonHeight = MCH_ConfigGui.this.buttonHeight(buttonWidth, labels);
            titleY = (height - titleHeight - detailHeight - buttonHeight - 16) / 2;
            detailY = titleY + titleHeight + 5;
            int y = detailY + detailHeight + 11;
            int x = (width - textWidth) / 2;
            for (int i = 0; i < labels.length; i++) {
                buttonList.add(new MCH_WrappedButton(i, x + i * (buttonWidth + GAP), y, buttonWidth, buttonHeight, labels[i]));
            }
        }

        @Override
        public void drawScreen(int mouseX, int mouseY, float partialTicks) {
            drawDefaultBackground();
            int x = (width - textWidth) / 2;
            fontRendererObj.drawSplitString(text("reset_all_confirm"), x, titleY, textWidth, 0xFFFFFF);
            fontRendererObj.drawSplitString(text("reset_all_detail"), x, detailY, textWidth, 0xCCCCCC);
            super.drawScreen(mouseX, mouseY, partialTicks);
        }

        @Override
        protected void actionPerformed(GuiButton button) {
            MCH_ConfigGui.this.confirmClicked(button.id == 1, 0);
        }

        @Override
        protected void keyTyped(char character, int key) {
            if (key == Keyboard.KEY_ESCAPE) MCH_ConfigGui.this.confirmClicked(false, 0);
        }

        @Override
        public boolean doesGuiPauseGame() {
            return false;
        }
    }

    private static final class NativeControls extends GuiControls {
        NativeControls(GuiScreen parent, GameSettings options) {
            super(parent, options);
        }

        @Override
        public void onGuiClosed() {
            mc.gameSettings.saveOptions();
        }
    }
}
