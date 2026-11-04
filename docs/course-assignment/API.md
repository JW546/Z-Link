# API 文档（源码核对版）

默认地址 `http://localhost:8080`；端口可由启动参数修改。请求与响应为 `application/json`，GET 参数在查询串中。

以下字段由处理器静态提取，属于可见字段索引，嵌套 Map 的完整结构以附带处理器及被调用类为准。未对运行时作在线验证。

公共包装：OPTIONS 204；参数异常 400；其他异常 500。鉴权为本地演示逻辑，不能视为生产安全鉴权。


## A01 /api/health

- 请求方式：GET。请求类型：查询参数 / 无请求体；响应类型：JSON。

- 输入字段：无直接字段；详见源码调用。

- 输出字段：ok, service, timestamp, message, qwen。

- 证据：`source/server/FrontendApiServer.java:152`。

```java

private static void health(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "GET");
        Map<String, Object> response = new LinkedHashMap<String, Object>();
        response.put("ok", true);
        response.put("service", "drone-intent-java-api");
        response.put("timestamp", System.currentTimeMillis());
        response.put("message", "前后端 API 已融合，支持自然语言识别、Agent 规划、DDS 主题和设备动作。");
        DeepSeekConfig llm = new DeepSeekConfig();
        Map<String, Object> qwen = new LinkedHashMap<String, Object>();
        qwen.put("enabled", llm.isEnabled());
        qwen.put("provider", llm.getBaseUrl() != null && llm.getBaseUrl().toLowerCase().contains("dashscope") ? "qwen-compatible" : "deepseek-compatible");
        qwen.put("model", llm.getModel());
        qwen.put("baseUrl", llm.getBaseUrl());
        response.put("qwen", qwen);
        sendJson(exchange, 200, response);
    }

```


## A02 /api/auth/login

- 请求方式：POST。请求类型：JSON body；响应类型：JSON。

- 输入字段：username, password。

- 输出字段：token, user。

- 证据：`source/server/FrontendApiServer.java:169`。

```java

private static void login(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "POST");
        JsonObject body = requestJson(exchange);
        String username = requiredString(body, "username");
        String password = requiredString(body, "password");
        if (!isValidLogin(username, password)) {
            sendJson(exchange, 401, actionResult(false, "用户名或密码错误"));
            return;
        }
        Map<String, Object> user = new LinkedHashMap<String, Object>();
        user.put("id", "u-" + username.toLowerCase());
        user.put("username", username);
        user.put("displayName", "指挥员 " + username);
        user.put("role", "mission-commander");
        user.put("permissions", Arrays.asList("mission:write", "dds:publish", "device:dispatch", "capability:run"));

        Map<String, Object> response = actionResult(true, "登录成功，后端会话已建立");
        response.put("token", "local-session-" + username + "-" + System.currentTimeMillis());
        response.put("user", user);
        sendJson(exchange, 200, response);
    }

```


## A03 /api/auth/logout

- 请求方式：POST。请求类型：JSON body；响应类型：JSON。

- 输入字段：无直接字段；详见源码调用。

- 输出字段：委托模块返回或 actionResult；见处理器。

- 证据：`source/server/FrontendApiServer.java:191`。

```java

private static void logout(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "POST");
        sendJson(exchange, 200, actionResult(true, "已退出登录"));
    }

```


## A04 /api/capabilities

- 请求方式：GET。请求类型：查询参数 / 无请求体；响应类型：JSON。

- 输入字段：无直接字段；详见源码调用。

- 输出字段：ok, updatedAt, summary, groups。

- 证据：`source/server/FrontendApiServer.java:196`。

```java

private static void listCapabilities(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "GET");
        Map<String, Object> response = new LinkedHashMap<String, Object>();
        response.put("ok", true);
        response.put("updatedAt", System.currentTimeMillis());
        response.put("summary", "后端能力已按 NLU/DSL/Java、Agent/LLM、DDS/IDL、地图、协议车辆、Benchmark/Demo 统一暴露；硬件或长任务依赖先走模拟动作。");
        response.put("groups", backendCapabilityGroups());
        sendJson(exchange, 200, response);
    }

```


## A05 /api/capability/action

- 请求方式：POST。请求类型：JSON body；响应类型：JSON。

- 输入字段：capabilityId, action, input, episodes。

- 输出字段：capabilityId, action, timestamp, mode, data, simulated。

- 证据：`source/server/FrontendApiServer.java:206`。

