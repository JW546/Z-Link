package integration;
import com.google.gson.*;import server.ModuleServices;import java.nio.file.*;
/** Run with -Xmx64m: a long record history must not retain every full payload on the heap. */
public class ExplanationMemoryTest {
 public static void main(String[] args)throws Exception{
  Path archive=Files.createTempDirectory("zlink-explanation-test-");System.setProperty("zlink.explanation.archive",archive.toString());
  Gson gson=new Gson();
  for(int tick=0;tick<45;tick++){
   JsonObject data=new JsonObject();data.addProperty("missionId","memory-regression");data.addProperty("tick",tick);data.addProperty("largeEvidence","a".repeat(1024*1024));
   ModuleServices.handle("explanation","record",data);
  }
  var history=ModuleServices.handle("explanation","history",new JsonObject());
  if(gson.toJson(history).length()>20000)throw new AssertionError("History still returns all full snapshots");
  var latest=ModuleServices.handle("explanation","latest",new JsonObject());
  if(((Number)latest.get("tick")).intValue()!=44||!latest.containsKey("largeEvidence"))throw new AssertionError("Latest full evidence lost");
  try(var files=Files.list(archive)){if(files.count()!=45)throw new AssertionError("Full evidence not archived");}
  System.out.println("PASS 45 MB evidence history under 64 MB heap; lightweight history and complete archive/latest retained");
 }
}
