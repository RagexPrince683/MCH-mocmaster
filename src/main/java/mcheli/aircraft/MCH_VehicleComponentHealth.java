package mcheli.aircraft;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.nbt.NBTTagCompound;

/** Owns the live component HP and mirrors server changes through entity metadata. */
final class MCH_VehicleComponentHealth {
   static final int WATCHER_ID = 7;
   private static final String HEALTH_TAG = "MCH_ComponentHP";
   private static final String LEGACY_TAG = "TrackDamage";

   private final Map<String, MCH_VehicleComponent> components = new LinkedHashMap<>();
   private NBTTagCompound savedHP;
   private int legacyDamage;
   private String receivedHealth;
   private int trackHP;
   private int trackMaxHP;
   private int destroyedTracks;

   void configure(MCH_EntityBaseVehicle vehicle, Map<String, MCH_VehicleComponent.Definition> definitions) {
      Map<String, MCH_VehicleComponent> previous = new LinkedHashMap<>(components);
      components.clear();
      for(MCH_VehicleComponent.Definition definition : definitions.values()) {
         MCH_VehicleComponent old = previous.get(definition.id);
         int hp = old != null ? old.getHP() : definition.maxHP;
         if(savedHP != null && savedHP.hasKey(definition.id, 99)) {
            hp = savedHP.getInteger(definition.id);
         } else if(savedHP == null && definition.type == MCH_VehicleComponent.Type.TRACK
               && MCH_VehicleComponent.LEGACY_TRACKS.equals(definition.id)) {
            hp = Math.min(hp, definition.maxHP - legacyDamage);
         }
         components.put(definition.id, new MCH_VehicleComponent(definition, hp));
      }
      savedHP = null;
      legacyDamage = 0;
      receivedHealth = null;
      refreshTracks();
      publish(vehicle);
   }

   MCH_VehicleComponent get(String id) { return components.get(id); }
   int getTrackHP() { return trackHP; }
   int getTrackMaxHP() { return trackMaxHP; }
   boolean hasDestroyedTrack() { return destroyedTracks > 0; }

   void setHP(MCH_EntityBaseVehicle vehicle, MCH_VehicleComponent component, int hp) {
      component.setHP(hp);
      refreshTracks();
      publish(vehicle);
   }

   void read(NBTTagCompound tag) {
      savedHP = tag.hasKey(HEALTH_TAG, 10) ? tag.getCompoundTag(HEALTH_TAG) : null;
      legacyDamage = Math.max(0, tag.getInteger(LEGACY_TAG));
   }

   void write(NBTTagCompound tag) {
      if(savedHP != null) {
         tag.setTag(HEALTH_TAG, savedHP);
      } else if(!components.isEmpty()) {
         NBTTagCompound health = new NBTTagCompound();
         for(MCH_VehicleComponent component : components.values()) {
            health.setInteger(component.getId(), component.getHP());
         }
         tag.setTag(HEALTH_TAG, health);
      } else if(legacyDamage > 0) {
         tag.setInteger(LEGACY_TAG, legacyDamage);
      }
   }

   static boolean hasSavedHealth(NBTTagCompound tag) {
      return tag.hasKey(HEALTH_TAG, 10) || tag.getInteger(LEGACY_TAG) > 0;
   }

   private void publish(MCH_EntityBaseVehicle vehicle) {
      if(vehicle.worldObj.isRemote) return;
      StringBuilder encoded = new StringBuilder();
      for(MCH_VehicleComponent component : components.values()) {
         if(component.getHP() == component.getMaxHP()) continue;
         encoded.append(component.getId()).append('=').append(component.getHP()).append(',');
      }
      vehicle.getDataWatcher().updateObject(WATCHER_ID, encoded.toString());
   }

   void syncFromServer(MCH_EntityBaseVehicle vehicle) {
      String health = vehicle.getDataWatcher().getWatchableObjectString(WATCHER_ID);
      if(health.equals(receivedHealth)) return;
      receivedHealth = health;
      for(MCH_VehicleComponent component : components.values()) component.setHP(component.getMaxHP());
      for(String entry : health.split(",")) {
         int separator = entry.indexOf('=');
         if(separator < 1) continue;
         MCH_VehicleComponent component = components.get(entry.substring(0, separator));
         if(component != null) component.setHP(Integer.parseInt(entry.substring(separator + 1)));
      }
      refreshTracks();
   }

   private void refreshTracks() {
      trackHP = trackMaxHP = destroyedTracks = 0;
      for(MCH_VehicleComponent component : components.values()) {
         if(component.getType() != MCH_VehicleComponent.Type.TRACK) continue;
         trackHP += component.getHP();
         trackMaxHP += component.getMaxHP();
         if(component.getState() == MCH_VehicleComponent.State.DESTROYED) ++destroyedTracks;
      }
   }
}
