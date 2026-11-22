package simulation;

import java.util.*;

/** Immutable-by-value evidence from the road state that produced a simulation message. */
public final class SceneTopicEvidence {
 private static boolean VirtualSensorStatus(Map<String,Object> payload){return payload.containsKey("positionNode")&&"BEFORE_DECISION".equals(payload.get("phase"));}
 public static Map<String,Object> attach(VirtualTrafficWorld world,String source,Map<String,Object> payload){
  Map<String,Object> result=new LinkedHashMap<>(payload);
  if(world==null||world.roadNetwork.geographicSource.isEmpty())return result;
  VirtualRoadNetwork network=world.roadNetwork;
  VirtualDeviceState publisher=world.devices().stream().filter(d->d.deviceId.equals(source)).findFirst().orElse(null);
  if(publisher!=null){
   result.put("speedMps",publisher.speedMps);result.put("totalTravelMeters",publisher.totalTravelMeters);result.put("deviceStatus",publisher.status);
   VirtualRoadNetwork.RoadEdge occupied=network.roadEdge(publisher.roadEdgeId);
   result.put("currentRoadName",occupied==null?"":occupied.label);
   result.put("positionLabel",occupied==null?network.node(publisher.roadNodeId).label:occupied.label);
  }
  if(payload.containsKey("observedRoute")){
   VirtualRoadNetwork.VirtualRoute observed=network.route(String.valueOf(payload.get("observedRoute")));
   if(observed!=null)result.put("observationRoadIds",new ArrayList<>(observed.edgeIds));
   VirtualRoadNetwork.VirtualRoute recommended=network.route(String.valueOf(payload.get("route")));
   if(recommended!=null){Set<String> names=new LinkedHashSet<>();for(String id:recommended.edgeIds)names.add(network.roadEdge(id).label);result.put("recommendedRoadNames",new ArrayList<>(names));}
  }
  if(source.equals(world.drone.deviceId)&&payload.containsKey("route")){
   VirtualRoadNetwork.VirtualRoute selected=network.routes.stream().filter(r->r.routeId.equals(payload.get("route"))).findFirst().orElse(null);
   if(selected!=null)result.put("estimatedMinutes",selected.estimatedMinutes);
  }
  Set<String> ids=new LinkedHashSet<>();
  Object controlled=payload.get("controlledEdges");
  if(controlled instanceof List<?>)for(Object id:(List<?>)controlled)ids.add(String.valueOf(id));
  else {
   VirtualDeviceState device=world.devices().stream().filter(d->d.deviceId.equals(source)).findFirst().orElse(null);
   if(device!=null&&!device.roadEdgeId.isEmpty())ids.add(device.roadEdgeId);
   Object explicitRoad=payload.get("roadEdgeId");if(explicitRoad!=null&&!String.valueOf(explicitRoad).isBlank())ids.add(String.valueOf(explicitRoad));
   if(source.equals(world.drone.deviceId))for(String key:List.of("observedRoute","affectedRoute","route")){
    Object id=payload.get(key);VirtualRoadNetwork.VirtualRoute route=id==null?null:network.route(String.valueOf(id));
    if(route!=null)ids.addAll(route.edgeIds);
   }
  }
  if(source.equals(world.vehicle.deviceId)&&VirtualSensorStatus(payload)){
   if(!world.vehicle.roadEdgeId.isEmpty())ids.add(world.vehicle.roadEdgeId);
   else for(var edge:network.edges)if(edge.fromNodeId.equals(world.vehicle.roadNodeId)||edge.toNodeId.equals(world.vehicle.roadNodeId))ids.add(edge.edgeId);
  }
  List<Map<String,Object>> roads=new ArrayList<>();
  for(String id:ids){VirtualRoadNetwork.RoadEdge edge=network.roadEdge(id);if(edge==null)continue;
   Map<String,Object> row=new LinkedHashMap<>();row.put("tick",world.tick);row.put("edgeId",id);row.put("roadName",edge.label);row.put("fromNodeId",edge.fromNodeId);row.put("toNodeId",edge.toNodeId);row.put("fromPlace",network.node(edge.fromNodeId).label);row.put("toPlace",network.node(edge.toNodeId).label);row.put("lengthMeters",Math.round(edge.lengthKm*1000));row.put("congestionLevel",edge.congestionLevel);row.put("riskScore",edge.riskScore);row.put("event",edge.event);
   List<Map<String,Object>> signals=new ArrayList<>();for(VirtualRoadNetwork.TrafficSignal signal:network.trafficSignals)if(signal.controlledEdgeIds.contains(id))signals.add(new LinkedHashMap<>(signal.toMap(network.node(signal.nodeId))));
   row.put("signals",signals);roads.add(row);
  }
  Map<String,Object> context=new LinkedHashMap<>();context.put("tick",world.tick);context.put("simulatedSeconds",network.simulatedSeconds);context.put("origin",network.node(network.originNodeId).label);context.put("destination",network.destinationLabel);context.put("trafficSource","PROJECT_SIMULATION");context.put("geographicSource",network.geographicSource);context.put("sceneFile","data/scenes/swu-neighborhood.json");
  result.put("sceneContext",context);result.put("roadEvidence",roads);return result;
 }
}
