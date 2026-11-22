package integration;

import collaboration.runtime.TaskContractCliMain;
import com.google.gson.*;
import java.io.*;
import java.nio.file.*;
import java.time.Instant;

public class InteractiveTaskContractTest {
    public static void main(String[] args) throws Exception {
        Path directory = Files.createTempDirectory("interactive-contract-");
        try {
            verify(directory.resolve("one.json"), "自车 CAR-NEW-001 前往图书馆，优先安全。", "图书馆", 7);
            verify(directory.resolve("two.json"), "无人机 UAV-NEW-002 侦察 B 区。", "B 区", 12);
            reject(directory.resolve("empty.json"), "\n");
            reject(directory.resolve("bad-coordinate.json"), "自车 CAR-X-1 前往校门\n校内\n91\n");
            reject(directory.resolve("ambiguous.json"), "无人车待命\n校内\n29\n106\n校门\n5\n");
            reject(directory.resolve("bad-time.json"), "自车 CAR-X-1 前往校门\n校内\n29\n106\n校门\n0\n");
            System.out.println("[PASS] Interactive input, independent outputs, explicit metadata, IDL consistency and invalid-input rejection");
        } finally {
            try (var files = Files.list(directory)) { for (Path file : files.toList()) Files.delete(file); }
            Files.delete(directory);
        }
    }
    private static void verify(Path file, String text, String target, int minutes) throws Exception {
        String input = text + "\n新起点\n30.1\n107.2\n" + target + "\n" + minutes + "\n";
        Instant now = Instant.parse("2026-11-22T08:00:00Z");
        TaskContractCliMain.run(new BufferedReader(new StringReader(input)),new PrintWriter(new StringWriter()),file,now);
        JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        JsonObject contract = root.getAsJsonObject("contract");
        JsonObject message = root.getAsJsonObject("unifiedTask").getAsJsonObject("idlMessage");
        check(text.equals(contract.get("originalText").getAsString()),"original text");
        check(target.equals(contract.get("target").getAsString()),"target");
        check(now.plusSeconds(minutes*60L).toString().equals(message.get("deadline_iso8601").getAsString()),"deadline");
        check(message.get("origin_latitude").getAsDouble()==30.1,"origin");
        check(root.getAsJsonArray("devices").isEmpty(),"no fabricated status");
        check(message.getAsJsonArray("required_agents").size()==1,"no fixed devices");
        for (JsonElement element : contract.getAsJsonArray("deviceActions"))
            check(element.getAsJsonObject().get("deadlineIso8601").equals(message.get("deadline_iso8601")),"action deadline");
    }
    private static void reject(Path file,String input) throws Exception {
        try {
            TaskContractCliMain.run(new BufferedReader(new StringReader(input)),new PrintWriter(new StringWriter()),file,Instant.now());
            throw new AssertionError("invalid input accepted");
        } catch (IllegalArgumentException | EOFException expected) { check(!Files.exists(file),"no output for invalid input"); }
    }
    private static void check(boolean valid,String reason) { if(!valid)throw new AssertionError(reason); }
}
