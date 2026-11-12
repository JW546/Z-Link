import {cleanup,render,screen} from '@testing-library/react';
import {afterEach,expect,it} from 'vitest';
import {PublishedPayloadExplanation} from './PublishedPayloadExplanation';
import publications from '../lib/fixtures/scene-publications.json';
afterEach(cleanup);
it('renders explanations for every actual tick-zero DSL field including the nested contract',()=>{
 const event=publications.find(event=>event.topic==='cabin/passenger/intent.dsl');
 expect(event).toBeTruthy();render(<PublishedPayloadExplanation event={event!}/>);
 expect(screen.getByText('用户任务原文')).toBeTruthy();
 expect(screen.getByText('DSL 契约文本')).toBeTruthy();
 expect(screen.getByText('structuredDsl.routeRequirement.timeLimitMinutes')).toBeTruthy();
 expect(screen.queryByText(/暂未配置专门释义/)).toBeNull();
});
it('explains actual IDL header, required roles and interval parameter without claiming periodic execution',()=>{
 const event=publications.find(event=>event.topic==='runtime/intent/contract');
 expect(event).toBeTruthy();render(<PublishedPayloadExplanation event={event!}/>);
 expect(screen.getByText('header.source_id')).toBeTruthy();
 expect(screen.getByText(/500 毫秒等于 0.5 秒/)).toBeTruthy();
 expect(screen.getByText(/不代表已按此间隔自动上报/)).toBeTruthy();
 expect(screen.queryByText(/暂未配置专门释义/)).toBeNull();
});
