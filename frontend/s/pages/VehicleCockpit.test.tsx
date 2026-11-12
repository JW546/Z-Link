import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { act, cleanup, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { VehicleCockpit } from "./VehicleCockpit";
import { useAppStore } from "../store/useAppStore";
import type { PlanResult } from "../types";
const mapMock = vi.hoisted(() => ({ overlays: [] as unknown[] }));
vi.mock("../components/MissionMap", () => ({
 applyTripOrigin: (overlay: Record<string, unknown>, origin: { lat: number; lng: number }) => ({ ...overlay, origin }),
 MissionMap: ({ overlay }: { overlay: unknown }) => { mapMock.overlays.push(overlay); return <div>当前路线地图</div>; }
}));
const initial = useAppStore.getState();
beforeEach(() => useAppStore.setState({ planResult: null, inputText: "", parseResult: null }));
afterEach(() => { cleanup(); useAppStore.setState(initial); });
beforeEach(() => { mapMock.overlays = []; });
const renderCockpit = () => render(<MemoryRouter><VehicleCockpit onVoice={vi.fn()} voiceMessage="" voiceState="idle"/></MemoryRouter>);
it("未规划时显示目的地输入，不显示虚构的行程、速度或完成状态", () => {
 renderCockpit();
 expect(screen.getByRole("textbox", { name: "描述目的地、时效和安全偏好" })).toBeTruthy();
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
 await user.type(screen.getByRole("textbox", { name: "描述目的地、时效和安全偏好" }), "安全去医院");
 await user.click(screen.getByRole("button", { name: "规划路线" }));
 expect(analyze).toHaveBeenCalledOnce();
 useAppStore.setState({ planResult: { missionId: "TRIP", originalInput: "安全去医院", responseSource: "remote", dashboardTrace: { finalRoute: "route-safe", conflictResolution: { whetherReplanningTriggered: true } }, mapOverlay: { destination: { label: "医院" }, durationMin: 12, distanceKm: 4.2 }, subscribeTopics: [], publishTopics: [] } as unknown as PlanResult });
 await user.click(await screen.findByRole("button", { name: "开始行程预览" }));
 expect(execute).toHaveBeenCalledOnce();
 expect(screen.getByText("路线已重新规划")).toBeTruthy();
 await user.click(screen.getByText("调整任务"));
 await user.type(screen.getByRole("textbox", { name: "描述目的地、时效和安全偏好" }), "，避开学校");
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
 await user.click(screen.getByRole("button", { name: "查看消息明细、冲突与决策依据" }));
 await user.click(screen.getByText("任务契约、消息与执行记录"));
 expect(screen.getByText(/task hospital/)).toBeTruthy();
 expect(screen.getByText(/route\/advice/)).toBeTruthy();
 await user.click(screen.getByText("冲突处理与重规划依据"));
 expect(screen.getByText(/风险过高/)).toBeTruthy();
});

it("定位成功后，普通页面刷新复用同一地图数据，不触发地图重新初始化", async () => {
 const user = userEvent.setup();
 const origin = { lat: 29.8123, lng: 106.4012, accuracy: 18 };
 useAppStore.setState({ inputText: "去西南大学", planResult: {
  missionId: "GPS-MAP", originalInput: "去西南大学", responseSource: "remote",
  mapOverlay: { origin: { id: "origin", lat: 29.5, lng: 106.5 }, destination: { id: "destination", label: "西南大学", lat: 29.8, lng: 106.4 } }
 } as unknown as PlanResult });
 const onTaskSubmit = vi.fn().mockResolvedValue(origin);
 render(<MemoryRouter><VehicleCockpit onVoice={vi.fn()} voiceMessage="" voiceState="idle" onTaskSubmit={onTaskSubmit} /></MemoryRouter>);
 await user.click(screen.getByText("调整任务"));
 await user.click(screen.getByRole("button", { name: "定位并生成 DSL，启动场景" }));
 expect(onTaskSubmit).toHaveBeenCalledOnce();
 const overlayAfterLocation = mapMock.overlays[mapMock.overlays.length - 1];
 const renderCountAfterLocation = mapMock.overlays.length;
 act(() => useAppStore.setState({ executing: true }));
 expect(mapMock.overlays.length).toBeGreaterThan(renderCountAfterLocation);
 expect(mapMock.overlays[mapMock.overlays.length - 1]).toBe(overlayAfterLocation);
});

it("右侧任务提交后，将同一任务的终点与实时起点交给地图，并展示契约紧急程度", async () => {
 const user=userEvent.setup();
 const origin={lat:29.81,lng:106.41,accuracy:20};
 useAppStore.setState({inputText:"尽快去西南大学附属医院"});
 const onTaskSubmit=vi.fn(async()=>{
  useAppStore.setState({planResult:{missionId:"TASK-INPUT",originalInput:"尽快去西南大学附属医院",responseSource:"remote",structuredDsl:{target:"西南大学附属医院",priority:"HIGH"},mapOverlay:{origin:{label:"当前位置",lat:29.81,lng:106.41},destination:{label:"过时的展示名称"}},subscribeTopics:[],publishTopics:[]} as unknown as PlanResult});
  return origin;
 });
 render(<MemoryRouter><VehicleCockpit onVoice={vi.fn()} voiceMessage="" voiceState="idle" onTaskSubmit={onTaskSubmit}/></MemoryRouter>);
 await user.click(screen.getByRole('button',{name:'定位并生成 DSL，启动场景'}));
 expect(onTaskSubmit).toHaveBeenCalledOnce();
 expect(screen.getByText('已识别目的地：西南大学附属医院 · 紧急程度：紧急')).toBeTruthy();
 const latest=mapMock.overlays[mapMock.overlays.length-1] as any;
 expect(latest.destination.label).toBe('西南大学附属医院');expect(latest.origin.lat).toBe(origin.lat);
});

it("默认任务使用吾悦广场并保留协同要求",()=>{
 useAppStore.setState({inputText:initial.inputText});
 renderCockpit();
 expect((screen.getByRole('textbox',{name:'描述目的地、时效和安全偏好'}) as HTMLTextAreaElement).value).toBe('我要尽快去吾悦广场，路上如果拥堵就让无人机看一下前方，帮我选最快路线。');
});
it('定位与规划完成前禁止重复提交，并在失败后保留任务和具体原因',async()=>{
 const user=userEvent.setup(); let reject!:(error:Error)=>void;
 const onTaskSubmit=vi.fn(()=>new Promise<void>((_,fail)=>{reject=fail}));
 useAppStore.setState({inputText:'我要去吾悦广场'});
 render(<MemoryRouter><VehicleCockpit onVoice={vi.fn()} voiceMessage='' voiceState='idle' onTaskSubmit={onTaskSubmit}/></MemoryRouter>);
 const button=screen.getByRole('button',{name:'定位并生成 DSL，启动场景'});
 await user.click(button);
 expect((screen.getByRole('button',{name:'正在定位与规划…'}) as HTMLButtonElement).disabled).toBe(true);
 await user.click(button);expect(onTaskSubmit).toHaveBeenCalledOnce();
 await act(async()=>reject(new Error('浏览器定位超时')));
 expect(screen.getByRole('alert').textContent).toContain('浏览器定位超时');
 expect((screen.getByRole('textbox',{name:'描述目的地、时效和安全偏好'}) as HTMLTextAreaElement).value).toBe('我要去吾悦广场');
 expect((screen.getByRole('button',{name:'定位并生成 DSL，启动场景'}) as HTMLButtonElement).disabled).toBe(false);
});
it('同一任务重新定位失败时隐藏旧地图并清除旧路线指标',async()=>{
 const user=userEvent.setup();useAppStore.setState({inputText:'去吾悦广场',planResult:{missionId:'OLD',originalInput:'去吾悦广场',responseSource:'remote',mapOverlay:{origin:{lat:29.8,lng:106.4},destination:{label:'吾悦广场'}},subscribeTopics:[],publishTopics:[]} as unknown as PlanResult});
 render(<MemoryRouter><VehicleCockpit onVoice={vi.fn()} voiceMessage='' voiceState='idle' onTaskSubmit={async()=>{throw new Error('浏览器拒绝定位')}}/></MemoryRouter>);
 await user.click(screen.getByRole('button',{name:'定位并生成 DSL，启动场景'}));
 expect(await screen.findByRole('alert')).toBeTruthy();
 expect(mapMock.overlays[mapMock.overlays.length-1]).toBeNull();
});
