import {useEffect,useState} from 'react';
import {displayValue,obj,text} from '../lib/topicMessages';
import type {Event} from '../lib/topicMessages';
import {describeSceneFacts} from '../lib/describeSceneFacts';
const labels:Record<string,string>={tick:'Tick',phase:'感知/执行阶段',missionStatus:'执行状态',route:'建议/执行路线',observedRoute:'观测路线',affectedRoute:'受影响路线',roadEdgeId:'所在道路编号',positionNode:'所在节点',intersection:'路口',signalPhase:'灯态',signalSecondsRemaining:'剩余秒数',road_event:'道路事件',controlledEdges:'受控道路编号',congestionLevel:'拥堵系数',riskScore:'风险系数',affectedRiskScore:'受影响道路风险',queueLengthM:'模拟队列（米）',queueEstimationModel:'队列估算方式',followingRisk:'跟车风险',explanation:'说明',recommendation:'协同建议',reason:'触发原因',lat:'纬度',lng:'经度',estimatedMinutes:'预计分钟',confidence:'模拟证据置信度',observationMode:'观测方式'};
Object.assign(labels,{speedMps:'速度（米/秒）',totalTravelMeters:'累计行驶（米）',currentRoadName:'当前道路',positionLabel:'当前位置',deviceStatus:'设备运动状态',observationRoadIds:'无人机观测道路编号',recommendedRoadNames:'建议路线经过道路'});
export function SceneMessageContent({event}:{event:Event}){
 const p=obj(event.payload),context=obj(p.sceneContext),roads=Array.isArray(p.roadEvidence)?p.roadEvidence.map(obj):[];
 return <div className="sceneMessageContent">
 {describeSceneFacts(text(event.topic),event)&&<p className="sceneConcreteFacts"><strong>{describeSceneFacts(text(event.topic),event)}</strong></p>}
 {Object.keys(context).length>0&&<p className="scenePayloadContext">路况快照 Tick {text(context.tick)} · 仿真 {text(context.simulatedSeconds)} 秒 · {text(context.origin)} → {text(context.destination)} · 项目模拟交通状态</p>}
 <dl className="payloadFieldList">{Object.entries(p).filter(([key])=>!['sceneContext','roadEvidence'].includes(key)).map(([key,value])=><div key={key}><dt>{labels[key]||key}<code>{key}</code></dt><dd>{displayValue(value)||'空值'}</dd></div>)}</dl>
 {roads.length>0?<div className="messageRoadEvidence"><strong>本条消息对应路况 · {roads.length} 条道路</strong><div className="evidenceTableScroll"><table><thead><tr><th>道路 / 编号</th><th>拥堵 / 风险</th><th>模拟事件与信号灯</th></tr></thead><tbody>{roads.map((road,index)=><tr key={`${text(road.edgeId)}-${index}`} data-evidence-edge={text(road.edgeId)}><td><b>{text(road.roadName)}</b><code>{text(road.edgeId)}</code><small>{text(road.fromPlace)} → {text(road.toPlace)}</small></td><td>{Math.round(Number(road.congestionLevel)*100)}% / {Math.round(Number(road.riskScore)*100)}%</td><td>{text(road.event)||'无事件'}{(Array.isArray(road.signals)?road.signals.map(obj):[]).map(signal=><small key={text(signal.signalId)}>{text(signal.intersectionName)} · {displayValue(signal.phase)} · {text(signal.secondsRemaining)} 秒</small>)}</td></tr>)}</tbody></table></div></div>:<p className="topicModeNote">此记录未附带道路观测，不用当前路况补造历史证据。</p>}
 </div>;
}

export function SceneMessageDetails({event,receipts,initialOpen=false}:{event:Event;receipts:Event[];initialOpen?:boolean}){
 const [open,setOpen]=useState(initialOpen);
 useEffect(()=>setOpen(initialOpen),[initialOpen]);
 return <details open={open} onToggle={e=>setOpen(e.currentTarget.open)}><summary>具体载荷与对应路况</summary>{open&&<><SceneMessageContent event={event}/><details><summary>原始发布 / 订阅记录</summary><pre>{JSON.stringify({publication:event,deliveries:receipts},null,2)}</pre></details></>}</details>;
}
