package integration;

import simulation.VirtualTrafficSimulationService;
import java.util.*;
import java.nio.file.*;
import com.google.gson.GsonBuilder;

/** Regenerates frontend schema-coverage fixtures from real simulation publications, including tick-zero contracts. */
public class ScenePayloadCatalog {
 @SuppressWarnings("unchecked") public static void main(String[] args) throws Exception {
  VirtualTrafficSimulationService service=new VirtualTrafficSimulationService();
  Map<String,Map<String,Object>> samples=new LinkedHashMap<>();
  try {
   Map<String,Object> state=service.start("beibei-district","从西南大学到吾悦广场，优先安全，遇到拥堵请无人机和路侧单元协同");
   collect((List<Map<String,Object>>)state.get("recentDdsMessages"),samples);
   for(int i=0;i<3;i++)collect(service.tick().ddsMessages,samples);
   Path target=Paths.get("frontend/s/lib/fixtures/scene-publications.json");
   Files.createDirectories(target.getParent());
   Files.writeString(target,new GsonBuilder().setPrettyPrinting().create().toJson(new ArrayList<>(samples.values())));
   System.out.println("Captured "+samples.size()+" actual publication variants, including DSL and IDL, into "+target);
  } finally {service.stop();}
 }
 @SuppressWarnings("unchecked") private static void collect(List<Map<String,Object>> events,Map<String,Map<String,Object>> samples){
  for(Map<String,Object> event:events){
   if(!"PUBLISH".equals(event.get("operation")))continue;
   Map<String,Object> payload=(Map<String,Object>)event.get("payload");
   String signature=event.get("topic")+"|"+payload.get("phase")+"|"+payload.get("targetDevice");
   samples.putIfAbsent(signature,event);
  }
 }
}