```java

private static void capabilityAction(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "POST");
        JsonObject body = requestJson(exchange);
        String capabilityId = requiredString(body, "capabilityId");
        String action = body.has("action") ? body.get("action").getAsString() : "run";
        String input = body.has("input") ? body.get("input").getAsString() : "从重庆市观音桥步行街出发，派无人机去解放碑巡检并保持 DDS 同步";

        Map<String, Object> response = actionResult(true, "能力 " + capabilityId + " 已执行动作：" + action);
        response.put("capabilityId", capabilityId);
        response.put("action", action);
        response.put("timestamp", System.currentTimeMillis());

        if ("nlu.pipeline".equals(capabilityId)) {
            PipelineArtifacts artifacts = runOriginalPipeline(input, "cap_" + System.currentTimeMillis());
            Map<String, Object> data = new LinkedHashMap<String, Object>();
            data.put("dslPreview", artifacts.dslCode);
            data.put("dslFilePath", artifacts.dslFilePath);
            data.put("javaFilePath", artifacts.javaFilePath);
            data.put("javaClassName", artifacts.javaClassName);
            data.put("compileStatus", artifacts.compileStatus);
            data.put("javaCode", artifacts.javaCode);
            response.put("mode", artifacts.compileStatus.startsWith("ORIGINAL") ? "real" : "fallback");
            response.put("data", data);
        } else if ("agent.qwenHealth".equals(capabilityId)) {
            response.put("mode", "real");
            response.put("data", qwenHealth());
        } else if ("policy.rlTraining".equals(capabilityId)) {
            int episodes = body.has("episodes") ? body.get("episodes").getAsInt() : 120;
            response.put("mode", "simulation-training");
            response.put("data", ROUTE_TRAINING.runExperiment(episodes));
        } else if ("map.route".equals(capabilityId)) {
            response.put("mode", "real-with-fallback");
            response.put("data", mapOverlay(input));
        } else if ("dds.topicCatalog".equals(capabilityId)) {
            Map<String, Object> data = new LinkedHashMap<String, Object>();
            data.put("subscribeTopics", capabilitySubscribeTopics());
            data.put("publishTopics", capabilityPublishTopics("MSN-CAPABILITY"));
            response.put("mode", "real-schema");
            response.put("data", data);
        } else if ("mission.list".equals(capabilityId)) {
            response.put("mode", "real");
            response.put("data", MISSIONS);
        } else if ("device.list".equals(capabilityId)) {
            response.put("mode", "real");
            response.put("data", DEVICES);
        } else {
            response.put("mode", "simulated");
            response.put("simulated", true);
            response.put("data", simulatedCapabilityData(capabilityId, action, input));
        }
        sendJson(exchange, 200, response);
    }

```


## A06 /api/nlu/parse

- 请求方式：POST。请求类型：JSON body；响应类型：JSON。

- 输入字段：text（requestText 必填；simulate 有默认回退）。

- 输出字段：intentSummary, confidence, agentNarrative, entities, constraints, risks, naturalLanguagePlanHint。

- 证据：`source/server/FrontendApiServer.java:259`。

```java

private static void parseIntent(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "POST");
        String text = requestText(exchange);
        Map<String, Object> response = new LinkedHashMap<String, Object>();
        response.put("intentSummary", summarizeIntent(text));
        response.put("confidence", text.length() > 15 ? 0.93 : 0.82);
        response.put("agentNarrative", agentNarrative(text));
        response.put("entities", Arrays.asList(
            pair("乘客意图", containsIgnoreCase(text, "安全") || containsIgnoreCase(text, "稳") ? "安全稳定优先" : "时效与风险平衡"),
            pair("目标地点", extractDestinationLabel(text)),
            pair("协同设备", "无人车 + 后车 + 无人机 + 合规广域中继")
        ));
        response.put("constraints", Arrays.asList("车辆必须自主融合建议并决策", "合规广域链路只提供态势，不进行远程派单", "DDS 订阅/发布主题需保持 QoS 与 IDL 类型一致"));
        response.put("risks", Arrays.asList("前方拥堵状态可能突变", "无人机前视感知存在短时延迟", "邻车建议与全局态势可能冲突，需要置信度融合"));
        response.put("naturalLanguagePlanHint", "Agent 将先发布乘客意图 DSL，再订阅后车、无人机、路口与合规广域态势，最后由车辆发布路线建议和重规划触发。");
        sendJson(exchange, 200, response);
    }

```


## A07 /api/agent/plan

- 请求方式：POST。请求类型：JSON body；响应类型：JSON。

- 输入字段：text（requestText 必填；simulate 有默认回退）。

- 输出字段：missionId, planNarrative, agentNarrative, dslPreview, dslFilePath, javaFilePath, javaClassName, compileStatus, javaCode, steps, subscribeTopics, publishTopics, kpis, linkStrategy, mapOverlay, collaboration, platformPlan, structuredDsl, ddsSimulation, communicationLogs, riskWarnings, riskAssessment, topicTopology, activeFaults, fallbackStrategies, ddsRuntimeMode, executionTimeline, dashboardTrace。

- 证据：`source/server/FrontendApiServer.java:277`。

