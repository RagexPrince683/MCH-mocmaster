package mcheli;

import java.util.function.Predicate;
import net.minecraft.client.settings.KeyBinding;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

//Any kind of keybinding
public class MCH_Key {

   private final int fixedCode;
   private final KeyBinding binding;
   private int lastCode;
   private boolean isPress;
   private boolean isBeforePress;


   public MCH_Key(int k) {
      this.fixedCode = k;
      this.binding = null;
      this.lastCode = k;
   }

   public MCH_Key(KeyBinding binding) {
      this.fixedCode = 0;
      this.binding = binding;
      this.lastCode = binding.getKeyCode();
   }

   public int getKeyCode() {
      return binding == null ? fixedCode : binding.getKeyCode();
   }

   public boolean matches(KeyBinding candidate) {
      return candidate != null && binding == candidate;
   }

   public boolean isKeyDown() {
      return !this.isBeforePress && this.isPress;
   }

   public boolean isKeyPress() {
      return this.isPress;
   }

   public boolean isKeyUp() {
      return this.isBeforePress && !this.isPress;
   }

   public static void updateAll(MCH_Key[] keys) {
      updateAll(keys, null);
   }

   public static void updateAll(MCH_Key[] keys, Predicate<MCH_Key> consumed) {
      // Filter contextual input before resolving duplicates between the remaining actions.
      for (MCH_Key key : keys) {
         key.update();
         if (key.isPress && consumed != null && consumed.test(key)) key.isPress = false;
      }
      for (int i = 0; i < keys.length; i++) {
         MCH_Key first = keys[i];
         if (!first.isPress) continue;
         for (int j = i + 1; j < keys.length; j++) {
            MCH_Key second = keys[j];
            if (!second.isPress || first.lastCode != second.lastCode || first.sharesEquipmentDefault(second)) continue;
            if (second.priority() > first.priority()) {
               first.isPress = false;
               break;
            }
            second.isPress = false;
         }
      }
   }

   private int priority() {
      if (binding == null) return 0;
      if (!(binding instanceof MCH_ClientKeyBindings.PolledBinding)) return 2;
      return binding.getKeyCodeDefault() == lastCode ? 1 : 0;
   }

   private boolean sharesEquipmentDefault(MCH_Key other) {
      return lastCode == Keyboard.KEY_V && isDefaultEquipment() && other.isDefaultEquipment();
   }

   private boolean isDefaultEquipment() {
      return binding == MCH_ClientKeyBindings.FLARES.binding || binding == MCH_ClientKeyBindings.CHAFF.binding
            || binding == MCH_ClientKeyBindings.MAINTENANCE.binding || binding == MCH_ClientKeyBindings.PROTECTION.binding;
   }

   public void update() {
      int code = getKeyCode();
      boolean down = isKeyDown(code);
      // Rebinding while the physical input is held must not synthesize a press.
      isBeforePress = code == lastCode ? isPress : down;
      isPress = down;
      lastCode = code;
   }

   public void reset() {
      this.isPress = false;
      this.isBeforePress = false;
   }

   public static boolean isKeyDown(int key) {
      if (key > 0) return Keyboard.isCreated() && key < Keyboard.KEYBOARD_SIZE && Keyboard.isKeyDown(key);
      int button = key + 100;
      return key < 0 && Mouse.isCreated() && button >= 0 && button < Mouse.getButtonCount() && Mouse.isButtonDown(button);
   }

   public static boolean isKeyDown(KeyBinding keyBind) {
      return isKeyDown(keyBind.getKeyCode());
   }
}
