package mcheli.tank;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import mcheli.aircraft.MCH_VehicleComponent;
import net.minecraft.nbt.NBTTagCompound;

/** Engine temperatures and power delivery. Component HP is owned by the shared vehicle system. */
final class MCH_GroundPowertrain {
   static final int WATCHER_ID = 6;
   private static final String SAVE_TAG = "MCH_EngineThermal";
   private static final int TICKS_PER_SECOND = 20;
   private static final int MAX_TEMPERATURE = 2000;

   private final MCH_TankInfo info;
   final Map<String, Engine> engines = new LinkedHashMap<>();
   final double driveWeight;
   private String lastSnapshot;

   MCH_GroundPowertrain(MCH_TankInfo info) {
      this.info = info;
      double weight = 0.0D;
      for(Definition definition : info.groundEngines.values()) {
         this.engines.put(definition.id, new Engine(definition));
         weight += definition.driveWeight;
      }
      this.driveWeight = weight;
   }

   double drivePower(MCH_EntityTank tank) {
      if(this.driveWeight == 0.0D) return 1.0D;
      this.sync(tank);
      double power = 0.0D;
      for(Engine engine : this.engines.values()) {
         power += engine.definition.driveWeight * this.enginePower(tank, engine);
      }
      return power / this.driveWeight;
   }

   double mowerPower(MCH_EntityTank tank) {
      if(this.info.mowerEngine == null) return 1.0D;
      this.sync(tank);
      return this.enginePower(tank, this.engines.get(this.info.mowerEngine));
   }

   private double enginePower(MCH_EntityTank tank, Engine engine) {
      MCH_VehicleComponent component = tank.getComponent(engine.definition.id);
      return component.getHealthFraction() * (engine.isOverheating() ? engine.definition.thermal.hotPower : 1.0D);
   }

   void tick(MCH_EntityTank tank, double driveLoad, double mowerLoad) {
      for(Engine engine : this.engines.values()) {
         Definition definition = engine.definition;
         MCH_VehicleComponent component = tank.getComponent(definition.id);
         double load = definition.driveWeight > 0.0D ? driveLoad : 0.0D;
         if(definition.id.equals(this.info.mowerEngine)) load = Math.max(load, mowerLoad);
         double radiatorHealth = 1.0D;
         if(!definition.radiators.isEmpty()) {
            double total = 0.0D;
            for(String id : definition.radiators) total += tank.getComponent(id).getHealthFraction();
            radiatorHealth = total / definition.radiators.size();
         }
         int wear = engine.advance(component.getHP() > 0 ? load : 0.0D, radiatorHealth);
         if(wear > 0) tank.damageOverheatedEngine(component, wear);
      }
      this.publish(tank);
   }

   void write(NBTTagCompound tag) {
      NBTTagCompound thermal = new NBTTagCompound();
      for(Engine engine : this.engines.values()) {
         NBTTagCompound state = new NBTTagCompound();
         state.setDouble("Temperature", engine.temperature);
         state.setInteger("HotTicks", engine.hotTicks);
         thermal.setTag(engine.definition.id, state);
      }
      if(!thermal.hasNoTags()) tag.setTag(SAVE_TAG, thermal);
   }

   void read(NBTTagCompound tag) {
      NBTTagCompound thermal = tag.getCompoundTag(SAVE_TAG);
      for(Engine engine : this.engines.values()) {
         String id = engine.definition.id;
         if(!thermal.hasKey(id, 10)) continue;
         NBTTagCompound state = thermal.getCompoundTag(id);
         Thermal settings = engine.definition.thermal;
         double temperature = state.getDouble("Temperature");
         if(Double.isFinite(temperature)) {
            engine.temperature = Math.max(settings.ambient, Math.min(MAX_TEMPERATURE, temperature));
         }
         engine.hotTicks = engine.temperature >= settings.damageTemp
               ? Math.max(0, Math.min(settings.damageDelay - 1, state.getInteger("HotTicks"))) : 0;
      }
   }

   void publish(MCH_EntityTank tank) {
      boolean changed = this.lastSnapshot == null;
      for(Engine engine : this.engines.values()) {
         int temperature = engine.displayTemperature();
         changed |= temperature != engine.lastPublished;
         engine.lastPublished = temperature;
      }
      if(!changed) return;
      StringBuilder snapshot = new StringBuilder();
      for(Engine engine : this.engines.values()) {
         snapshot.append(engine.definition.id).append('=').append(engine.lastPublished).append(',');
      }
      this.lastSnapshot = snapshot.toString();
      tank.getDataWatcher().updateObject(WATCHER_ID, this.lastSnapshot);
   }

