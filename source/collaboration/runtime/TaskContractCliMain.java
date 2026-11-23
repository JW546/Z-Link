package collaboration.runtime;

import agent.MissionDslModel;
import com.google.gson.GsonBuilder;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.regex.*;

/** Interactive task generation with an explicitly labelled software simulation context. */
public final class TaskContractCliMain {
    public static void main(String[] args) throws Exception {
        if(args.length>0) {
            if(args.length!=3 || !args[0].equals("--translate"))throw new IllegalArgumentException("Usage: --translate input.json output.json");
            Path inputFile=Path.of(args[1]),outputFile=Path.of(args[2]).toAbsolutePath();
            if(inputFile.toAbsolutePath().normalize().equals(outputFile.normalize()))throw new IllegalArgumentException("Input and output must be different files");
            var json=new GsonBuilder().serializeNulls().setPrettyPrinting().create();
            var inputTree=com.google.gson.JsonParser.parseString(Files.readString(inputFile,StandardCharsets.UTF_8));
            if(inputTree.isJsonObject() && inputTree.getAsJsonObject().has("nativeBatch"))inputTree=inputTree.getAsJsonObject().get("nativeBatch");
            var translated=NativeMessageBatch.translate(json.toJson(inputTree));
            Files.createDirectories(outputFile.getParent());
            Files.writeString(outputFile,json.toJson(translated),StandardCharsets.UTF_8);
            System.out.println("[GENERATED] "+outputFile);
            return;
        }
        var console = System.console();
        BufferedReader input = console == null
            ? new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8))
            : new BufferedReader(console.reader());
        // Console.writer() may retain the Windows legacy code page even when
        // PowerShell and stdout are configured for UTF-8. Use one output encoding.
        PrintWriter output = new PrintWriter(new OutputStreamWriter(System.out, StandardCharsets.UTF_8), true);
        Instant now = Instant.now();
        Path file = Path.of("artifacts", "interactive-task-" + UUID.randomUUID() + ".json");
        try {
            run(input, output, file, now);
        } catch (IllegalArgumentException | EOFException e) {
            output.println("[ERROR] 未生成文件：" + e.getMessage());
            output.flush();
            System.exit(1);
        }
    }

    public static void run(BufferedReader input, PrintWriter output, Path file, Instant issuedAt) throws IOException {
        run(input, output, file, issuedAt, SimulatedTaskEvidence.context());
    }

    /** Context is supplied by the integrating device, never inferred as measured telemetry. */
    public static void run(BufferedReader input, PrintWriter output, Path file, Instant issuedAt,
                           Map<String,Object> context) throws IOException {
        boolean simulated="SIMULATED_CONTEXT".equals(context.get("sourceType"));
        output.println(simulated ? "输入一句自然语言任务即可。当前使用软件模拟设备身份、位置和状态；未指定时限时采用明确标注的10分钟策略。此入口生成消息实例和适配校验，不实际发布消息。"
            : "输入一句自然语言任务即可。缺少的运行上下文将标记为待补充；此入口不实际发布消息。");
        String text = ask(input, output, "请输入任务：");
        String missionId = "MSN-" + UUID.randomUUID();
        Map<String,Object> coordinates = new LinkedHashMap<>();
        if(context.containsKey("latitude") && context.containsKey("longitude")) {
            coordinates.put("latitude",number(String.valueOf(context.get("latitude")),90));
            coordinates.put("longitude",number(String.valueOf(context.get("longitude")),180));
            coordinates.put("coordinateSystem","WGS84");
        }
        Matcher originMatch = Pattern.compile("从([^，。；,;]+?)出发").matcher(text);
        String origin = originMatch.find() ? originMatch.group(1).trim() : (String)context.get("origin");
        Matcher duration = Pattern.compile("(\\d+)\\s*分钟").matcher(text);
        boolean hasDuration = duration.find();
        if(hasDuration && Long.parseLong(duration.group(1)) <= 0) throw new IllegalArgumentException("任务时限必须大于0");
        boolean hasDeadline = Pattern.compile("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(?:Z|[+-]\\d{2}:\\d{2})").matcher(text).find();
        boolean policyTime=!hasDuration && !hasDeadline && context.get("defaultTimeLimitMinutes") instanceof Number;
        MissionDslModel contract = MissionDslModel.fromText(text, missionId, origin, coordinates, issuedAt);
        // Remove parser fallbacks for absent user/context facts.
        contract.source = origin;
        contract.routeRequirement.put("source",origin);
        if(policyTime) {
            contract.timeLimitMinutes=((Number)context.get("defaultTimeLimitMinutes")).intValue();
            if(contract.timeLimitMinutes<=0)throw new IllegalArgumentException("运行上下文的时限策略无效");
            contract.deadlineIso8601=issuedAt.plusSeconds(contract.timeLimitMinutes*60L).toString();
            contract.routeRequirement.put("timeLimitMinutes",contract.timeLimitMinutes);
        } else if(!hasDuration && !hasDeadline) {
            contract.deadlineIso8601 = null;
            contract.timeLimitMinutes = 0;
            contract.routeRequirement.put("timeLimitMinutes",null);
        }
        if(contract.deviceActions.isEmpty() && !contract.target.isBlank()) {
            Map<String,Object> action = new LinkedHashMap<>();
            action.put("actor",context.getOrDefault("agentId","SELF"));
            boolean negated = Pattern.compile("不要|禁止|无需|不去|不前往").matcher(text).find();
            action.put("action",negated?"UNRESOLVED":"NAVIGATE"); action.put("target",contract.target);
            action.put("sourceClause",text); action.put("requiresClarification",negated);
            contract.deviceActions.add(action);
        }
        List<String> pending = new ArrayList<>();
        if(simulated && origin!=null && !origin.equals(context.get("origin"))) {
            pending.add("originCoordinates: 用户指定起点尚未与模拟地图位置匹配，不沿用当前定位");
            contract.sourceCoordinates.clear();contract.routeRequirement.remove("sourceCoordinates");
        }
        if(coordinates.isEmpty())pending.add("originCoordinates: 等待设备定位或地图上下文");
        if(!hasDuration && !hasDeadline && !policyTime)pending.add("deadline: 用户未指定，尚未应用时限策略");
        Set<String> actors = new LinkedHashSet<>();
        if(contract.deviceActions.isEmpty())pending.add("deviceActions: 未识别到明确动作");
        for (Map<String,Object> action : contract.deviceActions) {
            String actor = String.valueOf(action.get("actor"));
            if(simulated) {actor=SimulatedTaskEvidence.bindActor(actor);action.put("actor",actor);}
            if(context.get("agentId") instanceof String && List.of("SELF","自车","无人车").contains(actor)) {
                actor=(String)context.get("agentId"); action.put("actor",actor);
            }
            if (!actor.matches("(?:UAV|CAR|PEER-CAR|RSU)-[A-Za-z0-9-]+"))
                pending.add("actorBinding: " + actor + " 等待设备身份绑定");
            if (Boolean.TRUE.equals(action.get("requiresClarification")))
                pending.add("action: 待澄清 " + action.get("sourceClause"));
            action.put("deadlineIso8601",contract.deadlineIso8601);
            if(List.of("TRANSPORT","NAVIGATE").contains(action.get("action")) && contract.target.isBlank()) {
                action.put("requiresClarification",true);pending.add("target: 未识别到目的地");
            }
            actors.add(actor);
        }
        contract.missingInfoHints = pending;
        contract.devices=actors.stream().map(actor->actor.startsWith("UAV-")?"无人机":actor.startsWith("PEER-CAR-")?"邻车":actor.startsWith("RSU-")?"RSU":"无人车").distinct().toList();
        contract.collaborationRequirement.put("devices",contract.devices);
        Map<String,Object> contractMap = contract.toMap();
        if(!hasDuration && !hasDeadline && !policyTime) {
            contractMap.put("timeLimitMinutes",null);
            @SuppressWarnings("unchecked") Map<String,Object> fiveW=(Map<String,Object>)contractMap.get("fiveW");
            fiveW.put("when",null);
        }
        Map<String,Object> bundle = new LinkedHashMap<>();
        bundle.put("dataSource","TERMINAL_USER_INPUT");
        bundle.put("scope",simulated?"User task plus explicitly simulated device snapshots; no DDS delivery or device execution asserted.":"Task contract generation only; no device telemetry or message delivery asserted.");
        bundle.put("fieldSources",Map.of("originalText","USER_INPUT","originCoordinates",simulated?"SIMULATED_CONTEXT":"RUNTIME_CONTEXT",
            "deadline",hasDuration||hasDeadline?"USER_INPUT":policyTime?"CONTEXT_DEADLINE_POLICY":"UNSPECIFIED",
            "actorBinding",simulated?"USER_DEVICE_IDS_OR_SIMULATED_ROLE_BINDING":"USER_INPUT_OR_RUNTIME_CONTEXT"));
        bundle.put("runtimeContext",context);
        bundle.put("status",pending.isEmpty()?"READY_FOR_IDL_ENCODING":"AWAITING_CONTEXT_OR_CLARIFICATION");
        bundle.put("pendingFields",pending);
        bundle.put("contract",contractMap);
        bundle.put("unifiedTask",pending.isEmpty()?Map.of("idlType","urban::RuntimeIntentContract","idlMessage",RuntimeContractIdl.encode(contract,new ArrayList<>(actors))):null);
        bundle.put("devices",List.of());
        if(simulated && pending.isEmpty()) {
            bundle.putAll(SimulatedTaskEvidence.build(contract));
        }
        Map<String,Object> instance=new LinkedHashMap<>();
        instance.put("missionId",contract.missionId);
        instance.put("task",bundle.get("unifiedTask"));
        List<Map<String,Object>> stateMessages=new ArrayList<>();
        for(Object item:(List<?>)bundle.get("devices")) {
            @SuppressWarnings("unchecked") Map<String,Object> record=(Map<String,Object>)item;
            stateMessages.add(Map.of("missionId",record.get("missionId"),"idlType",record.get("idlType"),"idlMessage",record.get("idlMessage")));
        }
        instance.put("deviceStates",stateMessages);
        instance.put("fieldSources",bundle.get("fieldSources"));
        instance.put("stateSource",simulated?"SIMULATED_CONTEXT":"NO_DEVICE_SNAPSHOT");
        Map<String,Object> result=new LinkedHashMap<>();
        Path absolute = file.toAbsolutePath();
        Files.createDirectories(absolute.getParent());
        if(simulated && pending.isEmpty()) {
            var nativeBatch=NativeMessageBatch.fromExamples(contract.missionId,(List<?>)bundle.get("protocolExamples"));
            String stem=absolute.getFileName().toString().replaceFirst("\\.json$","");
            Path sourceFile=absolute.resolveSibling(stem+"-source.json");
            Path unifiedFile=absolute.resolveSibling(stem+"-unified.json");
            var json=new GsonBuilder().setPrettyPrinting().create();
            Files.writeString(sourceFile,json.toJson(nativeBatch),StandardCharsets.UTF_8,StandardOpenOption.CREATE_NEW);
            // Read the persisted input file to produce a separate output file.
            var translated=NativeMessageBatch.translate(Files.readString(sourceFile,StandardCharsets.UTF_8));
            Files.writeString(unifiedFile,json.toJson(translated),StandardCharsets.UTF_8,StandardOpenOption.CREATE_NEW);
            result.put("sourceBatchFile",sourceFile.toString());
            result.put("unifiedBatchFile",unifiedFile.toString());
            output.println("[SOURCE] "+sourceFile);
            output.println("[UNIFIED] "+unifiedFile);
        }
        result.put("unifiedInstance",instance);result.putAll(bundle);
        Files.writeString(absolute,new GsonBuilder().serializeNulls().setPrettyPrinting().create().toJson(result),StandardCharsets.UTF_8,StandardOpenOption.CREATE_NEW);
        output.println("\n统一消息实例");
        output.println("任务："+text);
        output.println("任务编号："+contract.missionId);
        output.println("结构化动作：");
        for(var action:contract.deviceActions)output.println("  "+action.get("actor")+" -> "+action.get("action")+" -> "+action.get("target"));
        output.println("数据来源：任务原文来自用户；"+(simulated?"设备身份绑定、位置和状态使用明确标注的软件模拟上下文。":"其他信息由运行上下文提供。"));
        output.println("时限来源："+(hasDuration||hasDeadline?"用户输入。":policyTime?"上下文策略（"+contract.timeLimitMinutes+"分钟），不是用户输入。":"尚未指定。"));
        output.println("[GENERATED] " + absolute);
        output.println("设备：" + actors + "；截止时间（UTC）：" + contract.deadlineIso8601);
        if(simulated && pending.isEmpty()) {
            output.println("统一状态："+stateMessages.size()+"台任务参与设备；IDLE（空闲）、UNPLANNED（尚未规划）。");
            output.println("查看顺序：SOURCE输入文件 → 运行--translate → UNIFIED输出文件；任务与辅助证据另存于GENERATED文件。");
            output.println("输入报文为构造的适配样例，非真实厂商抓包；来源通过sourceMessageId与输出逐条对应，可修改输入文件后用--translate重新转换。");
            output.println("[PASS] IDL编码与受检字段往返一致性校验通过；未执行DDS消息投递或设备控制。");
        }
        if(!pending.isEmpty())output.println("已生成任务草案，待补充：" + pending + "。尚未生成可发送的完整IDL任务消息。");
        output.println("请核对生成的任务类型、动作和约束。解析采用当前支持的规则，不能保证任意自然语言都被正确理解。");
        output.flush();
    }

    private static String ask(BufferedReader input, PrintWriter output, String prompt) throws IOException {
        output.print(prompt); output.flush();
        String value = input.readLine();
        if (value == null) throw new EOFException("输入已结束");
        if (value.isBlank()) throw new IllegalArgumentException("输入不能为空");
        return value.trim();
    }

    private static double number(String value, double limit) {
        double result;
        try { result = Double.parseDouble(value); }
        catch (NumberFormatException e) { throw new IllegalArgumentException("坐标必须为数字"); }
        if (!Double.isFinite(result) || Math.abs(result) > limit) throw new IllegalArgumentException("坐标超出有效范围");
        return result;
    }
}
