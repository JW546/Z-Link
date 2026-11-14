package integration;

import agent.MissionDslModel;
import java.time.Instant;
import java.util.Map;

public class StructuredMissionContractTest {
    public static void main(String[] args) {
        Instant issued = Instant.parse("2026-11-12T08:00:00Z");
        MissionDslModel model = MissionDslModel.fromText(
            "无人机 UAV-CQ-007 侦察 A 区，无人车 CAR-CQ-001 在5分钟内将患者送到医院，邻车 PEER-CAR-031 协同避让，优先安全。",
            "MSN-STRUCTURED", null, null, issued);
        Map<String,Object> contract = model.toMap();
        check("2026-11-12T08:05:00Z".equals(contract.get("deadlineIso8601")), "relative duration resolves against issuance time");
        check(model.deviceActions.size() == 3, "each device has an action");
        check("RECONNOITER".equals(model.deviceActions.get(0).get("action")), "UAV recon action");
        check("TRANSPORT".equals(model.deviceActions.get(1).get("action")), "vehicle transport action");
        check("YIELD".equals(model.deviceActions.get(2).get("action")), "peer yield action");
        check("A 区".equals(model.deviceActions.get(0).get("target")), "recon target belongs to its clause");
        MissionDslModel unknown = MissionDslModel.fromText("无人机 UAV-CQ-007 执行神秘操作", "UNKNOWN", null, null, issued);
        check(Boolean.TRUE.equals(unknown.deviceActions.get(0).get("requiresClarification")), "unknown action must not be silently executed");
        check(model.toDslPreview().contains("deadlineIso8601") && model.toDslPreview().contains("deviceActions"), "DSL preview retains actions and deadline");
        MissionDslModel absolute = MissionDslModel.fromText("无人车在2026-11-12T08:10:00Z前前往医院", "ABS", null, null, issued);
        check("2026-11-12T08:10:00Z".equals(absolute.deadlineIso8601), "absolute deadline preserved");
        try {
            MissionDslModel.fromText("在2026-11-12T07:00:00Z前前往医院", "PAST", null, null, issued);
            throw new AssertionError("expired deadline accepted");
        } catch (IllegalArgumentException expected) { }
        System.out.println("[PASS] Structured mission contract");
    }
    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
}