   void sync(MCH_EntityTank tank) {
      if(!tank.worldObj.isRemote) return;
      String snapshot = tank.getDataWatcher().getWatchableObjectString(WATCHER_ID);
      if(snapshot.equals(this.lastSnapshot)) return;
      this.lastSnapshot = snapshot;
      for(Engine engine : this.engines.values()) engine.temperature = engine.definition.thermal.ambient;
      for(String field : snapshot.split(",")) {
         int separator = field.indexOf('=');
         if(separator < 1) continue;
         Engine engine = this.engines.get(field.substring(0, separator));
         if(engine == null) continue;
         try {
            int temperature = Integer.parseInt(field.substring(separator + 1));
            engine.temperature = Math.max(engine.definition.thermal.ambient, Math.min(MAX_TEMPERATURE, temperature));
         } catch(NumberFormatException ignored) {}
      }
   }

   static final class Engine {
      final Definition definition;
      private double temperature;
      private int hotTicks;
      private int lastPublished;

      Engine(Definition definition) {
         this.definition = definition;
         this.temperature = definition.thermal.ambient;
      }

      int displayTemperature() { return (int)Math.floor(this.temperature); }
      boolean isOverheating() { return this.temperature >= this.definition.thermal.warningTemp; }

      int advance(double load, double radiatorHealth) {
         Thermal thermal = this.definition.thermal;
         double efficiency = thermal.residualCooling + (1.0D - thermal.residualCooling) * radiatorHealth;
         double cooling = (this.temperature - thermal.ambient) * thermal.coolingRate * efficiency;
         this.temperature = Math.max(thermal.ambient, Math.min(MAX_TEMPERATURE,
               this.temperature + (thermal.heatRate * load - cooling) / TICKS_PER_SECOND));
         if(this.temperature < thermal.damageTemp) {
            this.hotTicks = 0;
         } else if(++this.hotTicks >= thermal.damageDelay) {
            this.hotTicks -= TICKS_PER_SECOND;
            return thermal.damageHP;
         }
         return 0;
      }
   }

   static final class Definition {
      final String id;
      final double driveWeight;
      final List<String> radiators;
      final Thermal thermal;

      private Definition(String id, double driveWeight, List<String> radiators, Thermal thermal) {
         this.id = id;
         this.driveWeight = driveWeight;
         this.radiators = radiators;
         this.thermal = thermal;
      }

      static Definition parse(String data) {
         String[] fields = data.trim().split("\\s*,\\s*", -1);
         if(fields.length < 3) throw new IllegalArgumentException("Invalid AddGroundEngine: " + data);
         String type = fields[1].toLowerCase(Locale.ROOT);
         if(!("air".equals(type) && fields.length == 3 || "liquid".equals(type) && fields.length > 3)) {
            throw new IllegalArgumentException("Air engines omit radiators and liquid engines require radiators: " + data);
         }
         Set<String> radiators = new LinkedHashSet<>();
         for(int i = 3; i < fields.length; ++i) {
            if(!radiators.add(MCH_VehicleComponent.parseId(fields[i]))) {
               throw new IllegalArgumentException("Duplicate radiator link: " + fields[i]);
            }
         }
         return new Definition(MCH_VehicleComponent.parseId(fields[0]), number(fields[2], 0, 10000),
               Collections.unmodifiableList(new ArrayList<>(radiators)), null);
      }

      Definition withThermal(Thermal thermal) {
         return new Definition(this.id, this.driveWeight, this.radiators, thermal);
      }
   }

   static final class Thermal {
      final int ambient, warningTemp, damageTemp, damageDelay, damageHP;
      final double heatRate, coolingRate, residualCooling, hotPower;

      private Thermal(String[] fields) {
         this.ambient = integer(fields[1], -100, MAX_TEMPERATURE - 2);
         this.heatRate = number(fields[2], 0, 10000);
         this.coolingRate = number(fields[3], 0.001D, TICKS_PER_SECOND);
         // A nonzero floor also allows a stopped engine with a destroyed radiator to cool.
         this.residualCooling = number(fields[4], 0.001D, 1);
         this.warningTemp = integer(fields[5], this.ambient + 1, MAX_TEMPERATURE - 1);
         this.hotPower = number(fields[6], 0, 1);
         this.damageTemp = integer(fields[7], this.warningTemp + 1, MAX_TEMPERATURE);
         this.damageDelay = integer(fields[8], TICKS_PER_SECOND, 72000);
         this.damageHP = integer(fields[9], 0, 1000000);
      }

      static Thermal parse(String[] fields) {
         if(fields.length != 10) throw new IllegalArgumentException("GroundEngineThermal requires 10 fields");
         return new Thermal(fields);
      }
   }

   private static int integer(String text, int min, int max) {
      int value = Integer.parseInt(text);
      if(value < min || value > max) throw new IllegalArgumentException("Engine value out of range: " + text);
      return value;
   }

   private static double number(String text, double min, double max) {
      double value = Double.parseDouble(text);
      if(!Double.isFinite(value) || value < min || value > max) {
         throw new IllegalArgumentException("Engine value out of range: " + text);
      }
      return value;
   }
}
