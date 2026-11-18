import { afterEach, expect, it } from 'vitest';
import { cleanup, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { SimulationEvidence } from './SimulationEvidence';
afterEach(cleanup);
it('filters actual receipts and exposes the selected original payload',async()=>{
 const user=userEvent.setup();
 const events=[{operation:'PUBLISH',messageId:'M-1',sourceId:'UAV-1',topic:'risk',tick:1,payload:{risk:0.8}}, {operation:'SUBSCRIBE',messageId:'M-1',publisherId:'UAV-1',subscriberId:'CAR-1',topic:'risk',tick:1,status:'DELIVERED'}, {operation:'SUBSCRIBE',messageId:'M-2',publisherId:'UAV-2',subscriberId:'CAR-2',topic:'risk',tick:1,status:'DROPPED'}];
 render(<SimulationEvidence events={events} state={{}} tickResult={{}}/>);
 await user.click(screen.getByRole('button',{name:'接收回执'}));
 expect(screen.queryByRole('button',{name:'查看消息 M-1'})).toBeTruthy();
 expect(screen.queryByText('UAV-1')).toBeNull();
 await user.click(screen.getByRole('button',{name:'查看消息 M-2'}));
 expect(screen.getByText(/"status": "DROPPED"/)).toBeTruthy();
 await user.type(screen.getByRole('textbox',{name:'搜索消息'}),'nonexistent');
 expect(screen.getByText('没有匹配的消息')).toBeTruthy();
});
it('keeps an honest empty state without inventing activity',()=>{
 render(<SimulationEvidence events={[]} state={{}} tickResult={{}}/>);
 expect(screen.getByText('等待第一条消息')).toBeTruthy();
 expect(screen.getByText('等待决策')).toBeTruthy();
 expect(screen.getByText('0 条保留记录')).toBeTruthy();
});
