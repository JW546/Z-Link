package collaboration.runtime;

import agent.MissionDslModel;
import com.google.gson.GsonBuilder;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;

/** Interactive task-contract generation; never synthesizes device observations. */
public final class TaskContractCliMain {
    public static void main(String[] args) throws Exception {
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
        output.println("自然语言任务 → DSL契约 → IDL任务消息。此入口只生成文件，不发布消息，不生成设备状态。\n请使用明确设备编号（UAV-、CAR-、PEER-CAR-、RSU-开头）和动作；下列补充信息以你的输入为准。");
        String text = ask(input, output, "请输入任务：");
        String origin = ask(input, output, "起点名称：");
        double lat = number(ask(input, output, "起点WGS84纬度（-90至90）："), 90);
        double lon = number(ask(input, output, "起点WGS84经度（-180至180）："), 180);
        String target = ask(input, output, "任务目的地（区域任务可填写区域名）：");
        int minutes;
        try { minutes = Integer.parseInt(ask(input, output, "从现在起的任务时限（正整数分钟）：")); }
        catch (NumberFormatException e) { throw new IllegalArgumentException("时限必须是正整数分钟"); }
        if (minutes <= 0) throw new IllegalArgumentException("时限必须大于0");
        String missionId = "MSN-" + UUID.randomUUID();
        Map<String,Object> coordinates = Map.of("latitude",lat,"longitude",lon,"coordinateSystem","WGS84");
        MissionDslModel contract = MissionDslModel.fromText(text, missionId, origin, coordinates, issuedAt);
        contract.target = target;
        contract.timeLimitMinutes = minutes;
        contract.deadlineIso8601 = issuedAt.plusSeconds(minutes * 60L).toString();
        contract.routeRequirement.put("target",target);
        contract.routeRequirement.put("timeLimitMinutes",minutes);
        Set<String> actors = new LinkedHashSet<>();
        if (contract.deviceActions.isEmpty()) throw new IllegalArgumentException("未识别到设备及动作，请明确填写设备编号和动作");
        for (Map<String,Object> action : contract.deviceActions) {
            String actor = String.valueOf(action.get("actor"));
            if (!actor.matches("(?:UAV|CAR|PEER-CAR|RSU)-[A-Za-z0-9-]+"))
                throw new IllegalArgumentException("设备需要明确编号：" + actor);
            if (Boolean.TRUE.equals(action.get("requiresClarification")))
                throw new IllegalArgumentException("动作或作用对象尚不明确：" + action.get("sourceClause"));
            action.put("deadlineIso8601",contract.deadlineIso8601);
            if (List.of("TRANSPORT","NAVIGATE").contains(action.get("action"))) action.put("target",target);
            actors.add(actor);
        }
        Map<String,Object> message = RuntimeContractIdl.encode(contract, new ArrayList<>(actors));
        Map<String,Object> bundle = new LinkedHashMap<>();
        bundle.put("dataSource","TERMINAL_USER_INPUT");
        bundle.put("scope","Task contract generation only; no device telemetry or message delivery is asserted.");
        bundle.put("explicitInputs",Map.of("origin",origin,"coordinates",coordinates,"target",target,"timeLimitMinutes",minutes));
        bundle.put("contract",contract.toMap());
        bundle.put("unifiedTask",Map.of("idlType","urban::RuntimeIntentContract","idlMessage",message));
        bundle.put("devices",List.of());
        Path absolute = file.toAbsolutePath();
        Files.createDirectories(absolute.getParent());
        Files.writeString(absolute,new GsonBuilder().setPrettyPrinting().create().toJson(bundle),StandardCharsets.UTF_8,StandardOpenOption.CREATE_NEW);
        output.println("[GENERATED] " + absolute);
        output.println("设备：" + actors + "；截止时间（UTC）：" + contract.deadlineIso8601);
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