```java

private static void generatePlan(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "POST");
        String text = requestText(exchange);
        String missionId = "MSN-" + System.currentTimeMillis();

        Map<String, Object> apiPlan = API_FACADE.generatePlan(text, missionId);
        @SuppressWarnings("unchecked")
        Map<String, Object> collaboration = (Map<String, Object>) apiPlan.get("collaboration");
        @SuppressWarnings("unchecked")
        Map<String, Object> platformPlan = (Map<String, Object>) apiPlan.get("platformPlan");
        @SuppressWarnings("unchecked")
        Map<String, Object> finalDecision = (Map<String, Object>) collaboration.get("finalDecision");

        List<Map<String, Object>> subscribeTopics = passengerSubscribeTopics();
        List<Map<String, Object>> publishTopics = passengerPublishTopics(missionId, finalDecision);

        Map<String, Object> response = new LinkedHashMap<String, Object>();
        PipelineArtifacts artifacts = runOriginalPipeline(text, missionId);
        response.put("missionId", missionId);
        response.put("planNarrative", "Agent 已将乘客自然语言意图转换为车端自治协同任务，并完成 DDS/IDL 订阅发布映射。");
        response.put("agentNarrative", agentNarrative(text) + " 车辆作为决策主体，订阅后车、无人机、路口与合规广域态势建议；合规广域链路只做态势融合，不下发任务。");
        response.put("dslPreview", artifacts.dslCode);
        response.put("dslFilePath", artifacts.dslFilePath);
        response.put("javaFilePath", artifacts.javaFilePath);
        response.put("javaClassName", artifacts.javaClassName);
        response.put("compileStatus", artifacts.compileStatus);
        response.put("javaCode", artifacts.javaCode);
        response.put("steps", Arrays.asList(
            step("1", "识别乘客意图", "抽取目的地、时效偏好、安全偏好和协同提示", "done"),
            step("2", "生成 DSL/IDL 映射", "乘客意图、路线建议、环境感知和重规划触发映射到 DDS Topic", "done"),
            step("3", "自主订阅设备建议", "车辆订阅后车、无人机、路口感知和合规广域态势", "running"),
            step("4", "融合路线建议", "车辆按风险、置信度和链路延迟选择 " + finalDecision.get("route"), "pending")
        ));
        response.put("subscribeTopics", subscribeTopics);
        response.put("publishTopics", publishTopics);
        response.put("kpis", collaboration.get("experimentMetrics"));
        response.put("linkStrategy", linkStrategy("DDS over C-V2X / Ad Hoc Mesh", "5G-A 专网 / DDS Router / 合规低轨卫星互联网预留接口", "本地自治优先，合规广域链路只提供态势同步，不进行远程派单"));
        response.put("mapOverlay", mapOverlay(text));
        response.put("collaboration", collaboration);
        response.put("platformPlan", platformPlan);
        response.put("structuredDsl", platformPlan.get("structuredDsl"));
        response.put("ddsSimulation", platformPlan.get("ddsSimulation"));
        response.put("communicationLogs", platformPlan.get("communicationLogs"));
        response.put("riskWarnings", platformPlan.get("riskWarnings"));
        response.put("riskAssessment", platformPlan.get("riskAssessment"));
        response.put("topicTopology", platformPlan.get("topicTopology"));
        response.put("activeFaults", platformPlan.get("activeFaults"));
        response.put("fallbackStrategies", platformPlan.get("fallbackStrategies"));
        response.put("ddsRuntimeMode", platformPlan.get("ddsRuntimeMode"));
        response.put("executionTimeline", platformPlan.get("executionTimeline"));
        response.put("dashboardTrace", dashboardTrace(text, collaboration, platformPlan, artifacts));

        MISSIONS.add(0, mission(missionId, text, "pending", summarizeIntent(text)));
        PLATFORM_PLANS.put(missionId, platformPlan);
        sendJson(exchange, 200, response);
    }

    @SuppressWarnings("unchecked")

```


## A08 /api/agent/execute

- 请求方式：POST。请求类型：JSON body；响应类型：JSON。

- 输入字段：missionId, text。

- 输出字段：message。

- 证据：`source/server/FrontendApiServer.java:826`。

```java

private static void executeMission(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "POST");
        JsonObject body = requestJson(exchange);
        String missionId = requiredString(body, "missionId");
        updateMissionStatus(missionId, "running");
        Map<String, Object> plan = PLATFORM_PLANS.get(missionId);
        if (plan == null) {
            String text = body.has("text") ? body.get("text").getAsString() : "紧急调度无人车将患者送往医院，并请求无人机、RSU 和广域链路协同";
            plan = PLATFORM.buildFullPlan(text, missionId);
            PLATFORM_PLANS.put(missionId, plan);
        }
        Map<String, Object> response = PLATFORM.executePlan(plan);
        response.put("message", "任务 " + missionId + " 已进入可回放执行仿真，runId=" + response.get("runId"));
        sendJson(exchange, 200, response);
    }

```


## A09 /api/agent/devices

- 请求方式：GET。请求类型：查询参数 / 无请求体；响应类型：JSON。

- 输入字段：无直接字段；详见源码调用。

- 输出字段：ok, devices, summary, message。

- 证据：`source/server/FrontendApiServer.java:487`。

```java

private static void agentDevices(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "GET");
        Map<String, Object> response = new LinkedHashMap<String, Object>();
        response.put("ok", true);
        response.put("devices", DEVICE_REGISTRY.listDevices());
        response.put("summary", DEVICE_REGISTRY.summary());
        response.put("message", "返回平台级设备模型，包括能力、电量、负载、链路质量、位置、状态和支持 Topic。");
        sendJson(exchange, 200, response);
    }

```


## A10 /api/agent/topics

- 请求方式：GET。请求类型：查询参数 / 无请求体；响应类型：JSON。

- 输入字段：无直接字段；详见源码调用。

- 输出字段：ok, topics, runtimeMode, recentLogs, message。

- 证据：`source/server/FrontendApiServer.java:497`。

```java

private static void agentTopics(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "GET");
        Map<String, Object> response = new LinkedHashMap<String, Object>();
        response.put("ok", true);
        response.put("topics", PLATFORM.topicCatalog());
        response.put("runtimeMode", PLATFORM.ddsRuntimeMode());
        response.put("recentLogs", PLATFORM.latestLogs(30));
        response.put("message", "返回 DDS Topic、IDL 类型、默认 QoS、发布者/订阅者和最近通信日志。");
        sendJson(exchange, 200, response);
    }

```


## A11 /api/agent/logs

- 请求方式：GET。请求类型：查询参数 / 无请求体；响应类型：JSON。

- 输入字段：missionId, runId。

- 输出字段：ok, logs, executionLogs, filters, message。

