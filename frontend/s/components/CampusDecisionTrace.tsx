import {useState} from 'react';
type Row=Record<string,unknown>;
const obj=(v:unknown):Row=>v&&typeof v==='object'?v as Row:{};
const rows=(v:unknown):Row[]=>Array.isArray(v)?v as Row[]:[];
export function CampusDecisionTrace({decision,events}:{decision:Row;events:Row[]}){
 const [selected,setSelected]=useState('');
 const trace=obj(decision.decisionTrace),before=obj(trace.knowledgeBefore),after=obj(trace.knowledgeAfter),execution=obj(trace.execution);
 const ids=Array.isArray(trace.evidenceIds)?trace.evidenceIds as string[]:[];
 const changes=Object.entries(after).filter(([edge,value])=>obj(value).riskScore!==obj(before[edge]).riskScore||obj(value).congestionLevel!==obj(before[edge]).congestionLevel)
  .sort(([a,va],[b,vb])=>Math.abs(Number(obj(vb).riskScore)-Number(obj(before[b]).riskScore??.15))-Math.abs(Number(obj(va).riskScore)-Number(obj(before[a]).riskScore??.15)));
 const selectedEvent=events.find(event=>event.messageId===selected&&event.operation==='SUBSCRIBE'&&event.subscriberId==='CAR-CQ-001');
 return <section className="campusDecisionTrace" aria-label="校园设备决策追踪"><span className="labStep">LOCAL KNOWLEDGE / CAR-CQ-001</span><h3>信息如何改变路线</h3>
 {!Object.keys(trace).length?<p>推进校园仿真后展示实际认知、候选计算与执行回执。</p>:<>
 <article><b>01 接收与认知</b><p>投递模式 {String(trace.communicationMode)} · 已知 {Object.keys(after).length} 条道路 · 本次采用 {ids.length} 条证据</p>
 {changes.slice(0,4).map(([edge,value])=><div key={edge} className="campusKnowledgeChange"><strong>{edge}</strong><p>{!before[edge]&&Number(obj(value).riskScore)===.15?'新观测确认先验：风险 0.15':<>风险 {Number(obj(before[edge]).riskScore??.15).toFixed(2)} → {Number(obj(value).riskScore).toFixed(2)}{!before[edge]?'（原为先验）':''}</>}</p><small>观测 Tick {String(obj(value).observedTick)} · 来源 {String(obj(value).sourceId)}</small><button className="ghostButton" onClick={()=>setSelected(String(obj(value).messageId))}>核查消息 {String(obj(value).messageId).slice(0,8)}</button></div>)}
 {!changes.length&&<p>本 tick 道路估计未发生数值变化，未补造认知变化。</p>}</article>
 <article><b>02 候选路线与决定</b><p>{String(trace.previousRoute)} → {String(trace.route)}</p><code>{String(trace.decisionId)}</code><details><summary>展开实际候选评分</summary><table><thead><tr><th>候选</th><th>风险</th><th>评分</th><th>安全约束</th></tr></thead><tbody>{rows(trace.candidateScores).map(row=><tr key={String(row.routeId)}><td>{String(row.routeId)}</td><td>{Number(row.safetyRisk).toFixed(2)}</td><td>{Number(row.score).toFixed(2)}</td><td>{row.rejectedBySafetyConstraint?'排除':'通过'}</td></tr>)}</tbody></table></details></article>
 <article><b>03 实际执行回执</b><p>路线 {String(execution.route)} · {String(execution.missionStatus)}</p><small>所在道路 {String(execution.roadEdgeId||'路口')} · 节点 {String(execution.roadNodeId)}</small><code>引用决策 {String(execution.decisionId)}</code><small>消息 {String(execution.messageId)}</small></article>
 <details open={!!selected}><summary>证据消息与认知快照</summary>{selected&&<p>{selectedEvent?'已找到自车实际接收记录。':'该消息不在当前保留窗口，完整对照报告可查；此处不补造接收记录。'}</p>}<pre>{JSON.stringify({selectedReceipt:selectedEvent,trace},null,2)}</pre></details>
 </>}
 </section>;
}
