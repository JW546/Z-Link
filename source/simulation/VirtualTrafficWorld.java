package simulation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Running virtual traffic scene used when real unmanned devices are unavailable.
 */
public class VirtualTrafficWorld {
    public final String scenarioId;
    public final String scenarioName;
    public final String naturalLanguageTask;
    public final VirtualRoadNetwork roadNetwork;
    public final VirtualVehicleState vehicle;
    public final VirtualDroneState drone;
    public final VirtualRsuState rsu;
    public final VirtualNeighborVehicleState neighborVehicle;
    public int tick;
    public boolean running;
    public String finalRouteId = "";
    public String finalExplanation = "";
    public String destinationLabel = "天奇广场";
    public Map<String, Object> originCoordinates = new LinkedHashMap<String, Object>();
    public Map<String, Object> destinationCoordinates = new LinkedHashMap<String, Object>();

    public VirtualTrafficWorld(String scenarioId, String scenarioName, String naturalLanguageTask,
                               VirtualRoadNetwork roadNetwork, VirtualVehicleState vehicle,
                               VirtualDroneState drone, VirtualRsuState rsu,
                               VirtualNeighborVehicleState neighborVehicle) {
        this.scenarioId = scenarioId;
        this.scenarioName = scenarioName;
        this.naturalLanguageTask = naturalLanguageTask;
        this.roadNetwork = roadNetwork;
        this.vehicle = vehicle;
        this.drone = drone;
        this.rsu = rsu;
        this.neighborVehicle = neighborVehicle;
        this.running = true;
    }

    public void alignToScene(){
        moveDevice(vehicle,"route_A_main_road",0);moveDevice(drone,"route_A_main_road",.3);moveDevice(neighborVehicle,"route_A_main_road",.15);updateRsu();
        for(VirtualDeviceState device:devices())device.speedMps=0;
    }
    public void advanceKinematics() {
        tick += 1;
        roadNetwork.advance(tick);
        if(!roadNetwork.geographicSource.isEmpty()){
            roadNetwork.planFrom(vehicle.roadEdgeId.isEmpty()?vehicle.roadNodeId:vehicle.edgeToNodeId,vehicle.currentRouteId,
                vehicle.roadEdgeId.isEmpty()?lastVehicleEdge:vehicle.roadEdgeId);updateRsu();return;
        }
        vehicle.routeProgress = Math.min(1.0, vehicle.routeProgress + 0.12);
        vehicle.missionStatus = vehicle.routeProgress >= 1.0 ? "ARRIVED" : "EXECUTING_COLLABORATIVE_ROUTE";
        moveDevice(vehicle, vehicle.currentRouteId, vehicle.routeProgress);
        moveDevice(drone, drone.observedRouteId, Math.min(1.0, vehicle.routeProgress + 0.28));
        moveDevice(neighborVehicle, "route_A_main_road", Math.min(1.0, vehicle.routeProgress + 0.10));
        updateRsu();
    }

