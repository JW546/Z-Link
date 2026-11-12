import userEvent from "@testing-library/user-event";
import {cleanup,render,screen} from '@testing-library/react';
import {afterEach,expect,it} from 'vitest';
import {SimulationTopology} from './SimulationTopology';
afterEach(cleanup);
it('renders places as points and roads as lines and follows the selected route at each tick',()=>{
 const props={nodes:[{nodeId:'a',label:'起点',x:10,y:20},{nodeId:'b',label:'学校',x:70,y:40}],edges:[{edgeId:'ab',fromNodeId:'a',toNodeId:'b'}],routes:[{routeId:'safe',edgeIds:['ab']}],signals:[],devices:[{deviceId:'CAR-1',roadNodeId:'a'}],routeId:'',tick:'0',destination:'学校'};
 const {container,rerender}=render(<SimulationTopology {...props}/>);
 expect(screen.getByRole('img',{name:'仿真道路拓扑图'})).toBeTruthy();
 expect(screen.getByText('学校')).toBeTruthy();
 expect(container.querySelectorAll('circle')).toHaveLength(2);
 expect(container.querySelector('[data-edge-id="ab"]')?.getAttribute('data-selected')).toBe('false');
 rerender(<SimulationTopology {...props} routeId="safe" tick="1" devices={[{deviceId:'CAR-1',roadNodeId:'b'}]}/>);
 expect(container.querySelector('[data-edge-id="ab"]')?.getAttribute('data-selected')).toBe('true');
 expect(container.querySelector('[data-device-id="CAR-1"]')?.getAttribute('transform')).toBe('translate(680,248)');
 expect(screen.getByText('仿真道路拓扑 · Tick 1')).toBeTruthy();
});

it('draws supplied geographic road shape and shows simulated congestion, signals and provenance',async()=>{
 const {container}=render(<SimulationTopology nodes={[{nodeId:'origin',label:'西南大学',landmark:true,x:8,y:92},{nodeId:'lijie',label:'天生丽街',landmark:true,x:92,y:8}]} edges={[{edgeId:'real-road',fromNodeId:'origin',toNodeId:'lijie',label:'天生路',lengthKm:.8,geometry:[[106.4,29.8],[106.41,29.815],[106.42,29.82]],osmWayIds:['27883'],congestionLevel:.85,event:'模拟拥堵'}]} devices={[]} signals={[{signalId:'SIM-1',nodeId:'lijie',phase:'RED',secondsRemaining:18}]} routes={[]} routeId="" tick="3" destination="" source="OpenStreetMap" bounds={[106.4,29.8,106.42,29.82]}/>);
 expect(container.querySelector('[data-edge-id="real-road"]')?.getAttribute('points')?.split(' ')).toHaveLength(3);
 expect(container.querySelector('[data-edge-id="real-road"]')?.getAttribute('stroke')).toBe('#efb868');
 expect(container.querySelector('[data-signal-id="SIM-1"] circle')?.getAttribute('fill')).toBe('#fb7575');
 expect(screen.getByText('西南大学')).toBeTruthy();expect(screen.getByText('天生丽街')).toBeTruthy();
 expect(screen.getByText(/地理来源：OpenStreetMap/)).toBeTruthy();
});

it('keeps communication out of the road drawing by default and explains deliveries separately',async()=>{
 const {container}=render(<SimulationTopology nodes={[{nodeId:'a',label:'西南大学',x:10,y:20},{nodeId:'b',label:'吾悦广场',x:80,y:30}]} edges={[{edgeId:'ab',fromNodeId:'a',toNodeId:'b',label:'天生路'}]} routes={[]} routeId="" tick="2" destination="" signals={[]} devices={[{deviceId:'UAV-1',roadNodeId:'a'},{deviceId:'CAR-1',roadNodeId:'b'}]} messages={[{tick:2,operation:'SUBSCRIBE',publisherId:'UAV-1',subscriberId:'CAR-1',topic:'drone/observation',status:'DELIVERED'}]}/>);
 expect(container.querySelector('[data-message-topic]')).toBeNull();
 expect(screen.getByText('本 tick 设备通信')).toBeTruthy();
 expect(screen.getByText('UAV-1 → CAR-1')).toBeTruthy();
 await userEvent.setup().click(screen.getByRole('button',{name:'显示通信连线（可选）'}));
 expect(container.querySelector('[data-message-topic="drone/observation"]')).toBeTruthy();
});
