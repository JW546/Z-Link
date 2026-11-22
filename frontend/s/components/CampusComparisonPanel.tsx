import {useState} from 'react';
import {backend} from '../api/adapter';
import {SimulationTopology} from './SimulationTopology';
import {CampusDecisionTrace} from './CampusDecisionTrace';
type Row=Record<string,unknown>;
const obj=(value:unknown):Row=>value&&typeof value==='object'?value as Row:{};
const rows=(value:unknown):Row[]=>Array.isArray(value)?value as Row[]:[];
const names:Record<string,string>={NORMAL:'正常投递',BLOCKED:'阻断远端感知',DELAYED:'延迟投递'};
export function CampusComparisonPanel(){
 const [task,setTask]=useState('从西南大学到吾悦广场，优先安全，请无人机和路侧单元协同');
 const [delay,setDelay]=useState(3),[busy,setBusy]=useState(false),[error,setError]=useState('');
 const [report,setReport]=useState<Row>(),[mode,setMode]=useState('NORMAL'),[tick,setTick]=useState(1);
 const run=rows(report?.runs).find(item=>item.mode===mode),frames=rows(run?.frames);
 const frame=frames.find(item=>Number(item.tick)===tick),world=obj(frame?.worldState),network=obj(world.roadNetwork),decision=obj(frame?.finalDecision);
 const events=frames.filter(item=>Number(item.tick)<=tick).flatMap(item=>rows(item.ddsMessages));
 const execute=async()=>{setBusy(true);setError('');setReport(undefined);try{const value=await backend.compareCampusCommunication({task,delayTicks:delay,ticks:12});if(value.ok===false)throw new Error(String(value.message??value.reason));setReport(value);setTick(1);setMode('NORMAL');}catch(e){setError(e instanceof Error?e.message:String(e));}finally{setBusy(false);}};
 const download=()=>{const url=URL.createObjectURL(new Blob([JSON.stringify(report,null,2)],{type:'application/json;charset=utf-8'}));const link=document.createElement('a');link.href=url;link.download='zlink-campus-causality.json';link.click();URL.revokeObjectURL(url);};
 return <section className="causalityPanel cardPanel" aria-label="校园通信因果验证"><header className="causalHeading"><div><span className="labStep">CAMPUS / CONTROLLED EXPERIMENT</span><h2>在同一张校园地图，验证消息改变决定</h2><p>复用校园仿真、设备运动与决策服务；三组只改变远端感知消息的投递条件。</p></div><span className="causalScope">校园道路 · 局部认知 · 实际回执</span></header>
 <div className="causalParameters"><label className="campusTaskLabel">对照任务<input aria-label="校园对照任务" value={task} disabled={busy} onChange={e=>setTask(e.target.value)}/></label><label>延迟时间<select aria-label="校园消息延迟" disabled={busy} value={delay} onChange={e=>setDelay(Number(e.target.value))}>{[1,2,3,4,6].map(n=><option key={n} value={n}>{n} tick</option>)}</select></label><button onClick={()=>void execute()} disabled={busy||!task.trim()}>{busy?'运行校园对照中…':'运行三组校园对照'}</button>{report&&<button className="ghostButton" onClick={download}>导出校园完整证据</button>}</div>
 {error&&<p role="alert">{error}。没有生成替代结果。</p>}
 {!report?<div className="causalEmpty"><strong>等待运行校园对照</strong><p>在自车当前感知范围外选择可绕行道路进行封闭，比较正常、阻断和延迟接收后的真实路线与运动快照。</p></div>:<>
 <div className="causalComparison">{rows(report.runs).map(item=><button key={String(item.mode)} aria-pressed={mode===item.mode} className={mode===item.mode?'selected':''} onClick={()=>{setMode(String(item.mode));setTick(Math.min(tick,rows(item.frames).length));}}><strong>{names[String(item.mode)]}</strong><span>首次路线变化：{item.firstRouteChangeTick==null?'窗口内未发生':`Tick ${item.firstRouteChangeTick}`}</span><small>Tick 1：{String(obj(rows(item.frames)[0]?.finalDecision).route)} · 条件 {String(item.conditionsHash).slice(0,10)}</small></button>)}</div>
 <div className="causalPlayback"><button className="ghostButton" onClick={()=>setTick(tick-1)} disabled={tick<=1}>上一帧</button><label>校园回放<input aria-label="校园对照时间步" type="range" min={1} max={frames.length} value={tick} onChange={e=>setTick(Number(e.target.value))}/></label><strong>Tick {tick}</strong><button className="ghostButton" onClick={()=>setTick(tick+1)} disabled={tick>=frames.length}>下一帧</button><span>固定种子 20260703 · 封路 {String(obj(report.conditions).closureEdgeId)}</span></div>
 <div className="campusComparisonGrid"><div className="topologyCanvas"><SimulationTopology nodes={rows(network.nodes)} edges={rows(network.edges)} routes={rows(network.routes)} devices={rows(world.devices)} signals={rows(network.trafficSignals)} routeId={String(decision.route??'')} tick={String(tick)} destination={String(world.destinationLabel??'')} bounds={network.bounds} source={String(network.geographicSource??'')} binding={String(network.destinationBinding??'')} messages={rows(frame?.ddsMessages)} showCommunicationCards={false}/></div><aside className="campusTracePane"><CampusDecisionTrace decision={decision} events={events}/></aside></div>
 <p className="causalScopeNote">{String(report.scope)} 前6步等待于起点路口，以隔离消息传播和中途换路的影响，第7步起执行真实校园道路运动。地图显示世界状态，不等于自车已经知道这些状态。修改参数后须重新运行。报告任务：{String(obj(report.conditions).task)}。条件哈希：{String(report.conditionsHash).slice(0,16)}。</p>
 </>}
 </section>;
}
