import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { cleanup, render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import App from "./App";
import { useAppStore } from "./store/useAppStore";
import { backend } from "./api/adapter";


vi.mock("./api/adapter", () => {
 const methods: Record<string, ReturnType<typeof vi.fn>> = {};
 return { backend: new Proxy({}, { get: (_, key: string) => methods[key] ??= vi.fn().mockResolvedValue({}) }) };
});
const initial = useAppStore.getState();
beforeEach(() => useAppStore.setState({ currentUser: { id: "demo", displayName: "演示用户" } as typeof initial.currentUser, bootstrap: vi.fn(), health: { ok: true, service: "test", timestamp: 0, mode: "remote" }, planResult: null }));
afterEach(() => { cleanup(); useAppStore.setState(initial); });
it("默认进入仿真工作台，主导航不再显示独立行程导航", () => {
 render(<MemoryRouter initialEntries={["/"]} future={{ v7_startTransition: true, v7_relativeSplatPath: true }}><App/></MemoryRouter>);
 expect(screen.getByRole("heading", { name: /让每一次协同/ })).toBeTruthy();
 const nav = screen.getByRole("navigation", { name: "主要导航" });
 expect(within(nav).getAllByRole("link")).toHaveLength(3);
 expect(within(nav).getByRole("link", {name:"仿真工作台"}).getAttribute("aria-current")).toBe("page");
 expect(within(nav).queryByRole("link",{name:"行程导航"})).toBeNull();
 expect(screen.getByRole("region",{name:"运行证据台"})).toBeTruthy();
});
it("旧工作台链接迁移到仿真入口", () => {
 render(<MemoryRouter initialEntries={["/workbench"]} future={{ v7_startTransition: true, v7_relativeSplatPath: true }}><App/></MemoryRouter>);
 expect(screen.getByRole("textbox", { name: "场景任务" })).toBeTruthy();
 expect(screen.queryByRole("heading",{name:"设置目的地，开启下一程"})).toBeNull();
});
it("仿真入口仍可访问策略评估与工程工具", async () => {
 const user=userEvent.setup();
 render(<MemoryRouter initialEntries={["/simulation"]} future={{ v7_startTransition: true, v7_relativeSplatPath: true }}><App/></MemoryRouter>);
 await user.click(within(screen.getByRole("navigation",{name:"主要导航"})).getByRole("link",{name:"策略评估"}));
 expect(screen.getByText("尚无当前任务评估")).toBeTruthy();
 await user.click(screen.getByRole("button",{name:"设置与工具"}));
 expect(screen.getByRole("link",{name:"通信与设备详情"})).toBeTruthy();
});
