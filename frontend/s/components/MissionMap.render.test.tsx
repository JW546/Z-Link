import {MemoryRouter} from "react-router-dom";
import {VehicleCockpit} from "../pages/VehicleCockpit";
import {useAppStore} from "../store/useAppStore";
import type {PlanResult} from "../types";
import {act,cleanup,render,screen,waitFor,within} from '@testing-library/react';
import {afterEach,expect,it,vi} from 'vitest';
import {MissionMap} from './MissionMap';
import type {MapOverlay} from '../types';
afterEach(()=>{vi.useRealTimers();cleanup();vi.unstubAllGlobals();delete (window as any).AMap;});
const overlay={origin:{label:'当前位置',lat:29.81,lng:106.41},destination:{label:'吾悦广场'}} as MapOverlay;
const result={ok:true,destination:{lng:106.42,lat:29.82,name:'吾悦广场'},distanceMeters:2300,durationSeconds:420,instruction:'前方右转',routeCoordinates:[[106.41,29.81],[106.42,29.82]]};
function setup(data:any=result){
 const marker=vi.fn(),line=vi.fn();
 (window as any).AMap={Map:class{addControl(){}destroy(){}add(){}remove(){}setZoomAndCenter(){}setFitView(){}},Marker:class{constructor(options:any){marker(options);}},Polyline:class{constructor(options:any){line(options);}},Scale:class{},ToolBar:class{}};
 const fetch=vi.fn().mockResolvedValue({ok:true,json:async()=>data});vi.stubGlobal('fetch',fetch);
 return {marker,line,fetch};
}
it('loads destination, route geometry and time/distance from one bounded backend request',async()=>{
 const {marker,line,fetch}=setup();const summary=vi.fn();render(<MissionMap overlay={overlay} onRouteSummary={summary}/>);
 expect(await screen.findByText('前方右转')).toBeTruthy();
 expect(screen.getByText(/2.3 公里 · 7 分钟 · 预计到达/)).toBeTruthy();
 expect(marker.mock.calls.map(([m])=>m.title)).toEqual(['起点：当前位置','终点：吾悦广场']);
 expect(line.mock.calls[0][0].path).toEqual(result.routeCoordinates);
 expect(summary).toHaveBeenLastCalledWith(expect.objectContaining({distance:2300,time:420}));
 expect(fetch).toHaveBeenCalledWith('/api/navigation/route',expect.objectContaining({method:'POST',signal:expect.any(AbortSignal)}));
});
it('retains the resolved destination when driving fails, without displaying estimated metrics',async()=>{
 const {marker}=setup({ok:false,destination:result.destination,reason:'驾车路线失败：NO_ROUTE'});render(<MissionMap overlay={overlay}/>);
 expect(await screen.findByRole('alert')).toHaveProperty('textContent','驾车路线失败：NO_ROUTE');
 expect(marker.mock.calls.map(([m])=>m.title)).toContain('终点：吾悦广场');
 expect(screen.queryByText(/2.3 公里/)).toBeNull();
});
it('does not use default origin or present a second destination input',()=>{
 const {fetch}=setup();render(<MissionMap overlay={{...overlay,origin:{...overlay.origin,label:'默认起点'}}}/>);
 expect(screen.getByLabelText('高德车载导航地图').style.visibility).toBe('hidden');
 expect(screen.queryByRole('textbox')).toBeNull();expect(fetch).not.toHaveBeenCalled();
});
it('aborts a request that never returns and releases the loading state',async()=>{
 vi.useFakeTimers();setup();vi.stubGlobal('fetch',vi.fn((_url,opts)=>new Promise((_resolve,reject)=>opts.signal.addEventListener('abort',()=>reject(Object.assign(new Error('aborted'),{name:'AbortError'}))))));
 render(<MissionMap overlay={overlay}/>);
 await act(async()=>{});
 await act(async()=>{await vi.advanceTimersByTimeAsync(33000);});
 expect(screen.getByRole('alert').textContent).toContain('查询超时');
 expect(screen.queryByText('正在标注本次起终点…')).toBeNull();
});
it('times out if the map SDK plugin callback never returns',async()=>{
 vi.useFakeTimers();(window as any).AMap={plugin:()=>{}};
 render(<MissionMap overlay={overlay}/>);
 await act(async()=>{await vi.advanceTimersByTimeAsync(16000);});
 expect(screen.getByRole('alert').textContent).toContain('超时');
});

it('updates the workbench right-hand distance and ETA from the same successful map result',async()=>{
 const previous=useAppStore.getState();setup();
 try {
  useAppStore.setState({inputText:'我想去吾悦广场',planResult:{missionId:'NAV-INTEGRATION',originalInput:'我想去吾悦广场',responseSource:'remote',structuredDsl:{target:'吾悦广场',priority:'HIGH'},mapOverlay:overlay} as unknown as PlanResult});
  render(<MemoryRouter><VehicleCockpit onVoice={()=>{}} voiceState="idle" voiceMessage=""/></MemoryRouter>);
  const panel=within(screen.getByLabelText('行程规划'));
  expect(await panel.findByText('2.3')).toBeTruthy();expect(panel.getByText('7')).toBeTruthy();
  expect(panel.getByText(/预计 .* 到达/)).toBeTruthy();
  expect(panel.getByText('路线已生成')).toBeTruthy();
 } finally {cleanup();useAppStore.setState(previous);}
});
