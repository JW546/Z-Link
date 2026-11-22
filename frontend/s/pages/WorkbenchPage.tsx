import { CampusComparisonPanel } from "../components/CampusComparisonPanel";
import { CampusDecisionTrace } from "../components/CampusDecisionTrace";
import { CausalityPanel } from "../components/CausalityPanel";
import { SimulationEvidence } from "../components/SimulationEvidence";
import { TickTopicFlow } from "../components/TickTopicFlow";
import type { SimulationStage } from "../lib/simulationStage";
import { SimulationTopology } from "../components/SimulationTopology";
import { useEffect, useRef, useState } from "react";
import type { ReactNode } from "react";
import { backend } from "../api/adapter";
import { VehicleCockpit } from "./VehicleCockpit";
import { PolicyPage } from "./PolicyPage";
import { localeMeta, t } from "../lib/i18n";
import { useAppStore } from "../store/useAppStore";

type SpeechCtor = new () => SpeechRecognition;
type SpeechErrorCode =
  | "aborted"
  | "audio-capture"
  | "network"
  | "no-speech"
  | "not-allowed"
  | "service-not-allowed"
  | string;
type DashboardMap = Record<string, unknown>;

declare global {
  interface Window {
    webkitSpeechRecognition?: SpeechCtor;
    SpeechRecognition?: SpeechCtor;
  }

  interface SpeechRecognition extends EventTarget {
    continuous: boolean;
    interimResults: boolean;
    lang: string;
    onresult: ((event: SpeechRecognitionEvent) => void) | null;
    onend: (() => void) | null;
    onerror: ((event: { error: SpeechErrorCode }) => void) | null;
    abort: () => void;
    start: () => void;
    stop: () => void;
  }

  interface SpeechRecognitionEvent {
    results: {
      [index: number]: {
        [index: number]: {
          transcript: string;
        };
      };
      length: number;
    };
  }
}

const asMap = (value: unknown): DashboardMap =>
  value && typeof value === "object" && !Array.isArray(value) ? (value as DashboardMap) : {};

const asList = (value: unknown): DashboardMap[] =>
  Array.isArray(value) ? value.filter((item) => item && typeof item === "object").map((item) => item as DashboardMap) : [];

const asText = (value: unknown, fallback = "-"): string => {
  if (value === null || value === undefined || value === "") return fallback;
  if (Array.isArray(value)) return value.map((item) => asText(item, "")).filter(Boolean).join(" / ");
  if (typeof value === "object") return JSON.stringify(value);
  return String(value);
};

const asNumber = (value: unknown, fallback = 0) =>
  typeof value === "number" && Number.isFinite(value) ? value : fallback;

const percent = (value: unknown) => `${Math.round(asNumber(value, 0) * 100)}%`;

const short = (value: unknown, max = 120) => {
  const text = asText(value);
  return text.length > max ? `${text.slice(0, max)}...` : text;
};

function StatusBadge({ tone = "neutral", children }: { tone?: "neutral" | "good" | "warn" | "danger"; children: ReactNode }) {
  return <span className={`cockpitBadge ${tone}`}>{children}</span>;
}

function JsonInspector({ value, title = "原始 JSON",className="jsonInspector" }: { value: unknown; title?: string;className?:string }) {
  const [open,setOpen]=useState(false);
  return (
    <details className={className} open={open} onToggle={event=>setOpen(event.currentTarget.open)}>
      <summary>{title}</summary>
      {open&&<pre>{JSON.stringify(value ?? {}, null, 2)}</pre>}
    </details>
  );
}

function ScenarioCard({ scenario, onRun }: { scenario: DashboardMap; onRun: (scenario: DashboardMap) => void }) {
  return (
    <article className="scenarioCard">
      <strong>{asText(scenario.name)}</strong>
      <p>{short(scenario.description, 86)}</p>
      <small>{asText(scenario.expectedDecisionPrinciple)}</small>
      <button className="ghostButton" onClick={() => onRun(scenario)}>载入</button>
    </article>
  );
}

