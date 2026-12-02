package mcheli.gui;

import java.util.ArrayList;
import java.util.List;
import mcheli.MCH_Config;
import mcheli.MCH_ConfigPrm;
import mcheli.MCH_MOD;

/** Staged values belong to a single visit to Settings, including trips to child screens. */
final class MCH_SettingsSession {
    enum Category { GENERAL, CAMERA, HUD, GRAPHICS, GAMEPLAY, ADVANCED }
    enum Kind { HEADING, ACTION, TOGGLE, SLIDER }

    final List<Entry> entries = new ArrayList<Entry>();
    private final MCH_Config config = MCH_MOD.config;

    MCH_SettingsSession() {
        heading(Category.GENERAL, "mouse");
        toggle(Category.GENERAL, "invert", MCH_Config.InvertMouse);
        slider(Category.GENERAL, "sensitivity", MCH_Config.MouseSensitivity, 0, 30, .1, "");
        slider(Category.GENERAL, "zoom_sensitivity", MCH_Config.ZoomSensitivityEffect, 0, 100, 1, "percent");
        toggle(Category.GENERAL, "flight_mouse", MCH_Config.MouseControlFlightSimMode);
        toggle(Category.GENERAL, "heli_stick", MCH_Config.MouseControlStickModeHeli);
        toggle(Category.GENERAL, "plane_stick", MCH_Config.MouseControlStickModePlane);
        toggle(Category.GENERAL, "plane_aim", MCH_Config.EnableMouseAimControls);
        heading(Category.GENERAL, "input");
        toggle(Category.GENERAL, "weapon_wheel", MCH_Config.SwitchWeaponWithMouseWheel);
        heading(Category.CAMERA, "view");
        toggle(Category.CAMERA, "hold_look", MCH_Config.EnableHoldFreelook);
        toggle(Category.CAMERA, "vehicle_view", MCH_Config.ReplaceRenderViewEntity);
        heading(Category.CAMERA, "chase");
        toggle(Category.CAMERA, "chase_camera", MCH_Config.EnableNewPlaneThirdPersonCamera);
        slider(Category.CAMERA, "chase_base", MCH_Config.NewPlaneCameraDistance, 8, 120, 1, "blocks");
        slider(Category.CAMERA, "chase_min", MCH_Config.NewPlaneCameraMinDistance, 4, 120, 1, "blocks");
        slider(Category.CAMERA, "chase_max", MCH_Config.NewPlaneCameraMaxDistance, 4, 160, 1, "blocks");
        toggle(Category.CAMERA, "chase_speed", MCH_Config.EnableNewPlaneCameraSpeedDistance);
        slider(Category.CAMERA, "chase_rate", MCH_Config.PlaneChaseSpeedDistanceScale, 0, 80, .5, "");
        slider(Category.CAMERA, "chase_bonus", MCH_Config.PlaneChaseSpeedDistanceMaxBonus, 0, 20, 1, "blocks");
        slider(Category.CAMERA, "chase_height", MCH_Config.NewPlaneCameraHeight, -4, 30, .5, "blocks");
        slider(Category.CAMERA, "chase_side", MCH_Config.NewPlaneCameraSideOffset, -20, 20, .5, "blocks");
        slider(Category.CAMERA, "chase_size", MCH_Config.NewPlaneCameraSizeDistanceScale, 0, 5, .05, "");
        slider(Category.CAMERA, "chase_focus", MCH_Config.PlaneChaseFocusVerticalOffset, -10, 30, .5, "blocks");
        slider(Category.CAMERA, "chase_bias", MCH_Config.PlaneChaseScreenVerticalBias, -10, 30, .5, "blocks");
        toggle(Category.CAMERA, "chase_stable", MCH_Config.PlaneChaseHorizonStabilization);
        slider(Category.CAMERA, "chase_pitch", MCH_Config.PlaneChasePitchInfluence, 0, 1, .01, "");
        toggle(Category.CAMERA, "chase_roll_enabled", MCH_Config.EnableNewPlaneCameraRollInfluence);
        slider(Category.CAMERA, "chase_roll", MCH_Config.NewPlaneCameraRollInfluence, 0, 1, .01, "");
        toggle(Category.CAMERA, "chase_collision", MCH_Config.EnableNewPlaneCameraCollision);
        heading(Category.CAMERA, "fov");
        toggle(Category.CAMERA, "fov_override", MCH_Config.EnablePlaneChaseFOVOverride);
        slider(Category.CAMERA, "chase_fov", MCH_Config.PlaneChaseFOV, 30, 120, 1, "degrees");
        slider(Category.CAMERA, "orbit_fov", MCH_Config.PlaneChaseFreelookFOV, 30, 120, 1, "degrees");
        slider(Category.CAMERA, "fov_smoothing", MCH_Config.PlaneChaseFOVSmoothing, .01, 1, .01, "");
        heading(Category.CAMERA, "orbit");
        slider(Category.CAMERA, "orbit_speed", MCH_Config.PlaneFreelookOrbitSensitivity, .01, 2, .01, "");
        slider(Category.CAMERA, "orbit_yaw", MCH_Config.PlaneFreelookYawSmoothing, .01, 1, .01, "");
        slider(Category.CAMERA, "orbit_pitch", MCH_Config.PlaneFreelookPitchSmoothing, .01, 1, .01, "");
        slider(Category.CAMERA, "orbit_return", MCH_Config.PlaneFreelookReturnSmoothing, .01, 1, .01, "");
        slider(Category.CAMERA, "orbit_look_return", MCH_Config.FreelookReturnSmoothing, .01, 1, .01, "");
        slider(Category.CAMERA, "orbit_up", MCH_Config.PlaneFreelookMaxPitchUp, 0, 89, 1, "degrees");
        slider(Category.CAMERA, "orbit_down", MCH_Config.PlaneFreelookMaxPitchDown, 0, 89, 1, "degrees");
        heading(Category.CAMERA, "look_ahead");
        toggle(Category.CAMERA, "look_ahead", MCH_Config.EnablePlaneLookAhead);
        slider(Category.CAMERA, "look_distance", MCH_Config.PlaneLookAheadDistance, 0, 80, 1, "blocks");
        slider(Category.CAMERA, "look_response", MCH_Config.PlaneLookAheadSmoothing, .01, 1, .01, "");
        slider(Category.CAMERA, "look_return", MCH_Config.PlaneLookAheadReturnSmoothing, .01, 1, .01, "");
        heading(Category.CAMERA, "response");
        slider(Category.CAMERA, "position_response", MCH_Config.NewPlaneCameraPositionSmoothing, .01, 1, .01, "");
        slider(Category.CAMERA, "yaw_response", MCH_Config.NewPlaneCameraYawSmoothing, .01, 1, .01, "");
        slider(Category.CAMERA, "pitch_response", MCH_Config.NewPlaneCameraPitchSmoothing, .01, 1, .01, "");
        slider(Category.CAMERA, "distance_response", MCH_Config.NewPlaneCameraDistanceSmoothing, .01, 1, .01, "");
        slider(Category.CAMERA, "focus_response", MCH_Config.NewPlaneCameraFocusSmoothing, .01, 1, .01, "");
        slider(Category.CAMERA, "follow_pitch_response", MCH_Config.NewPlaneCameraPitchInfluenceSmoothing, .01, 1, .01, "");
        heading(Category.HUD, "overlay");
        action(Category.HUD, "layout");
        toggle(Category.HUD, "third_person", MCH_Config.DisplayHUDThirdPerson);
        inverseToggle(Category.HUD, "hints", MCH_Config.HideKeybind);
        heading(Category.HUD, "markers");
        toggle(Category.HUD, "show_markers", MCH_Config.ShowEntityMarkers);
        slider(Category.HUD, "entity_size", MCH_Config.EntityMarkerSize, 0, 30, 1, "");
        slider(Category.HUD, "block_size", MCH_Config.BlockMarkerSize, 0, 20, 1, "");
        heading(Category.HUD, "hit_marker");
        color("hit_alpha", 0);
        color("hit_red", 1);
        color("hit_green", 2);
        color("hit_blue", 3);
        action(Category.HUD, "hit_preview");
        heading(Category.GRAPHICS, "effects");
        toggle(Category.GRAPHICS, "smooth", MCH_Config.SmoothShading);
        toggle(Category.GRAPHICS, "explosions", MCH_Config.DefaultExplosionParticle);
        heading(Category.GAMEPLAY, "throttle");
        toggle(Category.GAMEPLAY, "heli_throttle", MCH_Config.AutoThrottleDownHeli);
        toggle(Category.GAMEPLAY, "plane_throttle", MCH_Config.AutoThrottleDownPlane);
        toggle(Category.GAMEPLAY, "ship_throttle", MCH_Config.AutoThrottleDownShip);
        toggle(Category.GAMEPLAY, "tank_throttle", MCH_Config.AutoThrottleDownTank);
        heading(Category.ADVANCED, "development");
        localToggle(Category.ADVANCED, "test_mode", MCH_Config.TestMode);
        action(Category.ADVANCED, "reload_vehicle");
        action(Category.ADVANCED, "reload_weapons");
        action(Category.ADVANCED, "reload_hud");
        heading(Category.GAMEPLAY, "world_rules");
        action(Category.GAMEPLAY, "server_camera");
        action(Category.GAMEPLAY, "server_markers");
        action(Category.GAMEPLAY, "server_pvp");
        action(Category.GAMEPLAY, "server_tiers");
        read();
    }

