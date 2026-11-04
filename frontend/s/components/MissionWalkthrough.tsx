import { useState } from "react";
import { Link } from "react-router-dom";
import { useAppStore } from "../store/useAppStore";
import { asList, asMap, asText } from "../pages/pageData";
import { MissionMap } from "./MissionMap";

const stages = [
 ["自然语言意图", "F01 · M01", "说明任务目标、目的地和安全约束。"],
 ["DSL 任务契约", "F01 · M01", "把意图整理为设备可消费的结构化任务契约。"],
 ["IDL / DDS 通信", "F02 · M02", "核对消息类型、发布者、订阅者和消息证据。"],
 ["多设备建议", "F03 · M03", "查看各设备提供的建议与依据。"],
 ["冲突与重规划", "F04 · M04", "说明建议为何冲突、如何采纳与拒绝，以及是否触发重规划。"],
 ["路线解释", "F05 · M05", "用路线与证据解释决策，再到实验页比较策略。"]
];

export function MissionWalkthrough() {
 const plan = useAppStore(s => s.planResult);
 const parse = useAppStore(s => s.parseResult);
 const [active, setActive] = useState(0);
 const trace = asMap(plan?.dashboardTrace);
 const collaboration = asMap(plan?.collaboration);
 const resolution = asMap(trace.conflictResolution);
 const detection = asMap(trace.conflictDetection);
 const final = asMap(collaboration.finalDecision);
 const accepted = asMap(resolution.acceptedSuggestion);
 const contract = trace.dslTaskContract ?? plan?.structuredDsl ?? plan?.platformPlan?.structuredDsl;
 const messages = asList(trace.ddsTimeline).length ? asList(trace.ddsTimeline) : asList(plan?.ddsSimulation);
 const advice = asList(trace.allAgentSuggestions).length ? asList(trace.allAgentSuggestions) : asList(collaboration.deviceAdvice);
 const rejected = asList(trace.rejectedRoutes).length ? asList(trace.rejectedRoutes) : asList(resolution.rejectedSuggestions);
 const replan = trace.replanningTriggered ?? resolution.whetherReplanningTriggered;
 const source = plan?.responseSource;
 return <section className="walkthrough cardPanel" aria-label="核心协同链路">
  <div className="panelHeader"><div><span className="eyebrow">Intent → Contract → Collaboration → Decision</span><h2>沿一条任务，讲清整个系统</h2></div>
   <span className="softBadge">{plan?.missionId ?? "等待输入"}</span>
  </div>
  {plan && <p className="sourceNote" role="status">{source === "mock-fallback" ? "模拟回退：本次方案使用前端示例数据。" : source === "mock-forced" ? "强制模拟：本次方案使用前端示例数据。" : source === "remote" ? "本次方案来自后端 API；通信实现与设备验证状态须另行核对。" : "本次方案的数据来源未记录，请重新生成后核对。"}</p>}
  <div className="missionStages" role="tablist" aria-label="任务讲解步骤">
   {stages.map(([label, code], i) => <button key={label} id={`stage-${i}`} role="tab" aria-selected={active === i} aria-controls="stage-content" className={active === i ? "missionStage active" : "missionStage"} onClick={() => setActive(i)}>
    <span>{String(i+1).padStart(2,"0")}</span><strong>{label}</strong><small>{code}</small>
   </button>)}
  </div>
  <div id="stage-content" className="stageContent" role="tabpanel" aria-labelledby={`stage-${active}`}>
   <div className="stageHeading"><div><span className="eyebrow">{stages[active][1]}</span><h3>{stages[active][0]}</h3><p>{stages[active][2]}</p></div><small>{active+1} / 6</small></div>
   {!plan ? <div className="emptyPanel"><h3>尚未生成任务</h3><p>在上方输入自然语言并生成方案，再依次查看各环节证据。步骤编号表示讲解顺序，不表示执行进度。</p></div> : <>
    {active === 0 && <><blockquote className="intentQuote">{plan.originalInput ?? plan.platformPlan?.input ?? "原始输入未记录"}</blockquote><p>{parse?.intentSummary ?? asText(asMap(trace.parsedIntent).intentSummary, "本次响应未提供意图摘要")}</p><div className="detailGridPanel">{parse?.entities.map(e => <article key={e.name}><span>{e.name}</span><strong>{e.value}</strong></article>)}</div><p className="supportText">解析摘要用于辅助观察；可执行语义以 DSL 契约及其校验结果为准。</p></>}
    {active === 1 && <><pre>{plan.dslPreview || "本次响应未提供 DSL 文本"}</pre><details><summary>结构化契约与编译状态</summary><p>{plan.compileStatus}</p><pre>{JSON.stringify(contract ?? {},null,2)}</pre></details></>}
    {active === 2 && <><div className="detailGridPanel"><article><span>订阅主题</span><strong>{plan.subscribeTopics?.length ?? 0}</strong></article><article><span>发布主题</span><strong>{plan.publishTopics?.length ?? 0}</strong></article><article><span>响应中的消息记录</span><strong>{messages.length}</strong></article></div><div className="evidenceList">{messages.slice(0,8).map((m,i) => <article key={i}><strong>{asText(m.topic ?? m.phase)}</strong><span>{asText(m.sourceId ?? m.actor)}</span><p>{asText(m.message ?? asMap(m.payload).explanation ?? asMap(m.payload).route)}</p></article>)}</div>{!messages.length && <p>本次响应未提供消息证据。</p>}<Link to="/topics">查看通信类型、主题与设备 →</Link></>}
    {active === 3 && <><div className="evidenceList">{advice.map((a,i) => <article key={i}><strong>{asText(a.nodeId ?? a.sourceId)}</strong><span>{asText(a.route)}</span><p>{asText(a.advice ?? a.reason)}</p><small>风险 {asText(a.riskScore)} · 置信度 {asText(a.confidence)} · 延迟 {asText(a.latencyMs)} ms</small></article>)}</div>{!advice.length && <p>本次响应未提供多设备建议，不代表设备已完成协同。</p>}</>}
    {active === 4 && <><div className="detailGridPanel"><article><span>冲突类型</span><strong>{asText(detection.conflictType ?? resolution.conflictType, "未提供检测结果")}</strong></article><article><span>重规划</span><strong>{replan === true ? "已触发重规划" : replan === false ? "未触发重规划" : "未提供重规划结果"}</strong></article><article><span>采纳路线</span><strong>{asText(accepted.route,"未提供")}</strong></article></div><p>{asText(resolution.decisionReason,"本次响应未提供消解依据")}</p><div className="evidenceList">{rejected.map((r,i) => <article key={i}><strong>{asText(r.route)}</strong><p>{asText(r.rejectionReason ?? r.reason)}</p></article>)}</div><details><summary>重规划时间线与完整消解证据</summary><pre>{JSON.stringify({ resolution, timeline: trace.replanningTimeline },null,2)}</pre></details></>}
    {active === 5 && <><div className="decisionSummary"><span className="eyebrow">Selected Route</span><h2>{asText(trace.finalRoute ?? accepted.route ?? final.route,"本次未提供最终路线")}</h2><p>{asText(trace.routeSelectionReason ?? final.reason ?? resolution.decisionReason,"本次响应未提供路线解释")}</p></div><MissionMap overlay={plan.mapOverlay}/><p className="supportText">路线为当前响应的观察结果；执行回放和本地 runtime 实验分别在对应入口操作。</p><Link to="/policy">继续 F06 · M06：实验与评估 →</Link></>}
   </>}
  </div>
  <div className="walkthroughFooter"><small>与作业图对应：F 功能编号 / M 模块编号</small><div><button className="ghostButton" disabled={active===0} onClick={() => setActive(active-1)}>上一步</button><button className="ghostButton" disabled={active===5} onClick={() => setActive(active+1)}>下一步</button></div></div>
 </section>;
}
