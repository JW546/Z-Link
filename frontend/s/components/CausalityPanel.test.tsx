import { afterEach, expect, it, vi } from 'vitest';
import { cleanup, render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { CausalityPanel } from './CausalityPanel';
import { backend } from '../api/adapter';
vi.mock('../api/adapter',()=>({backend:{compareCommunication:vi.fn()}}));
afterEach(()=>{cleanup();vi.resetAllMocks();});
const step=(route:string)=>({tick:1,knowledgeBefore:{},knowledgeAfter:{},decision:{routeId:route,previousRoute:'A',changed:route!=='A',decisionId:'D-1',candidateScores:[]},execution:{routeId:route,decisionId:'D-1',position:'J',status:'WAITING_AT_JUNCTION'}});
it('renders backend comparison and switches to the blocked arm without inventing decisions',async()=>{
 const user=userEvent.setup();
 vi.mocked(backend.compareCommunication).mockResolvedValue({conditionsHash:'identical',scope:'isolated',runs:[{mode:'NORMAL',firstRouteChangeTick:1,steps:[step('A'),step('B')],events:[]},{mode:'BLOCKED',firstRouteChangeTick:7,steps:[step('A'),step('A')],events:[]}]});
 render(<CausalityPanel/>);
 expect(screen.getByText('等待运行实验')).toBeTruthy();
 await user.click(screen.getByRole('button',{name:'运行三组对照'}));
 expect(backend.compareCommunication).toHaveBeenCalledWith({seed:42,closedRoute:'A',confidence:.95,releaseTick:3,ttlTicks:8});
 expect(screen.getByRole('img',{name:'实验执行路线 B，位置 J'})).toBeTruthy();
 await user.click(screen.getByRole('button',{name:/阻断消息/}));
 expect(screen.getByRole('img',{name:'实验执行路线 A，位置 J'})).toBeTruthy();
 expect(within(screen.getByRole('complementary',{name:'设备决策追踪'})).getByText('保持 A')).toBeTruthy();
});
it('shows API failure and never substitutes a fabricated report',async()=>{
 vi.mocked(backend.compareCommunication).mockRejectedValue(new Error('服务不可用'));
 render(<CausalityPanel/>);
 await userEvent.click(screen.getByRole('button',{name:'运行三组对照'}));
 expect(await screen.findByRole('alert')).toBeTruthy();
 expect(screen.queryByRole('button',{name:'导出完整证据'})).toBeNull();
});