    private void heading(Category category, String name) {
        entries.add(new Entry(category, Kind.HEADING, name, null, false, false, 0, 0, 0, "", -1));
    }

    private void action(Category category, String name) {
        entries.add(new Entry(category, Kind.ACTION, name, null, false, false, 0, 0, 0, "", -1));
    }

    private void toggle(Category category, String name, MCH_ConfigPrm parameter) {
        entries.add(new Entry(category, Kind.TOGGLE, name, parameter, false, false, 0, 1, 1, "", -1));
    }

    private void inverseToggle(Category category, String name, MCH_ConfigPrm parameter) {
        entries.add(new Entry(category, Kind.TOGGLE, name, parameter, true, false, 0, 1, 1, "", -1));
    }

    private void localToggle(Category category, String name, MCH_ConfigPrm parameter) {
        entries.add(new Entry(category, Kind.TOGGLE, name, parameter, false, true, 0, 1, 1, "", -1));
    }

    private void slider(Category category, String name, MCH_ConfigPrm parameter, double min, double max,
                        double step, String unit) {
        entries.add(new Entry(category, Kind.SLIDER, name, parameter, false, false, min, max, step, unit, -1));
    }

    private void color(String name, int channel) {
        entries.add(new Entry(Category.HUD, Kind.SLIDER, name, null, false, false, 0, 255, 1, "", channel));
    }

