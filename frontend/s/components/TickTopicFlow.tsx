import {describeTopicBatch} from '../lib/describeTopicBatch';
import {describeSceneFacts} from '../lib/describeSceneFacts';
import {PublishedPayloadExplanation} from './PublishedPayloadExplanation';
import {useEffect,useState} from 'react';
import {text,summary,isReceive,publisher,sameMessage,topicNames} from '../lib/topicMessages';
import type {Event} from '../lib/topicMessages';
import type {SimulationStage} from '../lib/simulationStage';
import {StageTopicFlow} from './StageTopicFlow';
import {SceneMessageContent} from './SceneMessageContent';
export function TickTopicFlow({events,currentTick,stages=[]}:{events:Event[];currentTick:number;stages?:SimulationStage[]}){
 const [selected,setSelected]=useState('current');
 const [viewMode,setViewMode]=useState<'stage'|'tick'>('stage');
 const [stageSelection,setStageSelection]=useState('latest');
 const latestStageId=stages[stages.length-1]?.id;
 useEffect(()=>{if(latestStageId!==undefined){setViewMode('stage');setStageSelection('latest');}},[latestStageId]);
 const [topicFilter,setTopicFilter]=useState('all');
 const tick=selected==='current'?currentTick:Number(selected);
 const history=[...new Set(events.map(e=>Number(e.tick)).filter(Number.isFinite))].sort((a,b)=>b-a);
 const current=events.filter(e=>Number(e.tick)===tick);
 const publications=current.filter(e=>text(e.operation).toUpperCase()==='PUBLISH'),receipts=current.filter(isReceive);
 const topics=[...new Set(current.map(e=>text(e.topic)))];
 const selectedStage=stageSelection==='latest'?stages[stages.length-1]:stages.find(stage=>String(stage.id)===stageSelection)??stages[stages.length-1];
 const stageControls=stages.length>0?<div className="stageViewControls"><label>查看阶段<select aria-label="查看阶段" value={stageSelection} onChange={event=>{setStageSelection(event.target.value);setViewMode('stage');}}><option value="latest">跟随最新阶段</option>{stages.map(stage=><option key={stage.id} value={stage.id}>阶段 {stage.id} · Tick {stage.fromTick}–{stage.toTick}</option>)}</select></label><button className="ghostButton" onClick={()=>setViewMode(mode=>mode==='stage'?'tick':'stage')}>{viewMode==='stage'?'查看单个 Tick':'查看整个阶段'}</button></div>:null;
 if(selectedStage&&viewMode==='stage')return <StageTopicFlow stage={selectedStage} currentTick={currentTick} topicFilter={topicFilter} setTopicFilter={setTopicFilter} controls={<>{stageControls}<label>查看 Tick<select aria-label="查看 Tick" value={selected} onChange={e=>{setSelected(e.target.value);setViewMode('tick');}}><option value="current">跟随当前 Tick {currentTick}</option>{history.map(t=><option key={t} value={String(t)}>Tick {t}</option>)}</select></label></>}/>;
 return <section className="tickTopicFlow" aria-label="每 tick Topic 发布订阅过程">
  {stageControls}
  <header><div><h4>Topic 发布 → 订阅过程</h4><p>Tick {tick} · {topics.length} 个 Topic · 发布 {publications.length} · 投递 {receipts.length}</p></div><label>查看 Tick<select aria-label="查看 Tick" value={selected} onChange={e=>setSelected(e.target.value)}><option value="current">跟随当前 Tick {currentTick}</option>{history.map(t=><option key={t} value={String(t)}>Tick {t}</option>)}</select></label></header>
  {selected!=='current'&&<p className="topicHistoryNotice">历史记录 Tick {tick}；地图仍为 Tick {currentTick}，此处仅回看消息。</p>}
  <p className="topicModeNote">仿真 DDS 总线记录 · 按 Topic 归类；每条发布与实际订阅投递对应。</p>
  <label className="topicFilter">讲解 Topic<select aria-label="讲解 Topic" value={topics.includes(topicFilter)?topicFilter:"all"} onChange={e=>setTopicFilter(e.target.value)}><option value="all">全部 Topic（{topics.length}）</option>{topics.map(topic=><option value={topic} key={topic}>{topicNames[topic]||`主题：${topic}`}</option>)}</select></label>
  <div className="topicFlowList">{topics.filter(topic=>!topics.includes(topicFilter)||topicFilter===topic).map(topic=>{
   const sent=publications.filter(e=>text(e.topic)===topic),received=receipts.filter(e=>text(e.topic)===topic);
   const orphan=received.filter(r=>!sent.some(p=>sameMessage(p,r)));
   return <article className="topicFlowCard" key={topic}><header><strong>{topicNames[topic]||'消息主题'}</strong><code>{topic}</code></header>
    <div className="topicBatchExplanation" data-topic-description={topic}><strong>这批消息在说什么</strong><p>{describeTopicBatch(topic,sent)}</p></div>
    {sent.map((event,i)=>{const delivered=received.filter(r=>sameMessage(event,r));return <div className="topicMessage" key={i}>
     <div className="topicParticipants"><span><small>发布者</small><b>{publisher(event)||'未记录发布者'}</b></span><span aria-hidden="true">→</span><span><small>订阅投递</small>{delivered.length?delivered.map((r,j)=><b key={j}>{text(r.subscriberId)} · {text(r.status)==='DELIVERED'?'已投递':text(r.status)||'状态未记录'}</b>):<b className="topicNoReceipt">无订阅投递记录</b>}</span></div>
     {describeSceneFacts(topic,event)&&<p className="sceneConcreteFacts"><strong>{describeSceneFacts(topic,event)}</strong></p>}
     <PublishedPayloadExplanation event={event}/>
     <details><summary>消息简要记录</summary><p>{summary(event)}</p></details><small>Tick {tick} · 发布状态：{text(event.status)||'已记录发布'}{!delivered.length&&event.targetId?` · 目标 ${text(event.targetId)}`:''}</small>
     <details><summary>载荷与投递详情</summary><SceneMessageContent event={event}/><pre>{JSON.stringify({publication:event,deliveries:delivered},null,2)}</pre></details>
    </div>;})}
    {orphan.map((event,i)=><div className="topicMessage" key={`receipt-${i}`}><p>{publisher(event)} → {text(event.subscriberId)} · {text(event.status)}</p><small>Tick {tick} · 仅有订阅记录，发布记录未保留</small><p>{summary(event)}</p><details><summary>订阅详情</summary><pre>{JSON.stringify(event,null,2)}</pre></details></div>)}
   </article>;
  })}{!current.length&&<p>本 tick 暂无消息记录。</p>}</div>
 </section>;
}
