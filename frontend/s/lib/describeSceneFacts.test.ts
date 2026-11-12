import {expect,it} from 'vitest';
import {describeSceneFacts} from './describeSceneFacts';
it('reports actual speed with units and stopped reason, never fabricates missing speed',()=>{
 const event={tick:4,payload:{speedMps:2.5,currentRoadName:'天生路',totalTravelMeters:36,deviceStatus:'WAITING_AT_RED_LIGHT'}};
 expect(describeSceneFacts('vehicle/status/telemetry',event)).toContain('9 km/h（2.5 m/s）');
 expect(describeSceneFacts('vehicle/status/telemetry',event)).toContain('等红灯');
 expect(describeSceneFacts('vehicle/status/telemetry',{tick:4,payload:{}})).not.toContain('速度');
 expect(describeSceneFacts('vehicle/status/telemetry',{tick:4,payload:{speedMps:0}})).toContain('0 km/h');
});
it('reports the observed road congestion rather than unrelated recommendation roads',()=>{
 const description=describeSceneFacts('drone/traffic/observation',{tick:3,payload:{observationRoadIds:['e1'],roadEvidence:[{edgeId:'e1',roadName:'天生路',congestionLevel:.82,event:'模拟事故：路段占用'},{edgeId:'e2',roadName:'云泉路',congestionLevel:.99}],recommendedRoadNames:['云泉路']}});
 expect(description).toContain('天生路拥堵 82%');expect(description).toContain('模拟事故');
 expect(description).not.toContain('99%');expect(description).toContain('建议比较经云泉路');
});
it('reports intersection-specific signal countdown and simulated queue length',()=>{
 expect(describeSceneFacts('roadside/risk/event',{tick:7,payload:{intersection:'天生路实验路口',signalPhase:'RED',signalSecondsRemaining:18}})).toContain('红灯，距离切换还有 18 秒');
 expect(describeSceneFacts('neighbor/vehicle/status',{tick:7,payload:{queueLengthM:42.5}})).toContain('模拟排队约 42.5 米');
});
