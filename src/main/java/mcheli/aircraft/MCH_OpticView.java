package mcheli.aircraft;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** Binds one optic to a seat and optionally to a camera index and selected weapon set. */
final class MCH_OpticView {
   final String componentId;
   final int seat;
   final int camera;
   final String weapon;

   private MCH_OpticView(String componentId, int seat, int camera, String weapon) {
      this.componentId = componentId;
      this.seat = seat;
      this.camera = camera;
      this.weapon = weapon;
   }

   static MCH_OpticView parse(String data) {
      String[] fields = data.trim().split("\\s*,\\s*", -1);
      if(fields.length < 2 || fields.length > 4 || fields[fields.length - 1].isEmpty()) {
         throw new IllegalArgumentException("Invalid AddOpticView: " + data);
      }
      int seat = Integer.parseInt(fields[1]);
      boolean hasCamera = fields.length > 2 && !fields[2].equals("*");
      int camera = hasCamera ? Integer.parseInt(fields[2]) : -1;
      if(seat < 0 || hasCamera && camera < 0) {
         throw new IllegalArgumentException("Invalid optic seat or camera: " + data);
      }
      String weapon = fields.length > 3 && !fields[3].equals("*") ? fields[3].toLowerCase(Locale.ROOT) : null;
      return new MCH_OpticView(MCH_VehicleComponent.parseId(fields[0]), seat, camera, weapon);
   }

   void validate(MCH_BaseVehicleInfo info, List<MCH_OpticView> views) {
      MCH_VehicleComponent.Definition component = info.componentDefinitions.get(componentId);
      if(component == null || component.type != MCH_VehicleComponent.Type.OPTIC) {
         throw new IllegalArgumentException("Unknown optic component: " + componentId);
      }
      if(seat >= info.mobSeatNum || camera >= info.cameraPosition.size() || seat > 0 && camera >= 0) {
         throw new IllegalArgumentException("Unknown seat or camera for optic: " + componentId);
      }
      if(weapon != null) {
         MCH_BaseVehicleInfo.Weapon station = info.getWeaponByName(weapon);
         if(station == null || station.seatID != seat && !(seat == 0 && station.canUsePilot)) {
            throw new IllegalArgumentException("Unknown weapon for optic seat: " + componentId + ", " + weapon);
         }
      }
      for(MCH_OpticView other : views) {
         if(other == this) break;
         if(seat == other.seat && camera == other.camera && Objects.equals(weapon, other.weapon)) {
            throw new IllegalArgumentException("Duplicate optic view: " + componentId + ", " + other.componentId);
         }
      }
   }

   static String resolve(List<MCH_OpticView> views, int seat, int camera, String weapon) {
      MCH_OpticView selected = null;
      for(MCH_OpticView view : views) {
         if(view.seat != seat || view.camera >= 0 && view.camera != camera
               || view.weapon != null && !view.weapon.equalsIgnoreCase(weapon)) continue;
         if(selected == null || view.specificity() > selected.specificity()) selected = view;
      }
      return selected == null ? null : selected.componentId;
   }

   private int specificity() {
      return (weapon == null ? 0 : 2) + (camera < 0 ? 0 : 1);
   }
}
