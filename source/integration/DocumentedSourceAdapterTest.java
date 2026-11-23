package integration;
import collaboration.runtime.*;
import com.google.gson.*;
import java.nio.file.*;

public class DocumentedSourceAdapterTest {
    public static void main(String[] args)throws Exception {
        JsonObject source=JsonParser.parseString(Files.readString(Path.of("test-fixtures/documented_source_messages.json"))).getAsJsonObject();
        JsonObject out=new Gson().toJsonTree(NativeMessageBatch.translate(source.toString())).getAsJsonObject();
        JsonObject dji=out.getAsJsonArray("messages").get(0).getAsJsonObject().getAsJsonObject("idlMessage");
        check(Math.abs(dji.get("position_x_m").getAsDouble()-Math.toRadians(.0002)*6378137*Math.cos(Math.toRadians(29.56)))<.00001,"DJI longitude projects to east metres");
        check(Math.abs(dji.get("position_y_m").getAsDouble()-Math.toRadians(.0001)*6378137)<.00001,"DJI latitude projects to north metres");
        check(dji.get("battery_pct").getAsInt()==78 && dji.get("speed_mps").getAsDouble()==8.5,"DJI actual property names");
        JsonObject ros=out.getAsJsonArray("messages").get(1).getAsJsonObject().getAsJsonObject("idlMessage");
        check(ros.get("speed_mps").getAsDouble()==5.0,"ROS linear vector magnitude");
        check(ros.get("battery_pct").getAsDouble()==84.0,"ROS fraction to percent");
        check(ros.get("mission_status").getAsString().equals("UNKNOWN"),"no invented mission state");
        check(out.has("unverifiedSources"),"AEP84 limitation retained");
        var broken=source.deepCopy();
        broken.getAsJsonArray("messages").get(1).getAsJsonObject().getAsJsonObject("payload").getAsJsonObject("battery").addProperty("percentage",84);
        reject(broken);
        broken=source.deepCopy();
        broken.getAsJsonArray("messages").get(0).getAsJsonObject().getAsJsonObject("payload").getAsJsonObject("data").remove("horizontal_speed");reject(broken);
        broken=source.deepCopy();broken.getAsJsonArray("messages").get(1).getAsJsonObject().getAsJsonObject("context").addProperty("poseFrameId","map");reject(broken);
        System.out.println("[PASS] Documentation-based DJI/ROS input, coordinate and unit conversion, provenance and invalid-source rejection");
    }
    private static void reject(JsonObject value){try{NativeMessageBatch.translate(value.toString());throw new AssertionError("invalid source accepted");}catch(IllegalArgumentException expected){}}
    private static void check(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
}