export function VirtualTrafficSimulationPanel({
  scenarios,
  state,
  tickResult,
  ddsEvents,
  mapData,
  selectedScenario,
  setSelectedScenario,
  onStart,
  onTick,
  tickBusy,
  advanceCount = 1,
  onAdvanceCount,
  stages = [],
  onStop
}: {
  scenarios: DashboardMap[];
  state: DashboardMap;
  tickResult: DashboardMap;
  ddsEvents: DashboardMap[];
  mapData: DashboardMap;
  selectedScenario: string;
  setSelectedScenario: (value: string) => void;
  onStart: () => void;
  onTick: () => void;
  tickBusy: boolean;
  advanceCount?: number;
  onAdvanceCount?: (count: number) => void;
  stages?: SimulationStage[];
  onStop: () => void;
}) {
  const [communicationMode,setCommunicationMode]=useState("NORMAL");
  const [communicationError,setCommunicationError]=useState("");
  useEffect(()=>{setCommunicationMode(asText(state.communicationMode,"NORMAL"));},[state.communicationMode]);
  const changeCommunication=async(mode:string)=>{try{setCommunicationError("");const response=await backend.configureCampusCommunication({mode,delayTicks:3});if(response.ok===false)throw new Error(asText(response.reason??response.message));setCommunicationMode(asText(response.communicationMode,mode));}catch(error){setCommunicationError(error instanceof Error?error.message:String(error));}};
  const world = asMap(state.world);
  const effectiveTickResult = Object.keys(tickResult).length ? tickResult : asMap(state.lastTickResult);
  const roadNetwork = Object.keys(asMap(world.roadNetwork)).length ? asMap(world.roadNetwork) : mapData;
  const nodes = asList(roadNetwork.nodes);
  const edges = asList(roadNetwork.edges);
  const routes = asList(roadNetwork.routes);
  const devices = asList(world.devices);
  const resultAdvice = asList(effectiveTickResult.agentAdvice);
  const coordinationAdvice = asList(effectiveTickResult.deviceCoordinationAdvice ?? effectiveTickResult.coordinationAdvice ?? state.deviceCoordinationAdvice ?? state.coordinationAdvice);
  const plannerResult = asMap(effectiveTickResult.plannerResult);
  const conflict = asMap(effectiveTickResult.conflictResolution);
  const finalDecision = asMap(effectiveTickResult.finalDecision);
  const currentTick = asText(state.currentTick ?? effectiveTickResult.tick, "0");
  const running = Boolean(state.running);
  const arrived = asMap(world.vehicle).missionStatus === "ARRIVED";
  const nodeById = new Map(nodes.map((node) => [asText(node.nodeId), node]));
  const finalRouteId = asText(finalDecision.route ?? world.finalRouteId, "");
  const finalRouteKey = finalRouteId.toLowerCase();
  const [previewRoute,setPreviewRoute]=useState("");
  const simulatedClock = asText(roadNetwork.clockLabel ?? world.clockLabel, "仿真待启动");
  const trafficSignals = asList(roadNetwork.trafficSignals);
  const targetName = asText(world.destinationLabel, asText(roadNetwork.destinationLabel,""));
  const tickEvents = ddsEvents.filter(event => asNumber(event.tick, -1) === Number(currentTick));
  const tickPublishEvents = tickEvents.filter(event => asText(event.operation).toUpperCase() === "PUBLISH");
  const tickSubscribeEvents = tickEvents.filter(event => asText(event.operation).toUpperCase() === "SUBSCRIBE");
  const originPoint = asMap(world.originCoordinates);
  const hasOrigin = typeof originPoint.lat === "number" && Number.isFinite(originPoint.lat) && typeof originPoint.lng === "number" && Number.isFinite(originPoint.lng);

  return (
    <section id="simulation" className="simulationDeck cardPanel">
      <div className="panelHeader">
        <div>
          <span className="eyebrow">Virtual Traffic Simulation</span>
          <h3>西南大学周边虚拟交通协同场景</h3>
        </div>
        <StatusBadge tone={running ? "good" : "warn"}>{running ? `TICK ${currentTick}` : "STOPPED"}</StatusBadge>
        {running && <StatusBadge tone="good">{simulatedClock} · {trafficSignals.length} 处信号灯运行</StatusBadge>}
      </div>

      <div className="simulationControls">
        <select value={selectedScenario} onChange={(event) => setSelectedScenario(event.target.value)}>
          {scenarios.map((scenario) => (
            <option key={asText(scenario.scenarioId)} value={asText(scenario.scenarioId)}>
              {asText(scenario.name, asText(scenario.scenarioId))}
            </option>
          ))}
        </select>
        <button onClick={onStart} disabled={tickBusy}>启动仿真</button>
        {onAdvanceCount&&<label className="advanceCountLabel">每次推进<select aria-label="每次推进" value={advanceCount} disabled={tickBusy} onChange={event=>onAdvanceCount(Number(event.target.value))}><option value={10}>10 tick · 答辩演示</option><option value={5}>5 tick · 分段查看</option><option value={1}>1 tick · 逐步讲解</option></select></label>}
        <button className="ghostButton" onClick={onTick} disabled={!running || tickBusy || arrived}>{tickBusy ? "正在推进…" : arrived ? "已到达终点" : advanceCount===1 ? "手动推进 1 个 tick" : `推进一阶段（${advanceCount} tick）`}</button>
        <button className="dangerButton" onClick={onStop} disabled={tickBusy}>停止</button>
      </div>

          <article className="sceneTaskSummary"><h4>本次任务 · Tick {currentTick}</h4><strong>{roadNetwork.geographicSource ? asText(asList(roadNetwork.nodes).find(node=>node.nodeId===roadNetwork.originNodeId)?.label,"场景起点") : hasOrigin ? "浏览器定位起点" : "等待起点"} → {targetName || "等待终点"}</strong><p>{asText(world.naturalLanguageTask,"等待任务输入")}</p><small>{simulatedClock} · 交通状态为仿真实验数据</small></article>
      <div className="campusCommunicationControls"><span>远端感知投递</span>{[["NORMAL","正常"],["BLOCKED","阻断"],["DELAYED","延迟3步"]].map(([value,label])=><button key={value} className="ghostButton" aria-pressed={communicationMode===value} disabled={!running||tickBusy} onClick={()=>void changeCommunication(value)}>{label}</button>)}<small>本地传感器不受干预。三组同条件比较请使用上方校园对照。</small></div>
      {communicationError&&<p role="alert">{communicationError}</p>}
      <div className="simulationGrid">
        <div className="topologyCanvas">
          <SimulationTopology nodes={nodes} edges={edges} devices={devices} signals={trafficSignals} routes={routes} routeId={previewRoute || finalRouteId} tick={currentTick} destination={targetName} bounds={roadNetwork.bounds} source={asText(roadNetwork.geographicSource, "")} binding={asText(roadNetwork.destinationBinding, "")} messages={tickEvents} showCommunicationCards={false}/>

        </div>

        <div className="simulationSide defenseSide">

          <div className="campusDecisionStack tickTopicFlow"><CampusDecisionTrace decision={finalDecision} events={ddsEvents}/><details open><summary>按 Topic 核查发布与接收记录</summary><TickTopicFlow events={ddsEvents} currentTick={Number(currentTick)} stages={stages}/></details></div>
        </div>
      </div>

      <section className="sceneCommunicationProcess" aria-label="沿途系统运行过程">
        <h4>沿途系统运行 · Tick {currentTick}</h4>
        <div><article><strong>1 感知与消息</strong><p>本 tick 发布 {tickPublishEvents.length} 条、投递 {tickSubscribeEvents.length} 条；车载、无人机和路侧单元交换道路证据。</p></article><article><strong>2 协同建议</strong><p>{resultAdvice.length} 条设备证据，{coordinationAdvice.length} 条协同建议。</p></article><article><strong>3 冲突与路线评估</strong><p>{asText(conflict.conflictType,"等待运行")} · {conflict.whetherReplanningTriggered ? "已触发重规划" : "本 tick 未触发重规划"}</p></article><article><strong>4 沿路执行</strong><p>路线 {asText(finalDecision.route ?? world.finalRouteId,"等待决策")} · 累计行驶 {Math.round(asNumber(asMap(world.vehicle).totalTravelMeters))} 米 · {asText(asMap(world.vehicle).missionStatus,"尚未开始")}</p></article></div>
        <small>右侧汇总本阶段全部 tick 的实际 Topic 和投递；历史阶段与单 tick 均使用当时消息路况，不改变当前地图。车辆位置消息区分决策前感知和决策后执行。</small>
      </section>
      <article className="sceneDecisionSummary"><h4>本 tick 路线决策说明</h4><p>{asText(finalDecision.explanation ?? world.finalExplanation,"推进 tick 后，展示设备证据如何影响路线决策。")}</p></article>
      <details className="sceneExpertDetails"><summary>展开答辩追问资料：设备建议、候选路线、信号灯与 baseline 评估</summary>
      <div className="simulationEvidenceGrid">
        <article><h4>路口信号灯状态</h4>{trafficSignals.map(signal => <div className="signalStatusRow" key={asText(signal.signalId)}><span>{asText(signal.intersectionName)}</span><strong>{asText(signal.phase)}</strong><small>{asText(signal.secondsRemaining)} 秒后切换</small></div>)}<p>每 tick = 5 秒；30 秒绿、5 秒黄、25 秒红，路口错峰运行。均为实验设定。</p></article>
        <article><h4>候选路线预览</h4><button className="ghostButton" onClick={()=>setPreviewRoute("")}>跟随当前决策</button>{routes.map(route=><div className={`routeStat ${asText(route.routeId).toLowerCase()===finalRouteKey?"active":""}`} key={asText(route.routeId)}><button className="ghostButton" onClick={()=>setPreviewRoute(asText(route.routeId))}>{asText(route.label,asText(route.routeId))}</button><span>拥堵 {percent(route.congestionLevel)} / 风险 {percent(route.riskScore)} / {asText(route.estimatedMinutes)} min</span></div>)}</article>
        <article className="tickAdviceArticle">
          <h4>决策 Agent：路线规划与设备协同建议</h4>
          <p className="simulationHint">
            Agent 读取 DDS/DSL 数据，动态评估风险、拥堵、队列和置信度，然后规划路线并向目标无人设备发布协同建议。
          </p>
          <div className="compactTimeline coordinationAdviceList">
            {(coordinationAdvice.length ? coordinationAdvice : resultAdvice).map((advice, index) => {
              const evidence = asMap(advice.evidence);
              const sourceDevices = asText(advice.sourceDevices, asText(advice.role, "DDS 数据"));
              const target = asText(advice.targetDevice, asText(advice.agentId ?? advice.nodeId, "协同设备"));
              const recommendation = asText(advice.recommendation ?? advice.explanation ?? advice.advice, "基于 DDS/DSL 证据生成协同建议");
              return (
                <div key={`${target}-${asText(advice.recommendationType)}-${index}`}>
                  <span>{sourceDevices} → {target}</span>
                  <strong>{asText(advice.recommendationType, asText(advice.route, "设备协同建议"))}</strong>
                  <small>{short(recommendation, 120)}</small>
                  <small>
                    route {asText(advice.route, "-")} · score {asText(advice.computedScore, "-")} · risk {percent(evidence.selectedRouteRisk)} · congestion {percent(evidence.selectedRouteCongestion)}
                  </small>
                </div>
              );
            })}
          </div>
        </article>
        <article>
          <h4>Planner 路线对比</h4>
          <div className="compactTimeline">
            {["dijkstraBaseline", "greedyBaseline", "riskAware", "multiObjective"].map((key) => {
              const plan = asMap(plannerResult[key]);
              return (
                <div key={key}>
                  <span>{key}</span>
                  <strong>{asText(plan.routeId, "-")}</strong>
                  <small>{short(plan.explanation, 90)}</small>
                </div>
              );
            })}
          </div>
        </article>
        <article>
          <h4>ConflictResolver</h4>
          <div className="detailGridPanel">
            <article><span>conflict</span><strong>{asText(conflict.conflictType, "NONE")}</strong></article>
            <article><span>replan</span><strong>{asText(conflict.whetherReplanningTriggered, "false")}</strong></article>
            <article><span>confidence</span><strong>{percent(conflict.confidence)}</strong></article>
          </div>
          <p>{short(conflict.decisionReason, 180)}</p>
        </article>
      </div>
      </details>
    </section>
  );
}

