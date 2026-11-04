import { afterEach, describe, expect, it } from "vitest";
import { cleanup, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { MissionWalkthrough } from "./MissionWalkthrough";
import { useAppStore } from "../store/useAppStore";
import type { PlanResult } from "../types";

afterEach(() => { cleanup(); useAppStore.setState({ planResult: null, parseResult: null }); });
describe("课程讲解中的协同证据", () => {
 it("未生成任务时不展示成功决策或虚构路线", () => {
  render(<MemoryRouter><MissionWalkthrough /></MemoryRouter>);
  expect(screen.getAllByRole("tab")).toHaveLength(6);
  expect(screen.getByText("尚未生成任务")).toBeTruthy();
  expect(screen.queryByText("无冲突")).toBeNull();
 });
 it("沿契约、消息、建议、冲突、解释讲解，同一任务状态保持", async () => {
  const user = userEvent.setup();
  const plan = {
   missionId: "TEST-01", responseSource: "mock-fallback", dslPreview: "task hospital {}",
   subscribeTopics: [], publishTopics: [],
   dashboardTrace: {
    dslTaskContract: { target: "医院" },
    ddsTimeline: [{ sourceId: "UAV-1", topic: "route/advice", payload: { route: "detour" } }],
    allAgentSuggestions: [{ nodeId: "UAV-1", route: "detour", advice: "前方拥堵" }],
    conflictResolution: { hasConflict: true, conflictType: "ROUTE_DIVERGENCE", whetherReplanningTriggered: true, decisionReason: "风险证据优先", acceptedSuggestion: { route: "detour" }, rejectedSuggestions: [{ route: "main", rejectionReason: "占用冲突" }] },
    finalRoute: "detour", routeSelectionReason: "绕行以避开占用冲突"
   }
  } as unknown as PlanResult;
  useAppStore.setState({ planResult: plan });
  render(<MemoryRouter><MissionWalkthrough /></MemoryRouter>);
  expect(screen.getByText(/模拟回退/)).toBeTruthy();
  await user.click(screen.getByRole("tab", { name: /DSL/ }));
  expect(screen.getByText("task hospital {}")).toBeTruthy();
  await user.click(screen.getByRole("tab", { name: /IDL/ }));
  expect(screen.getByText("route/advice")).toBeTruthy();
  await user.click(screen.getByRole("tab", { name: /设备建议/ }));
  expect(screen.getByText("前方拥堵")).toBeTruthy();
  await user.click(screen.getByRole("tab", { name: /冲突/ }));
  expect(screen.getByText("占用冲突")).toBeTruthy();
  expect(screen.getByText("已触发重规划")).toBeTruthy();
  await user.click(screen.getByRole("tab", { name: /路线解释/ }));
  expect(screen.getByText("绕行以避开占用冲突")).toBeTruthy();
  expect(useAppStore.getState().planResult?.missionId).toBe("TEST-01");
 });
});
