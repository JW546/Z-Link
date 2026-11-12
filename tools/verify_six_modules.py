"""Live proof of six module processes and actual contract/tick RPCs; writes reviewable evidence."""
import json,time,urllib.request,urllib.error,pathlib
registry='http://127.0.0.1:8848/nacos'
gateway='http://127.0.0.1:8080'
roles=['intent','communication','device-state','planning','explanation','evaluation']
def call(base,path,body=None):
    req=urllib.request.Request(base+path,data=None if body is None else json.dumps(body,ensure_ascii=False).encode(),headers={'Content-Type':'application/json'})
    try:
        with urllib.request.urlopen(req,timeout=30) as r:return r.status,{k.lower():v for k,v in r.headers.items()},json.load(r)
    except urllib.error.HTTPError as e:return e.code,{},json.load(e)
services={}
for role in roles+['gateway','navigation','simulation']:
    name='zlink-intent-collaboration' if role=='gateway' else 'zlink-'+role
    _,_,listing=call(registry,'/v1/ns/instance/list?healthyOnly=true&serviceName='+name)
    hosts=[h for h in listing['hosts'] if h['healthy'] and h['enabled']]
    assert len(hosts)==1,(role,hosts)
    base='http://%s:%s'%(hosts[0]['ip'],hosts[0]['port'])
    status,_,health=call(base,'/api/health')
    assert status==200 and health['serviceRole']==role and health['skywalkingAgent'] and health['governance']['sentinel'],health
    services[role]={'name':name,'base':base,'pid':health['pid']}
assert len({s['pid'] for s in services.values()})==9
status,headers,start=call(gateway,'/api/simulation/start',{'scenarioId':'beibei-district','missionIntent':'从西南大学到吾悦广场，优先安全，遇到拥堵请无人机和路侧单元协同'})
assert status==200 and start['currentTick']==0,(status,start)
mission_id=start['moduleMissionId']
start_trace=headers['x-trace-id']
status,headers,tick=call(gateway,'/api/simulation/tick',{})
assert status==200 and tick['tick']==1 and tick['finalDecision']['route'],(status,tick)
tick_trace=headers['x-trace-id']
_,_,devices=call(gateway,'/api/modules/device-state/latest')
_,_,decision=call(gateway,'/api/modules/explanation/latest')
_,_,evaluation=call(gateway,'/api/modules/evaluation/latest')
assert devices['tick']==decision['tick']==evaluation['tick']==tick['tick']
assert devices['missionId']==decision['missionId']==evaluation['missionId']
assert devices['missionId']==mission_id
assert decision['finalDecision']['route']==tick['finalDecision']['route']
assert evaluation['riskAware']==tick['plannerResult']['riskAware']
assert len(evaluation['candidateRoutes'])>=2
_,_,communication=call(gateway,'/api/modules/communication/catalog')
assert communication['contractsAdapted']>=1
status,_,_=call(services['intent']['base'],'/api/modules/evaluation/latest')
assert status==404,'module executed another module endpoint'
status,_,_=call(gateway,'/api/modules/communication/adapt-contract',{})
assert status==400,'invalid contract was silently accepted'
stale={**devices,'tick':0}
status,_,_=call(gateway,'/api/modules/device-state/snapshot',stale)
assert status==400,'out-of-order snapshot replaced the current tick'
traces={}
for name,trace in [('start',start_trace),('tick',tick_trace)]:
    query='{queryTrace(traceId:'+json.dumps(trace)+'){spans{serviceCode endpointName type refs{parentSegmentId parentSpanId}}}}'
    needed={'zlink-intent','zlink-communication','zlink-device-state'} if name=='start' else {'zlink-evaluation','zlink-planning','zlink-device-state','zlink-explanation'}
    for _ in range(20):
        _,_,result=call('http://127.0.0.1:12800','/graphql',{'query':query})
        spans=result['data']['queryTrace']['spans']
        actual={s['serviceCode'] for s in spans if s['type']=='Entry'}
        if needed<=actual:break
        time.sleep(1)
    assert needed<=actual,(name,actual,needed)
    for service in needed:assert any(s['serviceCode']==service and s['refs'] for s in spans),'unlinked module trace'
    traces[name]={'traceId':trace,'spans':spans}
_,_,catalog=call('http://127.0.0.1:12800','/graphql',{'query':'{listServices{id name}}'})
assert {s['name'] for s in services.values()} <= {s['name'] for s in catalog['data']['listServices']}
evidence={'services':services,'consistentMissionId':devices['missionId'],'tick':1,'route':tick['finalDecision']['route'],'traces':traces,'roleIsolation':404,'staleSnapshotRejected':400,'invalidContractRejected':400}
pathlib.Path('artifacts/six-modules-verification.json').write_text(json.dumps(evidence,ensure_ascii=False,indent=2),encoding='utf-8')
print('PASS nine independent processes; six business module RPCs; same mission/tick/decision; genuine linked start/tick traces; invalid input and role isolation')
