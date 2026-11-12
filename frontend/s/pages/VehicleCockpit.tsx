import { useMemo, useRef, useState } from "react";
import { applyTripOrigin, MissionMap, type NavigationSummary } from "../components/MissionMap";
import { useAppStore } from "../store/useAppStore";
import { asList, asMap, asText } from "./pageData";

function measure(value: unknown, digits = 0) {
  return typeof value === "number" && Number.isFinite(value) ? value.toFixed(digits) : "—";
}

export function VehicleCockpit({ onVoice, voiceMessage, voiceState, onTaskSubmit }: {
  onVoice: () => void; voiceMessage: string; voiceState: string; onTaskSubmit?: () => Promise<{lat:number;lng:number;accuracy?:number}|void>;
}) {
  const input = useAppStore(s => s.inputText);
  const setInput = useAppStore(s => s.setInputText);
  const plan = useAppStore(s => s.planResult);
  const loading = useAppStore(s => s.loading);
  const executing = useAppStore(s => s.executing);
  const analyze = useAppStore(s => s.analyzeAndPlan);
  const execute = useAppStore(s => s.executePlan);
  const feedback = useAppStore(s => s.lastAction);
  const [detailsOpen, setDetailsOpen] = useState(false);
  const [submitting,setSubmitting]=useState(false);
  const [submitError,setSubmitError]=useState("");
  const submittingRef=useRef(false);
  const trace = asMap(plan?.dashboardTrace);
  const collaboration = asMap(plan?.collaboration);
  const final = asMap(collaboration.finalDecision);
  const resolution = asMap(trace.conflictResolution);
  const accepted = asMap(resolution.acceptedSuggestion);
  const advice = asList(trace.allAgentSuggestions).length
    ? asList(trace.allAgentSuggestions) : asList(collaboration.deviceAdvice);
  const route = trace.finalRoute ?? accepted.route ?? final.route;
  const destination = plan?.mapOverlay?.destination?.label;
  const risk = accepted.riskScore ?? final.riskScore;
  const replanned = trace.replanningTriggered ?? resolution.whetherReplanningTriggered;
  const isMock = plan?.responseSource === "mock-fallback" || plan?.responseSource === "mock-forced";
  const changed = Boolean(plan && plan.originalInput !== input);
  const canPreview = Boolean(plan && route && !changed && !loading && !executing && !submitting && !submitError);
  const explanation = final.passengerExplanation ?? final.reason ?? trace.routeSelectionReason;

  const [currentOrigin,setCurrentOrigin]=useState<{lat:number;lng:number;accuracy?:number}|null>(null);
  const [navigationSummary,setNavigationSummary]=useState<NavigationSummary|null>(null);
  const contract=asMap(trace.dslTaskContract ?? plan?.structuredDsl);
  const target=asText(contract.target ?? contract.destination,destination ?? "");
  const urgency=/HIGH|URGENT|EMERGENCY/.test(asText(contract.priority))?"紧急":"普通";
  const mapOverlay=useMemo(()=>{
    if(!plan?.mapOverlay)return null;
    const base={...plan.mapOverlay,destination:{...plan.mapOverlay.destination,label:target||plan.mapOverlay.destination.label}};
    return currentOrigin?applyTripOrigin(base,currentOrigin):base;
  },[plan?.mapOverlay,currentOrigin,target]);
  const submitTask=async()=>{
    if(submittingRef.current)return;
    submittingRef.current=true;setSubmitting(true);setSubmitError("");setNavigationSummary(null);
    try{if(onTaskSubmit){const origin=await onTaskSubmit();if(origin)setCurrentOrigin(origin);}else await analyze();}
    catch(error){setCurrentOrigin(null);setNavigationSummary(null);setSubmitError(error instanceof Error?error.message:String(error));}
    finally{submittingRef.current=false;setSubmitting(false);}
  };
  return <div className="vehicleCockpit">
    <section className="journeyMap" aria-label="行程地图">
      {plan ? <MissionMap overlay={changed||isMock||submitError?null:mapOverlay} presentation="vehicle" urgency={urgency} onRouteSummary={setNavigationSummary}/> : <div className="navigationWelcome"><h1>设置目的地，开启下一程</h1><p>在右侧输入目的地与通行偏好。</p></div>}
      <div className="journeyMapLabel"><span className="connectionDot"/>{plan ? "路线方案" : "行程待规划"}<small>{isMock ? "离线示例" : "软件验证环境"}</small></div>
    </section>

    <aside className="journeyPanel" aria-label="行程规划">
      <div className="journeyPanelScroll">
    {submitError && <p role="alert" className="journeyNotice">{submitError}。请检查浏览器的位置权限和系统定位服务，然后重新提交。</p>}

      <div className="journeyPanelTitle"><span className="eyebrow">YOUR NEXT JOURNEY</span><h1>这一程，怎么走？</h1></div>
      <details className="journeyEditor" key={plan?.missionId ?? "draft"} open={!plan || changed}>
      <summary>{plan ? "调整任务" : "出行需求"}</summary>
      <form onSubmit={event => { event.preventDefault(); if (input.trim() && !loading && !executing && !submitting) void submitTask(); }}>
        <label htmlFor="journey-intent">描述目的地、时效和安全偏好</label>
        <textarea id="journey-intent" value={input} disabled={executing || submitting} onChange={event => setInput(event.target.value)} placeholder="例如：去医院，优先安全，避开拥堵" />
        <div className="journeyInputActions"><button type="button" className="ghostButton" disabled={executing || submitting} onClick={onVoice} aria-label="语音输入">{voiceState === "listening" ? "正在聆听…" : "语音输入"}</button><button type="submit" disabled={submitting || loading || executing || !input.trim()}>{submitting ? "正在定位与规划…" : loading ? "正在规划…" : onTaskSubmit ? "定位并生成 DSL，启动场景" : "规划路线"}</button></div>
        {voiceMessage && voiceMessage !== "可直接口述任务。" && <small role="status">{voiceMessage}</small>}
      </form>
      </details>

      <section className="journeyRoute" aria-label="当前路线方案">
        <div className="journeySectionTitle"><h2>{destination || "路线方案"}</h2><span>{plan ? navigationSummary ? "路线已生成" : "任务已解析" : "等待规划"}</span></div>
        {plan ? <>
          <div className="journeyMetrics"><div><strong>{navigationSummary ? Math.ceil(navigationSummary.time/60) : "—"}</strong><small>{navigationSummary?.arrivalTime ? `预计 ${navigationSummary.arrivalTime} 到达` : "预计分钟"}</small></div><div><strong>{navigationSummary ? (navigationSummary.distance/1000).toFixed(1) : "—"}</strong><small>公里</small></div></div>
          <p>已识别目的地：{target} · 紧急程度：{urgency}</p><p className="journeyRouteReason">{typeof explanation === "string" && /[\u4e00-\u9fff]/.test(explanation) ? explanation : advice.length ? `已收到 ${advice.length} 条协同建议，可查看完整路线选择依据。` : "方案已生成，可查看路线与协同详情。"}</p>
          <div className="journeyTags"><span>{typeof risk === "number" && Number.isFinite(risk) ? risk > .55 ? "注意路线风险" : risk > .32 ? "留意通行条件" : "风险评估较低" : "风险待评估"}</span>{replanned === true && <span>路线已重新规划</span>}</div>
          {isMock && <p className="journeyNotice" role="status">当前为离线示例方案。</p>}
          {changed && <p className="journeyNotice" role="status">需求已更改，请重新规划路线。</p>}
          {plan.executionStatus && <p className="journeyExecutionStatus">{plan.executionStatus === "SIMULATED_EXECUTION_COMPLETED" ? "行程预览已完成" : `预览状态：${plan.executionStatus}`}</p>}
        </> : <p className="journeyMuted">路线生成后，查看预计用时、距离和协同建议。</p>}
      </section>
      <p className="journeyFeedback" role="status">{submitting ? "正在获取本次定位并生成路线…" : loading ? "正在结合出行偏好规划路线…" : executing ? "正在启动行程预览…" : feedback.includes("失败") ? "操作暂未成功，请稍后重试。" : plan ? navigationSummary ? "路线方案已就绪" : "任务已解析；路线距离和预计用时尚未获取，请查看地图查询状态。" : "准备好后，为你规划路线。"}</p>
      </div>
      <div className="journeyActionDock">
        {plan && <button className="startJourneyButton" disabled={!canPreview} onClick={() => void execute()}>{executing ? "正在启动预览…" : "开始行程预览"}</button>}
        <p className="journeyEnvironment">行程预览使用后端执行仿真。</p>
      </div>
    </aside>

    <section className="journeyAwareness" aria-label="协同提醒">
      <div className="journeySectionTitle"><div><span className="eyebrow">CONNECTED AWARENESS</span><h2>多一份感知，从容向前</h2></div><button className="ghostButton" onClick={() => setDetailsOpen(!detailsOpen)} aria-expanded={detailsOpen}>查看消息明细、冲突与决策依据</button></div>
      <div className="awarenessItems">{advice.length ? advice.slice(0, 3).map((item, index) => <article key={index}><span className="awarenessIcon">{asText(item.nodeId ?? item.sourceId, "").includes("UAV") ? "空" : asText(item.nodeId ?? item.sourceId, "").includes("RSU") ? "路" : "车"}</span><div><strong>{asText(item.role ?? item.nodeId ?? item.sourceId, "协同节点")}</strong><p>{asText(item.advice ?? item.reason, "本次响应未提供建议说明")}</p></div></article>) : <p className="journeyMuted">{plan ? "本次方案没有提供设备建议。" : "规划行程后，在这里查看周边设备提供的路况与路线建议。"}</p>}</div>
    </section>

    {detailsOpen && <section className="journeyDetails cardPanel" aria-label="协同详情">
      <div className="panelHeader"><h2>路线与协同详情</h2><button className="ghostButton" onClick={() => setDetailsOpen(false)}>收起详情</button></div>
      <p>方案来源：{plan?.responseSource === "remote" ? "后端服务" : isMock ? "前端示例数据" : "尚未记录"} · {plan?.missionId ?? "暂无行程"}</p>
      <p>路线标识：{asText(route, "未提供")} · 风险评估：{measure(risk, 2)}</p>
      <p>{asText(explanation, "本次未提供路线解释")}</p>
      {advice.map((item, index) => <details key={index}><summary>{asText(item.nodeId ?? item.sourceId, "协同节点")} · {asText(item.route)}</summary><pre>{JSON.stringify(item, null, 2)}</pre></details>)}
      <details><summary>冲突处理与重规划依据</summary><pre>{JSON.stringify({ resolution, timeline: trace.replanningTimeline }, null, 2)}</pre></details>
      <details><summary>任务契约、消息与执行记录</summary><pre>{JSON.stringify({ dsl: plan?.dslPreview, contract: trace.dslTaskContract ?? plan?.structuredDsl, messages: trace.ddsTimeline ?? plan?.ddsSimulation, execution: plan?.executionTimeline }, null, 2)}</pre></details>
    </section>}
  </div>;
}

