import {cleanup,render,screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {afterEach,expect,it} from 'vitest';
import {TickTopicFlow} from './TickTopicFlow';
import type {SimulationStage,SceneRecord} from '../lib/simulationStage';
import actualPublications from '../lib/fixtures/scene-publications.json';
afterEach(cleanup);
it('mounts payload tables only for expanded ticks instead of rendering ten ticks of hidden tables',async()=>{
 const publications=actualPublications.filter(event=>!['cabin/passenger/intent.dsl','runtime/intent/contract'].includes(event.topic));
 const frames=Array.from({length:10},(_,i)=>({tick:i+1,events:publications.map(event=>({...event,tick:i+1,messageId:`${i}-${event.messageId}`})),roadNetwork:{},decision:{},conflict:{}}));
 render(<TickTopicFlow currentTick={10} events={[]} stages={[{id:1,fromTick:1,toTick:10,requestedCount:10,status:'COMPLETED',frames}]}/>);
 expect(screen.getAllByRole('region',{name:'发布信息逐项解释',hidden:true}).length).toBe(publications.length);
 const secondTick=screen.getAllByText(/^Tick 2 · 发布/)[0];
 await userEvent.setup().click(secondTick);
 expect(screen.getAllByRole('region',{name:'发布信息逐项解释',hidden:true}).length).toBeGreaterThan(publications.length);
});
function frame(tick:number,name:string,receiver:string){
 const payload={tick,sceneContext:{tick,simulatedSeconds:tick*5,origin:'西南大学',destination:'吾悦广场'},explanation:`观测${name}`,roadEvidence:[{tick,edgeId:'road-1',roadName:name,fromPlace:'学校路口',toPlace:'广场路口',congestionLevel:.8,riskScore:.6,event:'模拟事故：占道',signals:[{signalId:'S1',intersectionName:'天生路路口',phase:'RED',secondsRemaining:15}]}]};
 const common={tick,messageId:'same-fixture-id',topic:'drone/traffic/observation',payload};
 const events:SceneRecord[]=[{...common,operation:'PUBLISH',sourceId:'UAV'},{...common,operation:'SUBSCRIBE',publisherId:'UAV',subscriberId:receiver,status:'DELIVERED'}];
 return {tick,events,roadNetwork:{},decision:{route:'safe'},conflict:{conflictType:'SAFETY_RISK_CONFLICT'}};
}
it('shows a whole stage and its original per-tick road payloads, then switches stages without borrowing current roads',async()=>{
 const first:SimulationStage={id:1,fromTick:1,toTick:2,requestedCount:2,status:'COMPLETED',frames:[frame(1,'天生路旧快照','CAR-1'),frame(2,'云泉路旧快照','CAR-2')]};
 const second:SimulationStage={id:2,fromTick:3,toTick:3,requestedCount:1,status:'COMPLETED',frames:[frame(3,'龙凤路新快照','CAR-3')]};
 const user=userEvent.setup();render(<TickTopicFlow events={[...first.frames,...second.frames].flatMap(f=>f.events)} currentTick={3} stages={[first,second]}/>);
 expect(screen.getByText('阶段 2 · Tick 3–3 · 已完成')).toBeTruthy();
 expect(screen.queryByText('天生路旧快照')).toBeNull();
 await user.selectOptions(screen.getByRole('combobox',{name:'查看阶段'}),'1');
 expect(screen.getByText('2/2 个 tick · 1 个 Topic · 发布 2 · 投递 2')).toBeTruthy();
 expect(screen.getByText('Tick 1 · 发布 1 · 投递 1')).toBeTruthy();expect(screen.getByText('Tick 2 · 发布 1 · 投递 1')).toBeTruthy();
 expect(screen.getByText('CAR-1 · 已投递')).toBeTruthy();expect(screen.queryByText('CAR-2 · 已投递')).toBeNull();expect(screen.queryByText('CAR-3 · 已投递')).toBeNull();
 await user.selectOptions(screen.getByRole('combobox',{name:'讲解 Topic'}),'drone/traffic/observation');
 await user.click(screen.getByText('Tick 2 · 发布 1 · 投递 1'));
 expect(screen.getByText('CAR-2 · 已投递')).toBeTruthy();
 expect(screen.getByText('天生路旧快照')).toBeTruthy();expect(screen.getByText('云泉路旧快照')).toBeTruthy();
 expect(screen.getByText(/路况快照 Tick 1 · 仿真 5 秒/)).toBeTruthy();expect(screen.getByText(/历史阶段消息；地图仍为 Tick 3/)).toBeTruthy();
 expect(screen.queryByText('龙凤路新快照')).toBeNull();
});
it('keeps completed frames and marks a partial failed stage explicitly',()=>{
 render(<TickTopicFlow events={[]} currentTick={1} stages={[{id:1,fromTick:1,toTick:1,requestedCount:10,status:'FAILED',error:'服务中断',frames:[frame(1,'天生路','CAR')]}]}/>);
 expect(screen.getByText('1/10 个 tick · 1 个 Topic · 发布 1 · 投递 1')).toBeTruthy();
 expect(screen.getByRole('status').textContent).toContain('已成功的 1 个 tick 记录仍可查看');
});
it('opens readable payloads in wide view and closes it with Escape',async()=>{
 const user=userEvent.setup();render(<TickTopicFlow currentTick={1} events={[]} stages={[{id:1,fromTick:1,toTick:1,requestedCount:1,status:'COMPLETED',frames:[frame(1,'天生路','CAR')]}]}/>);
 await user.click(screen.getByRole('button',{name:'宽屏查看阶段'}));
 expect(screen.getByRole('region',{name:'每 tick Topic 发布订阅过程'}).classList.contains('stageWide')).toBe(true);
 await user.keyboard('{Escape}');
 expect(screen.getByRole('region',{name:'每 tick Topic 发布订阅过程'}).classList.contains('stageWide')).toBe(false);
});
