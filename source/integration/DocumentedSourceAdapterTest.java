package integration;
import collaboration.runtime.*;
import com.google.gson.*;
import java.nio.file.*;

public class DocumentedSourceAdapterTest {
    public static void main(String[] args)throws Exception {
        JsonObject source=JsonParser.parseString(Files.readString(Path.of("test-fixtures/documented_source_messages.json"))).getAsJsonObject();
        JsonObject out=new Gson().toJsonTree(NativeMessageBatch.translate(source.toString())).getAsJsonObject();
        for(var item:source.getAsJsonArray("messages")) {
            var entry=item.getAsJsonObject();
            check(!entry.has("sourceReferences") && !entry.has("sourceDocumentSha256"),"input has no reference metadata");
        }
        for(var item:out.getAsJsonArray("messages")) {
            var entry=item.getAsJsonObject();
            check(!entry.has("sourceReferences"),"output omits reference metadata");
            if(entry.has("conversionEvidence"))check(!entry.getAsJsonObject("conversionEvidence").has("source"),"conversion notes omit document citations");
            check(entry.has("dataSource"),"test data classification retained");
        }
        JsonObject dji=out.getAsJsonArray("messages").get(0).getAsJsonObject().getAsJsonObject("idlMessage");
        check(Math.abs(dji.get("position_x_m").getAsDouble()-Math.toRadians(.0002)*6378137*Math.cos(Math.toRadians(29.56)))<.00001,"DJI longitude projects to east metres");
        check(Math.abs(dji.get("position_y_m").getAsDouble()-Math.toRadians(.0001)*6378137)<.00001,"DJI latitude projects to north metres");
        check(dji.get("battery_pct").getAsInt()==78 && dji.get("speed_mps").getAsDouble()==8.5,"DJI actual property names");
        JsonObject ros=out.getAsJsonArray("messages").get(1).getAsJsonObject().getAsJsonObject("idlMessage");
        check(ros.get("speed_mps").getAsDouble()==5.0,"ROS linear vector magnitude");
        check(ros.get("battery_pct").getAsDouble()==84.0,"ROS fraction to percent");
        check(ros.get("mission_status").getAsString().equals("UNKNOWN"),"no invented mission state");
        JsonObject aep=out.getAsJsonArray("messages").get(3).getAsJsonObject().getAsJsonObject("idlMessage");
        check(aep.get("message_type").getAsString().equals("101"),"correct inertial-state message number");
        check(aep.get("speed_mps").getAsDouble()==13.0,"AEP84 north east down vector magnitude");
        check(Math.abs(aep.get("position_y_m").getAsDouble()-Math.toRadians(.0001)*6378137)<.00001,"radians to metres");
        check(aep.get("position_z_m").getAsDouble()==120,"AGL plus ground minus origin height");
        check(!out.has("unverifiedSources"),"provided standard now supports documented field subset");
        var broken=source.deepCopy();
        broken.getAsJsonArray("messages").get(1).getAsJsonObject().getAsJsonObject("payload").getAsJsonObject("battery").addProperty("percentage",84);
        reject(broken);
        broken=source.deepCopy();
        broken.getAsJsonArray("messages").get(0).getAsJsonObject().getAsJsonObject("payload").getAsJsonObject("data").remove("horizontal_speed");reject(broken);
        broken=source.deepCopy();broken.getAsJsonArray("messages").get(1).getAsJsonObject().getAsJsonObject("context").addProperty("poseFrameId","map");reject(broken);
        broken=source.deepCopy();broken.getAsJsonArray("messages").get(3).getAsJsonObject().getAsJsonObject("payload").getAsJsonObject("fields").addProperty("0101.04",29.56);reject(broken);
        System.out.println("[PASS] Documented DJI/ROS/AEP84 field inputs, coordinate and unit conversion, provenance and invalid-source rejection");
    }
    private static void reject(JsonObject value){try{NativeMessageBatch.translate(value.toString());throw new AssertionError("invalid source accepted");}catch(IllegalArgumentException expected){}}
    private static void check(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
}