- 证据：`source/server/FrontendApiServer.java:508`。

```java

private static void agentLogs(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "GET");
        Map<String, String> query = queryParams(exchange);
        String missionId = query.getOrDefault("missionId", "");
        String runId = query.getOrDefault("runId", "");
        Map<String, Object> response = new LinkedHashMap<String, Object>();
        response.put("ok", true);
        response.put("logs", PLATFORM.latestLogs(missionId, runId, 100));
        response.put("executionLogs", EXECUTION.logs(missionId, runId));
        response.put("filters", query);
        response.put("message", "返回最近的 DDS 发布、订阅、重试、失败、降级日志及执行时间线日志。");
        sendJson(exchange, 200, response);
    }

```


## A12 /api/agent/simulate

- 请求方式：POST。请求类型：JSON body；响应类型：JSON。

- 输入字段：text（requestText 必填；simulate 有默认回退）。

- 输出字段：委托模块返回或 actionResult；见处理器。

- 证据：`source/server/FrontendApiServer.java:522`。

```java

private static void agentSimulate(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "POST");
        String text;
        try {
            text = requestText(exchange);
        } catch (IllegalArgumentException ex) {
            text = "紧急调度无人车将患者送往医院，并请求无人机、RSU 和广域链路协同";
        }
        String missionId = "SIM-" + System.currentTimeMillis();
        Map<String, Object> simulation = PLATFORM.simulate(text, missionId);
        if (!PLATFORM_PLANS.containsKey(missionId)) PLATFORM_PLANS.put(missionId, PLATFORM.buildFullPlan(text, missionId));
        sendJson(exchange, 200, simulation);
    }

```


## A13 /api/agent/health

- 请求方式：GET。请求类型：查询参数 / 无请求体；响应类型：JSON。

- 输入字段：无直接字段；详见源码调用。

- 输出字段：委托模块返回或 actionResult；见处理器。

- 证据：`source/server/FrontendApiServer.java:536`。

```java

private static void agentHealth(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "GET");
        sendJson(exchange, 200, PLATFORM.health());
    }

```


## A14 /api/agent/scenarios

- 请求方式：GET。请求类型：查询参数 / 无请求体；响应类型：JSON。

- 输入字段：无直接字段；详见源码调用。

- 输出字段：ok, scenarios, message。

- 证据：`source/server/FrontendApiServer.java:541`。

```java

private static void agentScenarios(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "GET");
        Map<String, Object> response = new LinkedHashMap<String, Object>();
        response.put("ok", true);
        response.put("scenarios", SCENARIOS.list());
        response.put("message", "返回典型无人系统协同任务场景库。");
        sendJson(exchange, 200, response);
    }

```


## A15 /api/agent/scenario

- 请求方式：GET。请求类型：查询参数 / 无请求体；响应类型：JSON。

- 输入字段：id。

- 输出字段：ok, scenario。

- 证据：`source/server/FrontendApiServer.java:550`。

```java

private static void agentScenario(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "GET");
        String id = queryParams(exchange).getOrDefault("id", "medical-transfer");
        Map<String, Object> response = new LinkedHashMap<String, Object>();
        response.put("ok", true);
        response.put("scenario", SCENARIOS.get(id));
        sendJson(exchange, 200, response);
    }

```


## A16 /api/agent/scenario/plan

- 请求方式：POST。请求类型：JSON body；响应类型：JSON。

- 输入字段：scenarioId。

- 输出字段：ok, missionId, scenario, platformPlan, structuredDsl, riskAssessment, ddsSimulation, fallbackStrategies。

- 证据：`source/server/FrontendApiServer.java:559`。

```java

private static void agentScenarioPlan(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "POST");
        JsonObject body = requestJson(exchange);
        String id = body.has("scenarioId") ? body.get("scenarioId").getAsString() : "medical-transfer";
        Map<String, Object> scenario = SCENARIOS.get(id);
        String text = String.valueOf(scenario.get("defaultIntentText"));
        String missionId = "SCN-" + id + "-" + System.currentTimeMillis();
        Map<String, Object> platformPlan = PLATFORM.buildFullPlan(text, missionId);
        platformPlan.put("scenario", scenario);
        PLATFORM_PLANS.put(missionId, platformPlan);
        Map<String, Object> response = new LinkedHashMap<String, Object>();
        response.put("ok", true);
        response.put("missionId", missionId);
        response.put("scenario", scenario);
        response.put("platformPlan", platformPlan);
        response.put("structuredDsl", platformPlan.get("structuredDsl"));
        response.put("riskAssessment", platformPlan.get("riskAssessment"));
        response.put("ddsSimulation", platformPlan.get("ddsSimulation"));
        response.put("fallbackStrategies", platformPlan.get("fallbackStrategies"));
        sendJson(exchange, 200, response);
    }

```


## A17 /api/agent/faults

- 请求方式：GET。请求类型：查询参数 / 无请求体；响应类型：JSON。

- 输入字段：无直接字段；详见源码调用。

- 输出字段：ok, faults, deviceSummary。

- 证据：`source/server/FrontendApiServer.java:581`。

```java

private static void agentFaults(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "GET");
        Map<String, Object> response = new LinkedHashMap<String, Object>();
        response.put("ok", true);
        response.put("faults", FAULTS.list());
        response.put("deviceSummary", DEVICE_REGISTRY.summary());
        sendJson(exchange, 200, response);
    }

```


## A18 /api/agent/fault/inject

- 请求方式：POST。请求类型：JSON body；响应类型：JSON。

