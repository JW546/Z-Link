import { useEffect, useRef, useState } from "react";
import type { ReactNode } from "react";
import { backend } from "../api/adapter";
import { MissionWalkthrough } from "../components/MissionWalkthrough";
import { PolicyPage } from "./PolicyPage";
import { localeMeta, starterTemplates, t } from "../lib/i18n";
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

function JsonInspector({ value, title = "原始 JSON" }: { value: unknown; title?: string }) {
  return (
    <details className="jsonInspector">
      <summary>{title}</summary>
      <pre>{JSON.stringify(value ?? {}, null, 2)}</pre>
    </details>
  );
}

function MissionInputPanel({
  inputText,
  setInputText,
  selectedTemplate,
  setSelectedTemplate,
  onVoice,
  voiceState,
  voiceMessage,
  onAnalyze,
  onExecute,
  loading,
  executing,
  hasPlan
}: {
  inputText: string;
  setInputText: (value: string) => void;
  selectedTemplate: string;
  setSelectedTemplate: (value: string) => void;
  onVoice: () => void;
  voiceState: string;
  voiceMessage: string;
  onAnalyze: () => void;
  onExecute: () => void;
  loading: boolean;
  executing: boolean;
  hasPlan: boolean;
}) {
  const preferences = useAppStore((state) => state.preferences);
  const locale = preferences.locale;
  return (
    <section id="mission" className="missionInputPanel cardPanel">
      <div className="panelHeader">
        <div>
          <span className="eyebrow">Mission Input</span>
          <h3>自然语言任务输入</h3>
        </div>
        <StatusBadge tone={hasPlan ? "good" : "warn"}>{hasPlan ? "READY" : "PENDING"}</StatusBadge>
      </div>
      <select
        value={selectedTemplate}
        onChange={(event) => {
          setSelectedTemplate(event.target.value);
          if (event.target.value) setInputText(event.target.value);
        }}
      >
        <option value="">选择演示模板</option>
        {starterTemplates[locale].map((template) => (
          <option key={template} value={template}>{template}</option>
        ))}
      </select>
      <label className="fieldLabel" htmlFor="mission-intent">任务意图</label>
      <textarea id="mission-intent" className="missionInput cockpitInput" value={inputText} onChange={(event) => setInputText(event.target.value)} />
      <div className="commandBar">
        <button onClick={onAnalyze} disabled={loading || !inputText.trim()}>{loading ? "生成中" : "生成协同方案"}</button>
        <button className="ghostButton" onClick={onExecute} disabled={executing || loading || !hasPlan}>{executing ? "回放中" : "执行仿真回放"}</button>
        <button className={voiceState === "listening" ? "ghostButton active" : "ghostButton"} onClick={onVoice}>语音</button>
        <span className="supportText">{voiceMessage}</span>
      </div>
    </section>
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

function VirtualTrafficSimulationPanel({
  scenarios,
  state,
  tickResult,
  ddsEvents,
  selectedScenario,
  setSelectedScenario,
  onStart,
  onTick,
  onStop
}: {
  scenarios: DashboardMap[];
  state: DashboardMap;
  tickResult: DashboardMap;
  ddsEvents: DashboardMap[];
  selectedScenario: string;
  setSelectedScenario: (value: string) => void;
  onStart: () => void;
  onTick: () => void;
  onStop: () => void;
}) {
  const world = asMap(state.world);
  const effectiveTickResult = Object.keys(tickResult).length ? tickResult : asMap(state.lastTickResult);
  const roadNetwork = asMap(world.roadNetwork);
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
  const nodeById = new Map(nodes.map((node) => [asText(node.nodeId), node]));
  const finalRouteId = asText(finalDecision.route ?? world.finalRouteId, "");
  const finalRouteKey = finalRouteId.toLowerCase();

  const clampPercent = (value: unknown, min = 3, max = 97) => Math.max(min, Math.min(max, asNumber(value, 0)));

  const edgeEndpointText = (edge: DashboardMap) => `${asText(edge.fromNodeId)} ${asText(edge.toNodeId)} ${asText(edge.edgeId)} ${asText(edge.label)}`.toLowerCase();

  const hasBoth = (text: string, a: string[], b: string[]) =>
    a.some((token) => text.includes(token)) && b.some((token) => text.includes(token));

  const edgeMatchesFinalRoute = (edge: DashboardMap) => {
    if (!finalRouteKey) return false;

    const explicitRouteText = [
      edge.routeId,
      edge.routeIds,
      edge.routes,
      edge.route,
      edge.routeName,
      edge.pathId,
      edge.edgeId
    ]
      .map((item) => asText(item, ""))
      .join(" ")
      .toLowerCase();

    if (explicitRouteText.includes(finalRouteKey)) return true;

    const text = edgeEndpointText(edge);
    if (finalRouteKey.includes("emergency") || finalRouteKey.includes("green_wave") || finalRouteKey.includes("green")) {
      return (
        hasBoth(text, ["origin", "passenger", "start"], ["main", "junction"]) ||
        hasBoth(text, ["main", "junction"], ["emergency", "green"]) ||
        hasBoth(text, ["emergency", "green"], ["hospital", "destination", "target"])
      );
    }

    if (finalRouteKey.includes("elevated") || finalRouteKey.includes("detour")) {
      return (
        hasBoth(text, ["origin", "passenger", "start"], ["main", "junction"]) ||
        hasBoth(text, ["main", "junction"], ["elevated", "detour"]) ||
        hasBoth(text, ["elevated", "detour"], ["hospital", "destination", "target"])
      );
    }

    if (finalRouteKey.includes("main")) {
      return (
        hasBoth(text, ["origin", "passenger", "start"], ["main", "junction"]) ||
        hasBoth(text, ["main", "junction"], ["hospital", "destination", "target"]) ||
        hasBoth(text, ["main", "junction"], ["school"]) ||
        hasBoth(text, ["school"], ["hospital", "destination", "target"])
      );
    }

    return false;
  };

  const deviceKind = (device: DashboardMap) => {
    const type = asText(device.deviceType).toUpperCase();
    const id = asText(device.deviceId).toUpperCase();
    if (type.includes("UAV") || id.includes("UAV")) return "uav";
    if (type.includes("RSU") || id.includes("RSU")) return "rsu";
    if (type.includes("NEIGHBOR") || id.includes("PEER")) return "peer";
    return "vehicle";
  };

  const deviceIcon = (kind: string) => {
    if (kind === "uav") return "UAV";
    if (kind === "rsu") return "RSU";
    if (kind === "peer") return "PEER";
    return "CAR";
  };

  const deviceOffset = (device: DashboardMap, index: number) => {
    const kind = deviceKind(device);
    const x = asNumber(device.x);
    const y = asNumber(device.y);
    const clusterShift = [
      { dx: -1.2, dy: -1.2 },
      { dx: 1.2, dy: -1.2 },
      { dx: 1.2, dy: 1.2 },
      { dx: -1.2, dy: 1.2 }
    ][index % 4];

    const nearRight = x > 82;
    const nearLeft = x < 12;

    const base =
      kind === "uav"
        ? { dx: nearRight ? -8 : 0, dy: -9 }
        : kind === "rsu"
          ? { dx: -8, dy: 0 }
          : kind === "peer"
            ? { dx: nearRight ? -12 : 8, dy: -3 }
            : { dx: nearRight ? -9 : 0, dy: 8 };

    const destinationCluster = x > 70 && y < 45;
    const destinationExtra =
      destinationCluster && kind === "uav"
        ? { dx: -7, dy: -11 }
        : destinationCluster && kind === "peer"
          ? { dx: -9, dy: -2 }
          : destinationCluster && kind === "vehicle"
            ? { dx: -4, dy: 11 }
            : { dx: 0, dy: 0 };

    return {
      x: clampPercent(x + base.dx + destinationExtra.dx + clusterShift.dx, nearLeft ? 5 : 3, nearRight ? 90 : 97),
      y: clampPercent(y + base.dy + destinationExtra.dy + clusterShift.dy, 5, 95)
    };
  };

  const nodeLabelStyle = (node: DashboardMap) => {
    const id = asText(node.nodeId).toLowerCase();
    const label = asText(node.label).toLowerCase();
    if (id.includes("hospital") || id.includes("destination") || label.includes("hospital")) {
      return { transform: "translate(-50%, 18px)" };
    }
    if (id.includes("elevated") || label.includes("elevated")) {
      return { transform: "translate(-50%, -30px)" };
    }
    if (id.includes("school") || label.includes("school")) {
      return { transform: "translate(-50%, 20px)" };
    }
    return { transform: "translate(-50%, 18px)" };
  };

  const nodeDisplayLabel = (node: DashboardMap) => {
    const id = `${asText(node.nodeId)} ${asText(node.label)}`.toLowerCase();
    if (id.includes("origin") || id.includes("passenger") || id.includes("start")) return "乘客起点";
    if (id.includes("main") || id.includes("junction")) return "主路路口";
    if (id.includes("elevated") || id.includes("detour")) return "高架绕行";
    if (id.includes("school")) return "学校区域";
    if (id.includes("emergency") || id.includes("green")) return "应急绿波";
    if (id.includes("hospital") || id.includes("destination") || id.includes("target")) return "医院终点";
    return asText(node.label);
  };

  const deviceDisplayId = (device: DashboardMap) => {
    const raw = asText(device.deviceId).replace("-CQ-", "-").trim();
    const firstPart = raw.split(/\s+/)[0];
    return firstPart || raw;
  };

  return (
    <section id="simulation" className="simulationDeck cardPanel">
      <div className="panelHeader">
        <div>
          <span className="eyebrow">Virtual Traffic Simulation</span>
          <h3>二维虚拟交通协同仿真环境</h3>
        </div>
        <StatusBadge tone={running ? "good" : "warn"}>{running ? `TICK ${currentTick}` : "STOPPED"}</StatusBadge>
      </div>

      <div className="simulationControls">
        <select value={selectedScenario} onChange={(event) => setSelectedScenario(event.target.value)}>
          {scenarios.map((scenario) => (
            <option key={asText(scenario.scenarioId)} value={asText(scenario.scenarioId)}>
              {asText(scenario.name, asText(scenario.scenarioId))}
            </option>
          ))}
        </select>
        <button onClick={onStart}>启动仿真</button>
        <button className="ghostButton" onClick={onTick} disabled={!running}>推进 tick</button>
        <button className="dangerButton" onClick={onStop}>停止</button>
      </div>

      <div className="simulationGrid">
        <div className="topologyCanvas">
          <svg className="topologySvg" viewBox="0 0 100 100" preserveAspectRatio="none" aria-label="virtual traffic topology">
            {edges.map((edge) => {
              const from = nodeById.get(asText(edge.fromNodeId));
              const to = nodeById.get(asText(edge.toNodeId));
              if (!from || !to) return null;
              const congestion = asNumber(edge.congestionLevel);
              const risk = asNumber(edge.riskScore);
              const tone = risk > 0.55 ? "danger" : congestion > 0.6 ? "warn" : "normal";
              return (
                <line
                  key={asText(edge.edgeId)}
                  className={`roadEdgeLine ${tone} ${finalRouteId && !edgeMatchesFinalRoute(edge) ? "nonFinal" : ""}`}
                  x1={clampPercent(from.x, 0, 100)}
                  y1={clampPercent(from.y, 0, 100)}
                  x2={clampPercent(to.x, 0, 100)}
                  y2={clampPercent(to.y, 0, 100)}
                  vectorEffect="non-scaling-stroke"
                >
                  <title>{`${asText(edge.edgeId)} congestion=${percent(congestion)} risk=${percent(risk)}`}</title>
                </line>
              );
            })}

            {finalRouteId ? edges.filter(edgeMatchesFinalRoute).map((edge) => {
              const from = nodeById.get(asText(edge.fromNodeId));
              const to = nodeById.get(asText(edge.toNodeId));
              if (!from || !to) return null;
              return (
                <line
                  key={`final-${asText(edge.edgeId)}`}
                  className="finalRouteLine"
                  x1={clampPercent(from.x, 0, 100)}
                  y1={clampPercent(from.y, 0, 100)}
                  x2={clampPercent(to.x, 0, 100)}
                  y2={clampPercent(to.y, 0, 100)}
                  vectorEffect="non-scaling-stroke"
                >
                  <title>{`最终路线 ${finalRouteId}: ${asText(edge.edgeId)}`}</title>
                </line>
              );
            }) : null}
          </svg>

          {nodes.map((node) => (
            <div
              key={asText(node.nodeId)}
              className="roadNode"
              style={{ left: `${clampPercent(node.x)}%`, top: `${clampPercent(node.y)}%` }}
              title={`${asText(node.nodeId)} · ${asText(node.label)}`}
            >
              <span style={nodeLabelStyle(node)}>{nodeDisplayLabel(node)}</span>
            </div>
          ))}

          {devices.map((device, index) => {
            const kind = deviceKind(device);
            const position = deviceOffset(device, index);
            const deviceLabel = deviceDisplayId(device);
            return (
              <div
                key={asText(device.deviceId)}
                className={`simDevice ${kind} ${position.x > 84 ? "nearRight" : ""} ${position.x < 12 ? "nearLeft" : ""} ${position.y < 12 ? "nearTop" : ""} ${position.y > 88 ? "nearBottom" : ""}`}
                style={{ left: `${position.x}%`, top: `${position.y}%` }}
                title={`${asText(device.deviceId)} · ${asText(device.deviceType)} · ${asText(device.status)} · tick ${currentTick}`}
              >
                <span className="deviceIcon">{deviceIcon(kind)}</span>
                <span className="deviceLabel">{deviceLabel}</span>
              </div>
            );
          })}
        </div>

        <div className="simulationSide">
          <article>
            <h4>当前自然语言任务</h4>
            <p>{asText(world.naturalLanguageTask, "启动场景后显示任务意图")}</p>
          </article>
          <article>
            <h4>候选路线</h4>
            {routes.map((route) => (
              <div key={asText(route.routeId)} className={`routeStat ${asText(route.routeId).toLowerCase() === finalRouteKey ? "active" : ""}`}>
                <strong>{asText(route.routeId)}</strong>
                <span>拥堵 {percent(route.congestionLevel)} / 风险 {percent(route.riskScore)} / {asText(route.estimatedMinutes)} min</span>
              </div>
            ))}
          </article>
          <article>
            <h4>最终路线</h4>
            <strong>{asText(finalDecision.route ?? world.finalRouteId, "等待 tick")}</strong>
            <p>{short(finalDecision.explanation ?? world.finalExplanation, 180)}</p>
          </article>
        </div>
      </div>

      <div className="simulationEvidenceGrid">
        <article>
          <h4>DDS 消息时间线</h4>
          <div className="compactTimeline">
            {ddsEvents.slice(-8).map((event, index) => (
              <div key={`${asText(event.topic)}-${index}`}>
                <span>{asText(event.topic)}</span>
                <strong>{asText(event.sourceId)}</strong>
                <small>{short(asMap(event.payload).explanation ?? asMap(event.payload).missionStatus ?? asMap(event.payload).road_event, 90)}</small>
              </div>
            ))}
          </div>
        </article>
        <article>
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

export function WorkbenchPage({ view = "task" }: { view?: "task" | "experiments" }) {
  const inputText = useAppStore((state) => state.inputText);
  const planResult = useAppStore((state) => state.planResult);
  const loading = useAppStore((state) => state.loading);
  const executing = useAppStore((state) => state.executing);
  const preferences = useAppStore((state) => state.preferences);
  const setInputText = useAppStore((state) => state.setInputText);
  const analyzeAndPlan = useAppStore((state) => state.analyzeAndPlan);
  const executePlan = useAppStore((state) => state.executePlan);
  const pauseMission = useAppStore((state) => state.pauseMission);
  const resumeMission = useAppStore((state) => state.resumeMission);
  const stopMission = useAppStore((state) => state.stopMission);

  const recognitionRef = useRef<SpeechRecognition | null>(null);
  const [voiceState, setVoiceState] = useState<"idle" | "listening" | "unsupported">("idle");
  const [voiceMessage, setVoiceMessage] = useState("可直接口述任务。");
  const [selectedTemplate, setSelectedTemplate] = useState("");
  const [scenarios, setScenarios] = useState<DashboardMap[]>([]);
  const [simulationScenarios, setSimulationScenarios] = useState<DashboardMap[]>([]);
  const [selectedSimulationScenario, setSelectedSimulationScenario] = useState("hospital-emergency");
  const [simulationState, setSimulationState] = useState<DashboardMap>({});
  const [simulationTick, setSimulationTick] = useState<DashboardMap>({});
  const [simulationDdsEvents, setSimulationDdsEvents] = useState<DashboardMap[]>([]);
  const [runtimeProfile, setRuntimeProfile] = useState<DashboardMap>({});
  const [runtimeTopics, setRuntimeTopics] = useState<DashboardMap[]>([]);
  const [runtimeResult, setRuntimeResult] = useState<DashboardMap>({});
  const [runtimeRunning, setRuntimeRunning] = useState(false);
  const [faultType, setFaultType] = useState("DEVICE_OFFLINE");
  const [faultTarget, setFaultTarget] = useState("UAV-CQ-007");
  const [reportMarkdown, setReportMarkdown] = useState("");
  const [experimentError, setExperimentError] = useState("");
  const lastAction = useAppStore(state => state.lastAction);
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
        setSelectedSimulationScenario(asText(items[0].scenarioId, "hospital-emergency"));
      }
    }).catch(() => setSimulationScenarios([]));
    backend.simulationState().then((data) => {
      setSimulationState(data);
      setSimulationDdsEvents(asList(data.recentDdsMessages));
    }).catch(() => setSimulationState({}));
    backend.runtimeProfile().then((data) => setRuntimeProfile(data)).catch(() => setRuntimeProfile({}));
    backend.runtimeTopics().then((data) => setRuntimeTopics(data.topics ?? [])).catch(() => setRuntimeTopics([]));
  }, [view, planResult?.missionId, selectedSimulationScenario]);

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
    setSelectedTemplate(asText(scenario.scenarioId, ""));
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

  const startSimulation = async () => {
    const state = await backend.startSimulation(selectedSimulationScenario || "hospital-emergency");
    setSimulationState(state);
    setSimulationTick(asMap(state.lastTickResult));
    setSimulationDdsEvents(asList(state.recentDdsMessages));
  };

  const tickSimulation = async () => {
    const result = await backend.tickSimulation();
    setSimulationTick(result);
    await refreshSimulation();
  };

  const stopSimulation = async () => {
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

  if (view === "task") return (
    <div className="stackPage courseWorkbench">
      <header className="coursePageHeading"><span className="eyebrow">Z-LINK / MISSION WORKSPACE</span><h1>协同任务</h1><p>一句意图，从任务契约到有据可查的路线决策。</p></header>
        <MissionInputPanel
          inputText={inputText}
          setInputText={setInputText}
          selectedTemplate={selectedTemplate}
          setSelectedTemplate={setSelectedTemplate}
          onVoice={startVoiceInput}
          voiceState={voiceState}
          voiceMessage={voiceMessage}
          onAnalyze={() => void analyzeAndPlan()}
          onExecute={() => void executePlan()}
          loading={loading}
          executing={executing}
          hasPlan={Boolean(planResult)}
        />

      <p className="taskFeedback" role="status">{lastAction || "输入任务后生成方案；下方六步对应作业图的核心链路。"}</p>
      <MissionWalkthrough />
      <details className="cardPanel technicalDetails"><summary>任务产物与执行记录</summary><p>执行状态：{asText(planResult?.executionStatus, "尚未执行")}</p><pre>{JSON.stringify({ executionTimeline: planResult?.executionTimeline, compileStatus: planResult?.compileStatus, dslFilePath: planResult?.dslFilePath, javaCode: planResult?.javaCode }, null, 2)}</pre><JsonInspector value={planResult} title="完整接口响应（调试）" /></details>
    </div>
  );
  return <div className="stackPage courseExperiments">
    <header className="coursePageHeading"><span className="eyebrow">F06 · M06 / EXPERIMENTS</span><h1>实验与评估</h1><p>对照 baseline、观察故障后的重规划，再检查策略优化结果。实验结果按当前后端响应展示。</p></header>
    {experimentError && <p role="alert" className="sourceNote">实验失败：{experimentError}</p>}
    <PolicyPage />
    <details className="cardPanel technicalDetails"><summary>场景库：载入场景并生成方案</summary><div className="scenarioGrid">{scenarios.map(scenario => <ScenarioCard key={asText(scenario.scenarioId)} scenario={scenario} onRun={s => runAction(() => runScenario(s))} />)}</div>{!scenarios.length && <p>未获取到场景库。</p>}</details>
    <details className="cardPanel technicalDetails"><summary>动态实验：虚拟交通与本地 TCP 协同</summary><p className="sourceNote">虚拟交通与本地 runtime 是独立实验；runtime 使用内置任务，不是上方用户任务的实际设备执行。固定演示评估值不作为实测结论。</p>
      <VirtualTrafficSimulationPanel
        scenarios={simulationScenarios}
        state={simulationState}
        tickResult={simulationTick}
        ddsEvents={simulationDdsEvents}
        selectedScenario={selectedSimulationScenario}
        setSelectedScenario={setSelectedSimulationScenario}
        onStart={() => runAction(startSimulation)}
        onTick={() => runAction(tickSimulation)}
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
