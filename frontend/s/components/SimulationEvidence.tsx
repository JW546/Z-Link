import { useState } from "react";
import { isReceive, publisher, text } from "../lib/topicMessages";
type RecordValue = Record<string, unknown>;
export function SimulationEvidence({events,state,tickResult}:{events:RecordValue[];state:RecordValue;tickResult:RecordValue}) {
 const [filter,setFilter]=useState('all');
 const [query,setQuery]=useState('');
 const [selected,setSelected]=useState<RecordValue>();
 const sent=events.filter(event=>text(event.operation).toUpperCase()==='PUBLISH');
 const receipts=events.filter(isReceive);
 const delivered=receipts.filter(event=>text(event.status)==='DELIVERED');
 const rows=events.filter(event=>(filter==='all'||(filter==='send'?text(event.operation).toUpperCase()==='PUBLISH':isReceive(event)))&&JSON.stringify(event).toLowerCase().includes(query.toLowerCase())).slice(-100).reverse();
 const devices = (state.world as RecordValue|undefined)?.devices;
 const decision=(tickResult.finalDecision??(state.lastTickResult as RecordValue|undefined)?.finalDecision??{}) as RecordValue;
 return <section className="labEvidence" aria-label="运行证据台">
  <div className="labMetrics"><article><span>仿真设备</span><strong>{Array.isArray(devices)?devices.length:'—'}</strong><small>当前场景快照</small></article><article><span>已记录发布</span><strong>{sent.length}<em>条</em></strong><small>实际 PUBLISH 事件</small></article><article><span>已确认投递</span><strong>{delivered.length}<em>次</em></strong><small>仅统计 DELIVERED 回执</small></article><article><span>决策路线</span><strong className="labRoute">{text(decision.route)||'等待决策'}</strong><small>由本次仿真服务返回</small></article></div>
  <header className="labEvidenceHeader"><div><span className="labStep">03 / EVIDENCE</span><h2>消息证据台</h2><p>从发布到接收，核查真正发生的每一次交互。</p></div><span className="labCount">{events.length} 条保留记录</span></header>
  <div className="labEvidenceToolbar"><div role="group" aria-label="消息方向">{[['all','全部事件'],['send','发布'],['receive','接收回执']].map(([value,label])=><button key={value} aria-pressed={filter===value} onClick={()=>setFilter(value)}>{label}</button>)}</div><input aria-label="搜索消息" placeholder="搜索设备、Topic 或消息 ID…" value={query} onChange={event=>setQuery(event.target.value)}/></div>
  <div className="labEvidenceBody"><div className="labTableScroll"><table><thead><tr><th>时间步</th><th>方向</th><th>设备</th><th>Topic</th><th>状态</th></tr></thead><tbody>{rows.map((event,index)=><tr key={index} onClick={()=>setSelected(event)} className={selected===event?'selected':''}><td>T{text(event.tick)}</td><td><span className={isReceive(event)?'labReceive':'labPublish'}>{isReceive(event)?'接收':'发布'}</span></td><td><button className="labEventButton" onClick={()=>setSelected(event)} aria-label={`查看消息 ${text(event.messageId)||index}`}>{isReceive(event)?text(event.subscriberId):publisher(event)||'未记录'}</button></td><td>{text(event.topic)||'未记录'}</td><td>{text(event.status)||'未记录'}</td></tr>)}</tbody></table>{!rows.length&&<div className="labEmpty"><span>⌁</span><strong>{events.length?'没有匹配的消息':'等待第一条消息'}</strong><p>载入场景并推进仿真后，这里将展示后端返回的实际记录。</p></div>}</div><aside className="labMessageInspector"><span className="labStep">MESSAGE INSPECTOR</span><h3>{selected?'消息原文':'选择一条消息'}</h3><p>发布与接收分别记录。没有回执，不能视为已收到。</p>{selected?<pre>{JSON.stringify(selected,null,2)}</pre>:<div className="labInspectorPlaceholder">点击左侧设备名称<br/>检查消息 ID、载荷与投递状态</div>}</aside></div>
  {events.length>100&&<small>表格显示筛选结果中最近 100 条；完整记录可在下方 JSON 中检查。</small>}
 </section>;
}
