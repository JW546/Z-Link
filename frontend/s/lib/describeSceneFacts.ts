import {obj,text,displayValue} from './topicMessages';
import type {Event} from './topicMessages';

const number=(v:unknown):v is number=>typeof v==='number'&&Number.isFinite(v);
const decimal=(v:number)=>String(Math.round(v*10)/10);
export function describeSceneFacts(topic:string,event:Event):string {
 const p=obj(event.payload),parts:string[]=[];
 const roads=Array.isArray(p.roadEvidence)?p.roadEvidence.map(obj):[];
 const observationIds=Array.isArray(p.observationRoadIds)?p.observationRoadIds:[];
 const observed=observationIds.length?roads.filter(r=>observationIds.includes(r.edgeId)):roads;
 const location=text(p.currentRoadName)||text(p.positionLabel)||text(roads.find(r=>r.edgeId===p.roadEdgeId)?.roadName);
 if(topic==='vehicle/status/telemetry'){
  if(location)parts.push(`自车位于${location}`);
  if(number(p.speedMps))parts.push(`当前速度 ${decimal(p.speedMps*3.6)} km/h（${decimal(p.speedMps)} m/s）`);
  if(number(p.totalTravelMeters))parts.push(`累计行驶 ${decimal(p.totalTravelMeters)} 米`);
  const status=text(p.deviceStatus);
  if(status==='WAITING_AT_RED_LIGHT')parts.push('正在路口等红灯');
  else if(status==='WAITING_FOR_ROAD_TO_CLEAR'||status==='WAITING_FOR_REPLANNING')parts.push('因道路风险停车等待');
  else if(p.missionStatus)parts.push(displayValue(p.missionStatus));
 }
 if(topic==='neighbor/vehicle/status'){
  if(location)parts.push(`邻车位于${location}`);
  if(number(p.speedMps))parts.push(`邻车速度 ${decimal(p.speedMps*3.6)} km/h`);
  if(number(p.queueLengthM))parts.push(`该道路模拟排队约 ${decimal(p.queueLengthM)} 米`);
 }
 if(topic==='roadside/risk/event'){
  if(p.intersection)parts.push(text(p.intersection));
  if(p.signalPhase)parts.push(`${displayValue(p.signalPhase)}${number(p.signalSecondsRemaining)?`，距离切换还有 ${p.signalSecondsRemaining} 秒`:''}`);
 }
 if(['drone/traffic/observation','roadside/risk/event','vehicle/status/telemetry','neighbor/vehicle/status'].includes(topic)){
  const affected=topic==='vehicle/status/telemetry'||topic==='neighbor/vehicle/status'?observed.filter(r=>r.edgeId===p.roadEdgeId):observed;
  const busiest=[...affected].filter(r=>number(r.congestionLevel)).sort((a,b)=>Number(b.congestionLevel)-Number(a.congestionLevel))[0];
  if(busiest)parts.push(`${topic==='drone/traffic/observation'?'无人机观测路线中，':''}${text(busiest.roadName)||'该路段'}${Number(busiest.congestionLevel)>.65?'拥堵':'模拟拥堵系数'} ${Math.round(Number(busiest.congestionLevel)*100)}%`);
  const incidents=affected.filter(r=>text(r.event).includes('事故')&&!text(r.event).includes('清除'));
  if(incidents.length)parts.push(`${[...new Set(incidents.map(r=>text(r.roadName)))].join('、')}发生模拟事故，路段占用`);
 }
 if(topic==='drone/traffic/observation'&&Array.isArray(p.recommendedRoadNames)&&p.recommendedRoadNames.length)parts.push(`建议比较经${p.recommendedRoadNames.map(text).join(' → ')}的路线`);
 if(['vehicle/route/suggestion','coordination/final/decision'].includes(topic)){
  const names=[...new Set(roads.map(r=>text(r.roadName)).filter(Boolean))];
  if(names.length)parts.push(`${topic==='coordination/final/decision'?'决定':'建议'}经${names.join(' → ')}行驶`);
  if(number(p.estimatedMinutes))parts.push(`预计剩余 ${decimal(p.estimatedMinutes)} 分钟`);
 }
 if(topic==='coordination/device/advice'&&p.recommendation)parts.push(text(p.recommendation));
 return parts.length?`Tick ${text(event.tick)} · ${parts.join('；')}。`:'';
}