    public List<VirtualDeviceState> devices() {
        List<VirtualDeviceState> devices = new ArrayList<VirtualDeviceState>();
        devices.add(vehicle);
        devices.add(drone);
        devices.add(rsu);
        devices.add(neighborVehicle);
        return devices;
    }

    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<String, Object>();
        map.put("scenarioId", scenarioId);
        map.put("scenarioName", scenarioName);
        map.put("naturalLanguageTask", naturalLanguageTask);
        map.put("destinationLabel", destinationLabel);
        map.put("originCoordinates", new LinkedHashMap<String, Object>(originCoordinates));
        map.put("destinationCoordinates", new LinkedHashMap<String, Object>(destinationCoordinates));
        map.put("tick", tick);
        map.put("simulatedSeconds", roadNetwork.simulatedSeconds);
        map.put("clockLabel", String.format("仿真 +%02d:%02d", roadNetwork.simulatedSeconds / 60, roadNetwork.simulatedSeconds % 60));
        map.put("running", running);
        map.put("roadNetwork", roadNetwork.toMap());
        map.put("devices", devicesToMap());
        map.put("vehicle", vehicle.toMap());
        map.put("drone", drone.toMap());
        map.put("rsu", rsu.toMap());
        map.put("neighborVehicle", neighborVehicle.toMap());
        map.put("finalRouteId", finalRouteId);
        map.put("finalExplanation", finalExplanation);
        return map;
    }

    private List<Map<String, Object>> devicesToMap() {
        List<Map<String, Object>> result = new ArrayList<Map<String, Object>>();
        for (VirtualDeviceState device : devices()) {
            result.add(device.toMap());
        }
        return result;
    }

    private void moveDevice(VirtualDeviceState device, String routeId, double progress) {
        VirtualRoadNetwork.VirtualRoute route = roadNetwork.route(routeId);
        if (route == null || route.nodeIds.isEmpty()) return;
        int index = Math.min(route.nodeIds.size() - 1,
            Math.max(0, (int) Math.floor(progress * (route.nodeIds.size() - 1))));
        VirtualRoadNetwork.RoadNode node = roadNetwork.node(route.nodeIds.get(index));
        if (node == null) return;
        device.roadNodeId = node.nodeId;
        device.x = node.x;
        device.y = node.y;
        device.schematicX=node.schematicX;device.schematicY=node.schematicY;
        device.latitude = node.latitude;
        device.longitude = node.longitude;
        device.currentRouteId = routeId;
        device.status = running ? "ONLINE_TICK_" + tick : "STOPPED";
    }

    private String lastVehicleEdge="";
    public int holdVehicleUntilTick;
    public String incomingVehicleEdge(){return vehicle.roadEdgeId.isEmpty()?lastVehicleEdge:vehicle.roadEdgeId;}
    public void applySceneDecision(String route){
        if(roadNetwork.geographicSource.isEmpty())return;
        String previousEdge=vehicle.roadEdgeId;
        if(tick>holdVehicleUntilTick)moveAlongRoad(vehicle,route,8);
        else {vehicle.speedMps=0;vehicle.status="WAITING_AT_EXPERIMENT_JUNCTION";}
        if(!previousEdge.isEmpty())lastVehicleEdge=previousEdge;
        else if(!vehicle.roadEdgeId.isEmpty())lastVehicleEdge=vehicle.roadEdgeId;
        moveAlongRoad(drone,route,12);moveAlongRoad(neighborVehicle,"route_A_main_road",6);
        vehicle.routeProgress=Math.min(.99,vehicle.totalTravelMeters/Math.max(1,vehicle.totalTravelMeters+roadNetwork.route(route).distanceKm*1000));
        if(vehicle.roadNodeId.equals(roadNetwork.destinationNodeId)&&vehicle.roadEdgeId.isEmpty()){vehicle.routeProgress=1;vehicle.missionStatus="ARRIVED";}else vehicle.missionStatus=vehicle.speedMps==0?"WAITING_FOR_SIGNAL_OR_ROUTE":"EXECUTING_COLLABORATIVE_ROUTE";
    }
    private void moveAlongRoad(VirtualDeviceState device,String routeId,double baseSpeed){
        device.currentRouteId=routeId;
        if(device.roadEdgeId.isEmpty()){
            if(device.roadNodeId.equals(roadNetwork.destinationNodeId)){device.speedMps=0;device.status="ARRIVED";return;}
            String edgeId=roadNetwork.nextSceneEdge(device.roadNodeId,routeId);
            if(edgeId.isEmpty()){device.speedMps=0;device.status="NO_REACHABLE_ROUTE";return;}
            VirtualRoadNetwork.RoadEdge road=roadNetwork.roadEdge(edgeId);
            boolean red=roadNetwork.trafficSignals.stream().anyMatch(s->s.nodeId.equals(device.roadNodeId)&&"RED".equals(s.phase)&&s.controlledEdgeIds.contains(edgeId));
            if(red||road.riskScore>.9){device.speedMps=0;device.status=red?"WAITING_AT_RED_LIGHT":"WAITING_FOR_REPLANNING";return;}
            device.roadEdgeId=edgeId;device.edgeFromNodeId=device.roadNodeId;device.edgeToNodeId=road.fromNodeId.equals(device.roadNodeId)?road.toNodeId:road.fromNodeId;device.distanceOnEdgeMeters=0;
        }
        VirtualRoadNetwork.RoadEdge road=roadNetwork.roadEdge(device.roadEdgeId);
        if(road.riskScore>.9&&!device.deviceType.contains("UAV")){device.speedMps=0;device.status="WAITING_FOR_ROAD_TO_CLEAR";return;}
        double distance=Math.min(Math.max(0,road.lengthKm*1000-device.distanceOnEdgeMeters),baseSpeed*5*Math.max(.08,1-road.congestionLevel*.8));
        device.distanceOnEdgeMeters+=distance;device.totalTravelMeters+=distance;device.speedMps=distance/5;device.edgeProgress=Math.min(1,device.distanceOnEdgeMeters/Math.max(.01,road.lengthKm*1000));
        java.util.List<java.util.List<Double>> shape=new java.util.ArrayList<>(road.geometry);
        if(!road.fromNodeId.equals(device.edgeFromNodeId))java.util.Collections.reverse(shape);
        double remaining=device.edgeProgress*road.lengthKm*1000;
        for(int i=1;i<shape.size();i++){
            java.util.List<Double> a=shape.get(i-1),b=shape.get(i);double length=Math.hypot((b.get(0)-a.get(0))*96000,(b.get(1)-a.get(1))*111000);
            if(remaining<=length||i==shape.size()-1){double f=Math.min(1,remaining/Math.max(.001,length));device.longitude=a.get(0)+(b.get(0)-a.get(0))*f;device.latitude=a.get(1)+(b.get(1)-a.get(1))*f;break;}remaining-=length;
        }
        VirtualRoadNetwork.RoadNode from=roadNetwork.node(device.edgeFromNodeId),to=roadNetwork.node(device.edgeToNodeId);double f=device.edgeProgress;
        device.x=from.x+(to.x-from.x)*f;device.y=from.y+(to.y-from.y)*f;device.schematicX=from.schematicX+(to.schematicX-from.schematicX)*f;device.schematicY=from.schematicY+(to.schematicY-from.schematicY)*f;
        device.status="TRAVELLING_ON_"+road.label+"_TICK_"+tick;
        if(device.edgeProgress>=1){device.roadNodeId=device.edgeToNodeId;device.latitude=to.latitude;device.longitude=to.longitude;device.roadEdgeId="";device.distanceOnEdgeMeters=0;}
    }

    private void updateRsu() {
        VirtualRoadNetwork.RoadEdge risky = null;
        for (VirtualRoadNetwork.RoadEdge edge : roadNetwork.edges) {
            if (risky == null || edge.riskScore > risky.riskScore) risky = edge;
        }
        rsu.signalPhase = roadNetwork.signalPhase;
        rsu.roadNodeId = roadNetwork.signalNodeId;
        rsu.x = roadNetwork.node(roadNetwork.signalNodeId).x;
        rsu.y = roadNetwork.node(roadNetwork.signalNodeId).y;
        rsu.schematicX=roadNetwork.node(roadNetwork.signalNodeId).schematicX;rsu.schematicY=roadNetwork.node(roadNetwork.signalNodeId).schematicY;
        rsu.latitude = roadNetwork.node(roadNetwork.signalNodeId).latitude;
        rsu.longitude = roadNetwork.node(roadNetwork.signalNodeId).longitude;
        rsu.activeEvents.clear();
        if (risky != null && risky.riskScore > 0.55) {
            rsu.activeEvents.add(risky.event == null || risky.event.isBlank() ? "ELEVATED_RISK" : risky.event);
        }
        rsu.activeEvents.add((roadNetwork.geographicSource.isEmpty()?"胜利路信号灯 ":"校园实验信号灯 ") + rsu.signalPhase + "，" + roadNetwork.signalSecondsRemaining + " 秒后切换");
    }
}