- 输入字段：faultType, type, target, deviceId, reason。

- 输出字段：fault, faults, devices。

- 证据：`source/server/FrontendApiServer.java:590`。

```java

private static void agentFaultInject(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "POST");
        JsonObject body = requestJson(exchange);
        String type = body.has("faultType") ? body.get("faultType").getAsString() : body.has("type") ? body.get("type").getAsString() : "DEVICE_OFFLINE";
        String target = body.has("target") ? body.get("target").getAsString() : body.has("deviceId") ? body.get("deviceId").getAsString() : "UAV-CQ-007";
        String reason = body.has("reason") ? body.get("reason").getAsString() : "";
        Map<String, Object> response = actionResult(true, "故障已注入: " + type + " -> " + target);
        response.put("fault", FAULTS.inject(type, target, reason));
        response.put("faults", FAULTS.list());
        response.put("devices", DEVICE_REGISTRY.listDevices());
        sendJson(exchange, 200, response);
    }

```


## A19 /api/agent/fault/clear

- 请求方式：POST。请求类型：JSON body；响应类型：JSON。

- 输入字段：无直接字段；详见源码调用。

- 输出字段：faults, devices。

- 证据：`source/server/FrontendApiServer.java:603`。

```java

private static void agentFaultClear(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "POST");
        Map<String, Object> response = FAULTS.clear();
        response.put("faults", FAULTS.list());
        response.put("devices", DEVICE_REGISTRY.listDevices());
        sendJson(exchange, 200, response);
    }

```


## A20 /api/agent/topic-topology

- 请求方式：GET。请求类型：查询参数 / 无请求体；响应类型：JSON。

- 输入字段：无直接字段；详见源码调用。

- 输出字段：ok, topology。

- 证据：`source/server/FrontendApiServer.java:611`。

```java

private static void agentTopicTopology(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "GET");
        Map<String, Object> response = new LinkedHashMap<String, Object>();
        response.put("ok", true);
        response.put("topology", PLATFORM.topicTopology());
        sendJson(exchange, 200, response);
    }

```


## A21 /api/agent/history

- 请求方式：GET。请求类型：查询参数 / 无请求体；响应类型：JSON。

- 输入字段：missionId。

- 输出字段：ok, history, stats。

- 证据：`source/server/FrontendApiServer.java:619`。

```java

private static void agentHistory(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "GET");
        String missionId = queryParams(exchange).getOrDefault("missionId", "");
        Map<String, Object> response = new LinkedHashMap<String, Object>();
        response.put("ok", true);
        response.put("history", HISTORY.list(missionId));
        response.put("stats", HISTORY.stats());
        sendJson(exchange, 200, response);
    }

```


## A22 /api/agent/history/clear

- 请求方式：POST。请求类型：JSON body；响应类型：JSON。

- 输入字段：无直接字段；详见源码调用。

- 输出字段：委托模块返回或 actionResult；见处理器。

- 证据：`source/server/FrontendApiServer.java:629`。

```java

private static void agentHistoryClear(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "POST");
        HISTORY.clear();
        sendJson(exchange, 200, actionResult(true, "任务历史已清空"));
    }

```


## A23 /api/agent/dashboard

- 请求方式：GET。请求类型：查询参数 / 无请求体；响应类型：JSON。

- 输入字段：无直接字段；详见源码调用。

- 输出字段：ok, dashboard。

- 证据：`source/server/FrontendApiServer.java:635`。

```java

private static void agentDashboard(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "GET");
        Map<String, Object> response = new LinkedHashMap<String, Object>();
        response.put("ok", true);
        response.put("dashboard", DASHBOARD.build(DEVICE_REGISTRY, HISTORY, PLATFORM.dds(), FAULTS, PLATFORM.topicCatalog()));
        sendJson(exchange, 200, response);
    }

```


## A24 /api/agent/report

- 请求方式：GET, POST（missionId 分支限制）。请求类型：查询参数 / 无请求体；响应类型：JSON。

- 输入字段：missionId, missionId, missionId。

- 输出字段：ok, missionId, markdown。

- 证据：`source/server/FrontendApiServer.java:643`。

```java

private static void agentReport(HttpExchange exchange) throws IOException {
        String missionId = queryParams(exchange).getOrDefault("missionId", "");
        if (missionId.isBlank() && "POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            JsonObject body = requestJson(exchange);
            if (body.has("missionId")) missionId = body.get("missionId").getAsString();
        } else {
            requireMethod(exchange, "GET");
        }
        Map<String, Object> plan = missionId.isBlank() ? latestPlan() : PLATFORM_PLANS.get(missionId);
        Map<String, Object> execution = EXECUTION.latestRun(missionId);
        Map<String, Object> response = new LinkedHashMap<String, Object>();
        response.put("ok", true);
        response.put("missionId", missionId);
        response.put("markdown", REPORTS.buildMarkdown(plan, execution));
        sendJson(exchange, 200, response);
    }

```


## A25 /api/simulation/scenarios

- 请求方式：GET。请求类型：查询参数 / 无请求体；响应类型：JSON。

- 输入字段：无直接字段；详见源码调用。

- 输出字段：ok, scenarios, simulationBoundary。

- 证据：`source/server/FrontendApiServer.java:660`。

