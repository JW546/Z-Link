export type Event=Record<string,unknown>;
export const text=(value:unknown)=>value==null?'':typeof value==='object'?JSON.stringify(value):String(value);
export const displayValue=(value:unknown)=>({BEFORE_DECISION:'决策前感知',AFTER_DECISION:'决策后执行',WAITING_FOR_INTENT:'等待任务',EXECUTING_COLLABORATIVE_ROUTE:'沿协同路线行驶',ARRIVED:'已到达',RED:'红灯',GREEN:'绿灯',YELLOW:'黄灯'}[text(value)]??(typeof value==='number'&&!Number.isInteger(value)?String(Math.round(value*100)/100):text(value)));
export const obj=(value:unknown):Event=>value&&typeof value==='object'&&!Array.isArray(value)?value as Event:{};
export const topicNames:Record<string,string>={
 'cabin/passenger/intent.dsl':'自然语言转 DSL 任务契约',
 'runtime/intent/contract':'IDL 运行时任务契约',
 'vehicle/status/telemetry':'车辆位置与执行状态',
 'drone/traffic/observation':'无人机前方路况感知',
 'roadside/risk/event':'路侧信号灯与风险事件',
 'neighbor/vehicle/status':'邻车排队与跟车状态',
 'vehicle/route/suggestion':'车辆自主路线建议',
 'coordination/device/advice':'多设备协同建议',
 'coordination/final/decision':'冲突消解后的路线决策',
 'coordination/replanning/request':'动态重规划请求'
};
export function summary(event:Event){
 const p=obj(event.payload),parts:string[]=[];
 const labels:Record<string,string>={phase:'阶段',missionStatus:'执行状态',intersection:'路口',signalPhase:'灯态',signalSecondsRemaining:'剩余秒数',congestionLevel:'拥堵系数',queueLengthM:'队列米数',route:'路线',recommendation:'建议',reason:'原因'};
 Object.entries(labels).forEach(([key,label])=>{if(p[key]!==undefined&&p[key]!=='')parts.push(`${label}：${displayValue(p[key])}`);});
 const detail=text(p.explanation??p.decisionReason??p.road_event);
 return parts.length?parts.join(' · '):detail||Object.entries(p).slice(0,4).map(([key,value])=>`${key}：${text(value)}`).join(' · ')||'该记录未提供载荷摘要';
}
export const isReceive=(event:Event)=>text(event.operation).toUpperCase()==='SUBSCRIBE';
export const publisher=(event:Event)=>text(isReceive(event)?event.publisherId:event.sourceId);
export function sameMessage(publication:Event,receipt:Event){
 if(Number(publication.tick)!==Number(receipt.tick))return false;
 if(text(publication.topic)!==text(receipt.topic)||publisher(publication)!==publisher(receipt))return false;
 if(publication.messageId&&receipt.messageId)return publication.messageId===receipt.messageId;
 return publication.timestamp===receipt.timestamp&&JSON.stringify(publication.payload??{})===JSON.stringify(receipt.payload??{});
}
