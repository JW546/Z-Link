import {afterEach,expect,it,vi} from 'vitest';
import {cleanup,render,screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {CampusComparisonPanel} from './CampusComparisonPanel';
import {backend} from '../api/adapter';
vi.mock('../api/adapter',()=>({backend:{compareCampusCommunication:vi.fn()}}));
vi.mock('./SimulationTopology',()=>({SimulationTopology:({routeId}:{routeId:string})=><div data-testid="campus-map" data-route={routeId}/> }));
afterEach(()=>{cleanup();vi.resetAllMocks();});
const frame=(route:string)=>({tick:1,worldState:{roadNetwork:{nodes:[],edges:[],routes:[]},devices:[]},ddsMessages:[],finalDecision:{route,decisionTrace:{route,previousRoute:'route_A',knowledgeBefore:{},knowledgeAfter:{},candidateScores:[],evidenceIds:[],execution:{route,decisionId:'D-1'},decisionId:'D-1'}}});
it('uses real backend campus frames for both map and trace, and switches arms',async()=>{
 vi.mocked(backend.compareCampusCommunication).mockResolvedValue({ok:true,conditions:{closureEdgeId:'E-1'},runs:[{mode:'NORMAL',frames:[frame('route_C')],firstRouteChangeTick:1},{mode:'BLOCKED',frames:[frame('route_A')],firstRouteChangeTick:null}]});
 render(<CampusComparisonPanel/>);const user=userEvent.setup();
 await user.click(screen.getByRole('button',{name:'运行三组校园对照'}));
 expect(backend.compareCampusCommunication).toHaveBeenCalledWith(expect.objectContaining({delayTicks:3,ticks:12}));
 expect(screen.getByTestId('campus-map').getAttribute('data-route')).toBe('route_C');
 await user.click(screen.getByRole('button',{name:/阻断远端感知/}));
 expect(screen.getByTestId('campus-map').getAttribute('data-route')).toBe('route_A');
 expect(screen.getByText('route_A → route_A')).toBeTruthy();
});
it('does not fabricate campus results when the service fails',async()=>{
 vi.mocked(backend.compareCampusCommunication).mockRejectedValue(new Error('offline'));render(<CampusComparisonPanel/>);
 await userEvent.click(screen.getByRole('button',{name:'运行三组校园对照'}));
 expect(await screen.findByRole('alert')).toBeTruthy();expect(screen.queryByTestId('campus-map')).toBeNull();
});
