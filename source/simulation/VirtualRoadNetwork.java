package simulation;

import planner.RouteCandidate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Structured 2D road topology with route-level congestion and risk state.
 */
public class VirtualRoadNetwork {
    public final List<RoadNode> nodes = new ArrayList<RoadNode>();
    public final List<RoadEdge> edges = new ArrayList<RoadEdge>();
    public final List<VirtualRoute> routes = new ArrayList<VirtualRoute>();
    public final List<TrafficSignal> trafficSignals = new ArrayList<TrafficSignal>();

    public String originNodeId="origin", planningNodeId="origin";
    private String incomingSceneEdge="", committedSceneRoute="";
    public String geographicSource="", sceneBoundary="", destinationBinding="", incidentEdgeId="";
    public boolean controlledTraffic;
    public Map<String,Object> geographicMetadata=new LinkedHashMap<String,Object>();
    public static VirtualRoadNetwork swuNeighborhood(double congestion,double risk) {
        VirtualRoadNetwork network=new VirtualRoadNetwork();
        try {
            com.google.gson.JsonObject data=com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(java.nio.file.Paths.get("data/scenes/swu-neighborhood.json"))).getAsJsonObject();
            network.geographicSource=data.get("source").getAsString();network.sceneBoundary=data.get("limitations").getAsString();
            network.geographicMetadata=new com.google.gson.Gson().fromJson(data,Map.class);
            for(com.google.gson.JsonElement element:data.getAsJsonArray("nodes")){
                com.google.gson.JsonObject n=element.getAsJsonObject();
                RoadNode node=new RoadNode(n.get("nodeId").getAsString(),n.get("label").getAsString(),n.get("x").getAsDouble(),n.get("y").getAsDouble(),n.get("lat").getAsDouble(),n.get("lng").getAsDouble());
                node.landmark=n.get("landmark").getAsBoolean();if(n.has("schematicX")){node.schematicX=n.get("schematicX").getAsDouble();node.schematicY=n.get("schematicY").getAsDouble();}network.nodes.add(node);
            }
            for(com.google.gson.JsonElement element:data.getAsJsonArray("edges")){
                com.google.gson.JsonObject e=element.getAsJsonObject();String name=e.get("label").getAsString();
                double load=name.contains("天生路")?Math.max(.72,congestion):.25;
                RoadEdge edge=new RoadEdge(e.get("edgeId").getAsString(),e.get("fromNodeId").getAsString(),e.get("toNodeId").getAsString(),e.get("lengthKm").getAsDouble(),load,name.contains("天生路")?Math.max(.35,risk):.15);
                edge.label=name;edge.geometry=new com.google.gson.Gson().fromJson(e.get("geometry"),List.class);edge.osmWayIds=new com.google.gson.Gson().fromJson(e.get("osmWayIds"),List.class);
                if(name.contains("天生路"))edge.event="天生路：模拟通勤拥堵";network.edges.add(edge);
            }
            network.destinationNodeId="mall";network.destinationLabel=network.node("mall").label;network.destinationBinding="场景默认终点：吾悦广场；起点为西南大学道路锚点（非浏览器实时定位）";
            network.rebuildGeographicRoutes("mall");
            java.util.Set<String> chosen=new java.util.LinkedHashSet<String>();
            for(RoadEdge e:network.edges){if(chosen.size()>=5)break;if(!e.label.contains("天生路")&&!e.label.contains("云泉路"))continue;
                if(chosen.add(e.fromNodeId)){RoadNode n=network.node(e.fromNodeId);String label=e.label+"实验路口 "+chosen.size();network.trafficSignals.add(new TrafficSignal("SIM-SIGNAL-"+chosen.size(),label,n.nodeId,(chosen.size()-1)*12,java.util.Arrays.asList(e.edgeId)));}}
            for(RoadNode n:network.nodes){if(network.trafficSignals.size()>=5)break;if(chosen.add(n.nodeId)){java.util.List<String> controlled=new java.util.ArrayList<>();for(RoadEdge e:network.edges)if(e.fromNodeId.equals(n.nodeId)||e.toNodeId.equals(n.nodeId))controlled.add(e.edgeId);network.trafficSignals.add(new TrafficSignal("SIM-SIGNAL-"+chosen.size(),"校园周边实验路口 "+chosen.size(),n.nodeId,(chosen.size()-1)*12,controlled));}}
            network.signalNodeId=network.trafficSignals.get(0).nodeId;
            for(RoadEdge e:network.edges)if(network.routes.get(0).edgeIds.contains(e.edgeId)){network.incidentEdgeId=e.edgeId;break;}
            network.advance(0);return network;
        } catch(Exception e){throw new IllegalStateException("西南大学周边道路数据无法加载："+e.getMessage(),e);}
    }
    private static class ScenePath {List<String> nodes=new ArrayList<>(),edges=new ArrayList<>();double length;}
    private ScenePath shortestScenePath(String target,String banned){return shortestScenePath(target,banned,new java.util.HashMap<>());}
    private ScenePath shortestScenePath(String target,String banned,Map<String,Double> penalties){
        Map<String,Double> dist=new java.util.HashMap<>();Map<String,String> prev=new java.util.HashMap<>(),via=new java.util.HashMap<>();
        java.util.PriorityQueue<String> queue=new java.util.PriorityQueue<>(java.util.Comparator.comparingDouble(n->dist.getOrDefault(n,Double.POSITIVE_INFINITY)));
        dist.put(planningNodeId,0.0);queue.add(planningNodeId);java.util.Set<String> done=new java.util.HashSet<>();
        while(!queue.isEmpty()){
            String u=queue.poll();if(!done.add(u))continue;if(u.equals(target))break;
            for(RoadEdge e:edges){if(e.edgeId.equals(banned)||e.edgeId.equals(incomingSceneEdge))continue;String v=e.fromNodeId.equals(u)?e.toNodeId:e.toNodeId.equals(u)?e.fromNodeId:null;if(v==null||done.contains(v))continue;
                double next=dist.get(u)+e.lengthKm*penalties.getOrDefault(e.edgeId,1.0);if(next<dist.getOrDefault(v,Double.POSITIVE_INFINITY)){queue.remove(v);dist.put(v,next);prev.put(v,u);via.put(v,e.edgeId);queue.add(v);}}
        }
        if(!dist.containsKey(target))return null;ScenePath p=new ScenePath();p.length=dist.get(target);String at=target;p.nodes.add(at);
        while(!at.equals(planningNodeId)){p.edges.add(via.get(at));at=prev.get(at);p.nodes.add(at);}
        java.util.Collections.reverse(p.nodes);java.util.Collections.reverse(p.edges);return p;
    }
    private void rebuildGeographicRoutes(String target){
        // Shortest paths generate candidates/baseline only. Existing risk-aware Agent chooses the execution route.
        ScenePath first=shortestScenePath(target,"");
        // A genuine dead end may require returning; ordinary replanning must not send the car back along its incoming road.
        if(first==null&&!incomingSceneEdge.isEmpty()){incomingSceneEdge="";first=shortestScenePath(target,"");}
        if(first==null)throw new IllegalStateException("场景道路不连通");
        List<VirtualRoute> previous=new ArrayList<>(routes);
        List<ScenePath> paths=new ArrayList<>();paths.add(first);java.util.Set<String> unique=new java.util.HashSet<>();unique.add(first.edges.toString());
        Map<String,Double> penalties=new java.util.HashMap<>();for(String edge:first.edges)penalties.put(edge,10.0);
        for(int attempt=0;attempt<12 && paths.size()<4;attempt++){
            ScenePath alt=shortestScenePath(target,"",penalties);if(alt==null)break;
            for(String edge:alt.edges)penalties.put(edge,penalties.getOrDefault(edge,1.0)+10);
            boolean diverse=unique.add(alt.edges.toString());
            for(ScenePath chosen:paths){double shared=0,total=0;for(String edge:alt.edges){double length=edge(edge).lengthKm;total+=length;if(chosen.edges.contains(edge))shared+=length;}if(total>0&&shared/total>.82)diverse=false;}
            if(diverse)paths.add(alt);
        }
        VirtualRoute committed=previous.stream().filter(r->r.routeId.equals(committedSceneRoute)).findFirst().orElse(null);
        if(committed!=null){
            int start=committed.nodeIds.indexOf(planningNodeId);
            if(start>=0){ScenePath suffix=new ScenePath();suffix.nodes.addAll(committed.nodeIds.subList(start,committed.nodeIds.size()));suffix.edges.addAll(committed.edgeIds.subList(start,committed.edgeIds.size()));
                if(!suffix.edges.contains(incomingSceneEdge)&&paths.stream().noneMatch(p->p.edges.equals(suffix.edges))){if(paths.size()>=4)paths.remove(paths.size()-1);paths.add(suffix);}}
        }
        routes.clear();
        String[] ids={"route_A_main_road","route_C_elevated_detour","route_D_emergency_green_wave","route_E_yunhua"};
        Map<ScenePath,String> assigned=new LinkedHashMap<>();java.util.Set<String> used=new java.util.HashSet<>();
        // Route IDs identify the same remaining geometry, rather than a fresh candidate ranking each tick.
        for(ScenePath path:paths)for(VirtualRoute old:previous){int start=old.nodeIds.indexOf(planningNodeId);if(start>=0&&old.edgeIds.subList(start,old.edgeIds.size()).equals(path.edges)&&used.add(old.routeId)){assigned.put(path,old.routeId);break;}}
        for(int i=0;i<paths.size();i++){ScenePath path=paths.get(i);String id=assigned.get(path);if(id==null)for(String available:ids)if(used.add(available)){id=available;break;}java.util.Set<String> names=new java.util.LinkedHashSet<>();for(String edgeId:path.edges)names.add(edge(edgeId).label);addRoute(id,"候选 "+(i+1)+"："+String.join(" → ",names),path.nodes,path.edges);}
    }

    private RoadNode landmark(String name){
        if(name==null||name.isBlank())return null;
        for(RoadNode n:nodes){if(!n.landmark)continue;String base=n.label.split("[（(]",2)[0];if(name.equals(base)||name.equals(n.label)||(base.equals("西南大学")&&name.equals("西南大学北碚校区")))return n;}return null;
    }
    public void bindTask(String text,Map<String,Object> browserOrigin){
        String source=agent.IntentOrigin.infer(text),target=agent.IntentDestination.infer(text);
        RoadNode from=landmark(source),to=landmark(target);
        if(!source.isBlank()&&from==null)throw new IllegalArgumentException("起点“"+source+"”不在场景文件地点集中，请使用西南大学、天生丽街或吾悦广场");
        if(to==null)throw new IllegalArgumentException("终点“"+target+"”不在场景文件地点集中；不会替换成默认终点");
        if(from==null&&browserOrigin!=null&&browserOrigin.get("lat") instanceof Number&&browserOrigin.get("lng") instanceof Number){
            double lat=((Number)browserOrigin.get("lat")).doubleValue(),lng=((Number)browserOrigin.get("lng")).doubleValue(),best=Double.POSITIVE_INFINITY;
            for(RoadNode n:nodes){double distance=Math.hypot((lng-n.longitude)*96000,(lat-n.latitude)*111000);if(distance<best){best=distance;from=n;}}
            if(best>350)throw new IllegalArgumentException("浏览器起点不在校园场景道路附近，请在场景任务中明确填写从哪个地点出发");
        }
        if(from==null)throw new IllegalArgumentException("未识别场景起点，请输入“从西南大学到吾悦广场”等完整任务");
        originNodeId=from.nodeId;planningNodeId=originNodeId;destinationNodeId=to.nodeId;destinationLabel=to.label;
        destinationBinding="任务已绑定："+from.label+" → "+to.label+"；来源：独立场景文件 swu-neighborhood.json";
        rebuildGeographicRoutes(destinationNodeId);
        incidentEdgeId="";
        if(routes.size()>1){VirtualRoute main=routes.get(0),other=routes.get(1);for(String id:main.edgeIds)if(!other.edgeIds.contains(id)){incidentEdgeId=id;break;}}
    }
    public void planFrom(String nodeId){if(!geographicSource.isEmpty()&&!nodeId.equals(planningNodeId)){planningNodeId=nodeId;rebuildGeographicRoutes(destinationNodeId);}}
    public void planFrom(String nodeId,String routeId,String incomingEdge){
        committedSceneRoute=routeId;incomingSceneEdge=incomingEdge;
        planFrom(nodeId);
    }
    public String nextSceneEdge(String from,String routeId){
        VirtualRoute chosen=route(routeId);int index=chosen.nodeIds.indexOf(from);
        if(index>=0&&index<chosen.edgeIds.size())return chosen.edgeIds.get(index);
        String saved=planningNodeId;planningNodeId=from;
        Map<String,Double> risk=new java.util.HashMap<>();for(RoadEdge e:edges)risk.put(e.edgeId,1+e.riskScore*8+e.congestionLevel*3);
        ScenePath p=shortestScenePath(destinationNodeId,"",risk);planningNodeId=saved;return p==null||p.edges.isEmpty()?"":p.edges.get(0);
    }
    public RoadEdge roadEdge(String id){return edge(id);}

    /** Executor installs an explicit path; it must not silently choose a different global route. */
    public void installExecutionRoute(VirtualRoute approved) {
        if (approved == null || approved.nodeIds.size() != approved.edgeIds.size()+1 || !approved.nodeIds.get(approved.nodeIds.size()-1).equals(destinationNodeId))
            throw new IllegalArgumentException("Invalid approved execution path");
        for(int i=0;i<approved.edgeIds.size();i++) {
            RoadEdge road=roadEdge(approved.edgeIds.get(i));
            String from=approved.nodeIds.get(i),to=approved.nodeIds.get(i+1);
            if(road==null||!(road.fromNodeId.equals(from)&&road.toNodeId.equals(to)||road.toNodeId.equals(from)&&road.fromNodeId.equals(to)))
                throw new IllegalArgumentException("Execution path contains disconnected road");
        }
        routes.removeIf(route->route.routeId.equals(approved.routeId));
        routes.add(new VirtualRoute(approved.routeId,approved.label,approved.nodeIds,approved.edgeIds));
        refreshRoutes();
    }

    public static VirtualRoadNetwork urbanEmergencyNetwork(double initialCongestion, double initialRisk) {
        VirtualRoadNetwork network = new VirtualRoadNetwork();
        // Scene nodes are snapped to named OSM road vertices in Beibei; x/y remain fallback layout coordinates.
        network.addNode("origin", "北碚起点", 11, 70, 106.427793, 29.825184);
        network.addNode("tianxing", "天生路", 27, 63, 106.428801, 29.825980);
        network.addNode("tianxingli", "天生丽街", 43, 57, 106.432808, 29.828446);
        network.addNode("shengli", "胜利路路口", 56, 48, 106.433540, 29.827929);
        network.addNode("tianqi", "天奇广场", 84, 38, 106.435407, 29.829565);
        network.addNode("beibei_station", "北碚站", 22, 84, 106.433897, 29.828239);
        network.addNode("jiefang", "解放路", 43, 78, 106.432808, 29.828446);
        network.addNode("zhongshan", "中山路", 62, 73, 106.433540, 29.827929);
        network.addNode("yunhua", "云泉路", 76, 58, 106.432497, 29.824624);
        network.addNode("tianfu", "天生路南段", 30, 42, 106.402167, 29.812207);
        network.addNode("shuitu", "嘉陵风情步道", 57, 25, 106.400752, 29.801734);
        network.addNode("university", "西南大学片区", 78, 19, 106.419699, 29.818720);
        network.addNode("signal_shengli", "胜利路信号灯", 55, 43, 106.433540, 29.827929);
        network.addNode("signal_tianshengli", "天生丽街路口信号灯", 42, 54, 106.432808, 29.828446);
        network.addNode("signal_zhongshan", "中山路路口信号灯", 63, 69, 106.433212, 29.827598);
        network.addNode("signal_yunhua", "云泉路路口信号灯", 77, 54, 106.432497, 29.824624);
        network.addNode("signal_tianfu", "天生路南段信号灯", 31, 39, 106.402167, 29.812207);
        network.trafficSignals.add(new TrafficSignal("SIG-SHL-001", "胜利路路口", "signal_shengli", 0, Arrays.asList("e_shengli_tianqi")));
        network.trafficSignals.add(new TrafficSignal("SIG-TSL-002", "天生丽街路口", "signal_tianshengli", 12, Arrays.asList("e_tianxingli_shengli")));
        network.trafficSignals.add(new TrafficSignal("SIG-ZS-003", "中山路路口", "signal_zhongshan", 24, Arrays.asList("e_jiefang_zhongshan", "e_zhongshan_tianqi")));
        network.trafficSignals.add(new TrafficSignal("SIG-YH-004", "云华路路口", "signal_yunhua", 36, Arrays.asList("e_shengli_yunhua", "e_yunhua_tianqi")));
        network.trafficSignals.add(new TrafficSignal("SIG-TF-005", "天府路路口", "signal_tianfu", 48, Arrays.asList("e_tianxing_tianfu", "e_tianfu_shuitu")));

        network.addEdge("e_origin_tianxing", "origin", "tianxing", 1.4, initialCongestion * .55, initialRisk * .35);
        network.addEdge("e_tianxing_tianxingli", "tianxing", "tianxingli", 1.1, Math.max(.82, initialCongestion), Math.max(.62, initialRisk));
        network.addEdge("e_tianxingli_shengli", "tianxingli", "shengli", .9, .66, .42);
        network.addEdge("e_shengli_tianqi", "shengli", "tianqi", 1.3, .48, .28);
        network.addEdge("e_origin_station", "origin", "beibei_station", 1.6, .36, .24);
        network.addEdge("e_station_jiefang", "beibei_station", "jiefang", 1.4, .41, .25);
        network.addEdge("e_jiefang_zhongshan", "jiefang", "zhongshan", 1.1, .44, .26);
        network.addEdge("e_zhongshan_tianqi", "zhongshan", "tianqi", 1.4, .38, .22);
        network.addEdge("e_tianxing_tianfu", "tianxing", "tianfu", 1.7, .32, .24);
        network.addEdge("e_tianfu_shuitu", "tianfu", "shuitu", 2.0, .29, .20);
        network.addEdge("e_shuitu_university", "shuitu", "university", 1.8, .25, .18);
        network.addEdge("e_university_tianqi", "university", "tianqi", 2.4, .31, .20);
        network.addEdge("e_shengli_yunhua", "shengli", "yunhua", 1.2, .33, .20);
        network.addEdge("e_yunhua_tianqi", "yunhua", "tianqi", 1.0, .30, .18);
        network.addEdge("e_jiefang_tianxingli", "jiefang", "tianxingli", 1.1, .56, .31);
        network.addEdge("e_zhongshan_yunhua", "zhongshan", "yunhua", .9, .35, .2);
        network.addEdge("e_tianfu_tianxingli", "tianfu", "tianxingli", 1.9, .53, .29);

        network.signalNodeId = "signal_shengli";
        network.addRoute("route_A_main_road", "天生丽街—胜利路—天奇广场（拥堵）",
            Arrays.asList("origin", "tianxing", "tianxingli", "shengli", "tianqi"),
            Arrays.asList("e_origin_tianxing", "e_tianxing_tianxingli", "e_tianxingli_shengli", "e_shengli_tianqi"));
        network.addRoute("route_C_elevated_detour", "北碚站—解放路—中山路绕行",
            Arrays.asList("origin", "beibei_station", "jiefang", "zhongshan", "tianqi"),
            Arrays.asList("e_origin_station", "e_station_jiefang", "e_jiefang_zhongshan", "e_zhongshan_tianqi"));
        network.addRoute("route_D_emergency_green_wave", "天府路—嘉陵风情步道—大学城北路绕行",
            Arrays.asList("origin", "tianxing", "tianfu", "shuitu", "university", "tianqi"),
            Arrays.asList("e_origin_tianxing", "e_tianxing_tianfu", "e_tianfu_shuitu", "e_shuitu_university", "e_university_tianqi"));
        network.addRoute("route_E_yunhua", "中山路—云华路备选",
            Arrays.asList("origin", "beibei_station", "jiefang", "zhongshan", "yunhua", "tianqi"),
            Arrays.asList("e_origin_station", "e_station_jiefang", "e_jiefang_zhongshan", "e_zhongshan_yunhua", "e_yunhua_tianqi"));
        return network;
    }

    public String signalNodeId = "";
    public String destinationNodeId = "tianqi";
    public String destinationLabel = "天奇广场";
    public String signalPhase = "GREEN";
    public int signalSecondsRemaining = 0;
    public int simulatedSeconds = 0;

    public void advance(int tick) {
        simulatedSeconds = tick * 5;
        for (TrafficSignal signal : trafficSignals) signal.advance(simulatedSeconds);
        if(controlledTraffic){TrafficSignal primary=trafficSignals.get(0);signalPhase=primary.phase;signalSecondsRemaining=primary.secondsRemaining;refreshRoutes();return;}
        if(!geographicSource.isEmpty() && tick>=3 && tick<=6){RoadEdge incident=edge(incidentEdgeId);if(incident!=null){incident.riskScore=.95;incident.congestionLevel=.96;incident.event="模拟事故：路段占用（tick 3–6）";}}
        else if(!geographicSource.isEmpty()){RoadEdge incident=edge(incidentEdgeId);if(incident!=null&&incident.event.startsWith("模拟事故")){incident.riskScore=.25;incident.congestionLevel=.35;incident.event="模拟事故已清除";}}
        TrafficSignal primarySignal = trafficSignals.get(0);
        signalPhase = primarySignal.phase;
        signalSecondsRemaining = primarySignal.secondsRemaining;
        for (RoadEdge edge : edges) {
            double wave = Math.sin((tick + edge.edgeId.length()) / 3.0) * 0.018;
            edge.congestionLevel = clamp(edge.congestionLevel + wave);
            if (edge.edgeId.equals("e_tianxing_tianxingli") && tick <= 18) {
                edge.congestionLevel = clamp(Math.max(.82, edge.congestionLevel + .025));
                edge.riskScore = clamp(Math.max(.62, edge.riskScore + .012));
                edge.event = "天生丽街：模拟拥堵";
            }
            boolean redQueue = trafficSignals.stream().anyMatch(signal -> "RED".equals(signal.phase) && signal.controlledEdgeIds.contains(edge.edgeId));
            if (redQueue && !edge.event.startsWith("模拟事故")) {
                edge.congestionLevel = clamp(edge.congestionLevel + .035);
                edge.event = trafficSignals.stream().filter(signal -> "RED".equals(signal.phase) && signal.controlledEdgeIds.contains(edge.edgeId)).findFirst().get().intersectionName + "红灯排队";
            } else if (edge.event.contains("红灯排队")) {
                edge.event = "";
            }
        }
        refreshRoutes();
    }

    public List<RouteCandidate> routeCandidates() {
        refreshRoutes();
        List<RouteCandidate> candidates = new ArrayList<RouteCandidate>();
        for (VirtualRoute route : routes) {
            candidates.add(new RouteCandidate(
                route.routeId,
                route.estimatedMinutes,
                route.riskScore,
                route.congestionLevel,
                geographicSource.isEmpty() ? (route.routeId.contains("emergency") ? 0.86 : 0.48) : 0.0,
                0.86,
                geographicSource.isEmpty() ? (route.routeId.contains("green") ? 0.92 : 0.82) : 0.82,
                0.95,
                route.congestionLevel > 0.70 ? 0.16 : 0.04,
                0.0,
                0.0
            ));
        }
        return candidates;
    }

    public VirtualRoute bestByRiskAwareScore() {
        refreshRoutes();
        VirtualRoute best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (VirtualRoute route : routes) {
            double score = 1.0 - route.riskScore - route.congestionLevel * 0.45 - route.estimatedMinutes / 60.0;
            if (best == null || score > bestScore) {
                best = route;
                bestScore = score;
            }
        }
        return best;
    }

    public RoadNode node(String nodeId) {
        for (RoadNode node : nodes) {
            if (node.nodeId.equals(nodeId)) return node;
        }
        return nodes.isEmpty() ? null : nodes.get(0);
    }

    public VirtualRoute route(String routeId) {
        for (VirtualRoute route : routes) {
            if (route.routeId.equals(routeId)) return route;
        }
        return routes.isEmpty() ? null : routes.get(0);
    }

    public Map<String, Object> toMap() {
        refreshRoutes();
        Map<String, Object> map = new LinkedHashMap<String, Object>();
        List<Map<String, Object>> nodeMaps = new ArrayList<Map<String, Object>>();
        for (RoadNode node : nodes) nodeMaps.add(node.toMap());
        List<Map<String, Object>> edgeMaps = new ArrayList<Map<String, Object>>();
        for (RoadEdge edge : edges) {
            Map<String, Object> edgeMap = edge.toMap();
            List<String> routeIds = new ArrayList<String>();
            for (VirtualRoute route : routes) if (route.edgeIds.contains(edge.edgeId)) routeIds.add(route.routeId);
            edgeMap.put("routeIds", routeIds);
            edgeMaps.add(edgeMap);
        }
        List<Map<String, Object>> routeMaps = new ArrayList<Map<String, Object>>();
        for (VirtualRoute route : routes) routeMaps.add(route.toMap());
        if(!geographicSource.isEmpty()){map.put("geographicSource",geographicSource);map.put("sceneBoundary",sceneBoundary);map.put("landmarks",geographicMetadata.get("landmarks"));map.put("bounds",geographicMetadata.get("bounds"));map.put("destinationBinding",destinationBinding);map.put("coordinateSystem","WGS84");}
        map.put("nodes", nodeMaps);
        map.put("edges", edgeMaps);
        map.put("routes", routeMaps);
        List<Map<String, Object>> signalMaps = new ArrayList<Map<String, Object>>();
        for (TrafficSignal signal : trafficSignals) signalMaps.add(signal.toMap(node(signal.nodeId)));
        map.put("trafficSignals", signalMaps);
        map.put("signalNodeId", signalNodeId);
        map.put("signalPhase", signalPhase);
        map.put("signalSecondsRemaining", signalSecondsRemaining);
        map.put("simulatedSeconds", simulatedSeconds);
        map.put("originNodeId",originNodeId);map.put("planningNodeId",planningNodeId);map.put("sceneFile","data/scenes/swu-neighborhood.json");map.put("destinationNodeId", destinationNodeId);
        map.put("destinationLabel", destinationLabel);
        map.put("clockLabel", String.format("仿真 +%02d:%02d", simulatedSeconds / 60, simulatedSeconds % 60));
        return map;
    }

    public static class TrafficSignal {
        public final String signalId, intersectionName, nodeId;
        public final int phaseOffsetSeconds;
        public final List<String> controlledEdgeIds;
        public String phase = "GREEN";
        public int secondsRemaining = 30;
        TrafficSignal(String id, String name, String node, int offset, List<String> edges) {
            signalId=id; intersectionName=name; nodeId=node; phaseOffsetSeconds=offset; controlledEdgeIds=new ArrayList<String>(edges);
        }
        void advance(int seconds) {
            int t=(seconds+phaseOffsetSeconds)%60;
            phase=t<30?"GREEN":t<35?"YELLOW":"RED";
            secondsRemaining=t<30?30-t:t<35?35-t:60-t;
        }
        Map<String,Object> toMap(RoadNode node) {
            Map<String,Object> m=new LinkedHashMap<String,Object>();
            m.put("signalId",signalId);m.put("intersectionName",intersectionName);m.put("nodeId",nodeId);
            m.put("x",node==null?0:node.x);m.put("y",node==null?0:node.y);m.put("phase",phase);
            m.put("lat",node==null?0:node.latitude);m.put("lng",node==null?0:node.longitude);
            m.put("secondsRemaining",secondsRemaining);m.put("cycleSeconds",60);m.put("controlledEdges",new ArrayList<String>(controlledEdgeIds));return m;
        }
    }

    private void addNode(String id, String label, double x, double y, double latitude, double longitude) {
        nodes.add(new RoadNode(id, label, x, y, latitude, longitude));
    }

    public void setNodeCoordinates(String nodeId, double latitude, double longitude) {
        if(!geographicSource.isEmpty())return; // Geographic scene landmarks must not be moved to a browser/task coordinate.
        RoadNode node = node(nodeId);
        if (node != null) { node.latitude = latitude; node.longitude = longitude; }
    }

    public void setDestination(String label) {
        setDestination(label, Double.NaN, Double.NaN);
    }

    public void setDestination(String label, double latitude, double longitude) {
        if (label == null || label.isBlank()) return;
        if(!geographicSource.isEmpty()){
            RoadNode match=null;
            for(RoadNode n:nodes){if(!n.landmark)continue;String base=n.label.split("[（(]",2)[0];if(label.equals(base)||label.equals(n.label)||(!label.contains("医院")&&base.equals("西南大学")&&label.equals("西南大学北碚校区")))match=n;}
            if(match==null){destinationBinding="任务终点“"+label+"”不在本局部场景地点中；展示校园—吾悦广场场景实验，不冒充本次真实导航路线";return;}
            destinationNodeId=match.nodeId;destinationLabel=match.label;destinationBinding="任务终点已匹配场景地点："+match.label;rebuildGeographicRoutes(match.nodeId);return;
        }
        destinationLabel = label;
        RoadNode target = node(destinationNodeId);
        if (target != null) {
            target.label = label;
            if (Double.isFinite(latitude) && Double.isFinite(longitude) && Math.abs(latitude) <= 90 && Math.abs(longitude) <= 180) {
                target.latitude = latitude;
                target.longitude = longitude;
            }
        }
        refreshRoutes();
    }

    private void addEdge(String id, String from, String to, double lengthKm, double congestion, double risk) {
        edges.add(new RoadEdge(id, from, to, lengthKm, clamp(congestion), clamp(risk)));
    }

    private void addRoute(String id, String label, List<String> nodeIds, List<String> edgeIds) {
        routes.add(new VirtualRoute(id, label, nodeIds, edgeIds));
        refreshRoutes();
    }

    private void refreshRoutes() {
        for (VirtualRoute route : routes) {
            double distance = 0.0;
            double congestion = 0.0;
            double risk = 0.0;
            int count = 0;
            for (String edgeId : route.edgeIds) {
                RoadEdge edge = edge(edgeId);
                if (edge == null) continue;
                distance += edge.lengthKm;
                congestion += edge.congestionLevel;
                risk = Math.max(risk, edge.riskScore);
                count++;
            }
            route.distanceKm = distance;
            route.congestionLevel = count == 0 ? 0.0 : congestion / count;
            route.riskScore = risk;
            route.estimatedMinutes = Math.max(geographicSource.isEmpty()?4.0:.3, distance / Math.max(18.0, 46.0 - route.congestionLevel * 24.0) * 60.0);
            if(!geographicSource.isEmpty())for(TrafficSignal signal:trafficSignals){if("RED".equals(signal.phase)&&signal.controlledEdgeIds.stream().anyMatch(route.edgeIds::contains))route.estimatedMinutes+=signal.secondsRemaining/60.0;}
        }
    }

    private RoadEdge edge(String edgeId) {
        for (RoadEdge edge : edges) {
            if (edge.edgeId.equals(edgeId)) return edge;
        }
        return null;
    }

    private static double clamp(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }

    private static double round(double value) {
        return Math.round(value * 1000.0) / 1000.0;
    }

    public static class RoadNode {
        public final String nodeId;
        public String label;
        public boolean landmark=false;
        public double schematicX=Double.NaN,schematicY=Double.NaN;
        public final double x;
        public final double y;
        public double latitude;
        public double longitude;

        public RoadNode(String nodeId, String label, double x, double y, double latitude, double longitude) {
            this.nodeId = nodeId;
            this.label = label;
            this.x = x;
            this.y = y;
            this.latitude = latitude;
            this.longitude = longitude;
        }

        public Map<String, Object> toMap() {
            Map<String, Object> map = new LinkedHashMap<String, Object>();
            map.put("nodeId", nodeId);map.put("landmark",landmark);if(Double.isFinite(schematicX)){map.put("schematicX",schematicX);map.put("schematicY",schematicY);}
            map.put("label", label);
            map.put("x", x);
            map.put("y", y);
            map.put("lat", latitude);
            map.put("lng", longitude);
            return map;
        }
    }

    public static class RoadEdge {
        public final String edgeId;
        public final String fromNodeId;
        public final String toNodeId;
        public final double lengthKm;
        public double congestionLevel;
        public double riskScore;
        public String event = "";
        public String label="";
        public List<List<Double>> geometry=new ArrayList<>();
        public List<String> osmWayIds=new ArrayList<>();

        public RoadEdge(String edgeId, String fromNodeId, String toNodeId, double lengthKm,
                        double congestionLevel, double riskScore) {
            this.edgeId = edgeId;
            this.fromNodeId = fromNodeId;
            this.toNodeId = toNodeId;
            this.lengthKm = lengthKm;
            this.congestionLevel = congestionLevel;
            this.riskScore = riskScore;
        }

        public Map<String, Object> toMap() {
            Map<String, Object> map = new LinkedHashMap<String, Object>();
            map.put("edgeId", edgeId);map.put("label",label);map.put("geometry",geometry);map.put("osmWayIds",osmWayIds);
            map.put("fromNodeId", fromNodeId);
            map.put("toNodeId", toNodeId);
            map.put("lengthKm", lengthKm);
            map.put("congestionLevel", round(congestionLevel));
            map.put("riskScore", round(riskScore));
            map.put("event", event);
            return map;
        }
    }

    public static class VirtualRoute {
        public final String routeId;
        public final String label;
        public final List<String> nodeIds;
        public final List<String> edgeIds;
        public double distanceKm;
        public double estimatedMinutes;
        public double congestionLevel;
        public double riskScore;

        public VirtualRoute(String routeId, String label, List<String> nodeIds, List<String> edgeIds) {
            this.routeId = routeId;
            this.label = label;
            this.nodeIds = new ArrayList<String>(nodeIds);
            this.edgeIds = new ArrayList<String>(edgeIds);
        }

        public Map<String, Object> toMap() {
            Map<String, Object> map = new LinkedHashMap<String, Object>();
            map.put("routeId", routeId);
            map.put("label", label);
            map.put("nodeIds", new ArrayList<String>(nodeIds));
            map.put("edgeIds", new ArrayList<String>(edgeIds));
            map.put("distanceKm", round(distanceKm));
            map.put("estimatedMinutes", round(estimatedMinutes));
            map.put("congestionLevel", round(congestionLevel));
            map.put("riskScore", round(riskScore));
            return map;
        }
    }
}
