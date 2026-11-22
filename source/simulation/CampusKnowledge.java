package simulation;

import com.google.gson.Gson;
import dds.DDSMessage;
import java.util.*;

/** Vehicle-owned road estimates. This object never retains a world or live network reference. */
public final class CampusKnowledge {
    private final VirtualRoadNetwork network;
    private final Map<String, DDSMessage> observations = new LinkedHashMap<>();
    private final Map<String, String> dispositions = new LinkedHashMap<>();
    private final Map<String, Map<String, Object>> provenance = new LinkedHashMap<>();
    private final Set<String> usedIds = new LinkedHashSet<>();
    private final int maxAgeTicks;

    public CampusKnowledge(VirtualRoadNetwork staticMap, int maxAgeTicks) {
        Gson gson = new Gson();
        network = gson.fromJson(gson.toJson(staticMap), VirtualRoadNetwork.class);
        this.maxAgeTicks = maxAgeTicks;
        resetEstimates();
    }
    private void resetEstimates() {
        for (var edge : network.edges) { edge.riskScore = .15; edge.congestionLevel = .20; edge.event = "UNKNOWN_DYNAMIC_STATE"; }
        // Signal phases must also arrive as observations; don't advance a private world simulation.
        network.trafficSignals.clear();
        provenance.clear(); usedIds.clear();
    }
    public String receive(DDSMessage message, int now) {
        String reason;
        int observed = tick(message);
        if (observed > now) reason = "REJECTED_FUTURE";
        else if (now - observed > maxAgeTicks) reason = "REJECTED_EXPIRED";
        else if (message.confidence < .70) reason = "REJECTED_LOW_CONFIDENCE";
        else if (!(message.payload.get("roadEvidence") instanceof List<?>)) reason = "NO_ROAD_OBSERVATION";
        else { observations.putIfAbsent(message.messageId, message); reason = "ACCEPTED"; }
        dispositions.put(message.messageId, reason);
        return reason;
    }
    @SuppressWarnings("unchecked")
    public void refresh(int now) {
        resetEstimates();
        observations.values().stream().filter(m -> now - tick(m) <= maxAgeTicks)
            .sorted(Comparator.comparingInt(CampusKnowledge::tick).thenComparingDouble(m -> m.confidence))
            .forEach(message -> {
                for (Object item : (List<?>) message.payload.get("roadEvidence")) {
                    if (!(item instanceof Map<?, ?>)) continue;
                    var row = (Map<String, Object>) item;
                    var edge = network.roadEdge(String.valueOf(row.get("edgeId")));
                    if (edge == null || !valid(row.get("riskScore")) || !valid(row.get("congestionLevel"))) continue;
                    edge.riskScore = ((Number) row.get("riskScore")).doubleValue();
                    edge.congestionLevel = ((Number) row.get("congestionLevel")).doubleValue();
                    edge.event = String.valueOf(row.getOrDefault("event", ""));
                    provenance.put(edge.edgeId, Map.of("messageId", message.messageId, "observedTick", tick(message),
                        "sourceId", message.sourceId, "riskScore", edge.riskScore, "congestionLevel", edge.congestionLevel));
                }
            });
        for (var row : provenance.values()) usedIds.add(String.valueOf(row.get("messageId")));
        observations.entrySet().removeIf(entry -> now - tick(entry.getValue()) > maxAgeTicks);
    }
    public void planFrom(String node, String route, String incomingEdge) { network.planFrom(node, route, incomingEdge); }
    public VirtualRoadNetwork network() { return network; }
    public Map<String, Object> snapshot() { return new Gson().fromJson(new Gson().toJson(provenance), Map.class); }
    public List<String> evidenceIds() { return new ArrayList<>(usedIds); }
    public List<DDSMessage> evidence() { return new ArrayList<>(observations.values()); }
    public String disposition(String id) { return dispositions.getOrDefault(id, "NOT_USED_FOR_ROAD_KNOWLEDGE"); }
    private static int tick(DDSMessage message) { return ((Number) message.payload.getOrDefault("tick", 0)).intValue(); }
    private static boolean valid(Object value) { return value instanceof Number && Double.isFinite(((Number)value).doubleValue()) && ((Number)value).doubleValue() >= 0 && ((Number)value).doubleValue() <= 1; }
}
