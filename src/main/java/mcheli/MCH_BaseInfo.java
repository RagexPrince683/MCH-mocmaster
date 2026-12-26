package mcheli;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.function.Consumer;

import mcheli.aircraft.MCH_BaseVehicleInfo;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.util.Vec3;

//Items, vehicle items (ALL VEHICLE TYPES) not just 'turret' 'vehicles', HUD for some reason, throwable items (grenades), and weapon info inherits this.
public class MCH_BaseInfo {

   public String filePath;
   private Consumer<String> definitionWarning;
   private boolean recognized;

   /** Run the ordinary parser with diagnostics for inputs that legacy packs may silently ignore. */
   public final void loadChecked(String item, String data, Consumer<String> warning) {
      definitionWarning = warning;
      recognized = false;
      try {
         loadItemData(item, data);
         if(!recognized) warning.accept("Unsupported directive: " + item);
      } finally {
         definitionWarning = null;
      }
   }

   protected final boolean checkingDefinition() {
      return definitionWarning != null;
   }

   protected final boolean handled(boolean matched) {
      if(checkingDefinition() && matched) recognized = true;
      return matched;
   }

   protected final boolean directive(String item, String name) {
      return handled(item.equalsIgnoreCase(name));
   }

   protected final boolean directiveKey(String item, String key) {
      return handled(item.equals(key));
   }

   protected final void checkArguments(String[] fields, int min, int max) {
      if(checkingDefinition() && (fields.length < min || fields.length > max)) {
         definitionWarning.accept("Expected " + (min == max ? min : min + "–" + max)
               + " arguments, got " + fields.length);
      }
   }

   protected final void checkArgument(boolean valid, String message) {
      if(checkingDefinition() && !valid) definitionWarning.accept(message);
   }


   public boolean toBool(String s) {
      checkArgument("true".equalsIgnoreCase(s) || "false".equalsIgnoreCase(s), "Expected true or false: " + s);
      return s.equalsIgnoreCase("true");
   }

   public boolean toBool(String s, boolean defaultValue) {
      checkArgument("true".equalsIgnoreCase(s) || "false".equalsIgnoreCase(s), "Expected true or false: " + s);
      return s.equalsIgnoreCase("true")?true:(s.equalsIgnoreCase("false")?false:defaultValue);
   }

   public float toFloat(String s) {
      float value = Float.parseFloat(s);
      checkArgument(Float.isFinite(value), "Non-finite number: " + s);
      return value;
   }

   public float toFloat(String s, float min, float max) {
      float f = toFloat(s);
      return f < min?min:(f > max?max:f);
   }

   public double toDouble(String s) {
      double value = Double.parseDouble(s);
      checkArgument(Double.isFinite(value), "Non-finite number: " + s);
      return value;
   }

   public Vec3 toVec3(String x, String y, String z) {
      return Vec3.createVectorHelper(this.toDouble(x), this.toDouble(y), this.toDouble(z));
   }

   public int toInt(String s) {
      return Integer.parseInt(s);
   }

   public int toInt(String s, int min, int max) {
      int f = Integer.parseInt(s);
      return f < min?min:(f > max?max:f);
   }

   public int hex2dec(String s) {
      return !s.startsWith("0x") && !s.startsWith("0X") && s.indexOf(0) != 35?(int)(Long.decode("0x" + s).longValue() & -1L):(int)(Long.decode(s).longValue() & -1L);
   }

   public String[] splitParam(String data) {
      return data.split("\\s*,\\s*");
   }

   public String[] splitParamSlash(String data) {
      return data.split("\\s*/\\s*");
   }

   public boolean isValidData() throws Exception {
      return true;
   }

   public void loadItemData(String item, String data) {}

   public void loadItemData(int fileLine, String item, String data) {}

   public void preReload() {}

   public void postReload() {}

   public boolean canReloadItem(String item) {
      return false;
   }

   public boolean reload() {
      return this.reload(this);
   }

   private boolean reload(MCH_BaseInfo info) {
      MCH_Lib.DbgLog(false, "reloading items");
      int line = 0;
      MCH_InputFile inFile = new MCH_InputFile();
      Object br = null;
      File f = new File(info.filePath);

      try {
         if(inFile.openUTF8(f)) {
            info.preReload();

            String e;
            while((e = inFile.br.readLine()) != null) {
               ++line;
               e = e.trim();
               int eqIdx = e.indexOf(61);
               if(eqIdx >= 0 && e.length() > eqIdx + 1) {
                  String item = e.substring(0, eqIdx).trim().toLowerCase();
                  if(info.canReloadItem(item)) {
                     info.loadItemData(item, e.substring(eqIdx + 1).trim());
                  }
               }
            }

            boolean result = false;
            info.isValidData();
            info.postReload();
         }
      } catch (Exception exception) {
         if(line > 0) {
            MCH_Lib.Log("### Load failed %s : line=%d", new Object[]{f.getName(), Integer.valueOf(line)});
         } else {
            MCH_Lib.Log("### Load failed %s", new Object[]{f.getName()});
         }

         exception.printStackTrace();
      } finally {
         inFile.close();
      }

      return true;
   }

}