```java

private static void simulationScenarios(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "GET");
        Map<String, Object> response = new LinkedHashMap<String, Object>();
        response.put("ok", true);
        response.put("scenarios", TRAFFIC_SIMULATION.listScenarios());
        response.put("simulationBoundary", "structured_2d_virtual_traffic_not_physical_3d_simulation");
        sendJson(exchange, 200, response);
    }

```


## A26 /api/simulation/start

- 请求方式：POST。请求类型：JSON body；响应类型：JSON。

- 输入字段：scenarioId。

- 输出字段：ok, message。

- 证据：`source/server/FrontendApiServer.java:669`。

```java

private static void simulationStart(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "POST");
        JsonObject body = requestJson(exchange);
        String scenarioId = body.has("scenarioId") ? body.get("scenarioId").getAsString() : "hospital-emergency";
        Map<String, Object> response = TRAFFIC_SIMULATION.start(scenarioId);
        response.put("ok", true);
        response.put("message", "Virtual traffic collaboration simulation started.");
        sendJson(exchange, 200, response);
    }

```


## A27 /api/simulation/tick

- 请求方式：POST。请求类型：JSON body；响应类型：JSON。

- 输入字段：无直接字段；详见源码调用。

- 输出字段：ok。

- 证据：`source/server/FrontendApiServer.java:679`。

```java

private static void simulationTick(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "POST");
        SimulationTickResult tick = TRAFFIC_SIMULATION.tick();
        Map<String, Object> response = tick.toMap();
        response.put("ok", true);
        sendJson(exchange, 200, response);
    }

```


## A28 /api/simulation/stop

- 请求方式：POST。请求类型：JSON body；响应类型：JSON。

- 输入字段：无直接字段；详见源码调用。

- 输出字段：委托模块返回或 actionResult；见处理器。

- 证据：`source/server/FrontendApiServer.java:687`。

```java

private static void simulationStop(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "POST");
        sendJson(exchange, 200, TRAFFIC_SIMULATION.stop());
    }

```


## A29 /api/simulation/state

- 请求方式：GET。请求类型：查询参数 / 无请求体；响应类型：JSON。

- 输入字段：无直接字段；详见源码调用。

- 输出字段：委托模块返回或 actionResult；见处理器。

- 证据：`source/server/FrontendApiServer.java:692`。

```java

private static void simulationState(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "GET");
        sendJson(exchange, 200, TRAFFIC_SIMULATION.state());
    }

```


## A30 /api/simulation/dds-events

- 请求方式：GET。请求类型：查询参数 / 无请求体；响应类型：JSON。

- 输入字段：无直接字段；详见源码调用。

- 输出字段：ok, events。

- 证据：`source/server/FrontendApiServer.java:697`。

```java

private static void simulationDdsEvents(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "GET");
        Map<String, Object> response = new LinkedHashMap<String, Object>();
        response.put("ok", true);
        response.put("events", TRAFFIC_SIMULATION.ddsEvents());
        sendJson(exchange, 200, response);
    }

```


## A31 /api/runtime/profile

- 请求方式：GET。请求类型：查询参数 / 无请求体；响应类型：JSON。

- 输入字段：无直接字段；详见源码调用。

- 输出字段：ok, runtimeMode, coreSystemWithoutFrontend, defaultStatusIntervalMs, defaultStatusRateHz, supportedIntervalsMs, communicationPattern, subscriptionSource, missionContractText, contractSemanticTopics, contractResolvedSubscriptions, defaultSubscriptionsWhenNoContract, agents, ros2Boundary。

- 证据：`source/server/FrontendApiServer.java:705`。

```java

private static void runtimeProfile(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "GET");
        Map<String, Object> response = new LinkedHashMap<String, Object>();
        response.put("ok", true);
        response.put("runtimeMode", "local_tcp_dds_compatible");
        response.put("coreSystemWithoutFrontend", true);
        response.put("defaultStatusIntervalMs", 500);
        response.put("defaultStatusRateHz", 2.0);
        response.put("supportedIntervalsMs", Arrays.asList(1000, 500, 200));
        response.put("communicationPattern", Arrays.asList("initial_intent_contract", "periodic_status_sync", "event_triggered_conflict_and_replan"));
        response.put("subscriptionSource", "mission_contract");
        response.put("missionContractText", collaboration.runtime.CoordinatorAgent.MISSION_TEXT);
        response.put("contractSemanticTopics",
            new java.util.ArrayList<String>(collaboration.runtime.ContractSubscriptionResolver
                .semanticTopics(collaboration.runtime.CoordinatorAgent.MISSION_TEXT)));
        response.put("contractResolvedSubscriptions",
            collaboration.runtime.ContractSubscriptionResolver
                .subscriptionsByRole(collaboration.runtime.CoordinatorAgent.MISSION_TEXT));
        response.put("defaultSubscriptionsWhenNoContract",
            collaboration.runtime.ContractSubscriptionResolver.DEFAULT_SUBSCRIPTIONS);
        response.put("agents", Arrays.asList(
            runtimeAgent("UAV-CQ-007", "UAV", "DJI-STYLE", "runtime/agent/status", "runtime/protocol/native_frame"),
            runtimeAgent("UAV-AEP84-001", "UAV", "AEP84-STANAG4586", "runtime/agent/status", "runtime/protocol/native_frame"),
            runtimeAgent("CAR-CQ-001", "EGO_CAR", "ROS2-DDS", "runtime/agent/status", "runtime/protocol/native_frame"),
            runtimeAgent("PEER-CAR-031", "PEER_CAR", "GENERIC-PRIVATE-JSON", "runtime/agent/status", "runtime/protocol/native_frame"),
            runtimeAgent("COORDINATOR-CQ-001", "COORDINATOR", "DDS-COMPATIBLE", "runtime/conflict/event,runtime/replanning/request,runtime/decision/final", "runtime/policy/evaluation")
        ));
        response.put("ros2Boundary", "Local TCP broker can be replaced by a ROS 2/DDS Adapter without moving decision logic into the frontend.");
        sendJson(exchange, 200, response);
    }

```


