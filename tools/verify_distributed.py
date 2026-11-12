import json,urllib.request,urllib.error
from pathlib import Path
registry='http://127.0.0.1:8848/nacos'
def call(base,path,body=None):
 req=urllib.request.Request(base+path,data=None if body is None else json.dumps(body,ensure_ascii=False).encode(),headers={'Content-Type':'application/json'})
 try:
  with urllib.request.urlopen(req,timeout=60) as r:return r.status,{k.lower():v for k,v in r.headers.items()},json.load(r)
 except urllib.error.HTTPError as e:return e.code,{k.lower():v for k,v in e.headers.items()},json.load(e)
services={}
for name,role in [('zlink-intent-collaboration','gateway'),('zlink-navigation','navigation'),('zlink-simulation','simulation')]+[('zlink-'+r,r) for r in ['intent','communication','device-state','planning','explanation','evaluation']]:
 _,_,listing=call(registry,'/v1/ns/instance/list?serviceName='+name)
 for host in listing['hosts']:
  if not host['healthy'] or not host['enabled']:continue
  base='http://%s:%s'%(host['ip'],host['port'])
  _,_,health=call(base,'/api/health')
  if health.get('serviceRole')==role:services[role]={'name':name,'base':base,'pid':health['pid']};break
 assert role in services,(name,'missing healthy role')
assert len({s['pid'] for s in services.values()})==9
base=services['gateway']['base']
status,headers,start=call(base,'/api/simulation/start',{'scenarioId':'beibei-district','missionIntent':'从天生丽街到吾悦广场，优先安全，让无人机和路侧单元协同'})
assert status==200 and start['currentTick']==0,(status,start)
assert headers.get('x-zlink-service')=='zlink-simulation',headers
for i in range(1,4):
 status,headers,tick=call(base,'/api/simulation/tick',{})
 assert status==200 and tick['tick']==i and tick['agentAdvice'] and tick['conflictResolution'] and tick['finalDecision']
 assert all(e['tick']==i for e in tick['ddsMessages'])
 _,_,worker=call(services['simulation']['base'],'/api/simulation/state')
 assert worker['currentTick']==i
status,headers,invalid=call(base,'/api/navigation/route',{'destination':'吾悦广场'})
assert status==400 and headers.get('x-zlink-service')=='zlink-navigation',(status,headers,invalid)
status,_,invalid=call(services['navigation']['base'],'/api/simulation/state')
assert status==404, 'navigation worker must not execute simulation'
status,headers,bad=call(base,'/api/simulation/start',{'scenarioId':'beibei-district','missionIntent':'从西南大学到北京天安门'})
assert status==400,'gateway must preserve task validation failure'
result={'services':services,'verifiedTicks':3,'agentAdvice':len(tick['agentAdvice']),'ddsThisTick':len(tick['ddsMessages']),'decision':tick['finalDecision'],'gatewayHeaders':headers,'navigationValidationStatus':400,'roleIsolationStatus':404}
Path('artifacts/distributed-verification.json').write_text(json.dumps(result,ensure_ascii=False,indent=2),encoding='utf-8')
print(json.dumps(result,ensure_ascii=True))
print('PASS independent processes -> Nacos discovery -> gateway -> task binding -> DDS/Agents/conflict/decision -> shared simulation state; navigation forwarding and role isolation')
