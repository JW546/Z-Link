package integration;

import collaboration.runtime.TaskContractCliMain;
import com.google.gson.*;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;

public class InteractiveTaskContractTest {
    public static void main(String[] args) throws Exception {
        Path directory = Files.createTempDirectory("interactive-contract-");
        try {
            verify(directory.resolve("one.json"), "自车 CAR-NEW-001 在7分钟内前往图书馆，优先安全。", "图书馆", 7);
            verify(directory.resolve("two.json"), "无人机 UAV-NEW-002 在12分钟内侦察 B 区。", "", 12);
            verifyDraft(directory.resolve("draft.json"),"自车 CAR-001 前往图书馆，优先安全。");
            verifyDraft(directory.resolve("plain.json"),"去图书馆，优先安全。");
            reject(directory.resolve("empty.json"), "\n");
            reject(directory.resolve("bad-time.json"), "自车 CAR-X-1 在0分钟内前往校门\n");
            verifyUtf8Process(directory);
            System.out.println("[PASS] Single-sentence input, context binding, explicit missing fields, IDL readiness and UTF-8 round trip");
        } finally {
            try (var files = Files.list(directory)) { for (Path file : files.toList()) Files.delete(file); }
            Files.delete(directory);
        }
    }
    private static void verifyUtf8Process(Path directory) throws Exception {
        String classpath = java.util.Arrays.stream(System.getProperty("java.class.path").split(java.io.File.pathSeparator))
            .map(entry -> Path.of(entry).toAbsolutePath().toString()).collect(java.util.stream.Collectors.joining(java.io.File.pathSeparator));
        Process process = new ProcessBuilder(Path.of(System.getProperty("java.home"),"bin","java.exe").toString(),
            "-Dfile.encoding=GBK", "-Dstdout.encoding=GBK", "-cp", classpath,
            "collaboration.runtime.TaskContractCliMain").directory(directory.toFile()).start();
        String task = "自车 CAR-UTF8-001 前往图书馆，优先安全。";
        try (var input = process.getOutputStream()) {
            input.write((task+"\n").getBytes(StandardCharsets.UTF_8));
        }
        String output = new String(process.getInputStream().readAllBytes(),StandardCharsets.UTF_8);
        String error = new String(process.getErrorStream().readAllBytes(),StandardCharsets.UTF_8);
        check(process.waitFor()==0,"CLI process: "+error);
        check(output.contains("请输入任务：") && output.contains("设备：") && !output.contains("\uFFFD"),"UTF-8 prompts with legacy default encoding");
        Path artifacts = directory.resolve("artifacts");
        try (var files = Files.list(artifacts)) {
            for(Path file : files.toList()) {
                var root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                if(root.has("contract"))check(task.equals(root.getAsJsonObject("contract").get("originalText").getAsString()),"Chinese stdin preserved in JSON");
                Files.delete(file);
            }
        }
        Files.delete(artifacts);
    }
    private static void verify(Path file, String text, String target, int minutes) throws Exception {
        String input = text + "\n";
        Instant now = Instant.parse("2026-11-22T08:00:00Z");
        TaskContractCliMain.run(new BufferedReader(new StringReader(input)),new PrintWriter(new StringWriter()),file,now,
            java.util.Map.of("origin","设备当前位置","latitude",30.1,"longitude",107.2));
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
    private static void verifyDraft(Path file,String text) throws Exception {
        StringWriter output = new StringWriter();
        TaskContractCliMain.run(new BufferedReader(new StringReader(text+"\n")),new PrintWriter(output),file,Instant.now(),java.util.Map.of());
        var root=JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        var contract=root.getAsJsonObject("contract");
        check(root.get("status").getAsString().equals("AWAITING_CONTEXT_OR_CLARIFICATION"),"draft status");
        check(root.get("unifiedTask").isJsonNull(),"no incomplete sendable IDL");
        check(contract.get("source").isJsonNull() && contract.get("deadlineIso8601").isJsonNull(),"no invented origin or deadline");
        check(contract.get("target").getAsString().equals("图书馆"),"natural destination");
        check(!output.toString().contains("起点名称：") && !output.toString().contains("纬度（"),"no followup form prompts");
        check(contract.getAsJsonArray("deviceActions").get(0).getAsJsonObject().get("action").getAsString().equals("NAVIGATE"),"ordinary navigation action");
    }
    private static void reject(Path file,String input) throws Exception {
        try {
            TaskContractCliMain.run(new BufferedReader(new StringReader(input)),new PrintWriter(new StringWriter()),file,Instant.now());
            throw new AssertionError("invalid input accepted");
        } catch (IllegalArgumentException | EOFException expected) { check(!Files.exists(file),"no output for invalid input"); }
    }
    private static void check(boolean valid,String reason) { if(!valid)throw new AssertionError(reason); }
}
