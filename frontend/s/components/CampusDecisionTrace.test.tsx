import {afterEach,expect,it} from 'vitest';
import {cleanup,render,screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {CampusDecisionTrace} from './CampusDecisionTrace';
import {sameMessage} from '../lib/topicMessages';
afterEach(cleanup);
it('correlates a delayed receipt with its earlier publication by message ID',()=>{
 expect(sameMessage({tick:1,messageId:'M1',topic:'risk',sourceId:'UAV',operation:'PUBLISH'},{tick:4,messageId:'M1',topic:'risk',publisherId:'UAV',subscriberId:'CAR',operation:'SUBSCRIBE'})).toBe(true);
});
it('opens the actual vehicle receipt named by changed road knowledge',async()=>{
 render(<CampusDecisionTrace decision={{decisionTrace:{knowledgeBefore:{},knowledgeAfter:{E1:{messageId:'M1',riskScore:1,congestionLevel:.9,observedTick:1,sourceId:'UAV'}},evidenceIds:['M1'],previousRoute:'A',route:'B',decisionId:'D1',execution:{decisionId:'D1',route:'B'}}}} events={[{operation:'SUBSCRIBE',subscriberId:'CAR-CQ-001',messageId:'M1',disposition:'ACCEPTED',tick:4}]}/>);
 await userEvent.click(screen.getByRole('button',{name:'核查消息 M1'}));
 expect(screen.getByText('已找到自车实际接收记录。')).toBeTruthy();expect(screen.getByText(/"disposition": "ACCEPTED"/)).toBeTruthy();
});