## A32 /api/runtime/topics

- 请求方式：GET。请求类型：查询参数 / 无请求体；响应类型：JSON。

- 输入字段：无直接字段；详见源码调用。

- 输出字段：ok, idlFile, topics。

- 证据：`source/server/FrontendApiServer.java:736`。

```java

private static void runtimeTopics(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "GET");
        Map<String, Object> response = new LinkedHashMap<String, Object>();
        response.put("ok", true);
        response.put("idlFile", "idl/urban_intent_collaboration.idl");
        response.put("topics", Arrays.asList(
            runtimeTopic(LocalDDSBroker.TOPIC_INTENT_CONTRACT, "urban.RuntimeIntentContract", "RELIABLE_KEEP_LAST", "initial task contract"),
            runtimeTopic(LocalDDSBroker.TOPIC_AGENT_STATUS, "urban.RuntimeAgentStatus", "BEST_EFFORT_SENSOR_STREAM", "periodic status sync"),
            runtimeTopic(LocalDDSBroker.TOPIC_PROTOCOL_FRAME, "urban.ProtocolNativeFrame", "RELIABLE_KEEP_LAST", "adapter output for heterogeneous protocols"),
            runtimeTopic(LocalDDSBroker.TOPIC_CONFLICT_EVENT, "urban.ConflictEvent", "RELIABLE_LOW_LATENCY", "event triggered conflict detection"),
            runtimeTopic(LocalDDSBroker.TOPIC_REPLAN_REQUEST, "urban.ReplanningRequest", "RELIABLE_LOW_LATENCY", "dynamic replanning request"),
            runtimeTopic(LocalDDSBroker.TOPIC_FINAL_DECISION, "urban.RouteDecision", "RELIABLE_TRANSIENT_LOCAL", "explainable final decision"),
            runtimeTopic(LocalDDSBroker.TOPIC_POLICY_EVALUATION, "urban.PolicyEvaluationReport", "RELIABLE_KEEP_LAST", "baseline and cooperative policy comparison")
        ));
        sendJson(exchange, 200, response);
    }

```


## A33 /api/runtime/run

- 请求方式：POST。请求类型：JSON body；响应类型：JSON。

- 输入字段：intervalMs, ticks。

- 输出字段：ok, runtimeMode, intervalMs, rateHz, ticks, messageCount, history, agentStatuses, nativeProtocolFrames, conflictEvents, replanningRequests, policyEvaluations, finalDecision, runtimeBoundary。

- 证据：`source/server/FrontendApiServer.java:753`。

```java

private static void runtimeRun(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "POST");
        JsonObject body = requestJson(exchange);
        long intervalMs = body.has("intervalMs") ? body.get("intervalMs").getAsLong() : 500L;
        int ticks = body.has("ticks") ? body.get("ticks").getAsInt() : 6;
        if (intervalMs < 50L || intervalMs > 5_000L) {
            throw new IllegalArgumentException("intervalMs must be between 50 and 5000");
        }
        if (ticks < 1 || ticks > 40) {
            throw new IllegalArgumentException("ticks must be between 1 and 40 for API runtime runs");
        }

        RuntimeScenarioResult result;
        try {
            result = new LocalRuntimeScenario().run(intervalMs, ticks);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("runtime run interrupted", e);
        }

        Map<String, Object> response = new LinkedHashMap<String, Object>();
        response.put("ok", true);
        response.put("runtimeMode", "local_tcp_dds_compatible");
        response.put("intervalMs", intervalMs);
        response.put("rateHz", 1000.0 / intervalMs);
        response.put("ticks", ticks);
        response.put("messageCount", result.history.size());
        response.put("history", result.history);
        response.put("agentStatuses", filterTopic(result, LocalDDSBroker.TOPIC_AGENT_STATUS));
        response.put("nativeProtocolFrames", filterTopic(result, LocalDDSBroker.TOPIC_PROTOCOL_FRAME));
        response.put("conflictEvents", filterTopic(result, LocalDDSBroker.TOPIC_CONFLICT_EVENT));
        response.put("replanningRequests", filterTopic(result, LocalDDSBroker.TOPIC_REPLAN_REQUEST));
        response.put("policyEvaluations", filterTopic(result, LocalDDSBroker.TOPIC_POLICY_EVALUATION));
        response.put("finalDecision", result.finalDecision == null ? new LinkedHashMap<String, Object>() : result.finalDecision.toMap());
        response.put("runtimeBoundary", "Core Agent communication runs in backend socket processes; frontend is observer only.");
        sendJson(exchange, 200, response);
    }

```


## A34 /api/runtime/ros2/profile

- 请求方式：GET。请求类型：查询参数 / 无请求体；响应类型：JSON。

- 输入字段：无直接字段；详见源码调用。

- 输出字段：ok, ros2Available, ros2Executable, fallbackMode, messageEncoding, topicBindings, installState。

- 证据：`source/server/FrontendApiServer.java:791`。

