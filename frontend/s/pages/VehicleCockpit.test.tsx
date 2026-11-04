import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { cleanup, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { VehicleCockpit } from "./VehicleCockpit";
import { useAppStore } from "../store/useAppStore";
import type { PlanResult } from "../types";
vi.mock("../components/MissionMap", () => ({ MissionMap: () => <div>当前路线地图</div> }));
const initial = useAppStore.getState();
beforeEach(() => useAppStore.setState({ planResult: null, inputText: "", parseResult: null }));
afterEach(() => { cleanup(); useAppStore.setState(initial); });
const renderCockpit = () => render(<MemoryRouter><VehicleCockpit onVoice={vi.fn()} voiceMessage="" voiceState="idle"/></MemoryRouter>);
it("未规划时显示目的地输入，不显示虚构的行程、速度或完成状态", () => {
 renderCockpit();
 expect(screen.getByRole("textbox", { name: "想去哪里" })).toBeTruthy();
 expect(screen.getByText("设置目的地，开启下一程")).toBeTruthy();
 expect(screen.queryByText("当前路线地图")).toBeNull();
 expect(screen.getByRole("button", { name: "规划路线" }).hasAttribute("disabled")).toBe(true);
 expect(screen.queryByRole("tablist")).toBeNull();
});
it("使用现有规划和执行接口；修改意图后要求重新规划，避免执行旧方案", async () => {
 const user = userEvent.setup();
 const analyze = vi.fn().mockResolvedValue(undefined), execute = vi.fn().mockResolvedValue(undefined);
 useAppStore.setState({ analyzeAndPlan: analyze, executePlan: execute });
 renderCockpit();
 await user.type(screen.getByRole("textbox", { name: "想去哪里" }), "安全去医院");
 await user.click(screen.getByRole("button", { name: "规划路线" }));
 expect(analyze).toHaveBeenCalledOnce();
 useAppStore.setState({ planResult: { missionId: "TRIP", originalInput: "安全去医院", responseSource: "remote", dashboardTrace: { finalRoute: "route-safe", conflictResolution: { whetherReplanningTriggered: true } }, mapOverlay: { destination: { label: "医院" }, durationMin: 12, distanceKm: 4.2 }, subscribeTopics: [], publishTopics: [] } as unknown as PlanResult });
 await user.click(await screen.findByRole("button", { name: "开始行程预览" }));
 expect(execute).toHaveBeenCalledOnce();
 expect(screen.getByText("路线已重新规划")).toBeTruthy();
 await user.click(screen.getByText("调整目的地与偏好"));
 await user.type(screen.getByRole("textbox", { name: "想去哪里" }), "，避开学校");
 expect(screen.getByRole("button", { name: "开始行程预览" }).hasAttribute("disabled")).toBe(true);
 expect(screen.getByText("需求已更改，请重新规划路线。")).toBeTruthy();
});
it("乘客界面隐藏工程步骤，但仍能展开契约、消息、建议和重规划证据", async () => {
 const user = userEvent.setup();
 useAppStore.setState({ inputText: "去医院", planResult: {
  missionId: "EVIDENCE", originalInput: "去医院", responseSource: "mock-fallback", dslPreview: "task hospital {}",
  dashboardTrace: {
   finalRoute: "detour",
   allAgentSuggestions: [{ nodeId: "UAV-1", route: "detour", advice: "前方拥堵" }],
   ddsTimeline: [{ topic: "route/advice", sourceId: "UAV-1" }],
   conflictResolution: { whetherReplanningTriggered: true, decisionReason: "道路占用冲突", rejectedSuggestions: [{ route: "main", rejectionReason: "风险过高" }] }
  }
 } as unknown as PlanResult });
 renderCockpit();
 expect(screen.getByText("当前为离线示例方案。")).toBeTruthy();
 expect(screen.queryByText(/task hospital/)).toBeNull();
 await user.click(screen.getByRole("button", { name: "协同详情" }));
 await user.click(screen.getByText("任务契约、消息与执行记录"));
 expect(screen.getByText(/task hospital/)).toBeTruthy();
 expect(screen.getByText(/route\/advice/)).toBeTruthy();
 await user.click(screen.getByText("冲突处理与重规划依据"));
 expect(screen.getByText(/风险过高/)).toBeTruthy();
});
