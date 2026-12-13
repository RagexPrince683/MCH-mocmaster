package mcheli.aircraft;

import java.util.Locale;

/** The definition and current health of one configured vehicle component. */
public final class MCH_VehicleComponent {
   public enum Type { GENERIC, TRACK, OPTIC }
   public enum State { INTACT, DAMAGED, DESTROYED }

   public static final String LEFT_TRACK = "left_track";
   public static final String RIGHT_TRACK = "right_track";
   static final String LEGACY_TRACKS = "tracks";

   static boolean isSidedTrackId(String id) {
      return LEFT_TRACK.equals(id) || RIGHT_TRACK.equals(id);
   }

   static final class Definition {
      final String id;
      final Type type;
      final int maxHP;
      final float damageFactor;
      final int wrenchHP;

      Definition(String id, Type type, int maxHP, float damageFactor, int wrenchHP) {
         this.id = id;
         this.type = type;
         this.maxHP = maxHP;
         this.damageFactor = damageFactor;
         this.wrenchHP = wrenchHP;
      }

      static Definition parse(String data) {
         String[] fields = data.trim().split("\\s*,\\s*", -1);
         if(fields.length < 3 || fields.length > 5) throw new IllegalArgumentException("Invalid AddComponent: " + data);
         return new Definition(parseId(fields[0]), Type.valueOf(fields[1].toUpperCase(Locale.ROOT)),
               parseHP(fields[2], 1), fields.length > 3 ? parseFactor(fields[3]) : 1.0F,
               fields.length > 4 ? parseHP(fields[4], 0) : 10);
      }
   }

   final Definition definition;
   private int hp;

   MCH_VehicleComponent(Definition definition, int hp) {
      this.definition = definition;
      this.setHP(hp);
   }

   public String getId() { return definition.id; }
   public Type getType() { return definition.type; }
   public String getDisplayName() {
      if(getType() == Type.TRACK) {
         if(LEFT_TRACK.equals(getId())) return "Left Track";
         if(RIGHT_TRACK.equals(getId())) return "Right Track";
      }
      if(getType() == Type.OPTIC) {
         String key = "mcheli.component." + getId();
         String name = net.minecraft.util.StatCollector.translateToLocal(key);
         return key.equals(name) ? getId().replace('_', ' ') : name;
      }
      return getId();
   }
   public int getMaxHP() { return definition.maxHP; }
   public int getHP() { return hp; }
   public int getWrenchHP() { return definition.wrenchHP; }

   public State getState() {
      if(hp == 0) return State.DESTROYED;
      return hp == definition.maxHP ? State.INTACT : State.DAMAGED;
   }

   void setHP(int hp) {
      this.hp = Math.max(0, Math.min(definition.maxHP, hp));
   }

   static String parseId(String text) {
      String id = text.toLowerCase(Locale.ROOT);
      if(!id.matches("[a-z0-9_-]{1,32}")) throw new IllegalArgumentException("Invalid component or assembly ID: " + text);
      return id;
   }

   static float parseFactor(String text) {
      float factor = Float.parseFloat(text);
      if(!Float.isFinite(factor) || factor < 0.0F || factor > 10000.0F) {
         throw new IllegalArgumentException("Invalid component damage factor: " + text);
      }
      return factor;
   }

   private static int parseHP(String text, int min) {
      int hp = Integer.parseInt(text);
      if(hp < min || hp > 1000000) throw new IllegalArgumentException("Invalid component HP: " + text);
      return hp;
   }
}
