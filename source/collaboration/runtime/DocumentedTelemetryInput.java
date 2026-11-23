package collaboration.runtime;

import java.util.*;

/** Official-interface-shaped test inputs; transport envelopes are explicitly project-defined. */
public final class DocumentedTelemetryInput {
    private DocumentedTelemetryInput() {}
    public static boolean supports(String protocol) {return protocol.equals("DJI-CLOUD-OSD")||protocol.equals("ROS2-STANDARD-TELEMETRY");}

    @SuppressWarnings("unchecked")
    public static Map<String,Object> normalize(String protocol,Map<String,Object> payload,Map<String,Object> envelope) {
        Map<String,Object> context=map(envelope.get("context"));
        Map<String,Object> state=new LinkedHashMap<>();
        state.put("protocol",protocol);state.put("route","UNKNOWN");state.put("rateHz",num(context,"publishRateHz"));
        if(protocol.equals("DJI-CLOUD-OSD")) {
            String topic=Objects.toString(envelope.get("topic"),"");
            if(!topic.matches("thing/product/[^/]+/osd"))throw new IllegalArgumentException("Invalid DJI OSD topic");
            state.put("agentId",topic.split("/")[2]);state.put("role","UAV");
            state.put("timestamp",num(payload,"timestamp"));
            if(!(payload.get("tid") instanceof String)||!(payload.get("bid") instanceof String))throw new IllegalArgumentException("Missing DJI transaction identifiers");
            Map<String,Object> data=map(payload.get("data"));
            double lat=num(data,"latitude"),lon=num(data,"longitude");
            if(Math.abs(lat)>90||Math.abs(lon)>180)throw new IllegalArgumentException("Invalid WGS84 point");
            double originLat=num(context,"originLatitude"),originLon=num(context,"originLongitude");
            if(Math.abs(originLat)>90||Math.abs(originLon)>180)throw new IllegalArgumentException("Invalid origin");
            String frame="ENU:"+originLat+","+originLon+","+num(context,"originEllipsoidHeightM");
            if(!frame.equals(envelope.get("coordinateFrame")))throw new IllegalArgumentException("DJI projection frame mismatch");
            state.put("x",Math.toRadians(lon-originLon)*6378137*Math.cos(Math.toRadians(originLat)));
            state.put("y",Math.toRadians(lat-originLat)*6378137);
            state.put("z",num(data,"height")-num(context,"originEllipsoidHeightM"));
            state.put("speed",num(data,"horizontal_speed"));
            state.put("battery",num(map(data.get("battery")),"capacity_percent"));
            // Preserve the enum code without pretending it is the mission execution state.
            state.put("missionStatus","DJI_MODE_"+num(data,"mode_code"));
        } else {
            Map<String,Object> odometry=map(payload.get("odometry")),battery=map(payload.get("battery"));
            state.put("agentId",string(context,"agentId"));state.put("role",string(context,"role"));
            Map<String,Object> header=map(odometry.get("header")),stamp=map(header.get("stamp"));
            long sec=integer(stamp,"sec"),nano=integer(stamp,"nanosec");
            if(sec<0||nano<0||nano>=1_000_000_000)throw new IllegalArgumentException("Invalid ROS timestamp");
            Map<String,Object> batteryHeader=map(battery.get("header"));
            if(!stamp.equals(map(batteryHeader.get("stamp"))))throw new IllegalArgumentException("ROS snapshot samples must have matching timestamps");
            state.put("timestamp",Math.addExact(Math.multiplyExact(sec,1000L),nano/1_000_000));
            if(!string(header,"frame_id").equals(context.get("poseFrameId"))||!"ENU_AXES_METRES".equals(context.get("axisConvention")))throw new IllegalArgumentException("ROS pose needs explicit ENU frame binding");
            if(!Objects.equals(envelope.get("coordinateFrame"),context.get("coordinateFrame")))throw new IllegalArgumentException("ROS reference frame mismatch");
            Map<String,Object> position=map(map(map(odometry.get("pose")).get("pose")).get("position"));
            state.put("x",num(position,"x"));state.put("y",num(position,"y"));state.put("z",num(position,"z"));
            Map<String,Object> linear=map(map(map(odometry.get("twist")).get("twist")).get("linear"));
            double vx=num(linear,"x"),vy=num(linear,"y"),vz=num(linear,"z");
            state.put("speed",Math.hypot(Math.hypot(vx,vy),vz));
            double percentage=num(battery,"percentage");
            if(percentage<0||percentage>1)throw new IllegalArgumentException("ROS battery percentage must be 0..1");
            state.put("battery",percentage*100);state.put("missionStatus","UNKNOWN");
        }
        return state;
    }
    public static Map<String,Object> evidence(String protocol) {
        return Map.of("inputKind","DOCUMENTATION_BASED_SYNTHETIC_VALUES_NOT_DEVICE_CAPTURE",
            "envelope","Project-defined collection envelope; ROS odometry/battery are separate standard message snapshots",
            "transformations",protocol.equals("DJI-CLOUD-OSD")?List.of("Topic device_sn -> agent_id","WGS84 degrees -> local east/north metres (small-area approximation)","Ellipsoid height minus declared origin height -> local up","horizontal_speed remains horizontal speed; vertical_speed not merged","mode_code retained as DJI_MODE code; not interpreted as task state")
                :List.of("ROS sec/nanosec -> epoch milliseconds (sub-ms precision truncated)","Nested pose -> local metres with explicit frame binding","3D linear velocity -> scalar magnitude; direction is not retained","Battery percentage 0..1 -> 0..100","Identity/rate/frame binding from context; route and mission state unknown"),
            "roundTrip","Not lossless: original payload retained for traceability; covariance, orientation, vendor extensions and velocity direction are not represented in RuntimeAgentStatus");
    }
    @SuppressWarnings("unchecked") private static Map<String,Object> map(Object value){if(!(value instanceof Map<?,?>))throw new IllegalArgumentException("Missing message object");return (Map<String,Object>)value;}
    private static double num(Map<String,Object> object,String key){Object value=object.get(key);if(!(value instanceof Number)||!Double.isFinite(((Number)value).doubleValue()))throw new IllegalArgumentException("Missing/invalid numeric field: "+key);return ((Number)value).doubleValue();}
    private static long integer(Map<String,Object> object,String key){double value=num(object,key);if(value!=(long)value)throw new IllegalArgumentException("Expected integer: "+key);return (long)value;}
    private static String string(Map<String,Object> object,String key){Object value=object.get(key);if(!(value instanceof String)||((String)value).isBlank())throw new IllegalArgumentException("Missing string: "+key);return (String)value;}
}
