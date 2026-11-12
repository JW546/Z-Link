import {expect,it} from 'vitest';
import {explainPublishedPayload} from './explainPublishedPayload';
import scenePublications from './fixtures/scene-publications.json';
it('explains every field captured from actual simulation publications, including nested DSL and IDL',()=>{
 expect(scenePublications.length).toBeGreaterThan(0);
 expect(new Set(scenePublications.map(event=>event.topic)).size).toBe(10);
 const unexplained=scenePublications.flatMap(event=>explainPublishedPayload(event).filter(row=>row.meaning.includes('暂未配置')).map(row=>`${event.topic}: ${row.key}`));
 expect(unexplained).toEqual([]);
});
it('explains nested IDL header and contract fields instead of showing opaque objects',()=>{
 const rows=explainPublishedPayload({topic:'runtime/intent/contract',payload:{header:{source_id:'DSL-IDL-ADAPTER',target_id:'ALL'},time_limit_minutes:30,default_status_interval_ms:500,structuredDsl:{routeRequirement:{target:'吾悦广场',timeLimitMinutes:45},fiveW:{where:{from:'西南大学',to:'吾悦广场'}}}}});
 expect(rows.find(r=>r.key==='header.target_id')?.meaning).toContain('所有匹配的订阅者');
 expect(rows.find(r=>r.key==='structuredDsl.routeRequirement.timeLimitMinutes')?.meaning).toContain('单位分钟');
 expect(rows.find(r=>r.key==='structuredDsl.fiveW.where.to')?.meaning).toContain('终点');
 expect(rows.every(row=>!row.meaning.includes('暂未配置'))).toBe(true);
});
it('explains the meaning of actual values and units rather than a topic purpose',()=>{
 const rows=explainPublishedPayload({topic:'vehicle/status/telemetry',payload:{speedMps:5,congestionLevel:.82,queueLengthM:20}});
 expect(rows.find(r=>r.key==='speedMps')).toMatchObject({value:'5 m/s（18 km/h）',meaning:expect.stringContaining('乘以 3.6')});
 expect(rows.find(r=>r.key==='congestionLevel')?.meaning).toContain('不是车速');
 expect(rows.find(r=>r.key==='queueLengthM')?.meaning).toContain('不是排队车辆数量');
 expect(rows.some(r=>r.key==='signalPhase')).toBe(false);
});
it('preserves zero, false, empty and unknown fields without inventing data',()=>{
 const rows=explainPublishedPayload({payload:{speedMps:0,replanningTriggered:false,road_event:'',customValue:12}});
 expect(rows[0].value).toBe('0 m/s（0 km/h）');expect(rows[1].value).toBe('false');
 expect(rows[1].meaning).toContain('不等于一定切换');expect(rows[2].value).toContain('空字符串');
 expect(rows[3].value).toBe('12');expect(rows[3].meaning).toContain('暂未配置');
});
it('distinguishes suggested routes from final decisions and explains countdown and confidence',()=>{
 expect(explainPublishedPayload({topic:'coordination/final/decision',payload:{route:'A'}})[0].label).toBe('最终执行路线');
 expect(explainPublishedPayload({topic:'drone/traffic/observation',payload:{route:'A'}})[0].meaning).toContain('不等于已经');
 const rows=explainPublishedPayload({payload:{signalSecondsRemaining:18,confidence:.9}});
 expect(rows[0].value).toBe('18 秒');expect(rows[1].meaning).toContain('不是经过实测验证的准确率');
});
it('explains nested decision evidence and preserves published coordinate precision',()=>{
 const rows=explainPublishedPayload({payload:{lat:29.825184,evidence:{selectedRouteMinutes:2.5,queueLengthM:30}}});
 expect(rows[0].value).toBe('29.825184');
 expect(rows.find(r=>r.key==='evidence.selectedRouteMinutes')?.meaning).toContain('单位分钟');
 expect(rows.find(r=>r.key==='evidence.queueLengthM')?.value).toBe('30 米');
});
