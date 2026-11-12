export type Coordinate = [number, number];
export type OsmRoad = { id?: string | number; name?: string; class?: string; coordinates?: Coordinate[] };

const distance = (a: Coordinate, b: Coordinate) => {
  const dx = (a[0] - b[0]) * Math.cos((a[1] + b[1]) * Math.PI / 360);
  const dy = a[1] - b[1];
  return Math.hypot(dx, dy);
};

/** Shortest path over the actual OSM way segments, with endpoints snapped to nearby segments. */
export function routeOnOsm(roads: OsmRoad[], origin: Coordinate, destination: Coordinate): Coordinate[] | null {
  const points: Coordinate[] = [];
  const links: Array<{ a: number; b: number; cost: number }> = [];
  const index = (p: Coordinate) => {
    const key = `${p[0].toFixed(6)},${p[1].toFixed(6)}`;
    let i = points.findIndex(q => `${q[0].toFixed(6)},${q[1].toFixed(6)}` === key);
    if (i < 0) { i = points.length; points.push(p); }
    return i;
  };
  for (const road of roads) {
    const coords = road.coordinates ?? [];
    if (["footway", "path", "steps", "cycleway", "pedestrian"].includes(road.class ?? "")) continue;
    for (let i = 1; i < coords.length; i++) {
      const a=index(coords[i-1]), b=index(coords[i]);
      links.push({a,b,cost:distance(coords[i-1],coords[i])});
    }
  }
  if (!points.length) return null;
  const nearest = (p: Coordinate) => points.reduce((best, q, i) => distance(q,p)<distance(points[best],p)?i:best,0);
  const start=nearest(origin), end=nearest(destination);
  if (distance(points[start],origin) > 0.01 || distance(points[end],destination) > 0.01) return null;
  const graph=points.map(()=>[] as Array<{to:number;cost:number}>);
  for (const e of links) { graph[e.a].push({to:e.b,cost:e.cost}); graph[e.b].push({to:e.a,cost:e.cost}); }
  const dist=points.map(()=>Infinity), prev=points.map(()=>-1), seen=points.map(()=>false); dist[start]=0;
  for (;;) {
    let u=-1; for(let i=0;i<points.length;i++) if(!seen[i]&&(u<0||dist[i]<dist[u]))u=i;
    if(u<0||!Number.isFinite(dist[u])||u===end)break; seen[u]=true;
    for(const e of graph[u]) if(dist[e.to]>dist[u]+e.cost){dist[e.to]=dist[u]+e.cost;prev[e.to]=u;}
  }
  if (!Number.isFinite(dist[end])) return null;
  const path:Coordinate[]=[]; for(let i=end;i>=0;i=prev[i]){path.push(points[i]);if(i===start)break;}
  if(path[path.length-1]!==points[start])return null;
  path.reverse(); return [origin,...path,destination];
}
