package simulation;

import agent.AgentAdvice;
import agent.AgentRole;
import agent.AgentRuntime;
import agent.ScenarioLibrary;
import dds.DDSMessage;
import dds.DDSQoS;
import dds.VirtualDDSMessageBus;
import planner.RouteCandidate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Deep simulation module for virtual traffic collaboration.
 *
 * Public callers only start, tick, stop, and read state. The implementation owns
 * virtual devices, DDS publication, planner comparison, and conflict resolution.
 */
public class VirtualTrafficSimulationService {
    private final ScenarioLibrary scenarios = ScenarioLibrary.getInstance();
    private final AgentRuntime agentRuntime = new AgentRuntime();
    private VirtualTrafficWorld world;
    private VirtualDDSMessageBus bus;
    private SimulationTickResult lastTickResult;
    private String activeDslContract = "";
    private Map<String, Object> activeStructuredContract = new LinkedHashMap<String, Object>();
    private final List<String> subscribedTopics = new ArrayList<String>();
    private final Map<String,List<DDSMessage>> receivedByAgent = new LinkedHashMap<>();
    private CampusKnowledge campusKnowledge;
    private String communicationMode="NORMAL", experimentClosureEdge="";
    private int communicationDelayTicks=3, experimentEventTick=1;
    private final Map<String,Integer> releaseTicks=new LinkedHashMap<>();
    private final Map<String,DDSMessage> delayedSamples=new LinkedHashMap<>();
    private Map<String,Object> executionReceipt=new LinkedHashMap<>();
    private VirtualRoadNetwork decisionNetwork(){return campusKnowledge==null?world.roadNetwork:campusKnowledge.network();}
    private boolean remoteObservation(String topic){return List.of(VirtualDDSMessageBus.TOPIC_DRONE_OBSERVATION,VirtualDDSMessageBus.TOPIC_ROADSIDE_RISK_EVENT,VirtualDDSMessageBus.TOPIC_NEIGHBOR_STATUS).contains(topic);}
    private boolean pendingReplan;
    private int lastProcessedReplanningTick;
    private int lastRouteSwitchTick;
    private String moduleMissionId="";
    private Map<String,Object> moduleCall(String role,String action,Object input){
        return server.RemoteModules.enabled()?server.RemoteModules.call(role,action,input):server.ModuleServices.handle(role,action,new com.google.gson.Gson().toJsonTree(input).getAsJsonObject());
    }
    private final Map<String, List<String>> subscribersByTopic = new LinkedHashMap<String, List<String>>();
    private final List<Map<String, Object>> sceneDdsEvents = new ArrayList<Map<String, Object>>();
    private int receivedDdsSamples;

    public List<Map<String, Object>> listScenarios() {
        List<Map<String, Object>> result = new ArrayList<Map<String, Object>>();
        Map<String, Object> beibei = new LinkedHashMap<String, Object>();
        beibei.put("scenarioId", "beibei-district");
        beibei.put("name", "西南大学周边真实道路协同实验");
        beibei.put("description", "基于北碚区 OpenStreetMap 实际道路和经纬度布点；天生丽街拥堵、路口信号相位和多设备移动为可复现实验仿真。");
        beibei.put("naturalLanguageTask", "从北碚区出发去天奇广场，综合天生丽街拥堵和胜利路信号灯选择路线");
        beibei.put("simulationMode", "georeferenced_beibei_osm_virtual_traffic");
        beibei.put("mapBoundary", "OSM WGS84 西南大学周边道路拓扑；模拟信号灯、拥堵和事故，不代表实时路况或现场实际灯控");
        beibei.put("devices", list("CAR-CQ-001", "UAV-CQ-007", "RSU-SHL-009", "PEER-CAR-031"));
        result.add(beibei);
        for (Map<String, Object> scenario : scenarios.list()) {
            Map<String, Object> item = new LinkedHashMap<String, Object>();
            item.put("scenarioId", scenario.get("scenarioId"));
            item.put("name", scenario.get("name"));
            item.put("description", scenario.get("description"));
            item.put("naturalLanguageTask", scenario.get("passengerIntent"));
            item.put("simulationMode", "structured_2d_virtual_traffic");
            item.put("devices", list("CAR-CQ-001", "UAV-CQ-007", "RSU-SCHOOL-009", "PEER-CAR-031"));
            item.put("topics", list(
                VirtualDDSMessageBus.TOPIC_INTENT_DSL,
                VirtualDDSMessageBus.TOPIC_RUNTIME_INTENT_CONTRACT,
                VirtualDDSMessageBus.TOPIC_VEHICLE_STATUS,
                VirtualDDSMessageBus.TOPIC_DRONE_OBSERVATION,
                VirtualDDSMessageBus.TOPIC_ROADSIDE_RISK_EVENT,
                VirtualDDSMessageBus.TOPIC_NEIGHBOR_STATUS,
                VirtualDDSMessageBus.TOPIC_ROUTE_SUGGESTION,
                VirtualDDSMessageBus.TOPIC_DEVICE_COORDINATION_ADVICE,
                VirtualDDSMessageBus.TOPIC_FINAL_DECISION,
                VirtualDDSMessageBus.TOPIC_REPLANNING_REQUEST));
            result.add(item);
        }
        return result;
    }

    public Map<String, Object> start(String scenarioId) {
        return start(scenarioId, null);
    }

