import json,math,heapq,collections
from pathlib import Path
m=json.load(open('frontend/public/beibei-osm.json',encoding='utf-8'))
def hav(a,b):
 x,y=a;u,v=b;r=math.pi/180;h=math.sin((v-y)*r/2)**2+math.cos(y*r)*math.cos(v*r)*math.sin((u-x)*r/2)**2
 return 12742000*math.asin(min(1,math.sqrt(h)))
def gcj(x,y):
 a=x-105;b=y-35;p=math.pi
 la=-100+2*a+3*b+.2*b*b+.1*a*b+.2*math.sqrt(abs(a));la+=(20*math.sin(6*a*p)+20*math.sin(2*a*p))*2/3+(20*math.sin(b*p)+40*math.sin(b/3*p))*2/3+(160*math.sin(b/12*p)+320*math.sin(b*p/30))*2/3
 lo=300+a+2*b+.1*a*a+.1*a*b+.1*math.sqrt(abs(a));lo+=(20*math.sin(6*a*p)+20*math.sin(2*a*p))*2/3+(20*math.sin(a*p)+40*math.sin(a/3*p))*2/3+(150*math.sin(a/12*p)+300*math.sin(a/30*p))*2/3
 rad=y*p/180;v=1-.006693421622965943*math.sin(rad)**2;s=math.sqrt(v)
 return x+lo*180/(6378245/s*math.cos(rad)*p),y+la*180/((6378245*(1-.006693421622965943))/(v*s)*p)
def wgs(p):
 q=p
 for _ in range(5):
  t=gcj(*q);q=(q[0]+p[0]-t[0],q[1]+p[1]-t[1])
 return q
points={};adj=collections.defaultdict(dict);meta={}
allowed={'trunk','primary','secondary','tertiary','residential','unclassified','living_street','service','trunk_link','primary_link','secondary_link','tertiary_link'}
for road in m['roads']:
 if road['class'] not in allowed:continue
 cs=road['coordinates']
 for a,b in zip(cs,cs[1:]):
  if not all(106.402<x<106.439 and 29.807<y<29.831 for x,y in (a,b)):continue
  ka=tuple(a);kb=tuple(b)
  if ka==kb:continue
  points[ka]=a;points[kb]=b;d=hav(a,b);adj[ka][kb]=d;adj[kb][ka]=d
  meta[frozenset((ka,kb))]={'roadName':road['name'] if road['name'] not in allowed else '校区/街区支路','osmId':road['id'],'roadClass':road['class']}
# Largest connected road component prevents inventing connections across missing ways.
remaining=set(adj);components=[]
while remaining:
 start=next(iter(remaining));seen={start};todo=[start]
 while todo:
  for v in adj[todo.pop()]:
   if v not in seen:seen.add(v);todo.append(v)
 remaining-=seen;components.append(seen)
component=max(components,key=len)
landmarks=[('origin','西南大学（北碚校区）',[106.422968,29.821737]),('lijie','天生丽街',[106.423104,29.814173]),('mall','吾悦广场（重庆北碚店）',[106.432884,29.822252])]
anchors={};pois=[]
for ident,name,coord in landmarks:
 raw=wgs(coord);anchor=min(component,key=lambda p:hav(raw,p));anchors[ident]=anchor
 pois.append({'nodeId':ident,'label':name,'poiCoordinatesGCJ02':coord,'roadAnchorWGS84':list(anchor),'anchorDistanceMeters':round(hav(raw,anchor),1),'source':'高德 POI 2026-11-10；GCJ02 转 WGS84 后锚定 OSM 可通行道路节点'})
def shortest(start,end,banned=set(),penalties=None):
 q=[(0,start)];dist={start:0};prev={}
 while q:
  d,u=heapq.heappop(q)
  if u==end:
   path=[u]
   while u!=start:u=prev[u];path.append(u)
   return d,path[::-1]
  if d!=dist[u]:continue
  for v,c in adj[u].items():
   if frozenset((u,v)) in banned:continue
   nd=d+c*(penalties or {}).get(frozenset((u,v)),1)
   if nd<dist.get(v,math.inf):dist[v]=nd;prev[v]=u;heapq.heappush(q,(nd,v))
 return None
used=set()
for a,b in [('origin','mall'),('origin','lijie'),('lijie','mall')]:
 first=shortest(anchors[a],anchors[b]);assert first
 choices=[first];unique={tuple(first[1])}
 for u,v in zip(first[1],first[1][1:]):
  alt=shortest(anchors[a],anchors[b],{frozenset((u,v))})
  if alt and tuple(alt[1]) not in unique and alt[0]<first[0]*2.5:choices.append(alt);unique.add(tuple(alt[1]))
 choices.sort()
 selected=choices[:2]
 penalized={frozenset((u,v)):12 for u,v in zip(first[1],first[1][1:])}
 for attempt in range(4):
  alternative=shortest(anchors[a],anchors[b],penalties=penalized)
  if alternative:
   selected.append(alternative)
   for u,v in zip(alternative[1],alternative[1][1:]):penalized[frozenset((u,v))]=penalized.get(frozenset((u,v)),1)+12
 for _,path in selected:used.update(frozenset((u,v)) for u,v in zip(path,path[1:]))
