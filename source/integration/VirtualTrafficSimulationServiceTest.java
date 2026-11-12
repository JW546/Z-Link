package integration;

import simulation.SimulationTickResult;
import simulation.VirtualTrafficSimulationService;

import java.util.List;
import java.util.Map;

/**
 * End-to-end verification for the structured virtual traffic simulation.
 */
public class VirtualTrafficSimulationServiceTest {
    public static void main(String[] args) {
        VirtualTrafficSimulationService service = new VirtualTrafficSimulationService();
        testScenariosCanBeListed(service);
        testSimulationCanStartAndTick(service);
        testUserMissionIsPublishedToVirtualScenario(service);
        testStateIsFrontendReady(service);
        service.stop();
        System.out.println("[PASS] Virtual traffic simulation service test passed.");
    }

    @SuppressWarnings("unchecked")
    private static void testUserMissionIsPublishedToVirtualScenario(VirtualTrafficSimulationService service) {
        String intent="从天生丽街去吾悦广场，遇到拥堵请无人机和路侧单元协同";
        String upstream="mission CampusTrip { destination: 吾悦广场; }";
        Map<String,Object> started=service.start("beibei-district",intent,upstream,java.util.Map.of("target","吾悦广场"),null);
        Map<String,Object> world=(Map<String,Object>)started.get("world"),network=(Map<String,Object>)world.get("roadNetwork");
        require(intent.equals(world.get("naturalLanguageTask")),"user task is carried unchanged into the scene");
        require("lijie".equals(network.get("originNodeId"))&&"mall".equals(network.get("destinationNodeId")),"actual task endpoints replace the previous fixed experiment");
        require(service.ddsEvents().stream().anyMatch(event->{Map<?,?> p=(Map<?,?>)event.get("payload");Object contract=p.get("structuredDsl");return contract instanceof Map && upstream.equals(((Map<?,?>)contract).get("upstreamDslContract"));}),"scene contract preserves upstream DSL evidence");
        require(service.ddsEvents().stream().anyMatch(event->"runtime/intent/contract".equals(event.get("topic"))&&"urban.RuntimeIntentContract".equals(((Map<?,?>)event.get("payload")).get("idlType"))),"bound scene contract is published through the existing IDL/DDS chain");
        Map<String,Object> reversed=service.start("beibei-district","从吾悦广场到西南大学", "",null,null);
        Map<String,Object> reversedNetwork=(Map<String,Object>)((Map<String,Object>)reversed.get("world")).get("roadNetwork");
        require("mall".equals(reversedNetwork.get("originNodeId"))&&"origin".equals(reversedNetwork.get("destinationNodeId")),"reversed task regenerates candidates for reversed endpoints");
        List<Map<String,Object>> nodes=(List<Map<String,Object>>)reversedNetwork.get("nodes");
        require(nodes.stream().allMatch(n->n.get("lat") instanceof Number&&n.get("lng") instanceof Number),"independent scene nodes preserve geographic anchors");
        require(((Number)service.state().get("receivedDdsSamples")).intValue()>0,"devices receive the bound contract");
    }

    private static void testScenariosCanBeListed(VirtualTrafficSimulationService service) {
        List<Map<String, Object>> scenarios = service.listScenarios();
        require(!scenarios.isEmpty(), "simulation scenarios are available");
        require(scenarios.get(0).containsKey("simulationMode"), "scenario exposes simulation mode");
    }

    private static void testSimulationCanStartAndTick(VirtualTrafficSimulationService service) {
        Map<String, Object> started = service.start("hospital-emergency");
        require(Boolean.TRUE.equals(started.get("ok")), "simulation starts");
        require(Boolean.TRUE.equals(started.get("running")), "world is running after start");

        SimulationTickResult tick = service.tick();
        require(tick.tick == 1, "tick advances to one");
        require(tick.ddsMessages.size() >= 10, "vehicles, UAV, and independent RSUs publish DDS messages");
        require(tick.ddsMessages.stream().anyMatch(message -> "PUBLISH".equals(message.get("operation")) && Integer.valueOf(tick.tick).equals(message.get("tick")))
                && tick.ddsMessages.stream().anyMatch(message -> "SUBSCRIBE".equals(message.get("operation")) && "DELIVERED".equals(message.get("status")) && Integer.valueOf(tick.tick).equals(message.get("tick"))),
            "each tick exposes its topic publications and successful subscriber deliveries");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> signals = (List<Map<String, Object>>) ((Map<String, Object>) tick.worldState.get("roadNetwork")).get("trafficSignals");
        require(signals.size() >= 5, "Beibei scene runs multiple independently controlled intersections");
        require(signals.stream().map(signal -> signal.get("phase")).distinct().count() > 1, "signal controllers run staggered phases");
        require(tick.ddsMessages.stream().filter(message -> String.valueOf(message.get("topic")).contains("roadside/risk/event")).count() >= 5,
            "each intersection publishes phase and countdown to the roadside DDS topic");
        require(tick.agentAdvice.size() >= 4, "DDS messages generate device evidence");
        require(tick.deviceCoordinationAdvice.size() >= 4, "Agent computes route planning and device-to-device coordination advice");
        require(!tick.plannerResult.isEmpty(), "planner result is produced");
        require(tick.plannerResult.containsKey("riskAware"), "risk-aware planner output exists");
        require(!tick.conflictResolution.isEmpty(), "conflict resolver produces output");
        require(tick.conflictResolution.containsKey("finalRoute"), "conflict resolver selects final route");
        require(!String.valueOf(tick.finalDecision.get("route")).isBlank(), "final route is published");
        require(!String.valueOf(tick.deviceCoordinationAdvice.get(0).get("targetDevice")).isBlank(), "coordination advice targets a device");
    }

    @SuppressWarnings("unchecked")
    private static void testStateIsFrontendReady(VirtualTrafficSimulationService service) {
        Map<String, Object> state = service.state();
        require(state.containsKey("world"), "state includes world");
        require(state.containsKey("recentDdsMessages"), "state includes DDS timeline");
        require(state.containsKey("deviceCoordinationAdvice"), "state includes device coordination advice");
        Map<String, Object> world = (Map<String, Object>) state.get("world");
        require(((List<?>) world.get("devices")).size() >= 4, "world exposes virtual device states");
        Map<String, Object> roadNetwork = (Map<String, Object>) world.get("roadNetwork");
        require(((List<?>) roadNetwork.get("nodes")).size() >= 4, "road network exposes nodes");
        require(!((List<?>) roadNetwork.get("routes")).isEmpty(), "road network exposes routes");
        require(((List<?>) roadNetwork.get("nodes")).size() >= 12, "Beibei district scene exposes an extended named road topology");
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException("[FAIL] " + message);
        }
        System.out.println("[PASS] " + message);
    }
}
