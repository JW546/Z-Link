"""Exercise live HTTP protection and query actual SkyWalking spans; does not advance the user's scene."""
import concurrent.futures,json,time,urllib.request,urllib.error,pathlib
def request(url,body=None):
    req=urllib.request.Request(url,data=None if body is None else json.dumps(body).encode(),headers={'Content-Type':'application/json'})
    try:
        with urllib.request.urlopen(req,timeout=15) as response:return response.status,dict(response.headers),json.load(response)
    except urllib.error.HTTPError as error:return error.code,dict(error.headers),json.load(error)
base='http://127.0.0.1:8080'
for port in (8080,8091,8092):
    status,_,health=request(f'http://127.0.0.1:{port}/api/health')
    assert status==200 and health['skywalkingAgent'] and health['governance']['sentinel'],health
status,headers,before=request(base+'/api/simulation/state')
assert status==200
trace=headers.get('X-trace-id') or headers.get('X-Trace-Id')
assert trace and trace not in ('N/A','Ignored_Trace'),headers
with concurrent.futures.ThreadPoolExecutor(max_workers=40) as pool:
    responses=list(pool.map(lambda _:request(base+'/api/simulation/state'),range(50)))
counts={str(status):sum(r[0]==status for r in responses) for status in (200,429)}
assert counts['429']>0 and all(r[0] in (200,429) for r in responses),counts
assert all(r[2].get('stage')=='SENTINEL_FLOW_CONTROL' for r in responses if r[0]==429)
time.sleep(1.2)
_,_,after=request(base+'/api/simulation/state')
assert after['currentTick']==before['currentTick'],'read-only protection test advanced scene'
query='{queryTrace(traceId:'+json.dumps(trace)+'){spans{serviceCode endpointName segmentId spanId refs{parentSegmentId parentSpanId}}}}'
spans=[]
for _ in range(15):
    _,_,result=request('http://127.0.0.1:12800/graphql',{'query':query})
    spans=result['data']['queryTrace']['spans']
    if len(spans)>=3:break
    time.sleep(1)
assert {'zlink-intent-collaboration','zlink-simulation'} <= {s['serviceCode'] for s in spans},spans
assert any(s['serviceCode']=='zlink-simulation' and s['refs'] for s in spans),'missing cross-service parent reference'
_,_,services=request('http://127.0.0.1:12800/graphql',{'query':'{listServices{id name}}'})
assert {'zlink-intent-collaboration','zlink-navigation','zlink-simulation',*('zlink-'+r for r in ['intent','communication','device-state','planning','explanation','evaluation'])} <= {s['name'] for s in services['data']['listServices']}
evidence={'httpProtection':counts,'traceId':trace,'spans':spans,'services':services['data']['listServices'],'sceneTickUnchanged':after['currentTick']}
path=pathlib.Path('artifacts/observability-logs/live-verification.json');path.write_text(json.dumps(evidence,indent=2),encoding='utf-8')
print('PASS real HTTP 429, scene unchanged, nine observed services and linked gateway/worker trace:',counts)
