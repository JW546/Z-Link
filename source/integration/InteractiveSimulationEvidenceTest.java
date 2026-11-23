package integration;

import collaboration.runtime.*;
import com.google.gson.*;
import java.io.*;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;

public class InteractiveSimulationEvidenceTest {
    public static void main(String[] args) throws Exception {
        Path dir=Files.createTempDirectory("interactive-simulation-");
        try {
            JsonObject first=generate(dir.resolve("first.json"),"去图书馆，优先安全。");
            check(first.get("status").getAsString().equals("READY_FOR_IDL_ENCODING"),"complete single-sentence result");
            check(first.getAsJsonObject("contract").get("target").getAsString().equals("图书馆"),"destination from speech");
            check(first.getAsJsonObject("runtimeContext").get("sourceType").getAsString().equals("SIMULATED_CONTEXT"),"simulation source visible");
            check(first.getAsJsonObject("fieldSources").get("deadline").getAsString().contains("POLICY"),"default deadline disclosed");
            verify(first);
            JsonObject roleBound=generate(dir.resolve("role.json"),"自车去图书馆，优先安全。");
            check(roleBound.getAsJsonObject("unifiedTask").getAsJsonObject("idlMessage").getAsJsonArray("required_agents").get(0).getAsString().equals("CAR-SIM-001"),"role binds to simulated self");
            JsonObject second=generate(dir.resolve("second.json"),"无人机 UAV-X-1 侦察 A 区，无人机 UAV-AEP84-X-2 巡检 B 区，自车 CAR-X-1 在3分钟内将患者送到校医院，邻车 PEER-CAR-X-1 协同避让，优先安全。");
            check(second.getAsJsonObject("contract").get("timeLimitMinutes").getAsInt()==3,"explicit deadline wins");
            check(second.getAsJsonObject("fieldSources").get("deadline").getAsString().equals("USER_INPUT"),"explicit time source");
            check(second.getAsJsonArray("devices").size()==4,"four participants");
            verify(second);
            JsonObject negative=generate(dir.resolve("negative.json"),"不要去图书馆。");
            check(negative.get("unifiedTask").isJsonNull(),"negation cannot produce ready task");
            JsonObject namedOrigin=generate(dir.resolve("origin.json"),"自车 CAR-001 从校门出发前往图书馆。");
            check(namedOrigin.get("unifiedTask").isJsonNull(),"unknown origin cannot inherit unrelated coordinates");
            check(!namedOrigin.getAsJsonObject("contract").has("sourceCoordinates"),"no mismatched coordinates in draft");
            System.out.println("[PASS] Single-sentence simulated task/status IDL, source provenance, four-adapter mapping and executed round-trip checks");
        } finally {
            try(var files=Files.list(dir)){for(Path file:files.toList())Files.delete(file);}
            Files.delete(dir);
        }
    }
    private static JsonObject generate(Path file,String text)throws Exception {
        StringWriter terminal=new StringWriter();
        TaskContractCliMain.run(new BufferedReader(new StringReader(text+"\n")),new PrintWriter(terminal),file,Instant.parse("2026-11-22T08:00:00.123456Z"));
        check(!terminal.toString().contains("IDL field |"),"mapping details stay out of the primary terminal view");
        var root=JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        if(!root.get("unifiedTask").isJsonNull()) {
            check(!root.has("nativeBatch") && !root.has("unifiedBatch"),"batches are separate files");
            var source=JsonParser.parseString(Files.readString(Path.of(root.get("sourceBatchFile").getAsString()))).getAsJsonObject();
            var unified=JsonParser.parseString(Files.readString(Path.of(root.get("unifiedBatchFile").getAsString()))).getAsJsonObject();
            check(source.getAsJsonArray("messages").size()==4 && !source.has("unifiedBatch"),"input only");
            check(unified.getAsJsonArray("messages").size()==4 && !unified.has("nativeBatch"),"output only");
            source.getAsJsonArray("messages").get(0).getAsJsonObject().getAsJsonObject("payload").addProperty("speedMps",7.25);
            var changed=new Gson().toJsonTree(NativeMessageBatch.translate(source.toString())).getAsJsonObject();
            check(changed.getAsJsonArray("messages").get(0).getAsJsonObject().getAsJsonObject("idlMessage").get("speed_mps").getAsDouble()==7.25,"modified source payload drives translated output");
            var incomplete=source.deepCopy();
            incomplete.getAsJsonArray("messages").get(0).getAsJsonObject().getAsJsonObject("payload").remove("speedMps");
            try{NativeMessageBatch.translate(incomplete.toString());throw new AssertionError("missing speed silently defaulted");}catch(IllegalArgumentException expected){}
            source.getAsJsonArray("messages").get(0).getAsJsonObject().addProperty("protocol","UNSUPPORTED");
            try{NativeMessageBatch.translate(source.toString());throw new AssertionError("unsupported protocol accepted");}catch(IllegalArgumentException expected){}
            check(root.getAsJsonObject("unifiedInstance").get("task").equals(root.get("unifiedTask")),"presentation uses actual generated task");
            check(root.getAsJsonObject("unifiedInstance").getAsJsonArray("deviceStates").size()==root.getAsJsonArray("devices").size(),"presentation includes only actual participants");
        }
        return root;
    }
    private static void verify(JsonObject root)throws Exception {
        var message=root.getAsJsonObject("unifiedTask").getAsJsonObject("idlMessage");
        var contract=root.getAsJsonObject("contract");
        check(message.get("mission_id").equals(contract.get("missionId")),"mission consistency");
        for(var action:contract.getAsJsonArray("deviceActions"))check(action.getAsJsonObject().get("deadlineIso8601").equals(message.get("deadline_iso8601")),"consistent structured deadlines");
        Set<String> actors=new HashSet<>();
        for(var actor:message.getAsJsonArray("required_agents"))actors.add(actor.getAsString());
        Set<String> states=new HashSet<>();
        for(var item:root.getAsJsonArray("devices")) {
            var record=item.getAsJsonObject();
            var status=record.getAsJsonObject("idlMessage");
            states.add(status.get("agent_id").getAsString());
            check(record.get("missionId").equals(message.get("mission_id")),"state mission binding");
            check(record.getAsJsonObject("roundTrip").get("passed").getAsBoolean(),"executed round-trip");
            check(record.getAsJsonObject("taskAction").get("deadlineIso8601").equals(message.get("deadline_iso8601")),"action deadline");
            for(var value:status.entrySet())check(!value.getValue().isJsonNull(),"no empty IDL fields");
            check(status.keySet().equals(statusFields()),"exact status IDL fields");
            check(status.get("mission_status").getAsString().equals("IDLE"),"adapter preserves idle snapshot");
            check(status.get("route").getAsString().equals("UNPLANNED"),"no invented chosen route");
            Instant observed=Instant.parse(status.getAsJsonObject("header").get("timestamp_iso8601").getAsString());
            check(!observed.isBefore(Instant.parse(contract.get("issuedAtIso8601").getAsString())) && !observed.isAfter(Instant.parse(contract.get("deadlineIso8601").getAsString())),"state inside task time window");
        }
        check(states.equals(actors),"exact participant/state binding");
        Set<String> protocols=new HashSet<>();
        for(var item:root.getAsJsonArray("protocolExamples")) {
            var record=item.getAsJsonObject();protocols.add(record.get("protocol").getAsString());
            check(record.getAsJsonObject("roundTrip").get("passed").getAsBoolean(),"four protocol checks");
        }
        check(protocols.size()==4,"four protocol coverage independent from actors");
        check(root.getAsJsonArray("fieldMapping").size()>=19,"mapping table");
        Set<String> mapped=new HashSet<>();
        for(var item:root.getAsJsonArray("fieldMapping")) {
            var row=item.getAsJsonObject();mapped.add(row.get("idlField").getAsString());
            check(row.keySet().containsAll(protocols),"every row covers four source formats");
        }
        Set<String> required=statusFields();required.remove("header");
        check(mapped.containsAll(required),"mapping covers all status members");
    }
    private static Set<String> statusFields()throws Exception {
        String idl=Files.readString(Path.of("idl/urban_intent_collaboration.idl"));
        String body=idl.split("struct RuntimeAgentStatus \\{")[1].split("};")[0];
        var matcher=java.util.regex.Pattern.compile("\\w+\\s+(\\w+)\\s*;").matcher(body);
        Set<String> fields=new HashSet<>();while(matcher.find())fields.add(matcher.group(1));return fields;
    }
    private static void check(boolean condition,String reason){if(!condition)throw new AssertionError(reason);}
}
