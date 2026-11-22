package simulation;

import java.util.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;

/** Runs the actual campus service three times; no separate toy decision or motion model. */
public final class CampusCausalityComparison {
    @SuppressWarnings("unchecked")
    public Map<String,Object> compare(String task,int delayTicks,int ticks) {
        if(task==null||task.isBlank()||task.length()>500||delayTicks<1||delayTicks>8||ticks<8||ticks>30)
            throw new IllegalArgumentException("校园对照需要有效任务、1–8 tick 延迟和8–30步观察窗口");
        String closure=selectClosure(task);
        Map<String,Object> conditions=new LinkedHashMap<>();
        conditions.put("task",task);conditions.put("closureEdgeId",closure);conditions.put("eventTick",1);
        conditions.put("holdUntilTick",6);conditions.put("seed",20260703);conditions.put("knowledgeMaxAgeTicks",8);
        conditions.put("backgroundRoadState","uniform_risk_0.15_congestion_0.20_frozen_except_controlled_closure");
        conditions.put("delayTicks",delayTicks);conditions.put("observationWindow",ticks);
        conditions.put("sceneFileHash",hash(readScene()));
        String conditionsHash=hash(new com.google.gson.Gson().toJson(conditions));
        List<Map<String,Object>> runs=new ArrayList<>();
        for(String mode:List.of("NORMAL","BLOCKED","DELAYED")) {
            VirtualTrafficSimulationService service=new VirtualTrafficSimulationService();
            try {
                service.start("beibei-district",task);
                service.configureCommunication(mode,delayTicks,closure,1,6);
                List<Map<String,Object>> frames=new ArrayList<>();Integer firstChange=null;
                for(int i=0;i<ticks;i++) {
                    var result=service.tick();frames.add(result.toMap());
                    var trace=(Map<String,Object>)result.finalDecision.get("decisionTrace");
                    if(firstChange==null&&!Objects.equals(trace.get("previousRoute"),trace.get("route")))firstChange=result.tick;
                    if("ARRIVED".equals(((Map<String,Object>)result.worldState.get("vehicle")).get("missionStatus")))break;
                }
                Map<String,Object> run=new LinkedHashMap<>();run.put("mode",mode);run.put("conditionsHash",conditionsHash);
                run.put("frames",frames);run.put("firstRouteChangeTick",firstChange);runs.add(run);
            } finally {service.stop();}
        }
        Map<String,Object> report=new LinkedHashMap<>();report.put("ok",true);report.put("schemaVersion","campus-causality/v1");
        report.put("conditions",conditions);report.put("conditionsHash",conditionsHash);report.put("runs",runs);
        report.put("scope","实际校园道路服务的同条件对照；地图为世界真相，自车规划只读取局部认知。所有远端感知通道共同接受投递干预，本地传感器不受影响。观察窗口结束不等于车辆已到达。");
        return report;
    }
    @SuppressWarnings("unchecked") private String selectClosure(String task) {
        var network=VirtualRoadNetwork.swuNeighborhood(.72,.52);network.bindTask(task,null);
        var main=network.routes.get(0);var ids=new ArrayList<>(main.edgeIds);Collections.reverse(ids);
        for(String id:ids){var edge=network.roadEdge(id);
            if(edge.fromNodeId.equals(network.originNodeId)||edge.toNodeId.equals(network.originNodeId))continue;
            if(network.routes.stream().anyMatch(route->!route.edgeIds.contains(id)))return id;
        }
        throw new IllegalArgumentException("该任务没有可用于远端封路对照的独立分支，请更换起终点");
    }
    private static String readScene(){try{return Files.readString(Path.of("data/scenes/swu-neighborhood.json"));}catch(Exception e){throw new IllegalStateException(e);}}
    private static String hash(String value){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException(e);}}
}
