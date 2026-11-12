"""Real navigation probe using a public campus sample, never a browser-location substitute."""
import json,urllib.request,time
origin={'lng':106.418,'lat':29.817}
for destination in ['吾悦广场','天奇广场']:
 started=time.monotonic()
 request=urllib.request.Request('http://127.0.0.1:5173/api/navigation/route',data=json.dumps({'origin':origin,'destination':destination},ensure_ascii=False).encode(),headers={'Content-Type':'application/json'})
 with urllib.request.urlopen(request,timeout=40) as response: result=json.load(response)
 print(json.dumps({'query':destination,'public_sample_origin':origin,'seconds':round(time.monotonic()-started,2),'ok':result.get('ok'),'destination':result.get('destination'),'distanceMeters':result.get('distanceMeters'),'durationSeconds':result.get('durationSeconds'),'routePoints':len(result.get('routeCoordinates',[])),'reason':result.get('reason')},ensure_ascii=True),flush=True)
 if destination=='吾悦广场': assert result.get('ok') and result['distanceMeters']>0 and result['durationSeconds']>0 and len(result['routeCoordinates'])>1