    private void read() {
        int argb = Math.round(config.hitMarkColorAlpha * 255F) << 24 | config.hitMarkColorRGB;
        for (Entry entry : entries) {
            if (entry.channel >= 0) {
                entry.value = argb >>> ((3 - entry.channel) * 8) & 255;
            } else if (entry.parameter != null) {
                entry.value = entry.kind == Kind.TOGGLE
                        ? (entry.parameter.prmBool != entry.inverse ? 1 : 0) : entry.parameter.prmDouble;
            }
            if (entry.parameter == MCH_Config.EnableNewPlaneCameraCollision && !MCH_Config.NewPlaneCameraCollision.prmBool) {
                entry.value = 0;
            }
            entry.saved = entry.value;
        }
    }

    boolean isDirty() {
        for (Entry entry : entries) if (entry.value != entry.saved) return true;
        return false;
    }

    void reset(Category category, boolean allowLocal) {
        for (Entry entry : entries) {
            if ((category == null || category == entry.category) && (allowLocal || !entry.local)) {
                if (entry.channel >= 0) {
                    String[] defaults = MCH_Config.HitMarkColor.prmStringDefault.split(", ");
                    entry.value = Integer.parseInt(defaults[entry.channel]);
                } else if (entry.parameter != null) {
                    entry.value = entry.kind == Kind.TOGGLE
                            ? (entry.parameter.prmBoolDefault != entry.inverse ? 1 : 0)
                            : entry.parameter.prmDoubleDefault;
                }
            }
        }
    }

