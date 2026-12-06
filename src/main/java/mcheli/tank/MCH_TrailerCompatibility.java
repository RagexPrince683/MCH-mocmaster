package mcheli.tank;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.StatCollector;

/** Resolves fifth-wheel partners from the current tank-definition snapshot. */
public final class MCH_TrailerCompatibility {
   private static Map<?, ?> indexedRegistry;
   private static final Map<String, List<MCH_TankInfo>> tractors = new HashMap<>();
   private static final Map<String, List<MCH_TankInfo>> trailers = new HashMap<>();

   private MCH_TrailerCompatibility() {}

   public static boolean supportsCoupling(MCH_TankInfo info) {
      return info != null && info.semiTrailer.hitch != null && !info.semiTrailer.group.isEmpty();
   }

   public static boolean compatible(MCH_TankInfo tractor, MCH_TankInfo trailer) {
      return supportsCoupling(tractor) && supportsCoupling(trailer)
            && !tractor.semiTrailer.trailer && trailer.semiTrailer.trailer
            && tractor.semiTrailer.group.equals(trailer.semiTrailer.group);
   }

   private static synchronized List<MCH_TankInfo> partners(MCH_TankInfo info) {
      Map<?, ?> registry = MCH_TankInfoManager.map;
      if(registry != indexedRegistry) {
         tractors.clear();
         trailers.clear();
         for(Object value : registry.values()) {
            MCH_TankInfo candidate = (MCH_TankInfo)value;
            if(supportsCoupling(candidate)) {
               Map<String, List<MCH_TankInfo>> index = candidate.semiTrailer.trailer ? trailers : tractors;
               index.computeIfAbsent(candidate.semiTrailer.group, group -> new ArrayList<>()).add(candidate);
            }
         }
         indexedRegistry = registry;
      }
      Map<String, List<MCH_TankInfo>> opposite = info.semiTrailer.trailer ? tractors : trailers;
      return opposite.getOrDefault(info.semiTrailer.group, Collections.emptyList());
   }

   static List<String> partnerNames(MCH_TankInfo info) {
      Collator order = Collator.getInstance();
      TreeSet<String> names = new TreeSet<>((a, b) -> {
         int result = order.compare(a, b);
         return result == 0 ? a.compareTo(b) : result;
      });
      for(MCH_TankInfo candidate : partners(info)) {
         if(candidate.item != null && (info.semiTrailer.trailer ? compatible(candidate, info) : compatible(info, candidate))) {
            names.add(displayName(candidate));
         }
      }
      return new ArrayList<>(names);
   }

   static String heading(MCH_TankInfo info) {
      return StatCollector.translateToLocal(info.semiTrailer.trailer
            ? "mcheli.trailer.compatible_tractors" : "mcheli.trailer.compatible_trailers");
   }

   static String displayName(MCH_TankInfo info) {
      String key = info.item == null ? "" : info.item.getUnlocalizedName() + ".name";
      return !key.isEmpty() && StatCollector.canTranslate(key) ? StatCollector.translateToLocal(key) : fallbackName(info);
   }

   static IChatComponent chatName(MCH_TankInfo info) {
      return info.item != null ? new ChatComponentTranslation(info.item.getUnlocalizedName() + ".name")
            : new ChatComponentText(fallbackName(info));
   }

   private static String fallbackName(MCH_TankInfo info) {
      return info.displayName != null && !info.displayName.trim().isEmpty()
            ? info.displayName : StatCollector.translateToLocal("mcheli.trailer.unnamed");
   }
}