```java

private static void runtimeRos2Profile(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "GET");
        Ros2DdsAdapter adapter = new Ros2DdsAdapter();
        Map<String, Object> response = new LinkedHashMap<String, Object>();
        response.put("ok", true);
        response.put("ros2Available", adapter.isAvailable());
        response.put("ros2Executable", adapter.executable());
        response.put("fallbackMode", "local_tcp_dds_compatible_runtime");
        response.put("messageEncoding", "std_msgs/msg/String for quick interop; urban_runtime_msgs custom messages are available for structured ROS2 I/O");
        response.put("topicBindings", adapter.planBridge(null).topicBindings);
        response.put("installState", adapter.isAvailable() ? "ROS2 CLI detected" : "ROS2 CLI not detected; adapter remains in dry-run mode");
        sendJson(exchange, 200, response);
    }

```


## A35 /api/runtime/ros2/bridge-plan

- 请求方式：POST。请求类型：JSON body；响应类型：JSON。

- 输入字段：intervalMs, ticks。

- 输出字段：ok, sourceRuntimeMessageCount, finalDecision, note。

- 证据：`source/server/FrontendApiServer.java:805`。

```java

private static void runtimeRos2BridgePlan(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "POST");
        JsonObject body = requestJson(exchange);
        long intervalMs = body.has("intervalMs") ? body.get("intervalMs").getAsLong() : 500L;
        int ticks = body.has("ticks") ? body.get("ticks").getAsInt() : 4;
        RuntimeScenarioResult result;
        try {
            result = new LocalRuntimeScenario().run(intervalMs, ticks);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("runtime ROS2 bridge plan interrupted", e);
        }
        Ros2DdsAdapter adapter = new Ros2DdsAdapter();
        Map<String, Object> response = adapter.planBridge(result.history).toMap();
        response.put("ok", true);
        response.put("sourceRuntimeMessageCount", result.history.size());
        response.put("finalDecision", result.finalDecision == null ? new LinkedHashMap<String, Object>() : result.finalDecision.toMap());
        response.put("note", "Commands are dry-run unless ros2 CLI is detected; custom ROS2 interfaces are supported when ROS2_MESSAGE_MODE=custom.");
        sendJson(exchange, 200, response);
    }

```


## A36 /api/mission/action

- 请求方式：POST。请求类型：JSON body；响应类型：JSON。

- 输入字段：missionId, action。

- 输出字段：委托模块返回或 actionResult；见处理器。

- 证据：`source/server/FrontendApiServer.java:842`。

```java

private static void missionAction(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "POST");
        JsonObject body = requestJson(exchange);
        String missionId = requiredString(body, "missionId");
        String action = requiredString(body, "action");
        String status = "pending";
        if ("pause".equals(action)) status = "paused";
        if ("resume".equals(action) || "rerun".equals(action)) status = "running";
        if ("stop".equals(action)) status = "failed";
        updateMissionStatus(missionId, status);
        sendJson(exchange, 200, actionResult(true, "任务 " + missionId + " 已执行动作：" + action));
    }

```


## A37 /api/device/action

- 请求方式：POST。请求类型：JSON body；响应类型：JSON。

- 输入字段：deviceId, action。

- 输出字段：device, summary。

- 证据：`source/server/FrontendApiServer.java:855`。

```java

private static void deviceAction(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "POST");
        JsonObject body = requestJson(exchange);
        String deviceId = requiredString(body, "deviceId");
        String action = requiredString(body, "action");
        DeviceRegistry.DeviceRecord updated = DEVICE_REGISTRY.applyAction(deviceId, action);
        if (updated == null) {
            sendJson(exchange, 404, actionResult(false, "设备 " + deviceId + " 不存在"));
            return;
        }
        Map<String, Object> response = actionResult(true, "设备 " + deviceId + " 已执行动作：" + action);
        response.put("device", updated.toMap());
        response.put("summary", DEVICE_REGISTRY.summary());
        sendJson(exchange, 200, response);
    }

```


## A38 /api/topic/action

- 请求方式：POST。请求类型：JSON body；响应类型：JSON。

- 输入字段：topicName, action, payload。

- 输出字段：委托模块返回或 actionResult；见处理器。

- 证据：`source/server/FrontendApiServer.java:871`。

```java

private static void topicAction(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "POST");
        JsonObject body = requestJson(exchange);
        String topicName = requiredString(body, "topicName");
        String action = requiredString(body, "action");
        String payload = body.has("payload") ? body.get("payload").getAsString() : "";
        String detail = payload.trim().isEmpty() ? "" : "，payload=" + payload;
        sendJson(exchange, 200, actionResult(true, "主题 " + topicName + " 已执行动作：" + action + detail));
    }

```


## A39 /api/missions

- 请求方式：GET。请求类型：查询参数 / 无请求体；响应类型：JSON。

- 输入字段：无直接字段；详见源码调用。

- 输出字段：委托模块返回或 actionResult；见处理器。

- 证据：`source/server/FrontendApiServer.java:881`。

```java

private static void listMissions(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "GET");
        sendJson(exchange, 200, MISSIONS);
    }

```


## A40 /api/devices

- 请求方式：GET。请求类型：查询参数 / 无请求体；响应类型：JSON。

- 输入字段：无直接字段；详见源码调用。

- 输出字段：委托模块返回或 actionResult；见处理器。

- 证据：`source/server/FrontendApiServer.java:886`。

```java

private static void listDevices(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "GET");
        sendJson(exchange, 200, DEVICE_REGISTRY.listDevices());
    }

```