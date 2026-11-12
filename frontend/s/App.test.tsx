import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { cleanup, render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import App from "./App";
import { useAppStore } from "./store/useAppStore";
import { backend } from "./api/adapter";
import type { PlanResult } from "./types";

vi.mock("./api/adapter", () => {
 const methods: Record<string, ReturnType<typeof vi.fn>> = {};
 return { backend: new Proxy({}, { get: (_, key: string) => methods[key] ??= vi.fn().mockResolvedValue({}) }) };
});
const initial = useAppStore.getState();
beforeEach(() => useAppStore.setState({ currentUser: { id: "demo", displayName: "演示用户" } as typeof initial.currentUser, bootstrap: vi.fn(), health: { ok: true, service: "test", timestamp: 0, mode: "remote" }, planResult: null }));
afterEach(() => { cleanup(); useAppStore.setState(initial); });
it("车载主导航保留行程输入，工程工具收在设置入口", async () => {
 const user = userEvent.setup();
 render(<MemoryRouter initialEntries={["/overview"]} future={{ v7_startTransition: true, v7_relativeSplatPath: true }}><App/></MemoryRouter>);
 expect(screen.getByRole("heading", { name: "设置目的地，开启下一程" })).toBeTruthy();
 const nav = screen.getByRole("navigation", { name: "主要导航" });
 expect(within(nav).getAllByRole("link")).toHaveLength(4);
 const input = screen.getByRole("textbox", { name: "描述目的地、时效和安全偏好" });
 await user.clear(input); await user.type(input, "安全送往医院");
 await user.click(within(nav).getByRole("link", { name: "协同感知" }));
 expect(screen.getByText("还没有关联行程")).toBeTruthy();
 expect(screen.queryByRole("link", { name: "工程验证与策略评估" })).toBeNull();
 await user.click(screen.getByRole("button", { name: "设置与工具" }));
 await user.click(screen.getByRole("link", { name: "工程验证与策略评估" }));
 expect(screen.getByText("尚无当前任务评估")).toBeTruthy();
 expect(screen.queryByText("risk-aware / multi-objective")).toBeNull();
 await user.click(within(nav).getByRole("link", { name: "行程导航" }));
 expect((screen.getByRole("textbox", { name: "描述目的地、时效和安全偏好" }) as HTMLTextAreaElement).value).toBe("安全送往医院");
});
it("顶部虚拟场景入口打开独立的北碚交通仿真页", async () => {
 const user = userEvent.setup();
 render(<MemoryRouter initialEntries={["/workbench"]} future={{ v7_startTransition: true, v7_relativeSplatPath: true }}><App/></MemoryRouter>);
 await user.click(screen.getByRole("link", { name: "虚拟场景" }));
 expect(screen.getByRole("heading", { name: "北碚区虚拟协同场景" })).toBeTruthy();
 expect(screen.getByRole("heading", { name: "场景尚未运行" })).toBeTruthy();
});
it("实验入口保留故障注入和重算，并在返回工作台时保留同一方案", async () => {
 const user = userEvent.setup();
 const analyze = vi.fn().mockResolvedValue(undefined);
 useAppStore.setState({ analyzeAndPlan: analyze, planResult: { missionId: "KEPT-PLAN", dashboardTrace: {}, subscribeTopics: [], publishTopics: [] } as unknown as PlanResult });
 render(<MemoryRouter initialEntries={["/policy"]} future={{ v7_startTransition: true, v7_relativeSplatPath: true }}><App/></MemoryRouter>);
 expect(screen.getByText("本次响应未提供规划器对比数据。")).toBeTruthy();
 await user.click(screen.getByText("故障注入、任务控制与报告"));
 await user.click(screen.getByRole("button", { name: "注入并重算" }));
 expect(backend.injectFault).toHaveBeenCalledWith({ faultType: "DEVICE_OFFLINE", target: "UAV-CQ-007" });
 expect(analyze).toHaveBeenCalledOnce();
 await user.click(within(screen.getByRole("navigation", { name: "主要导航" })).getByRole("link", { name: "行程导航" }));
 await user.click(screen.getByRole("button", { name: "查看消息明细、冲突与决策依据" }));
 expect(screen.getAllByText(/KEPT-PLAN/).length).toBeGreaterThan(0);
});

it("从行程记录再次规划只恢复需求，不直接执行历史任务", async () => {
 const user = userEvent.setup();
 const execute = vi.fn();
 useAppStore.setState({ executePlan: execute, missions: [{ id: "HISTORY-1", sourceText: "去机场，优先安全", status: "success", intent: "去机场", createdAt: "10:30" }] });
 render(<MemoryRouter initialEntries={["/missions"]} future={{ v7_startTransition: true, v7_relativeSplatPath: true }}><App/></MemoryRouter>);
 await user.click(screen.getByRole("button", { name: "再次规划" }));
 expect((screen.getByRole("textbox", { name: "描述目的地、时效和安全偏好" }) as HTMLTextAreaElement).value).toBe("去机场，优先安全");
 expect(execute).not.toHaveBeenCalled();
});
