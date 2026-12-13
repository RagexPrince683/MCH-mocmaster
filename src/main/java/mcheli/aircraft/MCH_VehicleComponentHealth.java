package mcheli.aircraft;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.nbt.NBTTagCompound;

/** Owns the live component HP and mirrors server changes through entity metadata. */
final class MCH_VehicleComponentHealth {
   static final int WATCHER_ID = 7;
   private static final String HEALTH_TAG = "MCH_ComponentHP";
   private static final String LEGACY_TAG = "TrackDamage";
   private static final String LEFT_TAG = "LeftTrackHP";
   private static final String RIGHT_TAG = "RightTrackHP";

   private final Map<String, MCH_VehicleComponent> components = new LinkedHashMap<>();
   private NBTTagCompound savedHP = new NBTTagCompound();
   private int legacyDamage;
   private String receivedHealth;
   private int trackHP;
   private int trackMaxHP;
   private int destroyedTracks;

   void configure(MCH_EntityBaseVehicle vehicle, Map<String, MCH_VehicleComponent.Definition> definitions) {
      // Record dormant track HP as well, so temporarily disabling track hitboxes cannot repair them.
      for(MCH_VehicleComponent component : components.values()) {
         if(!savedHP.hasKey(component.getId(), 99)) savedHP.setInteger(component.getId(), component.getHP());
      }
      components.clear();
      for(MCH_VehicleComponent.Definition definition : definitions.values()) {
         components.put(definition.id, new MCH_VehicleComponent(definition, restoredHP(definition)));
      }

      NBTTagCompound dormantTracks = new NBTTagCompound();
      retainDormantTrack(dormantTracks, MCH_VehicleComponent.LEFT_TRACK);
      retainDormantTrack(dormantTracks, MCH_VehicleComponent.RIGHT_TRACK);
      if(components.containsKey(MCH_VehicleComponent.LEFT_TRACK) && components.containsKey(MCH_VehicleComponent.RIGHT_TRACK)) {
         legacyDamage = 0;
      } else {
         retainDormantTrack(dormantTracks, MCH_VehicleComponent.LEGACY_TRACKS);
      }
      savedHP = dormantTracks;
      receivedHealth = null;
      refreshTracks();
      publish(vehicle);
   }

   private int restoredHP(MCH_VehicleComponent.Definition definition) {
      if(savedHP.hasKey(definition.id, 99)) return savedHP.getInteger(definition.id);
      if(definition.type == MCH_VehicleComponent.Type.TRACK) {
         if(MCH_VehicleComponent.isSidedTrackId(definition.id)) {
            if(savedHP.hasKey(MCH_VehicleComponent.LEGACY_TRACKS, 99)) {
               return savedHP.getInteger(MCH_VehicleComponent.LEGACY_TRACKS);
            }
            return definition.maxHP - legacyDamage;
         }
         if(MCH_VehicleComponent.LEGACY_TRACKS.equals(definition.id)) return definition.maxHP - legacyDamage;
      }
      return definition.maxHP;
   }

   private void retainDormantTrack(NBTTagCompound dormantTracks, String id) {
      if(!components.containsKey(id) && savedHP.hasKey(id, 99)) dormantTracks.setInteger(id, savedHP.getInteger(id));
   }

   MCH_VehicleComponent get(String id) { return components.get(id); }
   int getTrackHP() { return trackHP; }
   int getTrackMaxHP() { return trackMaxHP; }
   int getDestroyedTrackCount() { return destroyedTracks; }

   void setHP(MCH_EntityBaseVehicle vehicle, MCH_VehicleComponent component, int hp) {
      component.setHP(hp);
      refreshTracks();
      publish(vehicle);
   }

   void read(NBTTagCompound tag) {
      savedHP = (NBTTagCompound)tag.getCompoundTag(HEALTH_TAG).copy();
      readTrackSide(tag, LEFT_TAG, MCH_VehicleComponent.LEFT_TRACK);
      readTrackSide(tag, RIGHT_TAG, MCH_VehicleComponent.RIGHT_TRACK);
      legacyDamage = Math.max(0, tag.getInteger(LEGACY_TAG));
   }

   private void readTrackSide(NBTTagCompound tag, String oldKey, String id) {
      if(!savedHP.hasKey(id, 99) && tag.hasKey(oldKey, 99) && tag.getInteger(oldKey) >= 0) {
         savedHP.setInteger(id, tag.getInteger(oldKey));
      }
   }

   void write(NBTTagCompound tag) {
      NBTTagCompound health = (NBTTagCompound)savedHP.copy();
      for(MCH_VehicleComponent component : components.values()) {
         health.setInteger(component.getId(), component.getHP());
      }
      if(!health.hasNoTags()) tag.setTag(HEALTH_TAG, health);
      if(legacyDamage > 0) tag.setInteger(LEGACY_TAG, legacyDamage);
   }

   boolean isEmpty() {
      return components.isEmpty() && savedHP.hasNoTags() && legacyDamage == 0;
   }

   static boolean hasSavedHealth(NBTTagCompound tag) {
      return tag.hasKey(HEALTH_TAG, 10) || tag.hasKey(LEFT_TAG, 99) || tag.hasKey(RIGHT_TAG, 99)
            || tag.getInteger(LEGACY_TAG) > 0;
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
