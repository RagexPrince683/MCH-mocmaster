package mcheli.aircraft;

import java.util.Locale;

/** The definition and current health of one configured vehicle component. */
public final class MCH_VehicleComponent {
   public enum Type { GENERIC, TRACK, OPTIC, BREECH, ENGINE, RADIATOR, AMMO_RACK, ERA }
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
      final int maxCyclePenalty;
      final float detonationChance;
      final int pooledTrackSaveMaxHP;

      Definition(String id, Type type, int maxHP, float damageFactor, int wrenchHP, int pooledTrackSaveMaxHP) {
         this(id, type, maxHP, damageFactor, wrenchHP, 0, 0.0F, pooledTrackSaveMaxHP);
      }

      private Definition(String id, Type type, int maxHP, float damageFactor, int wrenchHP,
            int maxCyclePenalty, float detonationChance, int pooledTrackSaveMaxHP) {
         this.id = id;
         this.type = type;
         this.maxHP = maxHP;
         this.damageFactor = damageFactor;
         this.wrenchHP = wrenchHP;
         this.maxCyclePenalty = maxCyclePenalty;
         this.detonationChance = detonationChance;
         this.pooledTrackSaveMaxHP = pooledTrackSaveMaxHP;
      }

      static Definition parse(String data) {
         String[] fields = data.trim().split("\\s*,\\s*", -1);
         if(fields.length < 3 || fields.length > 6) throw new IllegalArgumentException("Invalid AddComponent: " + data);
         Type type = Type.valueOf(fields[1].toUpperCase(Locale.ROOT));
         if(fields.length == 6 && type != Type.BREECH && type != Type.AMMO_RACK) {
            throw new IllegalArgumentException("Unexpected sixth component field: " + data);
         }
         int penalty = fields.length == 6 && type == Type.BREECH ? Integer.parseInt(fields[5]) : 0;
         if(penalty < 0 || penalty > 1200) throw new IllegalArgumentException("Invalid breech cycle penalty: " + fields[5]);
         float chance = type == Type.AMMO_RACK ? (fields.length == 6 ? Float.parseFloat(fields[5]) : 1.0F) : 0.0F;
         if(!Float.isFinite(chance) || chance < 0.0F || chance > 1.0F) {
            throw new IllegalArgumentException("Invalid ammunition rack detonation chance: " + data);
         }
         int maxHP = parseHP(fields[2], 1);
         return new Definition(parseId(fields[0]), type, maxHP, fields.length > 3 ? parseFactor(fields[3]) : 1.0F,
               fields.length > 4 ? parseHP(fields[4], 0) : 10, penalty, chance, maxHP);
      }
   }

   final Definition definition;
   private int hp;
   private long lastBreechShot = Long.MIN_VALUE;
   private int lastBreechInterval;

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
      if(getType() == Type.OPTIC || getType() == Type.BREECH || getType() == Type.ENGINE
            || getType() == Type.RADIATOR || getType() == Type.AMMO_RACK) {
         String key = "mcheli.component." + getId();
         String name = net.minecraft.util.StatCollector.translateToLocal(key);
         return key.equals(name) ? getId().replace('_', ' ') : name;
      }
      return getId();
   }
   public int getMaxHP() { return definition.maxHP; }
   public int getHP() { return hp; }
   public int getWrenchHP() { return definition.wrenchHP; }
   public double getHealthFraction() { return (double)hp / definition.maxHP; }

   public State getState() {
      if(hp == 0) return State.DESTROYED;
      return hp == definition.maxHP ? State.INTACT : State.DAMAGED;
   }

   public int getBreechCyclePenalty() {
      int lostHP = this.getMaxHP() - this.hp;
      return (int)(((long)this.definition.maxCyclePenalty * lostHP + this.getMaxHP() - 1) / this.getMaxHP());
   }

   public boolean canCycleBreech(long now) {
      if(this.hp == 0) return false;
      int penalty = this.getBreechCyclePenalty();
      return penalty == 0 || this.lastBreechShot == Long.MIN_VALUE
            || now >= this.lastBreechShot + this.lastBreechInterval + penalty;
   }

   public void recordBreechShot(long now, int interval) {
      this.lastBreechShot = now;
      this.lastBreechInterval = Math.abs(interval);
   }

   void setHP(int hp) {
      this.hp = Math.max(0, Math.min(definition.maxHP, hp));
      if(this.hp == 0) this.lastBreechShot = Long.MIN_VALUE;
   }

   public static String parseId(String text) {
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
