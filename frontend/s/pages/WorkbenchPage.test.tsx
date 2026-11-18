import { afterEach, expect, it, vi } from "vitest";
import { cleanup, render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { WorkbenchPage, VirtualTrafficSimulationPanel } from "./WorkbenchPage";
import { backend } from "../api/adapter";
vi.mock("../api/adapter", () => {
  const methods: Record<string, ReturnType<typeof vi.fn>> = {};
  return { backend: new Proxy({}, { get: (_, key: string) => methods[key] ??= vi.fn().mockResolvedValue({}) }) };
});
afterEach(cleanup);
it("does not draw an independently calculated OSM route over an unbound simulation", () => {
  const { container } = render(<VirtualTrafficSimulationPanel scenarios={[]} state={{running:true, world:{originCoordinates:{lng:106.4,lat:29.8},destinationLabel:"目标"}}} tickResult={{}} ddsEvents={[]} mapData={{bounds:[106.39,29.79,106.43,29.82],places:[{name:"目标",coordinates:[106.42,29.8]}],roads:[{coordinates:[[106.4,29.8],[106.41,29.8],[106.42,29.8]]}]}} selectedScenario="" setSelectedScenario={()=>{}} onStart={()=>{}} onTick={()=>{}} tickBusy={false} onStop={()=>{}}/>);
  expect(container.querySelector(".topologySvg")).toBeNull();
  expect(screen.getByRole("status")).toBeTruthy();
  expect(container.querySelector(".finalRouteLine")).toBeNull();
});
it("keeps the scene and disables overlapping tick requests until the snapshot is committed", async () => {
  let finish!: (value: Record<string,unknown>) => void;
  vi.mocked(backend.simulationState).mockResolvedValue({running:true,currentTick:0,world:{}});
  vi.mocked(backend.tickSimulation).mockImplementationOnce(()=>new Promise(resolve=>{finish=resolve;}));
  const user=userEvent.setup();
  render(<MemoryRouter><WorkbenchPage view="simulation"/></MemoryRouter>);
  await user.selectOptions(await screen.findByRole("combobox",{name:"每次推进"}),"1");
  const button=await screen.findByRole("button",{name:"手动推进 1 个 tick"});
  await user.click(button);
  expect((button as HTMLButtonElement).disabled).toBe(true);
  await user.click(button);
  expect(backend.tickSimulation).toHaveBeenCalledTimes(1);
  finish({tick:1,world:{},ddsMessages:[]});
  expect(await screen.findByText("TICK 1")).toBeTruthy();
});

it("counts DDS publications and deliveries for the displayed numeric tick",()=>{
 render(<VirtualTrafficSimulationPanel scenarios={[]} state={{running:true,currentTick:3,world:{}}} tickResult={{}} ddsEvents={[{tick:3,operation:'PUBLISH',topic:'traffic'},{tick:3,operation:'SUBSCRIBE',topic:'traffic'},{tick:2,operation:'PUBLISH',topic:'old'}]} mapData={{}} selectedScenario="" setSelectedScenario={()=>{}} onStart={()=>{}} onTick={()=>{}} tickBusy={false} onStop={()=>{}}/>);
 expect(screen.getByText('Tick 3 · 1 个 Topic · 发布 1 · 投递 1')).toBeTruthy();
 expect(screen.queryByText('本 tick 设备通信')).toBeNull();
 expect(screen.queryByText('DDS 逐 Tick 发布 / 订阅记录')).toBeNull();
 expect(document.querySelector('.sceneExpertDetails')?.hasAttribute('open')).toBe(false);
});

it("passes the entered task to the scene instead of substituting the campus sample",async()=>{
 vi.mocked(backend.startSimulation).mockResolvedValue({ok:true,running:true,currentTick:0,world:{}});
 const user=userEvent.setup();render(<MemoryRouter><WorkbenchPage view="simulation"/></MemoryRouter>);
 const input=screen.getByRole('textbox',{name:'场景任务'});
 await user.clear(input);await user.type(input,'从吾悦广场到天生丽街，优先安全');
 await user.click(screen.getByRole('button',{name:'识别任务并载入场景'}));
 expect(backend.startSimulation).toHaveBeenLastCalledWith('beibei-district','从吾悦广场到天生丽街，优先安全','',undefined,undefined,undefined);
});
it("runs consecutive ticks serially and stops scheduling when paused",async()=>{
 let inflight=0,maxInflight=0,tick=0;
 vi.mocked(backend.tickSimulation).mockReset().mockImplementation(async()=>{inflight++;maxInflight=Math.max(maxInflight,inflight);await new Promise(resolve=>setTimeout(resolve,30));inflight--;return {tick:++tick,worldState:{vehicle:{missionStatus:'EXECUTING_COLLABORATIVE_ROUTE'}},ddsEvents:[]};});
 vi.mocked(backend.simulationState).mockResolvedValue({running:true,currentTick:0,world:{}});
 const user=userEvent.setup();render(<MemoryRouter><WorkbenchPage view="simulation"/></MemoryRouter>);
 const run=screen.getByRole('button',{name:'连续运行'});
 await waitFor(()=>expect((run as HTMLButtonElement).disabled).toBe(false));await user.click(run);
 await waitFor(()=>expect(backend.tickSimulation).toHaveBeenCalledTimes(2),{timeout:2000});
 await user.click(screen.getByRole('button',{name:'暂停连续运行'}));const calls=vi.mocked(backend.tickSimulation).mock.calls.length;
 await new Promise(resolve=>setTimeout(resolve,750));
 expect(backend.tickSimulation).toHaveBeenCalledTimes(calls);expect(maxInflight).toBe(1);
});

it("advances ten ticks per click by default, preserves intermediate topics and stops on arrival",async()=>{
 let tick=0,inflight=0,maxInflight=0;
 vi.mocked(backend.simulationState).mockResolvedValue({running:true,currentTick:0,world:{}});
 vi.mocked(backend.tickSimulation).mockReset().mockImplementation(async()=>{inflight++;maxInflight=Math.max(maxInflight,inflight);await new Promise(resolve=>setTimeout(resolve,5));inflight--;const n=++tick;return {tick:n,worldState:{vehicle:{missionStatus:n===13?'ARRIVED':'EXECUTING_COLLABORATIVE_ROUTE'}},ddsEvents:[{tick:n,operation:'PUBLISH',topic:`topic/${n}`,sourceId:'CAR',payload:{tick:n}}]};});
 const user=userEvent.setup();render(<MemoryRouter><WorkbenchPage view="simulation"/></MemoryRouter>);
 const advance=await screen.findByRole('button',{name:'推进一阶段（10 tick）'});
 await waitFor(()=>expect((advance as HTMLButtonElement).disabled).toBe(false));
 await user.click(advance);await user.click(advance);
 await screen.findByText('TICK 10');expect(backend.tickSimulation).toHaveBeenCalledTimes(10);expect(maxInflight).toBe(1);
 await user.selectOptions(screen.getByRole('combobox',{name:'查看 Tick'}),'1');expect(screen.getAllByText('topic/1').length).toBeGreaterThan(0);
 await user.selectOptions(screen.getByRole('combobox',{name:'查看 Tick'}),'current');
 await user.click(screen.getByRole('button',{name:'推进一阶段（10 tick）'}));
 await screen.findByText('TICK 13');expect(backend.tickSimulation).toHaveBeenCalledTimes(13);
 await waitFor(()=>expect((screen.getByRole('button',{name:'已到达终点'}) as HTMLButtonElement).disabled).toBe(true));
});
it("retains the last successful tick and unlocks the stage button after a partial batch fails",async()=>{
 let tick=0;let fail=true;
 vi.mocked(backend.simulationState).mockResolvedValue({running:true,currentTick:0,world:{}});
 vi.mocked(backend.tickSimulation).mockReset().mockImplementation(async()=>{if(tick===2&&fail){fail=false;throw new Error('连接中断');}const n=++tick;return {tick:n,worldState:{vehicle:{missionStatus:'EXECUTING_COLLABORATIVE_ROUTE'}},ddsEvents:[{tick:n,operation:'PUBLISH',topic:`stage/${n}`,sourceId:'CAR'}]};});
 const user=userEvent.setup();render(<MemoryRouter><WorkbenchPage view="simulation"/></MemoryRouter>);
 const advance=await screen.findByRole('button',{name:'推进一阶段（10 tick）'});await waitFor(()=>expect((advance as HTMLButtonElement).disabled).toBe(false));await user.click(advance);
 expect(await screen.findByText('TICK 2')).toBeTruthy();expect(await screen.findByRole('alert')).toHaveProperty('textContent','场景运行失败：连接中断');
 await waitFor(()=>expect((advance as HTMLButtonElement).disabled).toBe(false));
 expect(screen.getByRole('region',{name:'每 tick Topic 发布订阅过程'})).toBeTruthy();
 await user.click(advance);expect(await screen.findByText('TICK 12')).toBeTruthy();
});
it('场景范围不匹配时仍交付本次导航起点，不阻断地图查询',async()=>{
 const {useAppStore}=await import('../store/useAppStore');const previous=useAppStore.getState();
 const descriptor=Object.getOwnPropertyDescriptor(navigator,'geolocation');
 const secureDescriptor=Object.getOwnPropertyDescriptor(window,'isSecureContext');Object.defineProperty(window,'isSecureContext',{configurable:true,value:true});
 try{
  Object.defineProperty(navigator,'geolocation',{configurable:true,value:{getCurrentPosition:(success:any)=>success({coords:{latitude:29.817,longitude:106.418,accuracy:12}})}});
  useAppStore.setState({inputText:'我要去吾悦广场',planResult:null,analyzeAndPlan:async(origin)=>{useAppStore.setState({planResult:{missionId:'NAV-SCENE-FAIL',originalInput:'我要去吾悦广场',responseSource:'remote',structuredDsl:{target:'吾悦广场'},mapOverlay:{origin:{...origin,label:'待绑定定位'},destination:{label:'吾悦广场',lat:29.82,lng:106.43}},subscribeTopics:[],publishTopics:[]} as any})}});
  vi.mocked(backend.startSimulation).mockRejectedValueOnce(new Error('起点超出校园场景范围'));
  const user=userEvent.setup();render(<MemoryRouter><WorkbenchPage view='task'/></MemoryRouter>);
  await user.click(screen.getByRole('button',{name:'定位并生成 DSL，启动场景'}));
  expect(await screen.findByText(/导航任务已生成；虚拟场景未载入/)).toBeTruthy();
  expect(screen.getByLabelText('本次任务起终点').textContent).toContain('浏览器当前位置');
  expect(screen.queryByText(/请检查浏览器的位置权限/)).toBeNull();
 }finally{if(secureDescriptor)Object.defineProperty(window,'isSecureContext',secureDescriptor);else delete (window as any).isSecureContext;useAppStore.setState(previous);if(descriptor)Object.defineProperty(navigator,'geolocation',descriptor);else delete (navigator as any).geolocation;}
});
