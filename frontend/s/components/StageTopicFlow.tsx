import {describeTopicBatch} from '../lib/describeTopicBatch';
import {describeSceneFacts} from '../lib/describeSceneFacts';
import {PublishedPayloadExplanation} from './PublishedPayloadExplanation';
import {createPortal} from 'react-dom';
import {useEffect,useState} from 'react';
import type {ReactNode} from 'react';
import type {SimulationStage,SceneRecord} from '../lib/simulationStage';
import {text,obj,isReceive,publisher,sameMessage,summary,topicNames} from '../lib/topicMessages';
import {SceneMessageContent,SceneMessageDetails} from './SceneMessageContent';
function StageTickGroup({tick,published,delivered,initialOpen,children}:{tick:number;published:number;delivered:number;initialOpen:boolean;children:ReactNode}){
 const [open,setOpen]=useState(initialOpen);
 return <details className="stageTickGroup" open={open} onToggle={event=>setOpen(event.currentTarget.open)}><summary>Tick {tick} · 发布 {published} · 投递 {delivered}</summary>{open&&children}</details>;
}
export function StageTopicFlow({stage,currentTick,topicFilter,setTopicFilter,controls}:{stage:SimulationStage;currentTick:number;topicFilter:string;setTopicFilter:(value:string)=>void;controls:ReactNode}){
 const [wide,setWide]=useState(false);
 useEffect(()=>{if(!wide)return;const close=(event:KeyboardEvent)=>{if(event.key==='Escape')setWide(false);};window.addEventListener('keydown',close);return()=>window.removeEventListener('keydown',close);},[wide]);
 const events=stage.frames.flatMap(frame=>frame.events),sent=events.filter(event=>text(event.operation).toUpperCase()==='PUBLISH'),received=events.filter(isReceive);
 const topics=[...new Set(events.map(event=>text(event.topic)))];
 const status={RUNNING:'推进中',COMPLETED:'已完成',ARRIVED:'到达后结束',FAILED:'部分失败，保留已完成记录'}[stage.status];
 const tickEvidence=(records:SceneRecord[])=>{
  const roads=records.flatMap(event=>Array.isArray(obj(event.payload).roadEvidence)?(obj(event.payload).roadEvidence as SceneRecord[]):[]);
  const affected=[...new Set(roads.filter(road=>text(road.event)||Number(road.congestionLevel)>.65).map(road=>`${text(road.roadName)}：${text(road.event)||'模拟拥堵'}`))];
  return affected.length?affected.slice(0,3).join('；'):'该 Topic 本 tick 未报告事故或高拥堵路段';
 };
 const panel = <section className={`tickTopicFlow stageTopicFlow ${wide?'stageWide':''}`} aria-label="每 tick Topic 发布订阅过程">
 <header><div><h4>本阶段 Topic 发布 → 订阅</h4><p>阶段 {stage.id} · {stage.frames.length?`Tick ${stage.fromTick}–${stage.toTick}`:'等待首个 tick'} · {status}</p><strong>{stage.frames.length}/{stage.requestedCount} 个 tick · {topics.length} 个 Topic · 发布 {sent.length} · 投递 {received.length}</strong></div><button className="ghostButton" onClick={()=>setWide(value=>!value)}>{wide?"收起宽屏（Esc）":"宽屏查看阶段"}</button></header>
 <div className="stageAllControls">{controls}</div>
 <p className="topicModeNote">本次任务保留最近 12 个阶段；展示所选阶段全部成功 tick，按 Topic → Tick → 消息查看。路况来自发布当时的快照；仿真 DDS，非高德实时交通。地图显示 Tick {currentTick}，阶段内各 tick 的路况以消息快照为准。</p>
 {stage.toTick!==currentTick&&<p className="topicHistoryNotice">历史阶段消息；地图仍为 Tick {currentTick}，以下路况取自历史消息。</p>}
 {stage.error&&<p role="status" className="topicHistoryNotice">阶段中断：{stage.error}。已成功的 {stage.frames.length} 个 tick 记录仍可查看。</p>}
 <label className="topicFilter">讲解 Topic<select aria-label="讲解 Topic" value={topics.includes(topicFilter)?topicFilter:'all'} onChange={e=>setTopicFilter(e.target.value)}><option value="all">全部 Topic（{topics.length}）</option>{topics.map(topic=><option value={topic} key={topic}>{topicNames[topic]||`主题：${topic}`}</option>)}</select></label>
 <div className="topicFlowList">{topics.filter(topic=>!topics.includes(topicFilter)||topic===topicFilter).map(topic=>{
  const publications=sent.filter(event=>event.topic===topic),deliveries=received.filter(event=>event.topic===topic);
  const ticks=[...new Set(events.filter(event=>event.topic===topic).map(event=>Number(event.tick)))].sort((a,b)=>a-b);
  return <article className="topicFlowCard" key={topic}><header><strong>{topicNames[topic]||'消息主题'}</strong><code>{topic}</code><small>{ticks.length} 个 tick · 发布 {publications.length} · 投递 {deliveries.length}</small></header>
   <div className="topicBatchExplanation" data-topic-description={topic}><strong>这批消息在说什么</strong><p>{describeTopicBatch(topic,publications)}</p></div>
   {ticks.map((tick,index)=>{
    const publicationsAtTick=publications.filter(event=>Number(event.tick)===tick),deliveriesAtTick=deliveries.filter(event=>Number(event.tick)===tick);
    const frame=stage.frames.find(frame=>frame.tick===tick);
    return <StageTickGroup key={tick} tick={tick} published={publicationsAtTick.length} delivered={deliveriesAtTick.length} initialOpen={index===0}>
     <p className="stageRoadSummary">{tickEvidence(publicationsAtTick)}</p>
     {frame&&<small>本 tick 决策：{text(frame.decision.route)||'未记录'} · 冲突：{text(frame.conflict.conflictType)||'未记录'}</small>}
     {publicationsAtTick.map((event,i)=>{const receipts=deliveriesAtTick.filter(receipt=>sameMessage(event,receipt));return <div className="topicMessage" key={text(event.messageId)||`${tick}-${i}`}>
      <div className="topicParticipants"><span><small>发布者</small><b>{publisher(event)||'未记录'}</b></span><span aria-hidden="true">→</span><span><small>订阅投递</small>{receipts.length?receipts.map((receipt,j)=><b key={j}>{text(receipt.subscriberId)} · {receipt.status==='DELIVERED'?'已投递':text(receipt.status)||'状态未记录'}</b>):<b className="topicNoReceipt">无订阅投递记录</b>}</span></div>
      {describeSceneFacts(topic,event)&&<p className="sceneConcreteFacts"><strong>{describeSceneFacts(topic,event)}</strong></p>}
      <PublishedPayloadExplanation event={event}/>
      <details><summary>消息简要记录</summary><p>{summary(event)}</p></details><small>Tick {tick} · 消息 {text(event.messageId)||i+1} · 发布状态 {text(event.status)||'已记录发布'}</small>
      <SceneMessageDetails event={event} receipts={receipts} initialOpen={topicFilter===topic&&i===0}/>
     </div>;})}
     {deliveriesAtTick.filter(receipt=>!publicationsAtTick.some(event=>sameMessage(event,receipt))).map((event,i)=><div className="topicMessage" key={`orphan-${i}`}><p>{publisher(event)} → {text(event.subscriberId)} · {text(event.status)}</p><small>仅保留订阅记录，未补造发布。</small><SceneMessageContent event={event}/></div>)}
    </StageTickGroup>;
   })}
  </article>;
 })}{!events.length&&<p>本阶段暂无成功 tick 的消息记录。</p>}</div>
 </section>;
 return wide?createPortal(panel,document.body):panel;
}
