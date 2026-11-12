import {cleanup,render,screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {afterEach,expect,it} from 'vitest';
import {TickTopicFlow} from './TickTopicFlow';
afterEach(cleanup);
it('explains actual published fields inline, not just the topic category or a JSON blob',()=>{
 render(<TickTopicFlow currentTick={8} events={[{tick:8,operation:'PUBLISH',sourceId:'RSU',topic:'roadside/risk/event',payload:{signalPhase:'RED',signalSecondsRemaining:18,congestionLevel:.82}}]}/>);
 expect(screen.getByRole('region',{name:'发布信息逐项解释'})).toBeTruthy();
 expect(screen.getByText('18 秒')).toBeTruthy();
 expect(screen.getByText(/距离当前灯态切换还有多少秒；不是到达终点的时间/)).toBeTruthy();
 expect(screen.getByText(/它不是车速，也不是拥堵发生概率/)).toBeTruthy();
});
it('shows concrete speed and congestion directly on each message without expanding JSON',()=>{
 render(<TickTopicFlow currentTick={4} events={[{tick:4,operation:'PUBLISH',sourceId:'CAR',topic:'vehicle/status/telemetry',payload:{phase:'AFTER_DECISION',speedMps:6,currentRoadName:'天生路',roadEdgeId:'e1',roadEvidence:[{edgeId:'e1',roadName:'天生路',congestionLevel:.82}]}}]}/>);
 expect(screen.getAllByText(/当前速度 21.6 km\/h（6 m\/s）/).length).toBeGreaterThan(0);
 expect(screen.getAllByText(/天生路拥堵 82%/).length).toBeGreaterThan(0);
});
it('shows all topics and actual deliveries for one tick, and can inspect history without mixing ticks',async()=>{
 const events=[{tick:1,operation:'PUBLISH',messageId:'old',sourceId:'CAR',topic:'old/topic',payload:{route:'old-route'}},
 {tick:2,operation:'PUBLISH',messageId:'a',sourceId:'UAV',topic:'drone/traffic/observation',payload:{explanation:'发现前方拥堵'}},
 {tick:2,operation:'SUBSCRIBE',messageId:'a',publisherId:'UAV',subscriberId:'CAR',topic:'drone/traffic/observation',status:'DELIVERED'},
 {tick:2,operation:'PUBLISH',messageId:'b',sourceId:'UAV',topic:'coordination/device/advice',payload:{recommendation:'减速通行'}}];
 const {rerender}=render(<TickTopicFlow events={events} currentTick={2}/>);
 expect(screen.getByText('drone/traffic/observation')).toBeTruthy();
 expect(screen.getByText('coordination/device/advice')).toBeTruthy();
 expect(screen.queryByText('old/topic')).toBeNull();
 expect(screen.getAllByText('发现前方拥堵')[0]).toBeTruthy();
 expect(screen.getByText('CAR · 已投递')).toBeTruthy();
 expect(screen.getByText('无订阅投递记录')).toBeTruthy();
 await userEvent.setup().selectOptions(screen.getByRole('combobox',{name:'讲解 Topic'}),'coordination/device/advice');
 expect(screen.queryByText('drone/traffic/observation')).toBeNull();
 expect(screen.getByText('coordination/device/advice')).toBeTruthy();
 await userEvent.setup().selectOptions(screen.getByRole('combobox',{name:'讲解 Topic'}),'all');
 await userEvent.setup().selectOptions(screen.getByRole('combobox',{name:'查看 Tick'}),'1');
 expect(screen.getByText('old/topic')).toBeTruthy();expect(screen.queryByText('drone/traffic/observation')).toBeNull();
 expect(screen.getByText(/历史记录.*地图仍为 Tick 2/)).toBeTruthy();
 rerender(<TickTopicFlow events={events} currentTick={3}/>);
 await userEvent.setup().selectOptions(screen.getByRole('combobox',{name:'查看 Tick'}),'current');
 expect(screen.getByText('本 tick 暂无消息记录。')).toBeTruthy();
});
it('keeps before and after execution messages distinct and matches receipts using actual bus fields',()=>{
 const before={tick:4,topic:'vehicle/status/telemetry',timestamp:123,sourceId:'CAR',payload:{phase:'BEFORE_DECISION',route:'A'}};
 const after={...before,payload:{phase:'AFTER_DECISION',route:'B'}};
 render(<TickTopicFlow currentTick={4} events={[{...before,operation:'PUBLISH'},{...after,operation:'PUBLISH'},{...after,operation:'SUBSCRIBE',publisherId:'CAR',subscriberId:'RSU',status:'DELIVERED'}]}/>);
 expect(screen.getAllByText('vehicle/status/telemetry')).toHaveLength(1);
 expect(screen.getByText('无订阅投递记录')).toBeTruthy();
 expect(screen.getByText('RSU · 已投递')).toBeTruthy();
 expect(screen.getByText('阶段：决策前感知 · 路线：A')).toBeTruthy();
 expect(screen.getByText('阶段：决策后执行 · 路线：B')).toBeTruthy();
});
