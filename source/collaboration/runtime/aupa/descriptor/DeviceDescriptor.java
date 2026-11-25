package collaboration.runtime.aupa.descriptor;

import java.util.LinkedHashMap;
import java.util.Map;

public final class DeviceDescriptor {
    public String descriptorId;
    public String descriptorVersion;
    public String manufacturer;
    public String model;
    public String deviceType;
    public String protocolName;
    public String protocolVersion;
    public String encoding;

    public String coordinateSystem;
    public Double originLatitude;
    public Double originLongitude;
    public Double originAltitude;

    public Map<String, FieldDescriptor> fields = new LinkedHashMap<>();

    public DeviceDescriptor() {
    }
}