graph=collections.defaultdict(set)
for edge in used:
 a,b=tuple(edge);graph[a].add(b);graph[b].add(a)
keep={p for p,ns in graph.items() if len(ns)!=2 or len({meta[frozenset((p,n))]['roadName'] for n in ns})>1}|set(anchors.values())
ids={p:f'junction-{i}' for i,p in enumerate(sorted(keep))}
for ident,p in anchors.items():ids[p]=ident
allp=list(graph);bounds=[min(p[0] for p in allp),min(p[1] for p in allp),max(p[0] for p in allp),max(p[1] for p in allp)]
nodes=[]
for p in sorted(keep):
 ident=ids[p];name=next((x['label'] for x in pois if x['nodeId']==ident),'');names=sorted({meta[frozenset((p,n))]['roadName'] for n in graph[p]});label=name or ' / '.join(names)
 nodes.append({'nodeId':ident,'label':label,'landmark':bool(name),'lng':p[0],'lat':p[1],'x':8+(p[0]-bounds[0])/(bounds[2]-bounds[0])*84,'y':92-(p[1]-bounds[1])/(bounds[3]-bounds[1])*84})
edges=[];walked=set()
for start in sorted(keep):
 for nxt in sorted(graph[start]):
  if frozenset((start,nxt)) in walked:continue
  path=[start,nxt];walked.add(frozenset((start,nxt)));prev=start;current=nxt
  while current not in keep:
   follow=next(n for n in graph[current] if n!=prev);walked.add(frozenset((current,follow)));path.append(follow);prev,current=current,follow
  records=[meta[frozenset((a,b))] for a,b in zip(path,path[1:])];names=list(dict.fromkeys(r['roadName'] for r in records));osm=list(dict.fromkeys(r['osmId'] for r in records))
  edges.append({'edgeId':f'osm-road-{len(edges)}','fromNodeId':ids[start],'toNodeId':ids[current],'label':' / '.join(names),'lengthKm':sum(hav(a,b) for a,b in zip(path,path[1:]))/1000,'geometry':[list(p) for p in path],'osmWayIds':osm,'roadClass':records[0]['roadClass']})
# Independent schematic positions spread parallel/nearby roads without changing their connectivity.
import random
rnd=random.Random(73)
xy={n['nodeId']:[n['x']+rnd.uniform(-1,1),n['y']+rnd.uniform(-1,1)] for n in nodes}
fixed={'origin':[14,24],'mall':[86,24],'lijie':[40,86]}
xy.update({k:list(v) for k,v in fixed.items()})
for step in range(650):
 force={key:[0.,0.] for key in xy}
 for i,a in enumerate(xy):
  for b in list(xy)[i+1:]:
   dx=xy[a][0]-xy[b][0];dy=xy[a][1]-xy[b][1];d=max(.5,math.hypot(dx,dy));f=90/(d*d)
   force[a][0]+=dx/d*f;force[a][1]+=dy/d*f;force[b][0]-=dx/d*f;force[b][1]-=dy/d*f
 for e in edges:
  a=e['fromNodeId'];b=e['toNodeId'];dx=xy[b][0]-xy[a][0];dy=xy[b][1]-xy[a][1];d=max(.1,math.hypot(dx,dy));f=(d-12)*.05
  force[a][0]+=dx/d*f;force[a][1]+=dy/d*f;force[b][0]-=dx/d*f;force[b][1]-=dy/d*f
 for key in xy:
  if key in fixed:continue
  xy[key][0]=max(6,min(94,xy[key][0]+max(-1,min(1,force[key][0]))*.4))
  xy[key][1]=max(8,min(92,xy[key][1]+max(-1,min(1,force[key][1]))*.4))
for n in nodes:n['schematicX'],n['schematicY']=xy[n['nodeId']]
data={'name':'西南大学周边真实道路协同实验区','source':'© OpenStreetMap contributors / Geofabrik 重庆 2026-11-08；地点高德 POI 2026-11-10','coordinateSystem':'WGS84','sourceFile':'frontend/public/beibei-osm.json','bounds':bounds,'landmarks':pois,'nodes':nodes,'edges':edges,'limitations':'道路为局部提取、双向抽象；不含完整单行/限行规则，不作为实际驾车导航。红绿灯、拥堵和事故为仿真设定，不代表现场灯控或实时路况。'}
Path('data/scenes/swu-neighborhood.json').write_text(json.dumps(data,ensure_ascii=False,indent=2),encoding='utf-8')
print(json.dumps({'nodes':len(nodes),'edges':len(edges),'anchors':pois,'roadNames':sorted({e['label'] for e in edges})},ensure_ascii=True))
