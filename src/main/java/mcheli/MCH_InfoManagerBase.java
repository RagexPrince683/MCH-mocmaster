package mcheli;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Base for information managers whose data is published as immutable snapshots. */
public abstract class MCH_InfoManagerBase {

   private String lastPath;
   private String lastType;
   private String lastReloadError = "";

   public abstract MCH_BaseInfo newInfo(String name);
   public abstract Map getMap();
   protected abstract void setMap(Map map);

   /** Copies runtime-only state from an already published entry. */
   protected void preserveRuntimeState(MCH_BaseInfo oldInfo, MCH_BaseInfo newInfo) {}
   protected void onNewReloadEntry(String name, MCH_BaseInfo info) {}

   public boolean load(String path, String type) {
      lastPath = path;
      lastType = type;
      return loadAndPublish(path, type, false);
   }

   private boolean loadAndPublish(String path, String type, boolean reload) {
      Map oldMap = getMap();
      LinkedHashMap newMap = new LinkedHashMap();
      path = path.replace('\\', '/');
      List<String> entries = MCH_ResourceHelper.listResources(path + type, ".txt");
      if(entries == null || entries.isEmpty()) {
         if(reload) {
            setMap(newMap);
            MCH_Lib.Log("Read 0 %s (all definitions removed)", new Object[]{type});
            return true;
         }
         return false;
      }

      for(int i = 0; i < entries.size(); ++i) {
         String resourcePath = entries.get(i);
         MCH_InputFile inFile = new MCH_InputFile();
         int line = 0;
         try {
            String name = MCH_ResourceHelper.getEntryName(resourcePath);
            if(!newMap.containsKey(name) && inFile.openClasspath("/" + resourcePath)) {
               MCH_BaseInfo info = newInfo(name);
               info.filePath = resourcePath;
               String str;
               while((str = inFile.readLine()) != null) {
                  ++line;
                  str = str.trim();
                  int eqIdx = str.indexOf(61);
                  if(eqIdx >= 0 && str.length() > eqIdx + 1) {
                     info.loadItemData(str.substring(0, eqIdx).trim().toLowerCase(), str.substring(eqIdx + 1).trim());
                  }
               }
               if(info.isValidData()) {
                  newMap.put(name, info);
               } else {
                  MCH_Lib.Log("### Invalid definition %s : line=%d; %s %s data",
                        new Object[]{resourcePath, Integer.valueOf(line), reload ? "keeping previous" : "skipping", type});
                  if(reload) return false;
               }
            }
         } catch(Exception e) {
            MCH_Lib.Log("### Definition load failed %s%s; %s %s data",
                  new Object[]{resourcePath, line > 0 ? " : line=" + line : "",
                        reload ? "keeping previous" : "skipping", type});
            e.printStackTrace();
            if(reload) return false;
         } finally {
            inFile.close();
         }
      }

      if(newMap.isEmpty()) return false;
      if(reload) {
         for(Object key : newMap.keySet()) {
            MCH_BaseInfo oldInfo = (MCH_BaseInfo)oldMap.get(key);
            if(oldInfo != null) preserveRuntimeState(oldInfo, (MCH_BaseInfo)newMap.get(key));
            else onNewReloadEntry((String)key, (MCH_BaseInfo)newMap.get(key));
         }
      }
      setMap(newMap); // Single volatile publication; published maps are never mutated.
      MCH_Lib.Log("Read %d %s", new Object[]{Integer.valueOf(newMap.size()), type});
      return true;
   }

   public boolean reload() {
      if(lastPath == null || lastType == null) {
         MCH_Lib.Log("### Cannot reload: never loaded");
         return false;
      }
      return loadAndPublish(lastPath, lastType, true);
   }

   /** Reloads one already-published definition without exposing partial data. */
   public synchronized boolean reloadEntry(String name) {
      MCH_ResourceHelper.refreshResourceSources();
      Map candidate = prepareReload(name, (info, previous, line) -> loadLine(info, line));
      if(candidate == null) return false;
      publishReload(candidate);
      return true;
   }

   @FunctionalInterface
   public interface ReloadLineLoader {
      void load(MCH_BaseInfo info, MCH_BaseInfo previous, String line);
   }

   /** Parses a reload candidate without replacing the current registry. */
   public Map prepareReload(String name, ReloadLineLoader loadLine) {
      lastReloadError = "";
      Map oldMap = getMap();
      MCH_BaseInfo oldInfo = (MCH_BaseInfo)oldMap.get(name);
      if(lastPath == null || lastType == null || (name != null && oldInfo == null)) {
         lastReloadError = "Vehicle definition is not loaded: " + name;
         return null;
      }
      List<String> resources = name == null
            ? MCH_ResourceHelper.listResources(lastPath.replace('\\', '/') + lastType, ".txt")
            : java.util.Collections.singletonList(MCH_ResourceHelper.normalizeAssetPath(oldInfo.filePath));
      if(resources == null || resources.isEmpty()) {
         lastReloadError = "No definitions found for " + lastType;
         return null;
      }
      // Registered vehicle items and saved entities still require their previous definitions.
      Map candidate = new LinkedHashMap(oldMap);
      java.util.Set<String> loaded = new java.util.HashSet<String>();
      for(String resource : resources) {
         String key = name == null ? MCH_ResourceHelper.getEntryName(resource) : name;
         if(!loaded.add(key)) continue;
         MCH_BaseInfo previous = (MCH_BaseInfo)oldMap.get(key);
         MCH_BaseInfo info = readReloadEntry(key, MCH_ResourceHelper.normalizeAssetPath(resource), previous, loadLine);
         if(info == null) return null;
         if(previous != null) preserveRuntimeState(previous, info);
         candidate.put(key, info);
      }
      return candidate;
   }

   public void publishReload(Map candidate) {
      Map oldMap = getMap();
      for(Object key : candidate.keySet()) {
         if(!oldMap.containsKey(key)) onNewReloadEntry((String)key, (MCH_BaseInfo)candidate.get(key));
      }
      setMap(candidate);
   }

   private MCH_BaseInfo readReloadEntry(String name, String resourcePath, MCH_BaseInfo previous, ReloadLineLoader loadLine) {
      int line = 0;
      try(BufferedReader reader = MCH_ResourceHelper.openResource(resourcePath)) {
         if(reader == null) throw new IOException("Resource is missing");
         MCH_BaseInfo newInfo = newInfo(name);
         newInfo.filePath = resourcePath;
         String str;
         while((str = reader.readLine()) != null) {
            ++line;
            loadLine.load(newInfo, previous, str);
         }
         if(!newInfo.isValidData()) throw new IllegalArgumentException("Invalid definition");
         return newInfo;
      } catch(Exception e) {
         lastReloadError = "Parse failed: " + resourcePath + " : line=" + line + " (" + e + ")";
         return null;
      }
   }

   private static void loadLine(MCH_BaseInfo info, String line) {
      String text = line.trim();
      int equals = text.indexOf('=');
      if(equals >= 0 && equals + 1 < text.length())
         info.loadItemData(text.substring(0, equals).trim().toLowerCase(), text.substring(equals + 1).trim());
   }

   public String getLastReloadError() { return lastReloadError; }
}