function RuntimeCollaborationPanel({
  profile,
  topics,
  result,
  running,
  onRun
}: {
  profile: DashboardMap;
  topics: DashboardMap[];
  result: DashboardMap;
  running: boolean;
  onRun: () => void;
}) {
  const finalDecision = asMap(result.finalDecision);
  const finalPayload = asMap(finalDecision.payload);
  const nativeFrames = asList(result.nativeProtocolFrames);
  const conflicts = asList(result.conflictEvents);
  const replans = asList(result.replanningRequests);
  return (
    <section className="cardPanel">
      <div className="panelHeader">
        <div>
          <span className="eyebrow">Backend Runtime</span>
          <h3>真实后端多 Agent 通信</h3>
        </div>
        <StatusBadge tone={result.ok ? "good" : "warn"}>{asText(profile.runtimeMode, "local_tcp_dds_compatible")}</StatusBadge>
      </div>
      <div className="detailGridPanel">
        <article><span>状态频率</span><strong>{asText(profile.defaultStatusIntervalMs, "500")}ms</strong></article>
        <article><span>Agent 数</span><strong>{asList(profile.agents).length || 4}</strong></article>
        <article><span>Topic/IDL</span><strong>{topics.length}</strong></article>
        <article><span>消息数</span><strong>{asText(result.messageCount, "-")}</strong></article>
        <article><span>冲突事件</span><strong>{conflicts.length}</strong></article>
        <article><span>重规划</span><strong>{replans.length}</strong></article>
      </div>
      <div className="commandBar">
        <button onClick={onRun} disabled={running}>{running ? "运行中" : "运行一次后端协同"}</button>
        <span className="supportText">前端只触发和观察，通信、冲突消解、重规划都在后端完成。</span>
      </div>
      <div className="compactTimeline">
        {nativeFrames.slice(0, 3).map((frame, index) => {
          const payload = asMap(frame.payload);
          const native = asMap(payload.native);
          return (
            <div key={`${asText(frame.sourceId)}-${index}`}>
              <span>{asText(frame.sourceId)}</span>
              <strong>{asText(native.protocol)}</strong>
              <small>{short(native, 120)}</small>
            </div>
          );
        })}
        {result.ok ? (
          <div>
            <span>{asText(finalDecision.sourceId, "COORDINATOR-CQ-001")}</span>
            <strong>{asText(finalPayload.selectedStrategy)}</strong>
            <small>{short(finalPayload.explanation, 140)}</small>
          </div>
        ) : null}
      </div>
    </section>
  );
}