    /** Starts the selected virtual world using the user's active mission intent. */
    public Map<String, Object> start(String scenarioId, String missionIntent) {
        return start(scenarioId, missionIntent, "", null);
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> start(String scenarioId, String missionIntent, String dslContract, Object structuredContract) {
        return start(scenarioId, missionIntent, dslContract, structuredContract, null);
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> start(String scenarioId, String missionIntent, String dslContract, Object structuredContract, Object origin) {
        return start(scenarioId, missionIntent, dslContract, structuredContract, origin, null);
    }

    @SuppressWarnings("unchecked")
    public synchronized Map<String, Object> start(String scenarioId, String missionIntent, String dslContract,
                                     Object structuredContract, Object origin, Object destination) {
        server.RemoteModules.requireAvailable("intent","communication","device-state");
        stop();
        moduleMissionId="SCENE-"+java.util.UUID.randomUUID();
        lastTickResult = null;
        activeDslContract = dslContract == null ? "" : dslContract;
        activeStructuredContract = structuredContract instanceof Map<?, ?>
            ? new LinkedHashMap<String, Object>((Map<String, Object>) structuredContract)
            : new LinkedHashMap<String, Object>();
        boolean beibeiScenario = scenarioId == null || scenarioId.isBlank() || "beibei-district".equals(scenarioId);
        Map<String, Object> scenario = scenarios.get(beibeiScenario ? "hospital-emergency" : scenarioId);
        double congestion = number(castMap(scenario.get("initialWorldState")), "congestionLevel", 0.72);
        double risk = number(castMap(scenario.get("initialWorldState")), "roadRisk", 0.52);
        VirtualRoadNetwork roadNetwork = beibeiScenario ? VirtualRoadNetwork.swuNeighborhood(congestion,risk) : VirtualRoadNetwork.urbanEmergencyNetwork(congestion, risk);
        if(beibeiScenario){
            if(missionIntent==null||missionIntent.isBlank())missionIntent="从西南大学到吾悦广场，遇到拥堵请无人机和路侧单元协同";
            roadNetwork.bindTask(missionIntent,origin instanceof Map?(Map<String,Object>)origin:null);
            String upstreamDsl=activeDslContract;Map<String,Object> upstreamContract=new LinkedHashMap<>(activeStructuredContract);
            Map<String,Object> contract=moduleCall("intent","scene-contract",Map.of("text",missionIntent,"missionId",moduleMissionId,"source",roadNetwork.node(roadNetwork.originNodeId).label+"（场景道路锚点）","destination",roadNetwork.destinationLabel,"lat",roadNetwork.node(roadNetwork.originNodeId).latitude,"lng",roadNetwork.node(roadNetwork.originNodeId).longitude));
            activeDslContract=String.valueOf(contract.get("dslCode"));activeStructuredContract=castMap(contract.get("structuredDsl"));activeStructuredContract.put("sceneFile","data/scenes/swu-neighborhood.json");activeStructuredContract.put("upstreamDslContract",upstreamDsl);activeStructuredContract.put("upstreamTaskContract",upstreamContract);
        }
        this.world = new VirtualTrafficWorld(
            beibeiScenario ? "beibei-district" : String.valueOf(scenario.get("scenarioId")),
            beibeiScenario ? "西南大学周边真实道路协同实验区" : String.valueOf(scenario.get("name")),
            missionIntent == null || missionIntent.isBlank()
                ? String.valueOf(scenario.getOrDefault("passengerIntent", "")) : missionIntent,
            roadNetwork,
            new VirtualVehicleState("CAR-CQ-001", "Ego autonomous vehicle", "origin", 10, 68),
            new VirtualDroneState("UAV-CQ-007", "Forward perception UAV", "tianxingli", 36, 28),
            new VirtualRsuState("RSU-SHL-009", "胜利路智能路侧单元", "signal_shengli", 55, 43),
            new VirtualNeighborVehicleState("PEER-CAR-031", "Neighbor vehicle", "shengli", 30, 62)
        );
        this.world.destinationLabel = beibeiScenario ? agent.IntentDestination.infer(missionIntent) : resolveBeibeiDestination(missionIntent);
        if (!beibeiScenario && origin instanceof Map<?, ?>) {
            Map<String, Object> point = (Map<String, Object>) origin;
            if (point.get("lat") instanceof Number && point.get("lng") instanceof Number) {
                this.world.originCoordinates = new LinkedHashMap<String, Object>(point);
                double lat = ((Number) point.get("lat")).doubleValue();
                double lng = ((Number) point.get("lng")).doubleValue();
                if (lat >= 29.7314717 && lat <= 30.1267618 && lng >= 106.3008564 && lng <= 106.979527) {
                    this.world.roadNetwork.setNodeCoordinates("origin", lat, lng);
                }
            }
        }
        if (!beibeiScenario && destination instanceof Map<?, ?>) {
            Map<String, Object> point = (Map<String, Object>) destination;
            if (point.get("lat") instanceof Number && point.get("lng") instanceof Number) {
                this.world.destinationCoordinates = new LinkedHashMap<String, Object>(point);
                this.world.destinationLabel = String.valueOf(point.getOrDefault("label", this.world.destinationLabel));
                this.world.roadNetwork.setDestination(this.world.destinationLabel,
                    ((Number) point.get("lat")).doubleValue(), ((Number) point.get("lng")).doubleValue());
            } else if(!beibeiScenario)this.world.roadNetwork.setDestination(this.world.destinationLabel);
        } else if(!beibeiScenario)this.world.roadNetwork.setDestination(this.world.destinationLabel);
        if(beibeiScenario){
            this.world.destinationLabel=roadNetwork.destinationLabel;
            Map<String,Object> point=new LinkedHashMap<>();point.put("lat",roadNetwork.node(roadNetwork.originNodeId).latitude);point.put("lng",roadNetwork.node(roadNetwork.originNodeId).longitude);point.put("source","scene_task_anchor");this.world.originCoordinates=point;
            this.world.alignToScene();
        }
        this.campusKnowledge=beibeiScenario?new CampusKnowledge(roadNetwork,8):null;
        communicationMode="NORMAL";communicationDelayTicks=3;experimentClosureEdge="";
        delayedSamples.clear();releaseTicks.clear();executionReceipt=new LinkedHashMap<>();
        this.bus = new VirtualDDSMessageBus(20260703L);
        this.subscribedTopics.clear();
        this.subscribersByTopic.clear();
        this.receivedByAgent.clear();
        pendingReplan=false;lastProcessedReplanningTick=0;lastRouteSwitchTick=0;
        this.sceneDdsEvents.clear();
        this.receivedDdsSamples = 0;
        subscribeAgent("DSL-IDL-ADAPTER", VirtualDDSMessageBus.TOPIC_INTENT_DSL);
        subscribeAgent("COORDINATOR-CQ-001", VirtualDDSMessageBus.TOPIC_VEHICLE_STATUS);
        subscribeAgent("CAR-CQ-001", VirtualDDSMessageBus.TOPIC_DEVICE_COORDINATION_ADVICE);
        subscribeAgent("ROUTE-EXECUTOR", VirtualDDSMessageBus.TOPIC_FINAL_DECISION, message->{
            String route=String.valueOf(message.payload.get("route"));
            world.finalRouteId=route;world.finalExplanation=String.valueOf(message.payload.get("explanation"));
            if(campusKnowledge!=null)world.roadNetwork.installExecutionRoute(campusKnowledge.network().route(route));
            world.vehicle.currentRouteId=route;world.applySceneDecision(route);
            executionReceipt=payload("decisionId",message.payload.get("decisionId"),"messageId",message.messageId,"route",route,"tick",world.tick,"roadEdgeId",world.vehicle.roadEdgeId,"roadNodeId",world.vehicle.roadNodeId,"lat",world.vehicle.latitude,"lng",world.vehicle.longitude,"missionStatus",world.vehicle.missionStatus);
        });
        subscribeAgent("COORDINATOR-CQ-001", VirtualDDSMessageBus.TOPIC_REPLANNING_REQUEST, message->pendingReplan=true);
        subscribeAgent("CAR-CQ-001", VirtualDDSMessageBus.TOPIC_VEHICLE_STATUS);
        subscribeAgent("CAR-CQ-001", VirtualDDSMessageBus.TOPIC_ROUTE_SUGGESTION);
        subscribeAgent("CAR-CQ-001", VirtualDDSMessageBus.TOPIC_RUNTIME_INTENT_CONTRACT);
        subscribeAgent("CAR-CQ-001", VirtualDDSMessageBus.TOPIC_DRONE_OBSERVATION);
        subscribeAgent("CAR-CQ-001", VirtualDDSMessageBus.TOPIC_ROADSIDE_RISK_EVENT);
        subscribeAgent("CAR-CQ-001", VirtualDDSMessageBus.TOPIC_NEIGHBOR_STATUS);
        subscribeAgent("COORDINATOR-CQ-001", VirtualDDSMessageBus.TOPIC_ROUTE_SUGGESTION);
        subscribeAgent("UAV-CQ-007", VirtualDDSMessageBus.TOPIC_DEVICE_COORDINATION_ADVICE);
        subscribeAgent("PEER-CAR-031", VirtualDDSMessageBus.TOPIC_DEVICE_COORDINATION_ADVICE);
        subscribeAgent(world.rsu.deviceId,VirtualDDSMessageBus.TOPIC_DEVICE_COORDINATION_ADVICE);
        publishIntent();
        moduleCall("device-state","snapshot",Map.of("missionId",moduleMissionId,"tick",0,"devices",world.toMap().get("devices"),"source","simulation"));
        appendPublishEvents(bus.history(), 0);
        List<DDSMessage> startupMessages=new ArrayList<>();for(List<DDSMessage> inbox:receivedByAgent.values())for(DDSMessage message:inbox)if(!startupMessages.contains(message))startupMessages.add(message);
        sceneDdsEvents.addAll(subscriptionReceipts(startupMessages));
        Map<String, Object> state = state();
        state.put("missionIntent", world.naturalLanguageTask);
        state.put("taskBound", missionIntent != null && !missionIntent.isBlank());
        state.put("dslBound", !activeDslContract.isBlank());
        return state;
    }

    private String resolveBeibeiDestination(String intent) {
        if (intent == null || intent.isBlank()) return "天奇广场";
        String[] places = {"西南大学", "天奇广场", "北碚站", "北温泉", "缙云山", "蔡家", "水土", "歇马", "龙凤溪", "状元碑", "天生街道", "朝阳街道", "北碚区人民医院"};
        for (String place : places) if (intent.contains(place)) return place;
        return "北碚区目的地（待定位：" + intent.trim() + "）";
    }

    public synchronized SimulationTickResult tick() {
        ensureRunning();
        server.RemoteModules.requireAvailable("evaluation","planning","device-state","explanation");
        Map<String,Object> knowledgeBefore=campusKnowledge==null?Map.of():campusKnowledge.snapshot();
        String previousRoute=world.vehicle.currentRouteId;
        boolean requested=pendingReplan;
        world.advanceKinematics();
        if(campusKnowledge!=null){
            if(!experimentClosureEdge.isEmpty()&&world.tick>=experimentEventTick){var edge=world.roadNetwork.roadEdge(experimentClosureEdge);edge.riskScore=1;edge.congestionLevel=.99;edge.event="受控封路：消息因果对照";}
            campusKnowledge.planFrom(world.vehicle.roadEdgeId.isEmpty()?world.vehicle.roadNodeId:world.vehicle.edgeToNodeId,world.vehicle.currentRouteId,world.incomingVehicleEdge());
        }
        List<DDSMessage> released=new ArrayList<>();
        for(String id:new ArrayList<>(releaseTicks.keySet()))if(world.tick>=releaseTicks.get(id)){DDSMessage message=delayedSamples.remove(id);releaseTicks.remove(id);bus.releasePublication(message);released.add(message);}

        if(requested){lastProcessedReplanningTick=world.tick;pendingReplan=false;}
        List<DDSMessage> messages = publishDeviceMessages();
        if(campusKnowledge!=null)campusKnowledge.refresh(world.tick);
        List<DDSMessage> consumedEvidence=receivedEvidence();
        List<AgentAdvice> advice = adviceFromMessages(consumedEvidence);
        if (advice.isEmpty() && campusKnowledge==null) {
            advice.addAll(agentRuntime.collectAdvice(world.naturalLanguageTask));
        }
        Map<String, Object> plannerResult = plannerComparison();
        Map<String, Object> conflict = moduleCall("planning","resolve",Map.of("messages",consumedEvidence,"intent",world.naturalLanguageTask));
        Map<String, Object> accepted = castMap(conflict.get("acceptedSuggestion"));
        String plannerRoute = String.valueOf(castMap(plannerResult.get("riskAware")).getOrDefault("routeId", ""));
        String finalRoute = String.valueOf(accepted.getOrDefault("route", plannerRoute));
        if (finalRoute == null || finalRoute.isBlank()) {
            finalRoute = plannerRoute;
        }
        String explanation = String.valueOf(conflict.getOrDefault("decisionReason",
            "Planner selected the route with the best risk-aware score."));
        if(campusKnowledge!=null){
            finalRoute=plannerRoute;
            if(finalRoute.isBlank()||finalRoute.equals("null"))throw new IllegalStateException("局部认知中无安全可用路线，等待新观测");
            explanation="自车仅依据实际接收的道路证据和本地观测，通过风险感知规划器比较候选路线；冲突类型："+conflict.get("conflictType");
        }
        if(!world.roadNetwork.geographicSource.isEmpty()){
            boolean present=false;for(VirtualRoadNetwork.VirtualRoute candidate:decisionNetwork().routes)if(candidate.routeId.equals(finalRoute))present=true;
            if(!present){finalRoute=plannerRoute;boolean valid=false;for(VirtualRoadNetwork.VirtualRoute candidate:decisionNetwork().routes)if(candidate.routeId.equals(finalRoute))valid=true;if(!valid)finalRoute=decisionNetwork().routes.get(0).routeId;explanation+=" 建议路线不在当前可达候选中，执行当前规划器的有效路线。";}
            Map<String,Object> stability=stabilizeSceneRoute(finalRoute,plannerResult);
            finalRoute=String.valueOf(stability.get("executedRoute"));
            explanation+=" "+stability.get("reason");
            conflict.put("executionStability",stability);
            conflict.put("finalRoute",finalRoute);
            conflict.put("decisionReason",explanation);
            conflict.put("riskScore",decisionNetwork().route(finalRoute).riskScore);
        }
        List<Map<String, Object>> coordinationAdvice = buildDeviceCoordinationAdvice(consumedEvidence, plannerResult, conflict, finalRoute);
        messages.addAll(publishDeviceCoordinationAdvice(coordinationAdvice));
        // Movement occurs in ROUTE-EXECUTOR's actual final-decision subscription callback.
        DDSMessage finalDecisionMessage = publishFinalDecision(finalRoute, explanation, conflict);
        messages.add(finalDecisionMessage);
        if(!world.roadNetwork.geographicSource.isEmpty())messages.add(publishSceneMessage(VirtualDDSMessageBus.TOPIC_VEHICLE_STATUS,world.vehicle.deviceId,payload("tick",world.tick,"phase","AFTER_DECISION","missionStatus",world.vehicle.missionStatus,"positionNode",world.vehicle.roadNodeId,"roadEdgeId",world.vehicle.roadEdgeId,"lat",world.vehicle.latitude,"lng",world.vehicle.longitude,"route",finalRoute,"routeProgress",world.vehicle.routeProgress,"confidence",.95),DDSQoS.reliable()));

        if (Boolean.TRUE.equals(conflict.get("whetherReplanningTriggered"))) {
            messages.add(publishReplanningRequest(finalRoute, conflict));
        }

        List<Map<String, Object>> ddsMaps = messagesToMaps(messages);
        List<DDSMessage> receiptSources=new ArrayList<>(messages);receiptSources.addAll(released);
        ddsMaps.addAll(subscriptionReceipts(receiptSources));
        if(campusKnowledge!=null)ddsMaps.add(payload("operation","EXECUTE","tick",world.tick,"sourceId","ROUTE-EXECUTOR","topic",VirtualDDSMessageBus.TOPIC_FINAL_DECISION,"messageId",finalDecisionMessage.messageId,"payload",executionReceipt));
        sceneDdsEvents.addAll(ddsMaps);
        while (sceneDdsEvents.size() > 240) sceneDdsEvents.remove(0);
        List<Map<String, Object>> adviceMaps = adviceToMaps(advice);
        Map<String, Object> finalDecision = new LinkedHashMap<String, Object>();
        finalDecision.put("route", finalRoute);
        finalDecision.put("explanation", explanation);
        finalDecision.put("owner", "CAR-CQ-001");
        finalDecision.put("knowledgeScope", campusKnowledge==null?"legacy_non_geographic":"vehicle_local_observations_and_received_messages");
        finalDecision.put("decisionId", finalDecisionMessage.payload.get("decisionId"));
        if(campusKnowledge!=null)finalDecision.put("decisionTrace",payload("knowledgeBefore",knowledgeBefore,"knowledgeAfter",campusKnowledge.snapshot(),"evidenceIds",campusKnowledge.evidenceIds(),"previousRoute",previousRoute,"route",finalRoute,"candidateScores",castMap(plannerResult.get("riskAware")).get("candidateScores"),"decisionId",finalDecisionMessage.payload.get("decisionId"),"messageId",finalDecisionMessage.messageId,"execution",executionReceipt,"communicationMode",communicationMode));
        finalDecision.put("tick", world.tick);
        finalDecision.put("ddsTopic", VirtualDDSMessageBus.TOPIC_FINAL_DECISION);
        finalDecision.put("replanningTriggered", conflict.get("whetherReplanningTriggered"));
        finalDecision.put("coordinationAdviceTopic", VirtualDDSMessageBus.TOPIC_DEVICE_COORDINATION_ADVICE);
        finalDecision.put("coordinationAdviceCount", coordinationAdvice.size());

        lastTickResult = new SimulationTickResult(world.tick, world.toMap(), ddsMaps,
            adviceMaps, coordinationAdvice, plannerResult, conflict, finalDecision);
        moduleCall("device-state","snapshot",Map.of("missionId",moduleMissionId,"tick",world.tick,"devices",world.toMap().get("devices"),"source","simulation"));
        moduleCall("explanation","record",Map.of("missionId",moduleMissionId,"tick",world.tick,"finalDecision",finalDecision,"conflictResolution",conflict,"ddsMessages",ddsMaps,"worldState",world.toMap()));
        return lastTickResult;
    }

    /** Execution commitment sits after evidence fusion, before the DDS final decision. */
    @SuppressWarnings("unchecked")
    private Map<String,Object> stabilizeSceneRoute(String proposed,Map<String,Object> comparison){
        String current=world.finalRouteId;
        VirtualRoadNetwork.VirtualRoute active=decisionNetwork().routes.stream().filter(r->r.routeId.equals(current)).findFirst().orElse(null);
        Map<String,Double> scores=new LinkedHashMap<>();
        for(Map<String,Object> candidate:(List<Map<String,Object>>)castMap(comparison.get("riskAware")).get("candidateScores"))
            scores.put(String.valueOf(candidate.get("routeId")),((Number)candidate.get("score")).doubleValue());
        String selected=proposed,reason="首次决策，采用本 tick 设备证据与风险规划结果。";
        double improvement=scores.getOrDefault(current,Double.POSITIVE_INFINITY)-scores.getOrDefault(proposed,Double.POSITIVE_INFINITY);
        double margin=Math.max(3.0,Math.abs(scores.getOrDefault(current,0.0))*.15);
        if(active!=null){
            if(!world.vehicle.roadEdgeId.isEmpty()){
                selected=current;reason="自车正在道路中段，保持已承诺路线；新建议在下一个路口重新评估，危险路段由执行器停车等待。";
            }else if(current.equals(proposed))reason="本 tick 证据支持当前路线，继续执行。";
            else if(active.riskScore<=.70&&(world.tick-lastRouteSwitchTick<3||improvement<margin)){
                selected=current;reason="当前路线仍安全，候选收益未超过切换门槛或仍在冷却期，保持路线以避免反复切换。";
            }else reason="已到路口，当前路线存在安全风险或候选收益超过切换门槛，执行重规划。";
        }
        if(!selected.equals(current))lastRouteSwitchTick=world.tick;
        Map<String,Object> evidence=new LinkedHashMap<>();evidence.put("proposedRoute",proposed);evidence.put("executedRoute",selected);
        evidence.put("reason",reason);evidence.put("scoreImprovement",Double.isFinite(improvement)?improvement:0);
        evidence.put("switchMargin",margin);evidence.put("minimumHoldTicks",3);evidence.put("lastSwitchTick",lastRouteSwitchTick);
        return evidence;
    }

    public synchronized Map<String, Object> stop() {
        if (world != null) {
            world.running = false;
        }
        if (bus != null) {
            bus.shutdown();
        }
        Map<String, Object> response = new LinkedHashMap<String, Object>();
        response.put("ok", true);
        response.put("running", false);
        response.put("tick", world == null ? 0 : world.tick);
        return response;
    }

    public synchronized Map<String, Object> state() {
        Map<String, Object> state = new LinkedHashMap<String, Object>();
        state.put("ok", true);
        state.put("running", world != null && world.running);
        state.put("currentTick", world == null ? 0 : world.tick);
        state.put("moduleMissionId",moduleMissionId);
        state.put("world", world == null ? new LinkedHashMap<String, Object>() : world.toMap());
        state.put("recentDdsMessages", ddsEvents());
        state.put("pendingReplanningRequest",pendingReplan);
        state.put("lastProcessedReplanningTick",lastProcessedReplanningTick);
        state.put("subscribedTopics", new ArrayList<String>(subscribedTopics));
        state.put("receivedDdsSamples", receivedDdsSamples);
        state.put("communicationMode",communicationMode);state.put("delayTicks",communicationDelayTicks);state.put("closureEdgeId",experimentClosureEdge);
        state.put("topicDefinitions", bus == null ? new ArrayList<Map<String, Object>>() : bus.registeredTopics());
        state.put("lastTickResult", lastTickResult == null ? new LinkedHashMap<String, Object>() : lastTickResult.toMap());
        state.put("agentAdvice", new ArrayList<Map<String, Object>>());
        state.put("deviceCoordinationAdvice", new ArrayList<Map<String, Object>>());
        state.put("coordinationAdvice", new ArrayList<Map<String, Object>>());
        state.put("plannerResult", new LinkedHashMap<String, Object>());
        state.put("conflictResolution", new LinkedHashMap<String, Object>());
        state.put("finalDecision", new LinkedHashMap<String, Object>());
        if (lastTickResult != null) {
            state.put("agentAdvice", lastTickResult.agentAdvice);
            state.put("deviceCoordinationAdvice", lastTickResult.deviceCoordinationAdvice);
            state.put("coordinationAdvice", lastTickResult.deviceCoordinationAdvice);
            state.put("plannerResult", lastTickResult.plannerResult);
            state.put("conflictResolution", lastTickResult.conflictResolution);
            state.put("finalDecision", lastTickResult.finalDecision);
        }
        return state;
    }

    /** Applies communication intervention only to external observations, never to own sensors. */
    public synchronized Map<String,Object> configureCommunication(String mode,int delayTicks,String closureEdge,int eventTick,int holdUntilTick) {
        if(campusKnowledge==null||world==null||!world.running)throw new IllegalStateException("请先启动校园场景");
        if(!List.of("NORMAL","BLOCKED","DELAYED").contains(mode)||delayTicks<1||delayTicks>8||eventTick<1||holdUntilTick<0||holdUntilTick>10)
            throw new IllegalArgumentException("Invalid campus communication experiment configuration");
        if(!closureEdge.isEmpty()&&world.roadNetwork.roadEdge(closureEdge)==null)throw new IllegalArgumentException("Unknown closure road");
        communicationMode=mode;communicationDelayTicks=delayTicks;experimentClosureEdge=closureEdge;experimentEventTick=eventTick;world.holdVehicleUntilTick=holdUntilTick;
        world.roadNetwork.controlledTraffic=!closureEdge.isEmpty();
        if(world.roadNetwork.controlledTraffic&&world.tick==0){
            for(var road:world.roadNetwork.edges){road.riskScore=.15;road.congestionLevel=.20;road.event="受控实验背景先验";}
            world.roadNetwork.routeCandidates();
        }
        return state();
    }

    public List<Map<String, Object>> ddsEvents() {
        return new ArrayList<Map<String, Object>>(sceneDdsEvents);
    }

    private void publishIntent() {
        Map<String, Object> dslPayload = new LinkedHashMap<String, Object>();
        dslPayload.put("intentText", world.naturalLanguageTask);
        dslPayload.put("contractType", "DSL_TASK_CONTRACT");
        dslPayload.put("dslCode", activeDslContract);
        dslPayload.put("structuredDsl", new LinkedHashMap<String, Object>(activeStructuredContract));
        dslPayload.put("destination", world.destinationLabel);
        dslPayload.put("confidence", 0.93);
        publishSceneMessage(VirtualDDSMessageBus.TOPIC_INTENT_DSL, "CABIN-NLU", dslPayload, DDSQoS.reliable());

        Map<String, Object> idlPayload = new LinkedHashMap<String, Object>();
        idlPayload.put("idlType", "urban.RuntimeIntentContract");
        String missionId = "BEIBEI-MISSION-" + System.currentTimeMillis();
        idlPayload.put("header", payload("message_id", missionId, "source_id", "DSL-IDL-ADAPTER",
            "target_id", "ALL", "timestamp_iso8601", java.time.Instant.now().toString(),
            "frame_id", "beibei-district-schematic", "sample_sequence", world.tick));
        idlPayload.put("mission_id", missionId);
        idlPayload.put("natural_language", world.naturalLanguageTask);
        idlPayload.put("task_type", String.valueOf(activeStructuredContract.getOrDefault("taskType", "ROUTE_PLANNING")));
        idlPayload.put("time_limit_minutes", activeStructuredContract.getOrDefault("timeLimitMinutes", 30));
        idlPayload.put("deadline_iso8601", activeStructuredContract.getOrDefault("deadlineIso8601", ""));
        idlPayload.put("device_actions_json", new com.google.gson.Gson().toJson(activeStructuredContract.getOrDefault("deviceActions", java.util.List.of())));
        idlPayload.put("origin_latitude", number(world.originCoordinates, "lat", 0.0));
        idlPayload.put("origin_longitude", number(world.originCoordinates, "lng", 0.0));
        List<DDSMessage> contracts=receivedByAgent.get("DSL-IDL-ADAPTER");
        if(contracts==null||contracts.isEmpty())throw new IllegalStateException("DSL contract was not received by IDL adapter");
        idlPayload.put("dsl_contract",String.valueOf(contracts.get(contracts.size()-1).payload.get("dslCode")));
        if (String.valueOf(idlPayload.get("dsl_contract")).isBlank()) idlPayload.put("dsl_contract", new com.google.gson.Gson().toJson(activeStructuredContract));
        idlPayload.put("required_agents", list("EGO_CAR", "UAV", "PEER_CAR", "RSU"));
        idlPayload.put("default_status_interval_ms", 500);
        idlPayload=moduleCall("communication","adapt-contract",idlPayload);
        publishSceneMessage(VirtualDDSMessageBus.TOPIC_RUNTIME_INTENT_CONTRACT, "DSL-IDL-ADAPTER", idlPayload, DDSQoS.reliable());
    }

    private void subscribeAgent(String agentId,String topic){subscribeAgent(agentId,topic,message->{});}
    private void subscribeAgent(String agentId,String topic,java.util.function.Consumer<DDSMessage> handler){
        bus.subscribe(topic,agentId,message->{
            handler.accept(message);
            if(campusKnowledge!=null&&agentId.equals("CAR-CQ-001")&&(remoteObservation(topic)||(topic.equals(VirtualDDSMessageBus.TOPIC_VEHICLE_STATUS)&&message.sourceId.equals("CAR-CQ-001"))))campusKnowledge.receive(message,world.tick);
            receivedDdsSamples++;
            List<DDSMessage> inbox=receivedByAgent.computeIfAbsent(agentId,ignored->new ArrayList<>());
            inbox.add(message);while(inbox.size()>512)inbox.remove(0);
        });
        subscribedTopics.add(agentId+" ← "+topic);
        subscribersByTopic.computeIfAbsent(topic,ignored->new ArrayList<>()).add(agentId);
    }
    private List<DDSMessage> receivedEvidence(){
        if(campusKnowledge!=null){
            List<DDSMessage> received=new ArrayList<>(campusKnowledge.evidence());
            for(DDSMessage sample:receivedByAgent.getOrDefault("CAR-CQ-001",List.of()))if(sample.topic.equals(VirtualDDSMessageBus.TOPIC_ROUTE_SUGGESTION)&&number(sample.payload,"tick",-1)==world.tick)received.add(sample);
            return received;
        }
        Map<String,DDSMessage> evidence=new LinkedHashMap<>();
        for(String id:List.of("CAR-CQ-001","COORDINATOR-CQ-001"))for(DDSMessage message:receivedByAgent.getOrDefault(id,List.of())){
            if(message.payload.get("tick") instanceof Number&&((Number)message.payload.get("tick")).intValue()==world.tick)evidence.put(message.messageId,message);
        }
        return new ArrayList<>(evidence.values());
    }

    private List<DDSMessage> publishDeviceMessages() {
        if(!world.roadNetwork.geographicSource.isEmpty())return publishGeographicMessages();
        List<DDSMessage> messages = new ArrayList<DDSMessage>();
        VirtualRoadNetwork.VirtualRoute mainRoute = world.roadNetwork.route("route_A_main_road");
        VirtualRoadNetwork.VirtualRoute bestRoute = world.roadNetwork.bestByRiskAwareScore();
        String bestRouteId = bestRoute == null ? "route_D_emergency_green_wave" : bestRoute.routeId;
        double mainRisk = mainRoute == null ? 0.55 : mainRoute.riskScore;
        double mainCongestion = mainRoute == null ? 0.70 : mainRoute.congestionLevel;

        messages.add(publishSceneMessage(VirtualDDSMessageBus.TOPIC_VEHICLE_STATUS, world.vehicle.deviceId,
            payload("tick", world.tick, "phase","BEFORE_DECISION", "missionStatus", world.vehicle.missionStatus,
                "route", world.vehicle.currentRouteId, "positionNode", world.vehicle.roadNodeId,
                "x", world.vehicle.x, "y", world.vehicle.y, "routeProgress", world.vehicle.routeProgress,
                "confidence", 0.90), DDSQoS.bestEffort()));
        messages.add(publishSceneMessage(VirtualDDSMessageBus.TOPIC_DRONE_OBSERVATION, world.drone.deviceId,
            payload("tick", world.tick, "role", "UAV", "route", bestRouteId,
                "observedRoute", world.drone.observedRouteId, "congestionLevel", mainCongestion,
                "riskScore", bestRoute == null ? 0.34 : bestRoute.riskScore,
                "affectedRoute", "route_A_main_road", "affectedRiskScore", mainRisk,
                "timeAdvantage", bestRouteId.contains("green") ? 0.82 : 0.62,
                "intentAlignment", 0.82, "confidence", 0.88,
                "explanation", "UAV reports forward congestion and recommends the clearer route."),
            DDSQoS.bestEffort()));
        for (VirtualRoadNetwork.TrafficSignal signal : world.roadNetwork.trafficSignals) {
            messages.add(publishSceneMessage(VirtualDDSMessageBus.TOPIC_ROADSIDE_RISK_EVENT, signal.signalId,
                payload("tick", world.tick, "role", "RSU", "intersection", signal.intersectionName,
                    "signalPhase", signal.phase, "signalSecondsRemaining", signal.secondsRemaining,
                    "simulatedSeconds", world.roadNetwork.simulatedSeconds,
                    "road_event", signal.phase.equals("RED") ? signal.intersectionName + "红灯排队" : "",
                    "controlledEdges", signal.controlledEdgeIds, "route", bestRouteId,
                    "riskScore", signal.phase.equals("RED") ? 0.46 : 0.28,
                    "affectedRoute", "route_A_main_road", "affectedRiskScore", Math.max(0.62, mainRisk),
                    "timeAdvantage", 0.76, "intentAlignment", 0.88, "confidence", 0.94,
                    "explanation", signal.intersectionName + "路侧单元发布信号相位、剩余时间及受控路段状态。"), DDSQoS.reliable()));
        }
        messages.add(publishSceneMessage(VirtualDDSMessageBus.TOPIC_NEIGHBOR_STATUS, world.neighborVehicle.deviceId,
            payload("tick", world.tick, "role", "PEER_VEHICLE", "route", "route_C_elevated_detour",
                "queueLengthM", world.neighborVehicle.queueLengthM + world.tick * 18.0,
                "followingRisk", world.neighborVehicle.followingRisk + world.tick * 0.025,
                "riskScore", 0.34, "affectedRoute", "route_A_main_road",
                "affectedRiskScore", Math.max(0.56, mainRisk - 0.04), "timeAdvantage", 0.58,
                "intentAlignment", 0.74, "confidence", 0.78,
                "explanation", "Neighbor vehicle reports queue growth and following risk."),
            DDSQoS.bestEffort()));
        messages.add(publishSceneMessage(VirtualDDSMessageBus.TOPIC_ROUTE_SUGGESTION, world.vehicle.deviceId,
            payload("tick", world.tick, "role", "EGO_VEHICLE", "route", bestRouteId,
                "riskScore", bestRoute == null ? 0.30 : bestRoute.riskScore,
                "timeAdvantage", bestRouteId.contains("green") ? 0.84 : 0.60,
                "intentAlignment", 0.86, "confidence", 0.87,
                "explanation", "Vehicle publishes its local route suggestion after reading virtual DDS traffic evidence."),
            DDSQoS.reliable()));
        return messages;
    }

    private DDSMessage publishSceneMessage(String topic,String source,Map<String,Object> values,DDSQoS qos){
        Map<String,Object> enriched=SceneTopicEvidence.attach(world,source,values);
        // Campus observation validity is measured by virtual ticks in CampusKnowledge.
        if(campusKnowledge!=null&&(remoteObservation(topic)||topic.equals(VirtualDDSMessageBus.TOPIC_VEHICLE_STATUS)))qos=qos.withTimeToLiveMs(Long.MAX_VALUE);
        if(campusKnowledge!=null&&remoteObservation(topic)){
            if(communicationMode.equals("BLOCKED"))return bus.publish(topic,source,enriched,qos.withDropProbability(1));
            if(communicationMode.equals("DELAYED")){DDSMessage message=bus.holdPublication(topic,source,"ALL",enriched,qos);delayedSamples.put(message.messageId,message);releaseTicks.put(message.messageId,world.tick+communicationDelayTicks);return message;}
        }
        return bus.publish(topic,source,enriched,qos);
    }
    private DDSMessage publishSceneTo(String topic,String source,String target,Map<String,Object> values,DDSQoS qos){
        return bus.publishTo(topic,source,target,SceneTopicEvidence.attach(world,source,values),qos);
    }
    private List<DDSMessage> publishGeographicMessages(){
        List<DDSMessage> messages=new ArrayList<>();
        VirtualRoadNetwork network=world.roadNetwork;
        VirtualRoadNetwork.VirtualRoute best=network.bestByRiskAwareScore();
        VirtualRoadNetwork.VirtualRoute observed=network.route(world.vehicle.currentRouteId);
        if(observed==null)observed=network.route("route_A_main_road");
        if(best==null||observed==null)throw new IllegalStateException("本次场景无有效路线，不能发布虚构路况");
        messages.add(publishSceneMessage(VirtualDDSMessageBus.TOPIC_VEHICLE_STATUS,world.vehicle.deviceId,
            payload("tick",world.tick,"phase","BEFORE_DECISION","missionStatus",world.vehicle.missionStatus,"route",world.vehicle.currentRouteId,"positionNode",world.vehicle.roadNodeId,"roadEdgeId",world.vehicle.roadEdgeId,"lat",world.vehicle.latitude,"lng",world.vehicle.longitude,"confidence",.90),DDSQoS.bestEffort()));
        messages.add(publishSceneMessage(VirtualDDSMessageBus.TOPIC_DRONE_OBSERVATION,world.drone.deviceId,
            payload("tick",world.tick,"role","UAV","route",best.routeId,"observedRoute",observed.routeId,"congestionLevel",observed.congestionLevel,"riskScore",best.riskScore,"affectedRoute",observed.routeId,"affectedRiskScore",observed.riskScore,"timeAdvantage",1/(1+best.estimatedMinutes/10),"intentAlignment",.82,"confidence",.88,"observationMode","SCENE_STATE_ESTIMATE","explanation","依据本 tick 场景道路快照观测 "+observed.label+"，推荐综合风险更低的候选路线 "+best.label),DDSQoS.bestEffort()));
        for(VirtualRoadNetwork.TrafficSignal signal:network.trafficSignals){
            double risk=0,congestion=0;String event="";
            for(String edgeId:signal.controlledEdgeIds){VirtualRoadNetwork.RoadEdge edge=network.roadEdge(edgeId);if(edge!=null){risk=Math.max(risk,edge.riskScore);congestion=Math.max(congestion,edge.congestionLevel);if(!edge.event.isBlank())event=edge.event;}}
            String affected=network.routes.stream().filter(r->r.edgeIds.stream().anyMatch(signal.controlledEdgeIds::contains)).map(r->r.routeId).findFirst().orElse("");
            messages.add(publishSceneMessage(VirtualDDSMessageBus.TOPIC_ROADSIDE_RISK_EVENT,signal.signalId,
                payload("tick",world.tick,"role","RSU","intersection",signal.intersectionName,"signalPhase",signal.phase,"signalSecondsRemaining",signal.secondsRemaining,"simulatedSeconds",network.simulatedSeconds,"road_event",event,"controlledEdges",new ArrayList<>(signal.controlledEdgeIds),"route",affected,"riskScore",risk,"congestionLevel",congestion,"affectedRoute",affected,"affectedRiskScore",risk,"timeAdvantage",1/(1+best.estimatedMinutes/10),"intentAlignment",.88,"confidence",.94,"explanation",signal.intersectionName+"发布实际受控路段的模拟灯态、拥堵和事件"),DDSQoS.reliable()));
        }
        VirtualRoadNetwork.RoadEdge peerRoad=network.roadEdge(world.neighborVehicle.roadEdgeId);
        if(peerRoad==null)peerRoad=network.edges.stream().filter(edge->edge.fromNodeId.equals(world.neighborVehicle.roadNodeId)||edge.toNodeId.equals(world.neighborVehicle.roadNodeId)).findFirst().orElse(null);
        if(peerRoad!=null){
            world.neighborVehicle.queueLengthM=Math.min(peerRoad.lengthKm*1000,peerRoad.lengthKm*1000*peerRoad.congestionLevel*.2);
            world.neighborVehicle.followingRisk=peerRoad.riskScore;
            String peerEdgeId=peerRoad.edgeId;
            String peerRoute=network.routes.stream().filter(r->r.edgeIds.contains(peerEdgeId)).map(r->r.routeId).findFirst().orElse("");
            messages.add(publishSceneMessage(VirtualDDSMessageBus.TOPIC_NEIGHBOR_STATUS,world.neighborVehicle.deviceId,
                payload("tick",world.tick,"role","PEER_VEHICLE","route",peerRoute,"roadEdgeId",peerRoad.edgeId,"queueLengthM",world.neighborVehicle.queueLengthM,"followingRisk",world.neighborVehicle.followingRisk,"riskScore",peerRoad.riskScore,"congestionLevel",peerRoad.congestionLevel,"affectedRoute",peerRoute,"affectedRiskScore",peerRoad.riskScore,"timeAdvantage",1/(1+best.estimatedMinutes/10),"intentAlignment",.74,"confidence",.78,"queueEstimationModel","道路长度 × 本 tick 拥堵系数 × 0.2（模拟估算，非实测队列）","explanation","邻车依据所在道路的本 tick 拥堵和风险生成队列估算"),DDSQoS.bestEffort()));
        }
        if(campusKnowledge!=null){campusKnowledge.refresh(world.tick);var localPlan=new planner.RiskAwareRoutePlanner().plan(campusKnowledge.network().routeCandidates(),planner.PlanningContext.safetyFirst());best=campusKnowledge.network().route(localPlan.routeId);}
        messages.add(publishSceneMessage(VirtualDDSMessageBus.TOPIC_ROUTE_SUGGESTION,world.vehicle.deviceId,
            payload("tick",world.tick,"role","EGO_VEHICLE","route",best.routeId,"riskScore",best.riskScore,"congestionLevel",best.congestionLevel,"estimatedMinutes",best.estimatedMinutes,"timeAdvantage",1/(1+best.estimatedMinutes/10),"intentAlignment",.86,"confidence",.87,"explanation","基于本次场景候选路线的距离、拥堵和风险提出建议"),DDSQoS.reliable()));
        return messages;
    }

    private List<AgentAdvice> adviceFromMessages(List<DDSMessage> messages) {
        List<AgentAdvice> advice = new ArrayList<AgentAdvice>();
        for (DDSMessage message : messages) {
            String route = string(message.payload, "route", "");
            if (route.isBlank()) continue;
            String explanation = string(message.payload, "explanation", "DDS evidence converted to Agent advice.");
            advice.add(new AgentAdvice(message.sourceId, role(message.sourceId), message.topic, route,
                number(message.payload, "riskScore", 0.35), message.confidence, explanation));
        }
        return advice;
    }

    private Map<String, Object> plannerComparison() {
        List<RouteCandidate> candidates = decisionNetwork().routeCandidates();
        return moduleCall("evaluation","compare",Map.of("candidates",candidates,"missionId",moduleMissionId,"tick",world.tick));
    }


    /**
     * Decision agent layer: consumes the current tick's DDS/DSL evidence and computes
     * route planning plus device-to-device coordination advice. This is not a stored
     * text template: thresholds, target devices, and advice content are selected from
     * live route risk, congestion, queue, following-risk, confidence, and DSL intent.
     */
    private List<Map<String, Object>> buildDeviceCoordinationAdvice(List<DDSMessage> messages,
                                                                    Map<String, Object> plannerResult,
                                                                    Map<String, Object> conflict,
                                                                    String finalRoute) {
        Evidence evidence = extractEvidence(messages, finalRoute);
        VirtualRoadNetwork.VirtualRoute selected = decisionNetwork().route(finalRoute);
        if (selected != null) {
            evidence.selectedRouteRisk = selected.riskScore;
            evidence.selectedRouteCongestion = selected.congestionLevel;
            evidence.selectedRouteMinutes = selected.estimatedMinutes;
        }
        Map<String, Object> riskAware = castMap(plannerResult.get("riskAware"));
        String plannerRoute = String.valueOf(riskAware.getOrDefault("routeId", finalRoute));
        boolean safetyFirst = containsAny(world.naturalLanguageTask, "安全", "safety", "避开", "avoid");
        boolean urgent = containsAny(world.naturalLanguageTask, "尽快", "紧急", "医院", "urgent", "hospital");
        String dslConstraint = (urgent ? "urgent_destination" : "normal_destination")
            + "+" + (safetyFirst ? "safety_first" : "balanced")
            + "+avoid_congestion";

        List<Map<String, Object>> result = new ArrayList<Map<String, Object>>();
        double routeScore = clamp(1.0 - evidence.selectedRouteRisk * 0.44
            - evidence.selectedRouteCongestion * 0.30
            - evidence.mainRouteRisk * 0.16
            + evidence.averageConfidence * 0.10);

        String vehicleAction = world.vehicle.currentRouteId == null || !world.vehicle.currentRouteId.equals(finalRoute)
            ? "SWITCH_ROUTE" : "MAINTAIN_ROUTE";
        result.add(coordinationAdvice(
            "AGENT-FUSION-CORE", "CAR-CQ-001", vehicleAction,
            finalRoute,
            "按风险感知规划结果执行 " + finalRoute
                + "；当前主路风险=" + pct(evidence.mainRouteRisk)
                + "，目标路线风险=" + pct(evidence.selectedRouteRisk)
                + "，拥堵=" + pct(evidence.selectedRouteCongestion) + "。",
            dslConstraint, routeScore, evidence));

        String uavAction = evidence.mainRouteRisk > 0.58 || evidence.selectedRouteCongestion > 0.38
            ? "CONTINUE_FORWARD_OBSERVATION" : "VERIFY_HOSPITAL_APPROACH";
        result.add(coordinationAdvice(
            "AGENT-FUSION-CORE", "UAV-CQ-007", uavAction,
            finalRoute,
            "继续观测 " + finalRoute + " 与场景目标地点，重点复核受影响路线="
                + evidence.affectedRoute + " 的拥堵和风险变化；若风险继续上升，立即通过 DDS 更新观测。",
            dslConstraint, clamp(0.55 + evidence.mainRouteRisk * 0.28 + evidence.selectedRouteCongestion * 0.18), evidence));

        String rsuAction = evidence.mainRouteRisk > 0.60 ? "BROADCAST_RISK_AND_GREEN_WAVE" : "MAINTAIN_GREEN_WAVE_SUPPORT";
        result.add(coordinationAdvice(
            "AGENT-FUSION-CORE", world.rsu.deviceId, rsuAction,
            evidence.affectedRoute,
            "持续广播 " + evidence.affectedRoute + " 风险事件，并为 " + finalRoute
                + " 提供应急绿波/信号协同；当前 RSU 风险证据=" + pct(evidence.rsuRiskEvidence) + "。",
            dslConstraint, clamp(0.50 + evidence.rsuRiskEvidence * 0.35 + evidence.averageConfidence * 0.15), evidence));

        String peerAction = evidence.followingRisk > 0.45 || evidence.queueLengthM > 90.0
            ? "KEEP_SAFE_FOLLOWING_AND_SHARE_QUEUE" : "SHARE_LOCAL_FLOW_STATUS";
        result.add(coordinationAdvice(
            "AGENT-FUSION-CORE", "PEER-CAR-031", peerAction,
            evidence.affectedRoute,
            "保持安全跟驰并继续上报队列长度；当前队列=" + Math.round(evidence.queueLengthM)
                + "m，跟驰风险=" + pct(evidence.followingRisk)
                + "，这些数据将影响 CAR-CQ-001 的重规划触发。",
            dslConstraint, clamp(0.50 + evidence.followingRisk * 0.30 + Math.min(0.20, evidence.queueLengthM / 600.0)), evidence));

        for (Map<String, Object> advice : result) {
            advice.put("plannerRoute", plannerRoute);
            advice.put("conflictType", conflict.get("conflictType"));
            advice.put("replanningTriggered", conflict.get("whetherReplanningTriggered"));
            advice.put("generationMode", "dynamic_dds_dsl_evidence_driven_agent_planning");
            advice.put("publishTopic", VirtualDDSMessageBus.TOPIC_DEVICE_COORDINATION_ADVICE);
        }
        return result;
    }

    private List<DDSMessage> publishDeviceCoordinationAdvice(List<Map<String, Object>> adviceList) {
        List<DDSMessage> published = new ArrayList<DDSMessage>();
        for (Map<String, Object> advice : adviceList) {
            String target = String.valueOf(advice.getOrDefault("targetDevice", "ALL"));
            published.add(publishSceneTo(VirtualDDSMessageBus.TOPIC_DEVICE_COORDINATION_ADVICE,
                "AGENT-FUSION-CORE", target, advice, DDSQoS.reliable()));
        }
        return published;
    }

    private Map<String, Object> coordinationAdvice(String analyzedBy, String targetDevice,
                                                   String recommendationType, String route,
                                                   String recommendation, String dslConstraint,
                                                   double score, Evidence evidence) {
        Map<String, Object> item = new LinkedHashMap<String, Object>();
        item.put("analyzedBy", analyzedBy);
        item.put("targetDevice", targetDevice);
        item.put("recommendationType", recommendationType);
        item.put("route", route);
        item.put("recommendation", recommendation);
        item.put("dslConstraint", dslConstraint);
        item.put("computedScore", round(score));
        item.put("sourceDevices", new ArrayList<String>(evidence.sourceDevices));
        item.put("sourceTopics", new ArrayList<String>(evidence.sourceTopics));
        item.put("evidence", evidence.toMap());
        return item;
    }

    private Evidence extractEvidence(List<DDSMessage> messages, String finalRoute) {
        Evidence evidence = new Evidence();
        evidence.affectedRoute = "route_A_main_road";
        double confidenceSum = 0.0;
        int confidenceCount = 0;
        for (DDSMessage message : messages) {
            addUnique(evidence.sourceDevices, message.sourceId);
            addUnique(evidence.sourceTopics, message.topic);
            confidenceSum += message.confidence;
            confidenceCount += 1;
            Map<String, Object> payload = message.payload;
            String affectedRoute = string(payload, "affectedRoute", "");
            if (!affectedRoute.isBlank()) evidence.affectedRoute = affectedRoute;
            evidence.mainRouteRisk = Math.max(evidence.mainRouteRisk, number(payload, "affectedRiskScore", 0.0));
            evidence.mainRouteCongestion = Math.max(evidence.mainRouteCongestion, number(payload, "congestionLevel", 0.0));
            if (message.sourceId.contains("RSU")) {
                evidence.rsuRiskEvidence = Math.max(evidence.rsuRiskEvidence,
                    number(payload, "affectedRiskScore", number(payload, "riskScore", 0.0)));
            }
            evidence.queueLengthM = Math.max(evidence.queueLengthM, number(payload, "queueLengthM", 0.0));
            evidence.followingRisk = Math.max(evidence.followingRisk, number(payload, "followingRisk", 0.0));
        }
        evidence.averageConfidence = confidenceCount == 0 ? 0.0 : confidenceSum / confidenceCount;
        VirtualRoadNetwork.VirtualRoute selected = decisionNetwork().route(finalRoute);
        if (selected != null) {
            evidence.selectedRouteRisk = selected.riskScore;
            evidence.selectedRouteCongestion = selected.congestionLevel;
            evidence.selectedRouteMinutes = selected.estimatedMinutes;
        }
        return evidence;
    }

    private static class Evidence {
        final List<String> sourceDevices = new ArrayList<String>();
        final List<String> sourceTopics = new ArrayList<String>();
        String affectedRoute = "route_A_main_road";
        double mainRouteRisk;
        double mainRouteCongestion;
        double selectedRouteRisk;
        double selectedRouteCongestion;
        double selectedRouteMinutes;
        double rsuRiskEvidence;
        double queueLengthM;
        double followingRisk;
        double averageConfidence;

        Map<String, Object> toMap() {
            Map<String, Object> map = new LinkedHashMap<String, Object>();
            map.put("affectedRoute", affectedRoute);
            map.put("mainRouteRisk", round(mainRouteRisk));
            map.put("mainRouteCongestion", round(mainRouteCongestion));
            map.put("selectedRouteRisk", round(selectedRouteRisk));
            map.put("selectedRouteCongestion", round(selectedRouteCongestion));
            map.put("selectedRouteMinutes", round(selectedRouteMinutes));
            map.put("rsuRiskEvidence", round(rsuRiskEvidence));
            map.put("queueLengthM", round(queueLengthM));
            map.put("followingRisk", round(followingRisk));
            map.put("averageConfidence", round(averageConfidence));
            return map;
        }
    }

    private DDSMessage publishFinalDecision(String route, String explanation, Map<String, Object> conflict) {
        return publishSceneMessage(VirtualDDSMessageBus.TOPIC_FINAL_DECISION, "CAR-CQ-001",
            payload("decisionId",moduleMissionId+"-D-"+world.tick,"tick", world.tick, "route", route, "riskScore", conflict.get("riskScore"),
                "confidence", conflict.get("confidence"), "explanation", explanation,
                "decisionOwner", "CAR-CQ-001"), DDSQoS.reliable());
    }

    private DDSMessage publishReplanningRequest(String route, Map<String, Object> conflict) {
        return publishSceneMessage(VirtualDDSMessageBus.TOPIC_REPLANNING_REQUEST, "CAR-CQ-001",
            payload("tick", world.tick, "route", route, "reason", conflict.get("conflictType"),
                "confidence", 0.90, "explanation", "Risk or route divergence triggered dynamic replanning."),
            DDSQoS.reliable());
    }

    private void ensureRunning() {
        if (world == null || bus == null || !world.running) {
            start("hospital-emergency");
        }
    }

    private List<Map<String, Object>> messagesToMaps(List<DDSMessage> messages) {
        List<Map<String, Object>> result = new ArrayList<Map<String, Object>>();
        for (DDSMessage message : messages) {
            Map<String, Object> event = new LinkedHashMap<String, Object>(message.toMap());
            event.put("operation", "PUBLISH");
            event.put("tick", world.tick);
            if(delayedSamples.containsKey(message.messageId)){event.put("status","QUEUED");event.put("releaseTick",releaseTicks.get(message.messageId));}
            else if(bus.droppedMessages().stream().anyMatch(dropped->message.messageId.equals(dropped.get("messageId"))))event.put("status","DROPPED");
            result.add(event);
        }
        return result;
    }

    private List<Map<String, Object>> subscriptionReceipts(List<DDSMessage> messages) {
        List<Map<String, Object>> receipts = new ArrayList<Map<String, Object>>();
        for (DDSMessage message : messages) {
            List<String> subscribers = message.deliveredSubscribers();
            if (subscribers == null || subscribers.isEmpty() || message.deliveredAt() == 0L) continue;
            for (String subscriber : subscribers) {
                if (!"ALL".equals(message.targetId) && !subscriber.equals(message.targetId)) continue;
                Map<String, Object> receipt = new LinkedHashMap<String, Object>(message.toMap());
                receipt.put("operation", "SUBSCRIBE");
                receipt.put("action", "SUBSCRIBE");
                receipt.put("status", "DELIVERED");
                receipt.put("tick", world.tick);
                receipt.put("publisherId", message.sourceId);
                receipt.put("subscriberId", subscriber);
                receipt.put("publicationTick",message.payload.get("tick"));
                if(campusKnowledge!=null&&subscriber.equals("CAR-CQ-001"))receipt.put("disposition",campusKnowledge.disposition(message.messageId));
                receipt.put("sourceId", subscriber);
                receipts.add(receipt);
            }
        }
        return receipts;
    }

    private void appendPublishEvents(List<Map<String, Object>> messages, int tick) {
        for (Map<String, Object> message : messages) {
            Map<String, Object> event = new LinkedHashMap<String, Object>(message);
            event.put("operation", "PUBLISH");
            event.put("tick", tick);
            sceneDdsEvents.add(event);
        }
    }

    private List<Map<String, Object>> adviceToMaps(List<AgentAdvice> advice) {
        List<Map<String, Object>> result = new ArrayList<Map<String, Object>>();
        for (AgentAdvice item : advice) {
            result.add(item.toMap());
        }
        return result;
    }

    private List<Map<String, Object>> candidatesToMaps(List<RouteCandidate> candidates) {
        List<Map<String, Object>> result = new ArrayList<Map<String, Object>>();
        for (RouteCandidate candidate : candidates) {
            result.add(candidate.toMap());
        }
        return result;
    }


    private void addUnique(List<String> values, String value) {
        if (value != null && !value.isBlank() && !values.contains(value)) {
            values.add(value);
        }
    }

    private boolean containsAny(String text, String... terms) {
        if (text == null) return false;
        String lower = text.toLowerCase();
        for (String term : terms) {
            if (lower.contains(term.toLowerCase())) return true;
        }
        return false;
    }

    private String pct(double value) {
        return Math.round(clamp(value) * 100.0) + "%";
    }

    private static double clamp(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }

    private static double round(double value) {
        return Math.round(value * 1000.0) / 1000.0;
    }

    private AgentRole role(String sourceId) {
        if (sourceId == null) return AgentRole.EGO_VEHICLE;
        if (sourceId.contains("UAV")) return AgentRole.UAV;
        if (sourceId.contains("RSU")) return AgentRole.RSU;
        if (sourceId.contains("PEER")) return AgentRole.PEER_VEHICLE;
        return AgentRole.EGO_VEHICLE;
    }

    private Map<String, Object> payload(Object... values) {
        Map<String, Object> map = new LinkedHashMap<String, Object>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            map.put(String.valueOf(values[i]), values[i + 1]);
        }
        return map;
    }

    private List<String> list(String... values) {
        List<String> result = new ArrayList<String>();
        for (String value : values) result.add(value);
        return result;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> castMap(Object value) {
        return value instanceof Map<?, ?> ? (Map<String, Object>) value : new LinkedHashMap<String, Object>();
    }

    private String string(Map<String, Object> payload, String key, String fallback) {
        Object value = payload == null ? null : payload.get(key);
        return value == null ? fallback : String.valueOf(value);
    }

    private double number(Map<String, Object> payload, String key, double fallback) {
        Object value = payload == null ? null : payload.get(key);
        return value instanceof Number ? ((Number) value).doubleValue() : fallback;
    }
}
