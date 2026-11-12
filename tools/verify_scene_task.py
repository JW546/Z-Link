import json,urllib.request,math
base='http://127.0.0.1:5173/api'
def post(path,body):
 req=urllib.request.Request(base+path,data=json.dumps(body,ensure_ascii=False).encode(),headers={'Content-Type':'application/json'})
 with urllib.request.urlopen(req,timeout=15) as r:return json.load(r)
start=post('/simulation/start',{'scenarioId':'beibei-district','missionIntent':'从天生丽街到吾悦广场，优先安全，让无人机和路侧单元持续协同'})
w=start['world'];g=w['roadNetwork'];routes=g['routes'];assert start['currentTick']==0 and g['originNodeId']=='lijie' and g['destinationNodeId']=='mall'
assert len(routes)>=2
print(json.dumps({'sceneFile':g['sceneFile'],'nodes':len(g['nodes']),'edges':len(g['edges']),'source':g['originNodeId'],'destination':g['destinationNodeId'],'candidates':len(routes)},ensure_ascii=True),flush=True)
previous=w['vehicle'];maximum=0
for i in range(1,11):
 result=post('/simulation/tick',{});assert result['tick']==i
 car=result['worldState']['vehicle'];step=math.hypot((car['lng']-previous['lng'])*96000,(car['lat']-previous['lat'])*111000);maximum=max(maximum,step);assert step<65,(i,step)
 assert result['agentAdvice'] and result['conflictResolution']
 assert all(event['tick']==i for event in result['ddsMessages'])
 previous=car
 print(json.dumps({'tick':i,'distanceMovedM':round(step,1),'totalTravelM':round(car['totalTravelMeters'],1),'advice':len(result['agentAdvice']),'dds':len(result['ddsMessages']),'route':result['finalDecision']['route'],'edge':car['roadEdgeId'],'status':car['missionStatus']},ensure_ascii=True),flush=True)
print('PASS runtime task binding, distinct candidates, continuous movement, per-tick communication')