export function WorkbenchPage({ view = "task" }: { view?: "task" | "simulation" | "experiments" }) {
  const planResult = useAppStore((state) => state.planResult);
  const loading = useAppStore((state) => state.loading);
  const executing = useAppStore((state) => state.executing);
  const preferences = useAppStore((state) => state.preferences);
  const setInputText = useAppStore((state) => state.setInputText);
  const analyzeAndPlan = useAppStore((state) => state.analyzeAndPlan);
  const inputText = useAppStore((state) => state.inputText);
  const executePlan = useAppStore((state) => state.executePlan);
  const pauseMission = useAppStore((state) => state.pauseMission);
  const resumeMission = useAppStore((state) => state.resumeMission);
  const stopMission = useAppStore((state) => state.stopMission);

  const recognitionRef = useRef<SpeechRecognition | null>(null);
  const [voiceState, setVoiceState] = useState<"idle" | "listening" | "unsupported">("idle");
  const [voiceMessage, setVoiceMessage] = useState("可直接口述任务。");
  const [scenarios, setScenarios] = useState<DashboardMap[]>([]);
  const [simulationScenarios, setSimulationScenarios] = useState<DashboardMap[]>([]);
  const [selectedSimulationScenario, setSelectedSimulationScenario] = useState("beibei-district");
  const [simulationState, setSimulationState] = useState<DashboardMap>({});
  const [autoRun,setAutoRun]=useState(false);
  const [advanceCount,setAdvanceCount]=useState(10);
  const [simulationStages,setSimulationStages]=useState<SimulationStage[]>([]);
  const stageSequence=useRef(0);
  const committedTick=useRef(0);
  useEffect(()=>{committedTick.current=Number(simulationState.currentTick??0);},[simulationState.currentTick]);
  const [simulationTick, setSimulationTick] = useState<DashboardMap>({});
  const [simulationDdsEvents, setSimulationDdsEvents] = useState<DashboardMap[]>([]);
  const [simulationTickBusy, setSimulationTickBusy] = useState(false);
  const [beibeiMap, setBeibeiMap] = useState<DashboardMap>({});
  const simulationBusy = useRef(false);
  const [runtimeProfile, setRuntimeProfile] = useState<DashboardMap>({});
  const [runtimeTopics, setRuntimeTopics] = useState<DashboardMap[]>([]);
  const [runtimeResult, setRuntimeResult] = useState<DashboardMap>({});
  const [runtimeRunning, setRuntimeRunning] = useState(false);
  const [faultType, setFaultType] = useState("DEVICE_OFFLINE");
  const [faultTarget, setFaultTarget] = useState("UAV-CQ-007");
  const [reportMarkdown, setReportMarkdown] = useState("");
  const [experimentError, setExperimentError] = useState("");
  const runAction = (action: () => Promise<unknown>) => { setExperimentError(""); void action().catch(error => setExperimentError(error instanceof Error ? error.message : String(error))); };

  const locale = preferences.locale;
  const speechLang = localeMeta[locale].speechLang;

  useEffect(() => () => recognitionRef.current?.stop(), []);

  useEffect(() => {
    if (view !== "experiments") return;
    backend.listScenarios().then((data) => setScenarios(data.scenarios ?? [])).catch(() => setScenarios([]));
    backend.listSimulationScenarios().then((data) => {
      const items = data.scenarios ?? [];
      setSimulationScenarios(items);
      if (items.length && !selectedSimulationScenario) {
        setSelectedSimulationScenario(asText(items[0].scenarioId, "beibei-district"));
      }
    }).catch(() => setSimulationScenarios([]));
    backend.simulationState().then((data) => {
      setSimulationState(data);
      setSimulationDdsEvents(asList(data.recentDdsMessages));
    }).catch(() => setSimulationState({}));
    backend.runtimeProfile().then((data) => setRuntimeProfile(data)).catch(() => setRuntimeProfile({}));
    backend.runtimeTopics().then((data) => setRuntimeTopics(data.topics ?? [])).catch(() => setRuntimeTopics([]));
  }, [view, planResult?.missionId, selectedSimulationScenario]);

  useEffect(() => {
    if (view !== "task" && view !== "simulation") return;
    setSelectedSimulationScenario("beibei-district");
    backend.simulationEnvironment().then(setBeibeiMap).catch(error=>setExperimentError(`校园环境加载失败：${error instanceof Error?error.message:String(error)}`));
    backend.listSimulationScenarios().then(data => setSimulationScenarios(data.scenarios ?? [])).catch(() => setSimulationScenarios([]));
    backend.simulationState().then(data => { setSimulationState(data); setSimulationDdsEvents(asList(data.recentDdsMessages)); if(view==="simulation"){const task=asText(asMap(data.world).naturalLanguageTask,"");if(task)setInputText(task);} }).catch(() => undefined);
  }, [view]);

  const startVoiceInput = async () => {
    const Recognition = window.SpeechRecognition || window.webkitSpeechRecognition;
    if (!Recognition || !window.isSecureContext) {
      setVoiceState("unsupported");
      setVoiceMessage("当前浏览器环境不支持语音输入。");
      return;
    }
    try {
      recognitionRef.current?.abort();
    } catch {
      recognitionRef.current?.stop();
    }
    const recognition = new Recognition();
    recognition.lang = speechLang;
    recognition.continuous = false;
    recognition.interimResults = true;
    recognition.onresult = (event) => {
      const transcript = Array.from({ length: event.results.length })
        .map((_, index) => event.results[index]?.[0]?.transcript ?? "")
        .join("")
        .trim();
      if (transcript) setInputText(transcript);
    };
    recognition.onerror = () => {
      setVoiceState("idle");
      setVoiceMessage("语音输入失败，请检查权限。");
    };
    recognition.onend = () => {
      setVoiceState("idle");
      recognitionRef.current = null;
      setVoiceMessage("语音输入结束。");
    };
    recognitionRef.current = recognition;
    recognition.start();
    setVoiceState("listening");
    setVoiceMessage("正在聆听。");
  };

  const runScenario = async (scenario: DashboardMap) => {
    const text = asText(scenario.defaultIntentText, "");
    setInputText(text);
    await analyzeAndPlan();
  };

  const injectFault = async () => {
    await backend.injectFault({ faultType, target: faultTarget });
    await analyzeAndPlan();
  };

  const generateReport = async () => {
    const result = await backend.report(planResult?.missionId);
    setReportMarkdown(result.markdown ?? "");
  };

  const refreshSimulation = async () => {
    const [state, events] = await Promise.all([
      backend.simulationState(),
      backend.simulationDdsEvents()
    ]);
    setSimulationState(state);
    setSimulationDdsEvents(events.events ?? asList(state.recentDdsMessages));
  };

  const startSimulation = async (missionIntent = inputText, dslContract = "", structuredContract?: Record<string, unknown>, origin?: { lat: number; lng: number; accuracy?: number }, destination?: { label: string; lat: number; lng: number }) => {
    if (simulationBusy.current) return;
    setAutoRun(false);
    simulationBusy.current = true;
    try {
      const started = await backend.startSimulation(selectedSimulationScenario || "beibei-district", missionIntent || undefined, dslContract, structuredContract, origin, destination);
      if (started.ok === false) throw new Error(asText(started.reason ?? started.message, "场景启动失败"));
      setSimulationState(started);
      committedTick.current=Number(started.currentTick??0);
      setSimulationStages([]);
      stageSequence.current=0;
      setSimulationTick({});
      setSimulationDdsEvents(asList(started.recentDdsMessages));
    } finally { simulationBusy.current = false; }
  };

  const submitMissionToScenario = async () => {
    setSimulationState({ world: { naturalLanguageTask: inputText } });
    setSimulationTick({});
    setSimulationDdsEvents([]);
    const origin = await readCurrentLocation();
    await analyzeAndPlan(origin);
    const planned = useAppStore.getState().planResult;
    if (!planned || planned.originalInput !== inputText) throw new Error("任务规划未成功，场景未启动。");
    const targetLabel = asText(asMap(planned.structuredDsl).target,asText(planned.mapOverlay?.destination?.label, ""));
    const destination = typeof planned.mapOverlay?.destination?.lat === "number" && typeof planned.mapOverlay?.destination?.lng === "number"
      ? { label: targetLabel, lat: planned.mapOverlay.destination.lat, lng: planned.mapOverlay.destination.lng }
      : undefined;
    try{await startSimulation(inputText, planned.dslPreview, planned.structuredDsl, origin, destination);}
    catch(error){setExperimentError(`导航任务已生成；虚拟场景未载入：${error instanceof Error?error.message:String(error)}。地图导航可继续使用。`);}
    return origin;
  };

  const readCurrentLocation = async (): Promise<{ lat: number; lng: number; accuracy?: number }> => {
    let browserError = "";
    if (window.isSecureContext && navigator.geolocation) {
      try {
        return await new Promise((resolve, reject) => navigator.geolocation.getCurrentPosition(
          position => resolve({ lat: position.coords.latitude, lng: position.coords.longitude, accuracy: position.coords.accuracy }),
          error => reject(new Error(error.code === error.PERMISSION_DENIED ? "浏览器拒绝定位" : error.code === error.POSITION_UNAVAILABLE ? "设备未提供定位坐标" : "浏览器定位超时")),
          { enableHighAccuracy: true, maximumAge: 0, timeout: 12000 }
        ));
      } catch (error) { browserError = error instanceof Error ? error.message : String(error); }
    } else browserError = !window.isSecureContext ? "当前页面不是安全上下文" : "浏览器没有定位接口";

    throw new Error(browserError);
  };

  const tickSimulation = async (count = 1) => {
    if (simulationBusy.current) return;
    simulationBusy.current = true;
    setSimulationTickBusy(true);
    const stageId=++stageSequence.current;
    setSimulationStages(previous=>[...previous.slice(-11),{id:stageId,fromTick:committedTick.current+1,toTick:committedTick.current,requestedCount:count,status:'RUNNING',frames:[]}]);
    try {
      let result: DashboardMap | undefined;
      for(let step=0;step<count;step++) {
        result = await backend.tickSimulation();
        if (result.ok === false) throw new Error(asText(result.reason ?? result.message, "tick 推进失败"));
        const committed = result;
        committedTick.current=Number(committed.tick);
        const frameWorld=asMap(committed.worldState??committed.world);
        const frameEvents=asList(committed.ddsMessages??committed.ddsEvents).filter(event=>Number(event.tick)===Number(committed.tick));
        setSimulationStages(previous=>previous.map(stage=>stage.id===stageId?{...stage,fromTick:stage.frames.length?stage.fromTick:Number(committed.tick),toTick:Number(committed.tick),frames:[...stage.frames,{tick:Number(committed.tick),events:frameEvents,roadNetwork:asMap(frameWorld.roadNetwork),decision:asMap(committed.finalDecision),conflict:asMap(committed.conflictResolution)}]}:stage));
        setSimulationTick(committed);
        setSimulationState(previous => ({ ...previous, currentTick: committed.tick, world: committed.worldState ?? committed.world, lastTickResult: committed, receivedDdsSamples:committed.receivedDdsSamples ?? previous.receivedDdsSamples, subscribedTopics:committed.subscribedTopics ?? previous.subscribedTopics }));
        setSimulationDdsEvents(previous=>{
          const incoming=asList(committed.ddsEvents ?? committed.ddsMessages);
          const replaced=new Set(incoming.map(event=>Number(event.tick)));
          return [...previous.filter(event=>!replaced.has(Number(event.tick))),...incoming];
        });
        if(asMap(asMap(committed.worldState ?? committed.world).vehicle).missionStatus==="ARRIVED")break;
      }
      const arrived=asMap(asMap(result?.worldState??result?.world).vehicle).missionStatus==='ARRIVED';
      setSimulationStages(previous=>previous.map(stage=>stage.id===stageId?{...stage,status:arrived?'ARRIVED':'COMPLETED'}:stage));
      return result;
    } catch(error) {
      setSimulationStages(previous=>previous.map(stage=>stage.id===stageId?{...stage,status:'FAILED',error:error instanceof Error?error.message:String(error)}:stage));
      throw error;
    } finally {
      simulationBusy.current = false;
      setSimulationTickBusy(false);
    }
  };

  useEffect(()=>{
    if(view!=="simulation"){if(autoRun)setAutoRun(false);return;}
    if(!autoRun)return;
    let active=true;
    let timer:ReturnType<typeof setTimeout>|undefined;
    const step=async()=>{
      if(!active)return;
      try {
        const result=await tickSimulation();
        if(!active)return;
        if(asMap(asMap(result?.worldState).vehicle).missionStatus==="ARRIVED"){setAutoRun(false);return;}
        timer=setTimeout(step,600);
      } catch(error){setExperimentError(error instanceof Error?error.message:String(error));setAutoRun(false);}
    };
    void step();return ()=>{active=false;if(timer)clearTimeout(timer);};
  },[autoRun,view]);

  const stopSimulation = async () => {
    setAutoRun(false);
    await backend.stopSimulation();
    await refreshSimulation();
  };

  const runBackendRuntime = async () => {
    setRuntimeRunning(true);
    try {
      const result = await backend.runRuntime(500, 6);
      setRuntimeResult(result);
    } finally {
      setRuntimeRunning(false);
    }
  };

  if (view === "task") return <div className="stackPage defenseWorkbench">
    <header className="engineeringHeading"><span className="eyebrow">Z-LINK / 任务工作台</span><h1>任务工作台</h1><p>输入目的地和通行偏好，以当前位置为起点生成行程并启动协同任务。详细场景请打开顶部“虚拟场景”页。</p></header>
    <VehicleCockpit onVoice={startVoiceInput} voiceState={voiceState} voiceMessage={voiceMessage} onTaskSubmit={submitMissionToScenario} />
    <JsonInspector className="cardPanel" title="DSL 任务契约与 IDL/DDS Topic 证据" value={{dsl:planResult?.dslPreview,contract:asMap(planResult?.dashboardTrace).dslTaskContract??planResult?.structuredDsl,publishTopics:planResult?.publishTopics,subscribeTopics:planResult?.subscribeTopics,simulationDdsMessages:simulationDdsEvents}}/>
    {experimentError && <p role="alert" className="sourceNote">场景操作失败：{experimentError}</p>}
  </div>;
  if (view === "simulation") return <div className="stackPage sceneWorkbench">
    <header className="engineeringHeading"><span className="eyebrow">Z-LINK / SIMULATION LAB</span><h1>让每一次协同，都有迹可循<span className="labHeadingDot">.</span></h1><p>在虚拟环境中输入任务、运行多设备协同，沿消息证据追溯冲突消解与路线决策。</p></header>
    <CampusComparisonPanel/>
    <details className="cardPanel"><summary>简化路口单元验证（保留实验）</summary><CausalityPanel/></details>
    <details className="cardPanel campusExploration" open><summary>校园自由运行与通信记录（设备局部认知）</summary>
    {!simulationState.running && <section className="cardPanel sceneIdle"><span className="labStatusDot"/><div><h2>场景尚未运行</h2><p>输入任务后载入场景，再逐步推进或连续运行。所有消息与决策均来自当前仿真服务。</p></div><span className="labEnvironment">校园道路环境 · 虚拟设备</span></section>}
    {experimentError && <p role="alert" className="sourceNote">场景运行失败：{experimentError}</p>}
    <form className="cardPanel sceneMissionInput" onSubmit={event=>{event.preventDefault();runAction(()=>startSimulation(inputText));}}>
      <label htmlFor="scene-mission"><span className="labStep">01 / INTENT</span> 描述你的协同任务</label>
      <textarea id="scene-mission" aria-label="场景任务" value={inputText} disabled={autoRun||simulationTickBusy} onChange={event=>setInputText(event.target.value)} placeholder="例如：从天生丽街到吾悦广场，优先安全，让无人机和路侧单元协同"/>
      <div className="commandBar"><button type="submit" disabled={autoRun||simulationTickBusy||!inputText.trim()}>识别任务并载入场景</button><button type="button" className="ghostButton" disabled={autoRun||simulationTickBusy} onClick={()=>setInputText("从西南大学到吾悦广场，遇到拥堵请无人机和路侧单元协同")}>填入校园示例任务</button><button type="button" disabled={!simulationState.running||simulationTickBusy&&!autoRun} onClick={()=>setAutoRun(value=>!value)}>{autoRun?"暂停连续运行":"连续运行"}</button></div>
      <small>支持西南大学、天生丽街、吾悦广场。载入后停在 tick 0；每 tick 对应 5 秒仿真时间，到达终点后停止。</small>
    </form>
    <VirtualTrafficSimulationPanel scenarios={simulationScenarios.filter(s=>s.scenarioId==="beibei-district")} state={simulationState} tickResult={simulationTick} ddsEvents={simulationDdsEvents} mapData={beibeiMap} selectedScenario={selectedSimulationScenario} setSelectedScenario={setSelectedSimulationScenario} onStart={() => runAction(() => startSimulation(inputText))} onTick={() => runAction(()=>tickSimulation(advanceCount))} advanceCount={advanceCount} onAdvanceCount={setAdvanceCount} stages={simulationStages} tickBusy={simulationTickBusy||autoRun} onStop={() => runAction(stopSimulation)} />
    <SimulationEvidence events={simulationDdsEvents} state={simulationState} tickResult={simulationTick}/>
    <JsonInspector className="cardPanel" title="当前任务的 DSL、IDL 与消息记录" value={{intent:asMap(simulationState.world).naturalLanguageTask,ddsMessages:simulationDdsEvents}}/>
    </details>
  </div>;
  return <div className="stackPage engineeringExperiments">
    <header className="engineeringHeading"><span className="eyebrow">ENGINEERING / VALIDATION</span><h1>实验与评估</h1><p>对照 baseline、观察故障后的重规划，再检查策略优化结果。实验结果按当前后端响应展示。</p></header>
    {experimentError && <p role="alert" className="sourceNote">实验失败：{experimentError}</p>}
    <PolicyPage />
    <details className="cardPanel technicalDetails"><summary>场景库：载入场景并生成方案</summary><div className="scenarioGrid">{scenarios.map(scenario => <ScenarioCard key={asText(scenario.scenarioId)} scenario={scenario} onRun={s => runAction(() => runScenario(s))} />)}</div>{!scenarios.length && <p>未获取到场景库。</p>}</details>
    <details className="cardPanel technicalDetails"><summary>动态实验：虚拟交通与本地 TCP 协同</summary><p className="sourceNote">场景为二维本机仿真；当前任务契约通过虚拟 DDS Topic 发布，设备状态、建议、冲突处理和路线决策由仿真服务产生，不代表真实设备接入。</p>
      <VirtualTrafficSimulationPanel
        scenarios={simulationScenarios}
        state={simulationState}
        tickResult={simulationTick}
        ddsEvents={simulationDdsEvents}
        mapData={beibeiMap}
        selectedScenario={selectedSimulationScenario}
        setSelectedScenario={setSelectedSimulationScenario}
        onStart={() => runAction(() => startSimulation(inputText))}
        onTick={() => runAction(tickSimulation)}
        tickBusy={simulationTickBusy}
        onStop={() => runAction(stopSimulation)}
      />

      <RuntimeCollaborationPanel
        profile={runtimeProfile}
        topics={runtimeTopics}
        result={runtimeResult}
        running={runtimeRunning}
        onRun={() => runAction(runBackendRuntime)}
      />

    </details>
    <details className="cardPanel technicalDetails"><summary>故障注入、任务控制与报告</summary>
      <div className="debugToolGrid">
        <article><h3>故障注入与重算</h3><label className="fieldLabel">故障类型<select value={faultType} onChange={event => setFaultType(event.target.value)}>{["DEVICE_OFFLINE", "LOW_BATTERY", "LINK_DEGRADED", "DDS_PUBLISH_FAILED", "HIGH_CONGESTION", "ROUTE_BLOCKED", "SENSOR_UNAVAILABLE"].map(type => <option key={type}>{type}</option>)}</select></label><label className="fieldLabel">目标设备<input value={faultTarget} onChange={event => setFaultTarget(event.target.value)}/></label><button disabled={loading} onClick={() => runAction(injectFault)}>注入并重算</button><button className="ghostButton" disabled={loading} onClick={() => runAction(async () => { await backend.clearFaults(); await analyzeAndPlan(); })}>清除故障并重算</button></article>
        <article><h3>任务控制</h3><p>控制当前任务的执行仿真。</p><div className="commandBar"><button className="ghostButton" onClick={pauseMission} disabled={!planResult}>暂停</button><button className="ghostButton" onClick={resumeMission} disabled={!planResult}>继续</button><button className="dangerButton" onClick={stopMission} disabled={!planResult}>停止</button></div></article>
        <article><h3>任务报告</h3><button disabled={!planResult} onClick={() => runAction(generateReport)}>生成报告</button>{reportMarkdown && <><button className="ghostButton" onClick={() => runAction(async () => { await navigator.clipboard.writeText(reportMarkdown); })}>复制报告</button><pre>{reportMarkdown}</pre></>}</article>
      </div>
    </details>
  </div>;
}
