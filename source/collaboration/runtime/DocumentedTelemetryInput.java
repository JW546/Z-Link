package collaboration.runtime;

import java.util.*;

/** Official-interface-shaped test inputs; transport envelopes are explicitly project-defined. */
public final class DocumentedTelemetryInput {
    private DocumentedTelemetryInput() {}
    public static boolean supports(String protocol) {return protocol.equals("DJI-CLOUD-OSD")||protocol.equals("ROS2-STANDARD-TELEMETRY")||protocol.equals("AEP84-MSG101-FIELDS");}

    @SuppressWarnings("unchecked")
    public static Map<String,Object> normalize(String protocol,Map<String,Object> payload,Map<String,Object> envelope) {
        Map<String,Object> context=map(envelope.get("context"));
        Map<String,Object> state=new LinkedHashMap<>();
        state.put("protocol",protocol);state.put("route","UNKNOWN");state.put("rateHz",num(context,"publishRateHz"));
        if(protocol.equals("AEP84-MSG101-FIELDS"))return aep101(payload,context,envelope,state);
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
        if(protocol.equals("AEP84-MSG101-FIELDS"))return Map.of(
            "inputKind","STANDARD_DEFINED_FIELDS_SYNTHETIC_VALUES_NOT_CAPTURE",
            "representation","Project JSON projection of selected Message #101 fields, not the binary DLI wrapper or a complete wire message",
            "source","AEP-84 Volume I Edition A Version 1, April 2017; PDF pages 67 and 114-115; printed 4-15 and 4-62 to 4-63",
            "transformations",List.of("0101.04/.05 radians -> local east/north metres","0101.01 UTC seconds -> epoch milliseconds","0101.08/.09/.10 north/east/down components -> scalar magnitude","Altitude Type 2 (AGL) requires explicitly configured ground height and origin height","Battery and publish rate come from labelled simulation context; mission state/route UNKNOWN"),
            "roundTrip","Not lossless; original fields retained in source file. Attitude, acceleration and velocity direction are not represented in the unified status.");
        return Map.of("inputKind","DOCUMENTATION_BASED_SYNTHETIC_VALUES_NOT_DEVICE_CAPTURE",
            "envelope","Project-defined collection envelope; ROS odometry/battery are separate standard message snapshots",
            "transformations",protocol.equals("DJI-CLOUD-OSD")?List.of("Topic device_sn -> agent_id","WGS84 degrees -> local east/north metres (small-area approximation)","Ellipsoid height minus declared origin height -> local up","horizontal_speed remains horizontal speed; vertical_speed not merged","mode_code retained as DJI_MODE code; not interpreted as task state")
                :List.of("ROS sec/nanosec -> epoch milliseconds (sub-ms precision truncated)","Nested pose -> local metres with explicit frame binding","3D linear velocity -> scalar magnitude; direction is not retained","Battery percentage 0..1 -> 0..100","Identity/rate/frame binding from context; route and mission state unknown"),
            "roundTrip","Not lossless: original payload retained for traceability; covariance, orientation, vendor extensions and velocity direction are not represented in RuntimeAgentStatus");
    }
    private static Map<String,Object> aep101(Map<String,Object> payload,Map<String,Object> context,Map<String,Object> envelope,Map<String,Object> state) {
        if(integer(payload,"messageType")!=101)throw new IllegalArgumentException("Expected AEP84 Message #101, not Vehicle ID #20");
        Map<String,Object> f=map(payload.get("fields"));
        double stamp=num(f,"0101.01"),lat=num(f,"0101.04"),lon=num(f,"0101.05"),alt=num(f,"0101.06");
        if(stamp<0||stamp>Long.MAX_VALUE/1000.0||Math.abs(lat)>Math.PI/2||Math.abs(lon)>Math.PI||alt < -1000 || alt >100000)throw new IllegalArgumentException("AEP84 field range invalid");
        long vehicle=integer(f,"0101.02"),cucs=integer(f,"0101.03");
        if(vehicle<Integer.MIN_VALUE||vehicle>Integer.MAX_VALUE||cucs<Integer.MIN_VALUE||cucs>Integer.MAX_VALUE)throw new IllegalArgumentException("AEP84 ID outside Integer 4");
        if(integer(f,"0101.07")!=2)throw new IllegalArgumentException("Only explicitly bound AGL altitude supported in this subset");
        double originLat=num(context,"originLatitude"),originLon=num(context,"originLongitude"),originHeight=num(context,"originEllipsoidHeightM");
        if(Math.abs(originLat)>90||Math.abs(originLon)>180)throw new IllegalArgumentException("Invalid projection origin");
        if(!("ENU:"+originLat+","+originLon+","+originHeight).equals(envelope.get("coordinateFrame")))throw new IllegalArgumentException("AEP84 frame mismatch");
        state.put("agentId","UAV-AEP84-"+vehicle);state.put("role","UAV");state.put("timestamp",Math.round(stamp*1000));
        state.put("x",(lon-Math.toRadians(originLon))*6378137*Math.cos(Math.toRadians(originLat)));
        state.put("y",(lat-Math.toRadians(originLat))*6378137);
        state.put("z",alt+num(context,"groundEllipsoidHeightM")-originHeight);
        double u=num(f,"0101.08"),v=num(f,"0101.09"),w=num(f,"0101.10");
        if(Math.abs(u)>10000||Math.abs(v)>10000||Math.abs(w)>10000)throw new IllegalArgumentException("AEP84 speed component outside range");
        state.put("speed",Math.hypot(Math.hypot(u,v),w));state.put("battery",num(context,"simulatedBatteryPct"));
        state.put("missionStatus","UNKNOWN");state.put("messageType","101");
        return state;
    }
    @SuppressWarnings("unchecked") private static Map<String,Object> map(Object value){if(!(value instanceof Map<?,?>))throw new IllegalArgumentException("Missing message object");return (Map<String,Object>)value;}
    private static double num(Map<String,Object> object,String key){Object value=object.get(key);if(!(value instanceof Number)||!Double.isFinite(((Number)value).doubleValue()))throw new IllegalArgumentException("Missing/invalid numeric field: "+key);return ((Number)value).doubleValue();}
    private static long integer(Map<String,Object> object,String key){double value=num(object,key);if(value!=(long)value)throw new IllegalArgumentException("Expected integer: "+key);return (long)value;}
    private static String string(Map<String,Object> object,String key){Object value=object.get(key);if(!(value instanceof String)||((String)value).isBlank())throw new IllegalArgumentException("Missing string: "+key);return (String)value;}
}
