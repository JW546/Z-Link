import {obj,text,displayValue} from './topicMessages';
import type {Event} from './topicMessages';
import {describeSceneFacts} from './describeSceneFacts';
const unique=(values:string[])=>[...new Set(values.filter(Boolean))];
const routeName=(value:unknown)=>text(value).replace(/^route_([A-Z])_.*/, '候选路线 $1');
const range=(values:number[],suffix='')=>values.length?(Math.min(...values)===Math.max(...values)?`${Math.round(values[0])}${suffix}`:`${Math.round(Math.min(...values))}${suffix==="%"?"%":""}–${Math.round(Math.max(...values))}${suffix}`):'';
const numbers=(records:Event[],key:string)=>records.map(record=>obj(record.payload)[key]).filter((value):value is number=>typeof value==='number'&&Number.isFinite(value));
function ticks(values:number[]){
 const sorted=[...new Set(values.filter(Number.isFinite))].sort((a,b)=>a-b),parts:string[]=[];
 for(let i=0;i<sorted.length;i++){const start=sorted[i];let end=start;while(sorted[i+1]===end+1)end=sorted[++i];parts.push(start===end?String(start):`${start}–${end}`);}return parts.join('、');
}
const purpose:Record<string,string>={
 'cabin/passenger/intent.dsl':'这是用户需求整理后的任务契约，说明要去哪里、有哪些通行偏好和协同要求，供后续任务适配使用。',
 'runtime/intent/contract':'这是提供给设备侧的运行任务契约，把自然语言、DSL 和协同要求组织成统一消息。',
 'vehicle/status/telemetry':'这是车辆的位置与执行反馈，用于让协调模块了解车辆所在道路、行驶进度，以及是否正在等待或已经到达。',
 'drone/traffic/observation':'这是无人机依据仿真场景形成的前方路况观察，报告道路拥堵和风险，并提出候选路线供车辆比较。',
 'roadside/risk/event':'这是路侧单元对受控路口的通报，告诉车辆信号灯状态、剩余时间，以及相关道路的拥堵、风险和模拟事件。',
 'neighbor/vehicle/status':'这是邻车提供的道路、排队和跟车风险信息；队列长度依据场景路况模拟估算，不是传感器实测。',
 'vehicle/route/suggestion':'这是车辆结合本批路况提出的路线建议，还不是最终执行命令，需要与其他设备证据一起评估。',
 'coordination/device/advice':'这是针对车辆、无人机和路侧单元等角色生成的协同建议，说明各设备接下来应配合做什么；不代表所有动作都已完成。',
 'coordination/final/decision':'这是综合设备证据、处理冲突后输出的路线结论，包含所选路线和理由，供路线执行器接收处理。',
 'coordination/replanning/request':'这是重新评估路线的请求，说明哪些冲突或风险触发后续规划；发出请求不等于一定切换路线。'
};
export function describeTopicBatch(topic:string,publications:Event[]):string{
 if(!publications.length)return '本批没有发布记录，不能根据订阅记录补造发布内容。';
 const ordered=[...publications].sort((a,b)=>Number(a.tick)-Number(b.tick));
 const roads:Event[]=ordered.flatMap(event=>Array.isArray(obj(event.payload).roadEvidence)?(obj(event.payload).roadEvidence as Event[]).map(road=>({...road,tick:road.tick??event.tick})):[]);
 const latest=new Map<string,Event>();
 for(const event of ordered)latest.set(`${text(event.sourceId)}:${text(obj(event.payload).intersection)}`,event);
 const facts=[...latest.values()].map(event=>describeSceneFacts(topic,event)).filter(Boolean);
 const parts=facts.length?[`本阶段各发布者最后一条消息：${facts.slice(0,5).join(' ')}`]:[purpose[topic]||'这是该主题在本批次发布的运行记录，可展开各 tick 核对具体内容。'];
 const destination=unique(ordered.map(event=>text(obj(obj(event.payload).sceneContext).destination)||text(obj(event.payload).destination)));
 if(destination.length&&['cabin/passenger/intent.dsl','runtime/intent/contract'].includes(topic))parts.push(`本批任务目的地：${destination.join('、')}。`);
 if(roads.length){
  const names=unique(roads.map(road=>text(road.roadName)));
  if(names.length)parts.push(`本批涉及${names.slice(0,3).join('、')}${names.length>3?`等 ${names.length} 类道路`:''}。`);
  const congestion=roads.map(road=>road.congestionLevel).filter((value):value is number=>typeof value==='number'&&Number.isFinite(value)).map(value=>value*100);
  if(congestion.length)parts.push(`快照中的模拟拥堵为 ${range(congestion,'%')}。`);
  const incidents=roads.filter(road=>text(road.event).includes('事故')&&!text(road.event).includes('清除'));
  if(incidents.length)parts.push(`Tick ${ticks(incidents.map(road=>Number(road.tick)))} 有模拟事故记录${roads.some(road=>text(road.event).includes('事故')&&text(road.event).includes('清除'))?'，本批也记录了事故清除':''}。`);
 }else if(['vehicle/status/telemetry','drone/traffic/observation','roadside/risk/event','neighbor/vehicle/status'].includes(topic))parts.push('本批未附道路快照，不能据此判断具体道路是否畅通。');
 if(topic==='roadside/risk/event'){
  const phases=unique(ordered.map(event=>text(obj(event.payload).signalPhase))).map(displayValue);
  if(phases.length)parts.push(`本批记录的灯态包括${phases.join('、')}，各路口各 tick 的状态以展开记录为准。`);
 }
 if(topic==='neighbor/vehicle/status'){
  const queue=numbers(ordered,'queueLengthM');if(queue.length)parts.push(`本批模拟队列估算为 ${range(queue,' 米')}。`);
 }
 if(topic==='vehicle/status/telemetry'){
  const states=unique(ordered.map(event=>text(obj(event.payload).missionStatus))).map(displayValue);
  if(states.length)parts.push(`记录的执行状态包括${states.join('、')}。`);
 }
 if(['vehicle/route/suggestion','coordination/final/decision'].includes(topic)){
  const routes=ordered.map(event=>text(obj(event.payload).route)).filter(Boolean),names=unique(routes).map(routeName);
  if(names.length)parts.push(`本批${topic==='coordination/final/decision'?'决策':'建议'}涉及${names.join('、')}。`);
  if(topic==='coordination/final/decision'&&routes.length){const changed=routes.slice(1).filter((route,i)=>route!==routes[i]).length;parts.push(changed?`记录中发生 ${changed} 次路线编号变化。`:'本批路线编号保持不变；不代表没有进行重新评估。');}
 }
 if(topic==='coordination/device/advice'){
  const targets=unique(ordered.map(event=>text(event.targetId)||text(obj(event.payload).targetDevice))).filter(target=>target!=='ALL');
  const role=(id:string)=>id.includes('PEER')?'邻车':id.includes('UAV')?'无人机':id.includes('RSU')?'路侧单元':id.includes('CAR')?'车辆':id;
  if(targets.length)parts.push(`本批建议对象：${targets.map(role).join('、')}。`);
  const example=ordered.map(event=>text(obj(event.payload).recommendation)).find(Boolean);
  if(example){const readable=example.replace(/route_([A-Z])_[a-zA-Z0-9_]+/g,'候选路线 $1');parts.push(`其中一条建议是：“${readable.length>90?readable.slice(0,90)+'…':readable}”。`);}
 }
 if(topic==='coordination/replanning/request'){
  const labels:Record<string,string>={ROUTE_DIVERGENCE:'路线建议分歧',SAFETY_RISK_CONFLICT:'安全风险冲突',INTENT_TENSION:'时效与安全偏好冲突'};
  const reasons=unique(ordered.flatMap(event=>text(obj(event.payload).reason).split(/[+,]/))).map(reason=>labels[reason]||reason);
  if(reasons.length)parts.push(`本批记录的触发原因：${reasons.join('、')}。`);
 }
 return parts.join('');
}