    int hitColor() {
        int color = 0;
        for (Entry entry : entries) if (entry.channel >= 0) color |= (int)entry.value << ((3 - entry.channel) * 8);
        return color;
    }

    boolean save(boolean allowLocal) {
        if (!isDirty()) return true;
        String oldColor = MCH_Config.HitMarkColor.prmString;
        double oldMin = MCH_Config.NewPlaneCameraMinDistance.prmDouble;
        double oldMax = MCH_Config.NewPlaneCameraMaxDistance.prmDouble;
        boolean oldCollisionEnabled = MCH_Config.EnableNewPlaneCameraCollision.prmBool;
        boolean oldCollisionAlias = MCH_Config.NewPlaneCameraCollision.prmBool;
        boolean colorChanged = false;
        boolean framingChanged = false;
        for (Entry entry : entries) {
            if (entry.value == entry.saved || entry.local && !allowLocal) continue;
            entry.write(entry.value);
            colorChanged |= entry.channel >= 0;
            framingChanged |= entry.parameter == MCH_Config.NewPlaneCameraDistance
                    || entry.parameter == MCH_Config.NewPlaneCameraMinDistance
                    || entry.parameter == MCH_Config.NewPlaneCameraMaxDistance;
            if (entry.parameter == MCH_Config.EnableNewPlaneCameraCollision) {
                MCH_Config.NewPlaneCameraCollision.prmBool = entry.parameter.prmBool;
            }
        }
        if (framingChanged) {
            MCH_Config.NewPlaneCameraMinDistance.prmDouble = Math.min(MCH_Config.NewPlaneCameraMinDistance.prmDouble,
                    MCH_Config.NewPlaneCameraDistance.prmDouble);
            MCH_Config.NewPlaneCameraMaxDistance.prmDouble = Math.max(MCH_Config.NewPlaneCameraMaxDistance.prmDouble,
                    MCH_Config.NewPlaneCameraMinDistance.prmDouble);
        }
        if (colorChanged) {
            int rgba = hitColor();
            MCH_Config.HitMarkColor.prmString = (rgba >>> 24) + ", " + (rgba >>> 16 & 255)
                    + ", " + (rgba >>> 8 & 255) + ", " + (rgba & 255);
        }
        if (!config.save()) {
            for (Entry entry : entries) {
                if (entry.value != entry.saved && (!entry.local || allowLocal)) entry.write(entry.saved);
            }
            MCH_Config.HitMarkColor.prmString = oldColor;
            MCH_Config.NewPlaneCameraMinDistance.prmDouble = oldMin;
            MCH_Config.NewPlaneCameraMaxDistance.prmDouble = oldMax;
            MCH_Config.EnableNewPlaneCameraCollision.prmBool = oldCollisionEnabled;
            MCH_Config.NewPlaneCameraCollision.prmBool = oldCollisionAlias;
            return false;
        }
        if (colorChanged) config.updateHitMarkColor();
        read();
        return true;
    }

    static final class Entry {
        final Category category;
        final Kind kind;
        final String name;
        final MCH_ConfigPrm parameter;
        final boolean inverse;
        final boolean local;
        final double min;
        final double max;
        final double step;
        final String unit;
        final int channel;
        double value;
        double saved;

        Entry(Category category, Kind kind, String name, MCH_ConfigPrm parameter, boolean inverse,
              boolean local, double min, double max, double step, String unit, int channel) {
            this.category = category;
            this.kind = kind;
            this.name = name;
            this.parameter = parameter;
            this.inverse = inverse;
            this.local = local;
            this.min = min;
            this.max = max;
            this.step = step;
            this.unit = unit;
            this.channel = channel;
        }

        void write(double value) {
            if (parameter == null) return;
            if (kind == Kind.TOGGLE) parameter.prmBool = (value != 0) != inverse;
            else parameter.prmDouble = value;
        }
    }
}
