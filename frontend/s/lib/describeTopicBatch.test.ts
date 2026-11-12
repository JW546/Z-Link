import {expect,it} from 'vitest';
import {describeTopicBatch} from './describeTopicBatch';
it('leads with concrete speed from the last publication rather than a generic topic definition',()=>{
 const description=describeTopicBatch('vehicle/status/telemetry',[{tick:1,sourceId:'CAR',payload:{speedMps:5,currentRoadName:'天生路'}},{tick:2,sourceId:'CAR',payload:{speedMps:0,currentRoadName:'天生路',deviceStatus:'WAITING_AT_RED_LIGHT'}}]);
 expect(description).toContain('Tick 2');expect(description).toContain('0 km/h');expect(description).toContain('等红灯');expect(description).not.toContain('18 km/h');
});
it('summarizes only actual batch roads, signal changes, congestion and incident history',()=>{
 const records=[{tick:3,operation:'PUBLISH',sourceId:'S1',payload:{signalPhase:'RED',roadEvidence:[{tick:3,edgeId:'e1',roadName:'天生路',congestionLevel:.8,event:'模拟事故：占道'}]}},{tick:7,operation:'PUBLISH',sourceId:'S1',payload:{signalPhase:'GREEN',roadEvidence:[{tick:7,edgeId:'e1',roadName:'天生路',congestionLevel:.3,event:'模拟事故已清除'}]}}];
 const description=describeTopicBatch('roadside/risk/event',records);
 expect(description).toContain('天生路');expect(description).toContain('30%–80%');expect(description).toContain('红灯');expect(description).toContain('绿灯');expect(description).toContain('Tick 3');expect(description).toContain('清除');
 expect(description).not.toContain('云泉路');
});
it('explains queue estimates and decision route changes without inventing measurements',()=>{
 expect(describeTopicBatch('neighbor/vehicle/status',[{tick:1,payload:{queueLengthM:0}},{tick:2,payload:{queueLengthM:40}}])).toContain('0–40 米');
 expect(describeTopicBatch('neighbor/vehicle/status',[{tick:1,payload:{}}])).not.toContain('0 米');
 expect(describeTopicBatch('coordination/final/decision',[{tick:1,payload:{route:'route_A_main_road'}},{tick:2,payload:{route:'route_C_detour'}}])).toContain('发生 1 次路线编号变化');
});
it('does not invent traffic or publications for missing evidence',()=>{
 expect(describeTopicBatch('drone/traffic/observation',[{tick:2,payload:{}}])).toContain('未附道路快照');
 expect(describeTopicBatch('drone/traffic/observation',[])).toContain('没有发布记录');
});
