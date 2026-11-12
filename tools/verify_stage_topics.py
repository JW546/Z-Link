import json,urllib.request
from pathlib import Path
config=json.loads(Path('artifacts/frontend-logs/deployment.json').read_text(encoding='utf-8-sig'))
base='http://127.0.0.1:%s/api'%config['frontendPort']
def post(path,body):
 req=urllib.request.Request(base+path,data=json.dumps(body,ensure_ascii=False).encode(),headers={'Content-Type':'application/json'})
 with urllib.request.urlopen(req,timeout=30) as r:return json.load(r)
post('/simulation/start',{'scenarioId':'beibei-district','missionIntent':'从西南大学到吾悦广场，优先安全，遇到拥堵请无人机和路侧单元协同'})
records=[];ticks=[];events_seen=set()
for tick in range(1,11):
 result=post('/simulation/tick',{});network=result['worldState']['roadNetwork'];edges={e['edgeId']:e for e in network['edges']};signals={s['signalId']:s for s in network['trafficSignals']}
 messages=result['ddsMessages'];assert result['tick']==tick and all(e['tick']==tick for e in messages)
 published={e['messageId']:e for e in messages if e['operation']=='PUBLISH'}
 for event in messages:
  payload=event['payload'];assert payload['sceneContext']['tick']==tick and payload['sceneContext']['trafficSource']=='PROJECT_SIMULATION'
  for road in payload['roadEvidence']:
   edge=edges[road['edgeId']];assert road['roadName']==edge['label'] and abs(road['congestionLevel']-edge['congestionLevel'])<=.001 and road['event']==edge['event']
   if road['event']:events_seen.add(road['event'])
   for light in road['signals']:
    actual=signals[light['signalId']];assert light['phase']==actual['phase'] and light['secondsRemaining']==actual['secondsRemaining']
  if event['operation']=='SUBSCRIBE':
   publication=published[event['messageId']];assert publication['payload']==payload and publication['sourceId']==event['publisherId']
 records+=messages;ticks.append({'tick':tick,'publications':len(published),'deliveries':sum(e['operation']=='SUBSCRIBE' for e in messages)})
summary={'stage':{'fromTick':1,'toTick':10,'ticks':ticks},'topicCount':len({e['topic'] for e in records}),'publications':sum(e['operation']=='PUBLISH' for e in records),'deliveries':sum(e['operation']=='SUBSCRIBE' for e in records),'eventsObserved':sorted(events_seen)}
Path('artifacts/stage-topic-verification.json').write_text(json.dumps(summary,ensure_ascii=False,indent=2),encoding='utf-8')
print(json.dumps(summary,ensure_ascii=True));print('PASS actual frontend -> gateway -> simulation; 10 ticks, road/signal evidence and publication/receipt payloads match')
